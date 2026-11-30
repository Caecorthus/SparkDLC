package dev.caecorthus.sparkdlc.item.grenade;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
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
 * <p>{@link #land}: all the rays of one blast on one victim are ONE hit. The rays on each part are added up, each
 * worth the weapon's damage per ray in vanilla points, and that per-part amount enters the {@code health} feature
 * through a single call ({@code BodyDamageService.damageEachPartThroughArmor}) together with the killer, the
 * death-reason object and the blast's own kill call; nothing is written to the pool before it. The kill call runs
 * only when the hit leaves the pool lethal, so a victim who survives is never handed to it. A struck victim shows a
 * hurt as for a knife stab: the vanilla hurt packet with an attacker-less source, which tells nothing about who
 * threw the blast.</p>
 *
 * 一次爆炸的射线在部位血量池所覆盖的身体上击中了什么（{@link BlastRayGeometry}），以及它如何落到受害者身上。仅服务端。每次爆炸
 * 只投射一次，早于其任何受害者受伤或被击杀，采用各身体当时的姿态（{@code BodyHitboxes.currentPose}：爆炸背后没有瞄准的客户端，
 * 因此不做回溯）。
 *
 * <p>{@link #land}：一次爆炸落在同一名受害者身上的所有射线算作一击。各部位上的射线分别累加，每条按该武器每条射线的伤害（原版
 * 点数）计，这组分部位的数值连同凶手、死因对象与爆炸自身的击杀调用，经由唯一一次调用进入 {@code health} 功能
 * （{@code BodyDamageService.damageEachPartThroughArmor}）；在此之前不向血量池写入任何东西。只有这一击让血量池进入致死状态时
 * 才执行击杀调用，因此幸存的受害者绝不会被交给它。被击中的受害者与被小刀刺中时一样表现一次受击：原版受击数据包，来源不带
 * 攻击者，不透露爆炸出自谁手。</p>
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
     * Lands the rays of one blast on {@code victim} as one hit (class comment): {@code rays[part]} rays of
     * {@code damagePerRay} vanilla points each, through the victim's armour, by {@code killer} with
     * {@code deathReason}; {@code kill} is the blast's own kill call for this victim and runs only when the pool is
     * lethal afterwards. Nothing happens, and false is returned, when the pool no longer applies to the victim
     * (the round ended while the blast was being settled). Returns whether the pool is lethal.
     * 把一次爆炸的射线作为一击落到 {@code victim} 身上（见类注释）：{@code rays[部位]} 条射线、每条 {@code damagePerRay} 点原版
     * 伤害，经过受害者的护甲，由 {@code killer} 以 {@code deathReason} 负责；{@code kill} 是爆炸针对这名受害者自己的击杀调用，
     * 只有之后血量池处于致死状态时才执行。血量池已不再适用于受害者时（爆炸结算途中对局结束）什么都不做并返回 false。返回
     * 血量池是否处于致死状态。
     */
    public static boolean land(ServerPlayerEntity victim, int[] rays, float damagePerRay,
                               @Nullable ServerPlayerEntity killer, Identifier deathReason, Runnable kill) {
        if (!BodyDamageService.applies(victim)) {
            return false;
        }
        float[] amounts = new float[PART_COUNT];
        boolean any = false;
        for (int part = 0; part < PART_COUNT; part++) {
            amounts[part] = rays[part] * damagePerRay;
            any |= amounts[part] > 0.0F;
        }
        if (!any) {
            return false;
        }
        ServerWorld world = victim.getServerWorld();
        world.sendEntityDamage(victim, world.getDamageSources().generic());
        return BodyDamageService.damageEachPartThroughArmor(victim, amounts,
                world.getDamageSources().explosion(null, null), killer, deathReason, kill);
    }
}
