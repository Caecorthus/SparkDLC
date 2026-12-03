package dev.caecorthus.sparkdlc.role.jiahao.insider;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Pure Team Jiahao lineup for the round-start third-faction draw (owner, 2026-11-16 and Sphinx Hao Q1
 * 2026-11-17; the Sniper joined the partner pick in PR #24): one NoellesRoles Corrupt Cop, plus one partner when a
 * second slot is free. The partner is the Insider, 狮身豪 Sphinx Hao or the Sniper, uniform among the enabled ones
 * (1/3 each with all three, 1/2 each with two) from an index the caller draws; when only one of them is enabled, that
 * one; when none is, no partner. Until PR #24 the Sniper had no seat (only admins handed it out) and the partner was a
 * 50/50 coin between the other two. Team Jiahao never has more than {@link #MAX_MEMBERS} members from the draw:
 * forced members (a forced Sphinx Hao or Sniper counts like an Insider) count toward it and are always kept, and the
 * draw never deals a partner beside a present one, so never two of the Insider, Sphinx Hao and Sniper together. The
 * old "only with 4+ killers" pairing rule is gone, and the Corrupt Cop is no longer drawn by Wathe's neutral pass.
 * Without a Corrupt Cop (the role disabled) and none forced, the faction is not drawable.
 * 开局“第三阵营”抽取中嘉豪阵营的纯阵容规则（所有者 2026-11-16 及狮身豪 Q1 2026-11-17；狙击手自 PR #24 起加入同伴抽取）：
 * 一名 NoellesRoles 黑警，有第二个空位时再加一名同伴。同伴为内应、狮身豪或狙击手，在已启用者之间等概率（三者都启用时各
 * 1/3，启用两个时各 1/2），由调用方抽取的下标决定；只有其中一个启用时就是它；都未启用则没有同伴。PR #24 之前狙击手没有
 * 席位（只由管理员发放），同伴是另外两者之间的 50/50 硬币。经由抽取的嘉豪阵营成员从不超过 {@link #MAX_MEMBERS} 名：强制
 * 指定的成员（强制的狮身豪或狙击手与内应同样计入）计入其中且始终保留；已有同伴时抽取不再发放同伴，因此内应、狮身豪与狙击手
 * 从不同时出现两个。旧的“至少 4 名杀手才配对”规则已取消，黑警也不再由 Wathe 中立分配抽取。没有可用黑警（该职业被禁用）且
 * 没有强制指定时，本阵营不可抽取。
 */
public final class JiahaoThirdFactionLineupRules {
    /**
     * One Corrupt Cop and one partner (an Insider, a Sphinx Hao or a Sniper, drawn or forced).
     * 一名黑警与一名同伴（内应、狮身豪或狙击手，抽到的或强制指定的）。
     */
    public static final int MAX_MEMBERS = 2;

    private JiahaoThirdFactionLineupRules() {
    }

    /**
     * Seats to deal, in deal order (Corrupt Cop first). Never a second Corrupt Cop and never a partner beside a present
     * partner. {@code randomIndex.applyAsInt(n)} answers an index in {@code [0, n)} over the enabled partners in the
     * fixed order Insider, Sphinx Hao, Sniper; it is asked at most once, and only when a partner seat is actually dealt
     * with at least two partners enabled, so the caller's random sequence is otherwise untouched.
     * 按发放顺序返回要发放的席位（黑警在前）。从不发放第二名黑警，已有同伴时也不再发放同伴。{@code randomIndex.applyAsInt(n)}
     * 返回 {@code [0, n)} 内的下标，对应按固定顺序（内应、狮身豪、狙击手）排列的已启用同伴；最多询问一次，且只在确实发放
     * 同伴席位并至少启用两名同伴时询问，其他情况下调用方的随机序列不变。
     */
    public static List<Seat> seats(
            int corruptCopsPresent,
            int partnersPresent,
            boolean corruptCopAvailable,
            boolean insiderEnabled,
            boolean sphinxHaoEnabled,
            boolean sniperEnabled,
            IntUnaryOperator randomIndex,
            int remainingSlots
    ) {
        int room = Math.min(remainingSlots, MAX_MEMBERS - corruptCopsPresent - partnersPresent);
        if (room <= 0) {
            return List.of();
        }
        List<Seat> seats = new ArrayList<>(room);
        if (corruptCopsPresent == 0) {
            if (!corruptCopAvailable) {
                return List.of();
            }
            seats.add(Seat.CORRUPT_COP);
        }
        if (partnersPresent == 0 && seats.size() < room) {
            List<Seat> partners = new ArrayList<>(3);
            if (insiderEnabled) partners.add(Seat.INSIDER);
            if (sphinxHaoEnabled) partners.add(Seat.SPHINX_HAO);
            if (sniperEnabled) partners.add(Seat.SNIPER);
            if (!partners.isEmpty()) {
                int index = partners.size() == 1 ? 0 : randomIndex.applyAsInt(partners.size());
                seats.add(partners.get(index));
            }
        }
        return List.copyOf(seats);
    }

    public enum Seat {
        CORRUPT_COP,
        INSIDER,
        SPHINX_HAO,
        SNIPER
    }
}
