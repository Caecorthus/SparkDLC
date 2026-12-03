package dev.caecorthus.sparkdlc.item.grenade;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The player victims of one sphere blast ({@code GrenadeBlastService.victims}), in the order of the blast's own
 * candidates. Two kinds, told apart per player by whether the body-health pool covered them when the blast went off:
 * a player it does not cover is a victim by the 27-sample rule ({@code GrenadeBlastService.filterVictims}) and is
 * killed outright, as ever; a player it covers is a victim when at least one ray struck a part of the body
 * ({@link BlastBodyRays}) and takes body damage, dying only if that leaves the pool lethal. That hit carries the
 * blast centre as its origin, and an immunity or a shield registered with the health feature may void or absorb it
 * whole: such a victim is untouched and reaches no kill call.
 *
 * <p>The blast keeps its own loop and its own kill call: for each victim it calls {@link #settle} with that call,
 * wrappers and all. A blast whose kill loop is somebody else's (the Wathe grenade's is Wathe's) calls
 * {@link #settleAhead} instead and hands that loop the players it returns. Either way each victim is one attack
 * through {@link BlastBodyRays#strike}, the one entry of a blast's attack (2026-12-03, mode parity).</p>
 *
 * 一次球形爆炸的玩家受害者（{@code GrenadeBlastService.victims}），按爆炸自身候选者的顺序。分两类，按爆炸发生时部位血量池是否
 * 覆盖该玩家逐人区分：未被覆盖的玩家按 27 采样点规则（{@code GrenadeBlastService.filterVictims}）成为受害者，并一如既往地被
 * 直接击杀；被覆盖的玩家只要身体某个部位被至少一条射线击中（{@link BlastBodyRays}）就是受害者，承受部位伤害，只有血量池因此
 * 进入致死状态才会死亡。这一击以爆心作为来源位置，在血量功能中注册的免疫或护盾可以把它整个判为无效或吸收：这样的受害者毫发
 * 无损，也不会走到任何击杀调用。
 *
 * <p>爆炸保留自己的循环与自己的击杀调用：对每名受害者调用 {@link #settle} 并传入该调用及其全部包装。击杀循环属于别人的爆炸
 * （Wathe 手雷的循环属于 Wathe）改为调用 {@link #settleAhead}，并把它返回的玩家交给那个循环。无论哪种，每名受害者都是经
 * {@link BlastBodyRays#strike}（爆炸攻击唯一的入口）的一次攻击（2026-12-03，模式互通）。</p>
 */
public final class BlastVictims {
    private final List<ServerPlayerEntity> victims;
    private final BlastBodyRays rays;
    /** The blast centre, the origin of the hits. / 爆心，即各次受击的来源位置。 */
    private final Vec3d center;

    BlastVictims(List<ServerPlayerEntity> victims, BlastBodyRays rays, Vec3d center) {
        this.victims = List.copyOf(victims);
        this.rays = rays;
        this.center = center;
    }

    /** Every victim, in candidate order. / 全部受害者，按候选顺序。 */
    public List<ServerPlayerEntity> all() {
        return victims;
    }

    /** The rays on the bodies the pool covers. / 血量池所覆盖身体上的射线。 */
    public BlastBodyRays rays() {
        return rays;
    }

    /**
     * Settles one victim of {@link #all}: one attack through the blast's one entry ({@link BlastBodyRays#strike}), which
     * the one entry point of an attack lands. A victim the blast cast no rays at: the attack is the blast's old kill,
     * {@code kill} runs, exactly what the blast did before. A body of the blast: its rays land as one hit of
     * {@code damagePerRay} vanilla points per ray, and {@code kill} runs only if that leaves the pool lethal; a body no
     * ray struck is untouched. {@code kill} must be the blast's own kill call for this victim, with {@code killer} and
     * {@code deathReason} the very objects it passes. Returns whether {@code kill} ran (for
     * {@code BodyDamageService.KILL_LATER}: whether it is due); false for a survivor, and for a victim whose hit was
     * voided or absorbed.
     * 结算 {@link #all} 中的一名受害者：经爆炸唯一的入口（{@link BlastBodyRays#strike}）承受一次攻击，由攻击唯一的入口让它落下。爆炸
     * 未向其投射线的受害者：这次攻击就是爆炸一贯的击杀，执行 {@code kill}，与爆炸以往的行为完全一致。爆炸的身体：其射线作为一击落下，
     * 每条 {@code damagePerRay} 点原版伤害，只有血量池因此进入致死状态才执行 {@code kill}；没有射线击中的身体毫发无损。{@code kill}
     * 必须是爆炸针对这名受害者自己的击杀调用，{@code killer} 与 {@code deathReason} 即它所传入的那两个对象本身。返回 {@code kill}
     * 是否已执行（对于 {@code BodyDamageService.KILL_LATER}：是否应当执行）；幸存者以及受击被判无效或被吸收的受害者为 false。
     */
    public boolean settle(ServerPlayerEntity victim, float damagePerRay, @Nullable ServerPlayerEntity killer,
                          Identifier deathReason, Runnable kill) {
        int[] struck = rays.on(victim);
        if (struck == null && rays.covers(victim)) {
            return false;
        }
        return BlastBodyRays.strike(victim, struck, damagePerRay, killer, deathReason, center, kill).killRan();
    }

    /**
     * For a blast that does not own its kill loop: strikes the rays on every body now, killing nobody, and returns the
     * players the loop is to kill, in victim order: the victims the blast cast no rays at, whose attack is the loop's
     * own kill call (Wathe's grenade loop, its own kill call an attack of its own), and the bodies the hit left lethal.
     * A survivor is left out, so the loop and whatever wraps its kill call never see them. The hits land with
     * {@code BodyDamageService.KILL_LATER}; the caller runs the loop inside
     * {@code BodyDamageService.runWithDeferredKills}, so that the shields which answered a hit here are not asked
     * again by the loop's kill and a kill the loop's protections take back rolls the hit back.
     * 供不拥有击杀循环的爆炸使用：立即把射线落到每个身体上，不击杀任何人，并按受害者顺序返回应由该循环击杀的玩家：爆炸未向其投射线
     * 的受害者（其攻击就是该循环自己的击杀调用：Wathe 的手雷循环，其击杀调用本身就是一次攻击），以及这一击之后处于致死状态的身体。
     * 幸存者不在其中，因此该循环及包裹其击杀调用的一切都不会见到他们。这些受击以 {@code BodyDamageService.KILL_LATER} 落下；调用方在
     * {@code BodyDamageService.runWithDeferredKills} 之内执行该循环，使在此处已就受击作答的护盾不会被循环的击杀再次询问，而被循环中的
     * 保护取消的击杀会让这一击回滚。
     */
    public List<ServerPlayerEntity> settleAhead(float damagePerRay, @Nullable ServerPlayerEntity killer,
                                                Identifier deathReason) {
        List<ServerPlayerEntity> toKill = new ArrayList<>(victims.size());
        for (ServerPlayerEntity victim : victims) {
            int[] struck = rays.on(victim);
            if (!rays.covers(victim)) {
                toKill.add(victim);
            } else if (struck != null && BlastBodyRays.strike(victim, struck, damagePerRay, killer, deathReason,
                    center, BodyDamageService.KILL_LATER).killRan()) {
                toKill.add(victim);
            }
        }
        return toKill;
    }
}
