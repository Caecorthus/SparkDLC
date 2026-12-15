package dev.caecorthus.sparkdlc.trait.component;

import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Which request each pending trait lock comes from. A pending lock is saved as its trait id only, so two locks of
 * the same trait look alike; the stamp tells them apart: a lock that was removed and set again carries a new one. A
 * round whose trait plan is made ahead (the self-select opening) remembers the stamps of the locks it read and, when
 * it really starts, takes exactly those locks; one an admin set meanwhile waits for the next round.
 * <p>
 * Server memory only, keyed by player UUID so that a reconnect or a respawn copy keeps it; never saved or synced. A
 * lock loaded from a save has no stamp (0) until it is set again, which is all the comparison needs: a plan never
 * outlives the server that made it.
 * <p>
 * 每个待生效词条锁定来自哪一次设置。待生效锁定只按词条 id 保存，因此同一词条的两次锁定看起来一样；戳记用来区分它们：被移除后
 * 重新设置的锁定带有新的戳记。提前制定词条方案的对局（自选开局）会记下所读取锁定的戳记，真正开局时只取走这些锁定；管理员在此
 * 期间设置的锁定留给下一局。仅存在于服务器内存，以玩家 UUID 为键，因此重连或重生复制后仍然保留；不写入存档，也不同步。从存档
 * 读入的锁定在重新设置之前没有戳记（0），比较只需要这一点：方案不会比制定它的服务器活得更久。
 */
final class PendingTraitLockStamps {
    private static final Map<UUID, Map<Identifier, Long>> STAMPS = new HashMap<>();
    private static long next = 1L;

    private PendingTraitLockStamps() {
    }

    static void stamp(UUID player, Identifier traitId) {
        STAMPS.computeIfAbsent(player, ignored -> new HashMap<>()).put(traitId, next++);
    }

    static void forget(UUID player, Identifier traitId) {
        Map<Identifier, Long> stamps = STAMPS.get(player);
        if (stamps != null && stamps.remove(traitId) != null && stamps.isEmpty()) {
            STAMPS.remove(player);
        }
    }

    static void forgetAll(UUID player) {
        STAMPS.remove(player);
    }

    /** 0 for a lock that was not set since the server started. / 自服务器启动以来未被设置过的锁定为 0。 */
    static long of(UUID player, Identifier traitId) {
        Map<Identifier, Long> stamps = STAMPS.get(player);
        Long stamp = stamps == null ? null : stamps.get(traitId);
        return stamp == null ? 0L : stamp;
    }
}
