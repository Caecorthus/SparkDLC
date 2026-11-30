package dev.caecorthus.sparkdlc.item.grenade;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The player victims of one sphere blast ({@code GrenadeBlastService.victims}), in the order of the blast's own
 * candidates. Two kinds, told apart per player by whether the body-health pool covered them when the blast went off:
 * a player it does not cover is a victim by the 27-sample rule ({@code GrenadeBlastService.filterVictims}) and is
 * killed outright, as ever; a player it covers is a victim when at least one ray struck a part of the body
 * ({@link BlastBodyRays}) and takes body damage, dying only if that leaves the pool lethal.
 *
 * <p>The blast keeps its own loop and its own kill call: for each victim it calls {@link #settle} with that call,
 * wrappers and all. A blast whose kill loop is somebody else's (the Wathe grenade's is Wathe's) calls
 * {@link #settleAhead} instead and hands that loop the players it returns.</p>
 *
 * 一次球形爆炸的玩家受害者（{@code GrenadeBlastService.victims}），按爆炸自身候选者的顺序。分两类，按爆炸发生时部位血量池是否
 * 覆盖该玩家逐人区分：未被覆盖的玩家按 27 采样点规则（{@code GrenadeBlastService.filterVictims}）成为受害者，并一如既往地被
 * 直接击杀；被覆盖的玩家只要身体某个部位被至少一条射线击中（{@link BlastBodyRays}）就是受害者，承受部位伤害，只有血量池因此
 * 进入致死状态才会死亡。
 *
 * <p>爆炸保留自己的循环与自己的击杀调用：对每名受害者调用 {@link #settle} 并传入该调用及其全部包装。击杀循环属于别人的爆炸
 * （Wathe 手雷的循环属于 Wathe）改为调用 {@link #settleAhead}，并把它返回的玩家交给那个循环。</p>
 */
public final class BlastVictims {
    private final List<ServerPlayerEntity> victims;
    private final BlastBodyRays rays;

    BlastVictims(List<ServerPlayerEntity> victims, BlastBodyRays rays) {
        this.victims = List.copyOf(victims);
        this.rays = rays;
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
     * Settles one victim of {@link #all}. Not on the pool: {@code kill} runs, exactly what the blast did before. On
     * the pool: the rays land as one hit of {@code damagePerRay} vanilla points per ray
     * ({@link BlastBodyRays#land}), and {@code kill} runs only if that leaves the pool lethal. {@code kill} must be
     * the blast's own kill call for this victim, with {@code killer} and {@code deathReason} the very objects it
     * passes. Returns whether {@code kill} ran.
     * 结算 {@link #all} 中的一名受害者。不在血量池上：执行 {@code kill}，与爆炸以往的行为完全一致。在血量池上：射线作为一击落下，
     * 每条 {@code damagePerRay} 点原版伤害（{@link BlastBodyRays#land}），只有血量池因此进入致死状态才执行 {@code kill}。
     * {@code kill} 必须是爆炸针对这名受害者自己的击杀调用，{@code killer} 与 {@code deathReason} 即它所传入的那两个对象本身。
     * 返回 {@code kill} 是否已执行。
     */
    public boolean settle(ServerPlayerEntity victim, float damagePerRay, @Nullable ServerPlayerEntity killer,
                          Identifier deathReason, Runnable kill) {
        int[] struck = rays.on(victim);
        if (struck == null) {
            if (rays.covers(victim)) {
                return false;
            }
            kill.run();
            return true;
        }
        return BlastBodyRays.land(victim, struck, damagePerRay, killer, deathReason, kill);
    }

    /**
     * For a blast that does not own its kill loop: lands the rays on every victim on the pool now, killing nobody,
     * and returns the players the loop is to kill, in victim order: the victims not on the pool and those the hit
     * left lethal. A survivor is left out, so the loop and whatever wraps its kill call never see them.
     * 供不拥有击杀循环的爆炸使用：立即把射线落到每名在血量池上的受害者身上，不击杀任何人，并按受害者顺序返回应由该循环击杀的
     * 玩家：不在血量池上的受害者，以及这一击之后处于致死状态的受害者。幸存者不在其中，因此该循环及包裹其击杀调用的一切都不会
     * 见到他们。
     */
    public List<ServerPlayerEntity> settleAhead(float damagePerRay, @Nullable ServerPlayerEntity killer,
                                                Identifier deathReason) {
        List<ServerPlayerEntity> toKill = new ArrayList<>(victims.size());
        for (ServerPlayerEntity victim : victims) {
            if (settle(victim, damagePerRay, killer, deathReason, () -> { })) {
                toKill.add(victim);
            }
        }
        return toKill;
    }
}
