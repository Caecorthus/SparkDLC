package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Fiend gold visibility: a neutral is not a killer, so Wathe hides the coin counter unless this listener allows it.
 * The Fiend has no task money and no starting money (Wathe resets every balance to 0 at round start); gold comes only
 * from hit reactions, the bomb pass, every real death and every push rescue (2026-12-13). The counter shows only while
 * the Fiend is playing and alive, so the death reward shows once it is revived. Both sides: the role and Wathe's alive
 * state are synced to every client.
 * 魔人金币可见性：中立不是杀手，除非本监听器允许，否则 Wathe 会隐藏金币计数。魔人没有任务收入和开局金币
 * （Wathe 在开局时将所有余额重置为 0），金币只来自受击反应、炸弹转手、每一次真正的死亡与每一次推车救回（2026-12-13）。
 * 金币计数只在魔人参与且存活时显示，因此死亡奖励在其被复活后显示。两端通用：职业与 Wathe 存活状态均同步到所有客户端。
 */
public final class FiendEconomyService {
    private static boolean registered;

    private FiendEconomyService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CanSeeMoney.EVENT.register(FiendEconomyService::canSeeMoney);
    }

    static @Nullable CanSeeMoney.Result moneyVisibilityResult(boolean fiend, boolean playingAndAlive) {
        return fiend && playingAndAlive ? CanSeeMoney.Result.ALLOW : null;
    }

    private static @Nullable CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        return moneyVisibilityResult(FiendParticipation.isFiend(player), GameFunctions.isPlayerPlayingAndAlive(player));
    }
}
