package dev.caecorthus.sparkdlc.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * The pure rules of the self-select opening (owner 2026-12-14): how many roles a group is offered, which ones, and
 * the draw that settles the picks. No world access: roles are any values, so the rules are tested with fixed seeds.
 * <p>
 * A group has special roles and one blank role (白板: the plain Killer, the Accomplice, the Insider). The blank role is
 * always offered, is never limited (everyone who picks it gets it) and is the last resort of the draw; a special role
 * goes to one player.
 * <p>
 * 自选开局的纯规则（所有者 2026-12-14）：一个分组能看到多少个身份、是哪些，以及决定选择结果的抽签。不访问世界：身份可以是任意值，
 * 因此规则可用固定种子测试。每个分组有若干特殊身份与一个白板身份（普通杀手、共犯、内应）。白板身份必定出现在选项里，不限人数（选它的
 * 人都能拿到），并且是抽签的最后选择；特殊身份只归一名玩家。
 */
final class SelfSelectRules {
    private SelfSelectRules() {
    }

    /**
     * Owner: "身份选择数量 = 本局阵营人数 * 1.5，向上取整。如果身份数量不够则提供全部身份": ceil(1.5 × pickers), the whole pool when
     * it is smaller. The pool counts the blank role.
     * 所有者：“身份选择数量 = 本局阵营人数 * 1.5，向上取整。如果身份数量不够则提供全部身份”。身份池包含白板身份。
     */
    static int offerSize(int pickers, int poolSize) {
        if (pickers <= 0 || poolSize <= 0) {
            return 0;
        }
        return Math.min(poolSize, (3 * pickers + 1) / 2);
    }

    /**
     * The roles offered to a group of {@code pickers} players: the blank role last, and before it a random sample of
     * {@code specials}, in which {@code alwaysOffered} (the faction's leading role, or null) comes first whenever the
     * size leaves room for a special role at all.
     * 提供给 {@code pickers} 名玩家所在分组的身份：白板身份排在最后，之前是 {@code specials} 的随机抽样；只要数量还容得下特殊身份，
     * {@code alwaysOffered}（阵营的核心身份，或 null）就排在最前。
     */
    static <R> List<R> offer(int pickers, List<R> specials, @Nullable R alwaysOffered, R blank, Random random) {
        int size = offerSize(pickers, specials.size() + 1);
        if (size == 0) {
            return List.of();
        }
        List<R> offered = new ArrayList<>(size);
        List<R> rest = new ArrayList<>(specials);
        if (alwaysOffered != null && size > 1 && rest.remove(alwaysOffered)) {
            offered.add(alwaysOffered);
        }
        Collections.shuffle(rest, random);
        for (R special : rest) {
            if (offered.size() >= size - 1) {
                break;
            }
            offered.add(special);
        }
        offered.add(blank);
        return List.copyOf(offered);
    }

