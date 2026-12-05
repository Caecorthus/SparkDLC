package dev.caecorthus.sparkdlc.item.grenade;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the rays of one blast struck on the bodies the body-health pool covers ({@link BlastRayGeometry}), and how
 * that lands on a victim. Server only. Cast once per blast, before any of its victims is hurt or killed, at each
 * body's pose of that moment ({@code BodyHitboxes.currentPose}: a blast has no aiming client, so nothing is rewound).
 *
 * <p>{@link #strike}: all the rays of one blast on one victim are ONE hit, and the one entry of a blast's attack. The
 * rays on each part are added up, each worth the weapon's damage per ray in vanilla points, and that per-part amount is
 * struck through the one entry point of an attack ({@code Attacks.strike}, the hit built by
 * {@code BodyHit.Builder.onEachPart}) together with the killer, the death-reason object, the blast centre as the hit's
 * origin and the blast's own kill call; nothing is written to the pool before it. There the registered immunities and shields are asked about the
 * whole hit first: one they void or absorb does nothing to the victim, shows no hurt and reaches no kill call, and
 * a blast has no attacker-side cost to pay for it. The kill call runs only when the hit leaves the pool lethal, so
 * a victim who survives is never handed to it. A struck victim shows the vanilla hurt as a knife stab does (the hit's
 * default, {@code health.BodyHurt}): the hurt packet with an attacker-less source, which tells nothing about who
 * threw the blast, the hurt sound for everybody around, and, an explosion being a source vanilla does not knock back
 * with, no camera direction.</p>
 *
 * 一次爆炸的射线在部位血量池所覆盖的身体上击中了什么（{@link BlastRayGeometry}），以及它如何落到受害者身上。仅服务端。每次爆炸
 * 只投射一次，早于其任何受害者受伤或被击杀，采用各身体当时的姿态（{@code BodyHitboxes.currentPose}：爆炸背后没有瞄准的客户端，
 * 因此不做回溯）。
 *
 * <p>{@link #strike}：一次爆炸落在同一名受害者身上的所有射线算作一击，也是爆炸攻击唯一的入口。各部位上的射线分别累加，每条按该武器
 * 每条射线的伤害（原版点数）计，这组分部位的数值连同凶手、死因对象、作为来源位置的爆心与爆炸自身的击杀调用，经由攻击唯一的入口
 * 出手（{@code Attacks.strike}，受击由 {@code BodyHit.Builder.onEachPart} 构造）；在此之前不向血量池写入任何东西。
 * 在那里会先就整次受击询问已注册的免疫与护盾：被判无效或被吸收的受击对受害者毫无影响，没有受击表现，也不会走到击杀调用，
 * 而爆炸没有需要为此支付的攻击方代价。只有这一击让血量池进入致死状态时才执行击杀调用，因此幸存的受害者绝不会被交给它。
 * 被击中的受害者与被小刀刺中时一样表现原版受击（受击的默认表现，{@code health.BodyHurt}）：来源不带攻击者的受击数据包，
 * 不透露爆炸出自谁手；给周围每个人的受击音；爆炸属于原版不造成击退的来源，因此镜头晃动不带方向。</p>
 */
public final class BlastBodyRays {
    /** A blast with no body on the pool in it. / 范围内没有任何血量池覆盖的身体的爆炸。 */
    public static final BlastBodyRays NONE = new BlastBodyRays(Map.of());
    private static final int PART_COUNT = BodyPart.values().length;

    /** Every body the rays were cast at, with the rays on each part; all zeros for a body no ray struck. / 射线投向的每个身体及其各部位上的射线数。 */
    private final Map<ServerPlayerEntity, int[]> rays;

    private BlastBodyRays(Map<ServerPlayerEntity, int[]> rays) {
        this.rays = rays;
    }

    /** See {@code GrenadeBlastService.bodyRays}, which supplies the block snapshot. / 见提供方块快照的 {@code GrenadeBlastService.bodyRays}。 */
    static BlastBodyRays cast(List<ServerPlayerEntity> bodies, GrenadeBlastGeometry.Point origin,
                              GrenadeBlastGeometry.Space space, double reach, BlastRayGeometry.Metric metric) {
        if (bodies.isEmpty()) {
            return NONE;
        }
        List<BodyPose> poses = new ArrayList<>(bodies.size());
        for (ServerPlayerEntity body : bodies) {
            poses.add(BodyHitboxes.currentPose(body));
        }
        int[][] struck = BlastRayGeometry.cast(origin, poses, space, reach, metric);
        Map<ServerPlayerEntity, int[]> rays = new IdentityHashMap<>();
        for (int index = 0; index < bodies.size(); index++) {
            rays.putIfAbsent(bodies.get(index), struck[index]);
        }
        return new BlastBodyRays(rays);
    }

    /**
     * Whether {@code player} was one of the bodies of this blast: its rays, not the blast's ordinary victim rule,
     * decide what happens to that player. / {@code player} 是否为本次爆炸的身体之一：此时由射线而非爆炸原有的受害者规则
     * 决定其遭遇。
     */
    public boolean covers(ServerPlayerEntity player) {
        return rays.containsKey(player);
    }

    /**
     * The rays that struck each part of {@code player} (indexed by {@link BodyPart#ordinal()}, a copy), or null when
     * none did or the player was no body of this blast.
     * 击中 {@code player} 各部位的射线数（以 {@link BodyPart#ordinal()} 为下标，副本）；没有射线击中或该玩家不是本次爆炸的身体时
     * 为 null。
     */
    public int @Nullable [] on(ServerPlayerEntity player) {
        int[] struck = rays.get(player);
        if (struck == null) {
            return null;
        }
        for (int count : struck) {
            if (count > 0) {
                return struck.clone();
            }
        }
        return null;
    }

    /**
     * THE entry of a blast's attack on one victim (2026-12-03, mode parity): builds the attack and strikes it through
     * {@code Attacks.strike}, which picks the landing, so no blast branches on the mode. {@code rays} are the rays of
     * this blast that struck {@code victim} ({@link #on}, indexed by {@link BodyPart#ordinal()}), null for a victim the
     * blast cast no rays at. With rays the attack is one hit (class comment): {@code rays[part]} rays of
     * {@code damagePerRay} vanilla points each, through the victim's armour, by {@code killer} with
     * {@code deathReason}, coming from {@code origin} (the blast centre; null when unknown), whose {@code kill} (the
     * blast's own kill call for this victim) runs only when the pool is lethal afterwards; nothing happens, and
     * {@code VOIDED} is returned, when no ray struck or the victim is no longer playing and alive (the round ended while
     * the blast was being settled). Without rays the attack carries no pool damage and is
     * {@linkplain BodyHit.Builder#outright outright}: the blast's old kill, as it always was (a victim the pool did not
     * cover when the rays were cast, a Raven Form crow's owner caught through the crow). {@code kill} may be
     * {@code BodyDamageService.KILL_LATER} for a hit with rays. Returns what became of the attack.
     * 一次爆炸对一名受害者的攻击的<b>唯一</b>入口（2026-12-03，模式互通）：构造攻击并经 {@code Attacks.strike} 出手，由它选择落地
     * 方式，因此没有爆炸按模式分支。{@code rays} 是本次爆炸击中 {@code victim} 的射线（{@link #on}，以 {@link BodyPart#ordinal()} 为
     * 下标），爆炸未向其投射线的受害者为 null。有射线时这次攻击是一击（见类注释）：{@code rays[部位]} 条射线、每条
     * {@code damagePerRay} 点原版伤害，经过受害者的护甲，由 {@code killer} 以 {@code deathReason} 负责，来自 {@code origin}（爆心；
     * 未知时为 null），其 {@code kill}（爆炸针对这名受害者自己的击杀调用）只有之后血量池处于致死状态时才执行；没有射线击中，或受害者
     * 已不在局中存活时（爆炸结算途中对局结束），什么都不做并返回 {@code VOIDED}。没有射线时这次攻击不带血量池伤害，为
     * {@linkplain BodyHit.Builder#outright 直接击杀}：即爆炸一贯的击杀（投射线时血量池不覆盖的受害者、经由乌鸦被波及的化鸦乌鸦主人）。
     * 带射线的受击可以 {@code BodyDamageService.KILL_LATER} 作为 {@code kill}。返回这次攻击的结局。
     */
    public static AttackOutcome strike(ServerPlayerEntity victim, int @Nullable [] rays, float damagePerRay,
                                        @Nullable ServerPlayerEntity killer, Identifier deathReason,
                                        @Nullable Vec3d origin, Runnable kill) {
        float[] amounts = new float[PART_COUNT];
        if (rays != null) {
            if (!GameFunctions.isPlayerPlayingAndAlive(victim)) {
                return AttackOutcome.VOIDED;
            }
            boolean any = false;
            for (int part = 0; part < PART_COUNT; part++) {
                amounts[part] = rays[part] * damagePerRay;
                any |= amounts[part] > 0.0F;
            }
            if (!any) {
                return AttackOutcome.VOIDED;
            }
        }
        return Attacks.strike(BodyHit
                .of(victim, victim.getServerWorld().getDamageSources().explosion(null, null), killer, deathReason)
                .onEachPart(amounts)
                .from(origin)
                .outright(rays == null)
                .build(), kill);
    }
}
