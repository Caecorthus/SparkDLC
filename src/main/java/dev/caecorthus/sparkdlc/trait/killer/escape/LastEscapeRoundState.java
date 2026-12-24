package dev.caecorthus.sparkdlc.trait.killer.escape;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Round memory, deliberately independent of player entities and trait reassignment. */
public final class LastEscapeRoundState {
    public static final int DURATION_TICKS = 200;
    private final Map<UUID, Long> deadlines = new HashMap<>();
    // Presence means the trait was spent; death ends grayscale but does not refund the charge.
    // 有记录即已消耗词条次数；死亡结束灰屏，但不返还次数。
    private final Map<UUID, Boolean> grayscale = new HashMap<>();

    public boolean activate(UUID player, long now) {
        if (grayscale.putIfAbsent(player, true) != null) {
            return false;
        }
        grantWindow(player, now + DURATION_TICKS);
        return true;
    }

    /** A granted window neither spends the trait nor shortens an existing escape. / 外部给予的保护不消耗词条，也不缩短已有保护。 */
    public void grantWindow(UUID player, long until) {
        deadlines.merge(player, until, Math::max);
    }

    public boolean isActive(UUID player, long now) {
        Long until = deadlines.get(player);
        return until != null && now < until;
    }

    public boolean hasAnyActive(long now) {
        for (long until : deadlines.values()) {
            if (now < until) {
                return true;
            }
        }
        return false;
    }

    public boolean hasGrayscale(UUID player) {
        return Boolean.TRUE.equals(grayscale.get(player));
    }

    public Map<UUID, Long> activeDeadlines(long now) {
        Map<UUID, Long> result = new HashMap<>();
        deadlines.forEach((uuid, until) -> {
            if (now < until) {
                result.put(uuid, until);
            }
        });
        return result;
    }

    public void onDeath(UUID player) {
        deadlines.remove(player);
        grayscale.replace(player, false);
    }

    public void clear() {
        deadlines.clear();
        grayscale.clear();
    }
}
