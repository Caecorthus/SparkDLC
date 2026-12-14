package dev.caecorthus.sparkdlc.role.civilian.fisher;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-caster count of bait casts in a row without a rare catch (owner 2026-12-14). Keyed by the caster, never by the
 * role or the rod: whoever casts builds their own count. Round-scoped and server-thread only; cleared at round start
 * and end, on reset, on disconnect and when the server stops. Never saved, never sent.
 * 每位抛竿者连续用鱼饵未钓到稀有渔获的次数（所有者 2026-12-14）。按抛竿者计，不看职业也不看鱼竿：谁抛竿谁累计。
 * 只在一局内、只在服务端线程使用；开局、结算、重置、断线和关服时清空。不存档，不同步。
 */
public final class FisherCatchPity {
    private static final Map<UUID, Integer> DRY_CASTS = new HashMap<>();

    private FisherCatchPity() {
    }

    /** Bait casts in a row without a rare catch so far. / 目前连续落空的次数。 */
    public static int dryCasts(UUID caster) {
        return DRY_CASTS.getOrDefault(caster, 0);
    }

    /** Records one bait cast: a rare catch resets the count, anything else adds one. / 记录一竿：稀有清零，否则加一。 */
    public static void record(UUID caster, FisherCatch caught) {
        if (caught.isRare()) {
            DRY_CASTS.remove(caster);
        } else {
            DRY_CASTS.merge(caster, 1, Integer::sum);
        }
    }

    public static void clear(UUID caster) {
        DRY_CASTS.remove(caster);
    }

    public static void clearAll() {
        DRY_CASTS.clear();
    }
}