    /**
     * The draw when picks close. In a random order of the pickers: whoever picked the blank role gets it; the first
     * to have picked a special role wins it (so its winner is uniform among those who picked it), unless the roles
     * already settled in this draw take it away: one of them excludes it, or with them in play it may no longer
     * appear. Then everyone left (lost, or picked nothing) draws, one by one, uniformly from the offered special roles
     * that are still free in that sense, then from the group's other special roles that are, and gets the blank role
     * only when no special role is left (owner: "优先抽特殊身份，而不是白板（除非实在没身份了）").
     * 选择截止时的抽签。按分组玩家的随机顺序：选白板身份的人直接拿到；最先选到某个特殊身份的人赢得它（因此赢家在选它的人中等概率），
     * 除非本次抽签中已确定的身份让它不再可得：其中某个与它互斥，或有它们在场时它已不能出现。随后剩下的人（没抽中或没选）依次在仍然
     * 可得的已提供特殊身份中等概率抽取，其次是本组其余仍然可得的特殊身份，只有一个特殊身份都不剩时才拿白板（所有者：“优先抽特殊
     * 身份，而不是白板（除非实在没身份了）”）。
     *
     * @param picks    each picker's pick, absent or null for none; a pick that was not offered counts as none
     * @param offered  what {@link #offer} returned
     * @param specials every special role of the group, offered or not
     * @param excludes whether two roles may not be in play together (asked both ways)
     * @param appears  whether a role may still appear beside the special roles already settled in this draw (the
     *                 second argument, in the order they were settled)
     */
    static <P, R> Map<P, R> draw(List<P> pickers, Map<P, R> picks, List<R> offered, List<R> specials, R blank,
                                 BiPredicate<R, R> excludes, BiPredicate<R, Collection<R>> appears, Random random) {
        List<P> order = new ArrayList<>(pickers);
        Collections.shuffle(order, random);
        Map<P, R> won = new LinkedHashMap<>();
        Set<R> held = new LinkedHashSet<>();
        List<P> left = new ArrayList<>();
        for (P picker : order) {
            R pick = picks.get(picker);
            if (pick != null && pick.equals(blank)) {
                won.put(picker, blank);
            } else if (pick != null && offered.contains(pick) && isFree(pick, held, excludes, appears)) {
                won.put(picker, pick);
                held.add(pick);
            } else {
                left.add(picker);
            }
        }
        List<R> offeredSpecials = new ArrayList<>(offered);
        offeredSpecials.remove(blank);
        List<R> otherSpecials = new ArrayList<>(specials);
        otherSpecials.removeAll(offered);
        for (P picker : left) {
            R role = drawForLeftOut(offeredSpecials, otherSpecials, blank, held, excludes, appears, random);
            if (!role.equals(blank)) {
                held.add(role);
            }
            won.put(picker, role);
        }
        Map<P, R> result = new LinkedHashMap<>();
        for (P picker : pickers) {
            result.put(picker, won.get(picker));
        }
        return result;
    }

    /**
     * The role of one player left without a role: drawn uniformly from the offered special roles that are still free
     * beside {@code held}, else from the group's other special roles that are, and the blank role only when no special
     * role is left. The lottery uses it for everyone who lost or picked nothing, and the release uses it for a player
     * whose role an admin gave to somebody else during the opening, so both follow the one rule.
     * 一名没拿到身份的玩家的身份：在 {@code held} 之外仍然可得的已提供特殊身份中等概率抽取，其次是本组其余仍然可得的特殊身份，
     * 一个特殊身份都不剩时才是白板身份。抽签对没抽中或没选的人使用它，发牌时对身份被管理员在开局阶段给了别人的玩家也使用它，
     * 因此两处遵循同一条规则。
     */
    static <R> R drawForLeftOut(List<R> offeredSpecials, List<R> otherSpecials, R blank, Collection<R> held,
                                BiPredicate<R, R> excludes, BiPredicate<R, Collection<R>> appears, Random random) {
        R role = drawFree(offeredSpecials, held, excludes, appears, random);
        if (role == null) {
            role = drawFree(otherSpecials, held, excludes, appears, random);
        }
        return role == null ? blank : role;
    }

    /**
     * One role drawn uniformly from the {@code candidates} that are still free beside {@code held}, null when none
     * is.
     * 从 {@code candidates} 中在 {@code held} 之外仍然可得的身份里等概率抽取一个；一个都没有时为 null。
     */
    private static <R> @Nullable R drawFree(List<R> candidates, Collection<R> held, BiPredicate<R, R> excludes,
                                    BiPredicate<R, Collection<R>> appears, Random random) {
        List<R> free = new ArrayList<>();
        for (R candidate : candidates) {
            if (isFree(candidate, held, excludes, appears)) {
                free.add(candidate);
            }
        }
        return free.isEmpty() ? null : free.get(random.nextInt(free.size()));
    }

    private static <R> boolean isFree(R role, Collection<R> held, BiPredicate<R, R> excludes,
                                      BiPredicate<R, Collection<R>> appears) {
        for (R other : held) {
            if (other.equals(role) || excludes.test(role, other) || excludes.test(other, role)) {
                return false;
            }
        }
        return appears.test(role, held);
    }
}
