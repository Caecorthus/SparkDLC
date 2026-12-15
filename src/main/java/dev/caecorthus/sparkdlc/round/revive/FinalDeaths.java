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
 * when one is finalized and when the server stops. A seal on a living player holds for their next death. One thing
 * is no way back for the dead and so asks nothing: a rewind of the round itself, which puts everybody back to an
 * earlier instant; it {@link #lift}s the seal of a death it undid.
 * A mode that brings its own dead back by its rules (the Rain-Prayer Village) seals every death of its members, so that
 * no other way back competes with it, and returns them itself whatever the seal says.
 * 终局死亡：本局中死亡不可被任何方式撤销的玩家。它是核心在 {@link RevivalOffers} 之外的契约，不引用任何职业。击杀即终局的功能在
 * 击杀之前调用 {@link #seal}；让死者归来的每条途径都先问 {@link #isSealed}：{@link RevivalOffers} 拒绝向被封存的玩家发出邀请，
 * 也拒绝接受其答复（因此经它询问的每种复活都已覆盖），难民不会为其排队，被封存的死亡也不会转化为冤魂。该集合属于对局：对局初始化
 * 完成、对局结束以及停服时清空。对存活玩家的封存对其下一次死亡生效。有一件事不属于“让死者归来”，因此不询问：对局本身的回溯，它把
 * 所有人放回更早的时刻，并对它撤销的死亡调用 {@link #lift} 解除封存。按自己的规则让死者归来的模式（祈雨村）会封存其成员的每次死亡，使
 * 其他归来途径不与它竞争，并无视封存由自己让他们归来。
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

    /**
     * Lifts the seal on {@code player}: for a rule that undoes the round itself rather than revives one of its dead
     * (a rewind that puts everybody back to an earlier instant). No revival may call it to get past a final death.
     * 解除对 {@code player} 的封存：供撤销对局本身、而不是复活某个死者的规则使用（把所有人放回更早时刻的回溯）。任何复活都不得用它
     * 绕过终局死亡。
     */
    public static void lift(@Nullable UUID player) {
        if (player != null) {
            SEALED.remove(player);
        }
    }

    /** Whether this player's death in this round is final. / 该玩家在本局中的死亡是否为终局。 */
    public static boolean isSealed(@Nullable UUID player) {
        return player != null && SEALED.contains(player);
    }
}
