package dev.caecorthus.sparkdlc.round.revive;

import dev.doctor4t.wathe.api.event.GameEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Final deaths: the players of the running round whose death nothing may undo. The core's contract beside
 * {@link RevivalOffers}; it names no role. A feature whose kill is final calls {@link #seal} right before that kill;
 * every way back for the dead asks {@link #isSealed} first: {@link RevivalOffers} refuses to offer to a sealed player
 * and to accept their answer (so every revival that asks through it is covered), the Refugee does not queue one, and
 * a sealed death converts into no Wraith. The set is the round's: it is emptied when a round finishes initializing,
 * when one is finalized and when the server stops. A seal on a living player holds for their next death.
 * 终局死亡：本局中死亡不可被任何方式撤销的玩家。它是核心在 {@link RevivalOffers} 之外的契约，不引用任何职业。击杀即终局的功能在
 * 击杀之前调用 {@link #seal}；让死者归来的每条途径都先问 {@link #isSealed}：{@link RevivalOffers} 拒绝向被封存的玩家发出邀请，
 * 也拒绝接受其答复（因此经它询问的每种复活都已覆盖），难民不会为其排队，被封存的死亡也不会转化为冤魂。该集合属于对局：对局初始化
 * 完成、对局结束以及停服时清空。对存活玩家的封存对其下一次死亡生效。
 */
public final class FinalDeaths {
    private static final Set<UUID> SEALED = ConcurrentHashMap.newKeySet();
    private static boolean registered;

    private FinalDeaths() {
    }

    /** Start-up step of the shared core: the round and server boundaries. / 共享核心的启动步骤：回合与服务器边界。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> SEALED.clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> SEALED.clear());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> SEALED.clear());
    }

    /** Makes {@code player}'s death in this round final. / 使 {@code player} 在本局中的死亡成为终局。 */
    public static void seal(ServerPlayerEntity player) {
        SEALED.add(player.getUuid());
    }

    /** Whether this player's death in this round is final. / 该玩家在本局中的死亡是否为终局。 */
    public static boolean isSealed(@Nullable UUID player) {
        return player != null && SEALED.contains(player);
    }
}
