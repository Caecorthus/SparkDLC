package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import java.util.UUID;

/**
 * One domain as a player inside it knows it: whose it is, which decree, and the absolute world tick at which it ends.
 * An entry of {@link DecreeBoundComponent} and of {@code DecreeDomainService#activeDomains}.
 * 身处其中的玩家所知道的一个领域：属于谁、哪条律令、在哪个绝对世界刻结束。{@link DecreeBoundComponent} 与
 * {@code DecreeDomainService#activeDomains} 的条目。
 */
public record DecreeDomain(UUID caster, Decree decree, long endTick) {
    /** Whether this domain binds that player once inside: LIGHT spares its caster. / 该领域是否约束身处其中的这名玩家：禁止光明豁免施法者。 */
    public boolean binds(UUID playerId) {
        return !(decree == Decree.LIGHT && caster.equals(playerId));
    }

    /** Whether the domain still runs at world time {@code now}. / 在世界时间 now 时领域是否仍在进行。 */
    public boolean runsAt(long now) {
        return now < endTick;
    }

    /** Ticks left at world time {@code now}; 0 when over. / 在世界时间 now 时的剩余刻数；已结束为 0。 */
    public int ticksLeft(long now) {
        return (int) Math.clamp(endTick - now, 0L, Integer.MAX_VALUE);
    }
}
