package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Upkeep of what the Sack Ghost and the ghost arts leave on other players ({@link SackGhostVictimComponent}): the one
 * place that counts its timers down, and the shared "opening freeze". Server thread only.
 * 布袋鬼与诡物留在其他玩家身上的状态（{@link SackGhostVictimComponent}）的维护：唯一给其计时器倒数的地方，以及共用的“开场压制”。
 * 仅服务端线程。
 *
 * <p>The counters run on the server tick, not on any ghost's clock: a victim's 2–3 second lock must not hang on
 * whether the ghost that caused it still exists.
 * 这些计数按服务端刻走，而不是按某个布袋鬼的时钟：受害者 2–3 秒的锁定不应取决于施加它的布袋鬼是否还在。</p>
 */
public final class SackGhostVictims {
    private static boolean registered;

    private SackGhostVictims() {
    }

    /** Idempotent; called by the feature hub. / 幂等；由功能总入口调用。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // The opening freeze also silences key-bound role skills. Both sides: the count is synced to its owner.
        // 开场压制同时封住按键职业技能。两端通用：该计数只同步给本人。
        SparkTraitsApi.registerRoleSkillBlock(player ->
                SackGhostVictimComponent.KEY.get(player).suppressTicks() > 0);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(player);
                if (!victim.active()) {
                    continue;
                }
                if (!GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
                    victim.clear();
                    continue;
                }
                victim.tickDown();
            }
        });
    }

    /**
     * The freeze of the realm's opening and of anything else that pins a victim completely: no movement (the Hunter's
     * root), no attack and no item use (the Taotie head daze) and no key-bound role skill, for {@code ticks}.
     * 里世界开场以及其他完全定住受害者的压制：{@code ticks} 刻内不能移动（猎人的定身）、不能攻击与使用物品（饕餮头部眩晕），
     * 也不能使用按键职业技能。
     */
    public static void suppress(ServerPlayerEntity victim, int ticks) {
        if (ticks <= 0) {
            return;
        }
        root(victim, ticks);
        TaotieHeadDaze.apply(victim, ticks);
        SackGhostVictimComponent state = SackGhostVictimComponent.KEY.get(victim);
        state.setSuppressTicks(Math.max(state.suppressTicks(), ticks));
    }

    /** Roots {@code victim} for {@code ticks}: it can look and act but not move. / 定身：可转视角与行动，但不能移动。 */
    public static void root(ServerPlayerEntity victim, int ticks) {
        if (ticks > 0) {
            HunterPlayerComponent.KEY.get(victim).applyRoot(ticks);
        }
    }
}
