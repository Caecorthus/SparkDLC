package dev.caecorthus.sparkdlc.health;

import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;

/**
 * Round edges of the body-health pool, registered once from {@code SparkDLC#onInitialize}. Wathe fires
 * {@code ResetPlayer} when it initialises a round, when it finalises one and while it resets players in the lobby,
 * never on a death, so every player starts and leaves a round with full body health and every part's maximum back at
 * its base ({@link BodyHealthComponent#restoreAll} restores both). A death restores the pool and the maxima too
 * ({@code KillPlayer.AFTER}, which only a committed death reaches): whoever is brought back later in the round
 * (a revive, a role that returns the dead) starts whole instead of with the vital part at zero that killed them.
 * In between, the pool is raised only by an explicit heal ({@link BodyHealthComponent#heal}, the medical items) and
 * a maximum changes only through {@link BodyHealthComponent#setMaxHealth} / {@link BodyHealthComponent#restoreMaxHealth};
 * nothing heals by itself. Server only; both restores are unconditional, whatever {@link HealthModeComponent} says.
 * 部位血量池的回合节点，由 {@code SparkDLC#onInitialize} 注册一次。Wathe 在初始化对局、对局收尾以及在大厅重置玩家时触发
 * {@code ResetPlayer}，死亡时从不触发，因此每名玩家都以满部位血量、且每个部位的上限都回到基础上限的状态开始并离开一局
 * （{@link BodyHealthComponent#restoreAll} 同时恢复二者）。死亡同样会恢复血量池与上限（{@code KillPlayer.AFTER}，只有真正落定的
 * 死亡才会到达）：之后在局中被带回的玩家（复活、让死者回归的职业）以完整状态开始，而不是带着致其死亡的归零要害部位。在这之间，
 * 血量只会被显式治疗提高（{@link BodyHealthComponent#heal}，即医疗物品），上限只会经由 {@link BodyHealthComponent#setMaxHealth} /
 * {@link BodyHealthComponent#restoreMaxHealth} 改变；不会自行恢复。仅服务端；无论 {@link HealthModeComponent} 是否开启，这两种
 * 恢复都会执行。
 */
public final class BodyHealthService {
    private static boolean registered;

    private BodyHealthService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // ResetPlayer also ends a game mode's round base maxima; a death keeps them (the dead stay out of the pool).
        // ResetPlayer 同时结束游戏模式的对局基础上限；死亡则保留（死者本就不在血量池内）。
        ResetPlayer.EVENT.register(player -> BodyHealthComponent.KEY.get(player).clearBaseMaxHealth());
        KillPlayer.AFTER.register((victim, killer, deathReason) -> BodyHealthComponent.KEY.get(victim).restoreAll());
    }
}
