package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmoteC2SPayload;
import dev.doctor4t.wathe.api.WatheRoles;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The right column of the self-select opening screen as pure rules: which rows a {@link View} shows in a phase, which
 * row is read by default, and what a pick may be. No client class is touched, so the game tests run it on the server.
 * <p>
 * A picker in {@link Phase#CHOOSING} sees one row per offered role. Everybody else (a viewer in any phase, a picker
 * once the draw is done) sees the role they will play, the role they start as when that differs (a witch who starts
 * as the Bewitched), their traits and, for the Undercover, the roles the killers pick from.
 * <p>
 * 自选开局界面右栏的纯规则：某个阶段的 {@link View} 显示哪些行、默认阅读哪一行、哪些行可以选。不触及任何客户端类，因此游戏测试
 * 可以在服务端运行。选择阶段（{@link Phase#CHOOSING}）的自选者每个可选身份一行；其余情况（任何阶段的观看者、抽签完成后的自选者）
 * 显示将要扮演的身份、与之不同的开局身份（以魔化使开局的魔女）、词条，以及卧底可见的杀手可选身份。
 */
public final class SelfSelectTabs {
    private SelfSelectTabs() {
    }

    public enum Kind {
        /** A section caption; never selected. / 分组标题，不可选中。 */
        HEADER,
        /** The role the player will play. / 玩家将要扮演的身份。 */
        ROLE,
        /** The role the player starts the round as, when it is not {@link #ROLE}. / 与 {@link #ROLE} 不同的开局身份。 */
        STARTS_AS,
        /** One offered role of the player's group. / 本分组的一个可选身份。 */
        OPTION,
        /** One of the player's traits. / 玩家的一个词条。 */
        TRAIT,
        /** One role the killers pick from (the Undercover's list). / 杀手可选的一个身份（卧底的名单）。 */
        KILLER_OPTION
    }

    /** Only pickers with a settled role have a draw result. / 只有已经拿到身份的自选者有抽签结果。 */
    public enum Result {
        NONE, WON, LOST, RANDOM
    }

    /** The starting role and its promotion, independent of the article being scrolled. / 开局与晋升身份，不随正文滚走。 */
    public record Promotion(Identifier start, Identifier target) {
    }

    /** The captions of the column. / 右栏的分组标题。 */
    public enum Section {
        YOUR_ROLE,
        YOUR_TRAITS,
        OPTIONS,
        KILLER_OPTIONS
    }

    /**
     * One row. {@code id} is a role id, or a trait id for {@link Kind#TRAIT}, null for a header; {@code option} is the
     * index into {@link View#options()} for {@link Kind#OPTION}, -1 otherwise; {@code section} is set for a header.
     * 一行。{@code id} 为身份 id（{@link Kind#TRAIT} 为词条 id），标题行为 null；{@code option} 仅对 {@link Kind#OPTION} 有效，
     * 为 {@link View#options()} 的下标，其余为 -1；{@code section} 仅标题行有值。
     */
    public record Row(Kind kind, @Nullable Identifier id, int option, @Nullable Section section) {
        static Row header(Section section) {
            return new Row(Kind.HEADER, null, -1, section);
        }

        static Row of(Kind kind, Identifier id) {
            return new Row(kind, id, -1, null);
        }

        public boolean selectable() {
            return kind != Kind.HEADER;
        }

        /** Whether {@code id} names a trait (else a role). / {@code id} 是否为词条（否则为身份）。 */
        public boolean trait() {
            return kind == Kind.TRAIT;
        }

        /**
         * What the row shows, without its position: the selection follows this through every sync, so a row that only
         * moved (a re-deal that shuffled the offer) stays selected. 行所显示的内容（不含位置）：选中状态按它跟随每次同步，
         * 因此只是换了位置的行（重新发牌打乱了可选名单）仍保持选中。
         */
        public boolean sameSubject(@Nullable Row other) {
            return other != null && kind == other.kind && Objects.equals(id, other.id);
        }
    }

    /** Whether the player may pick now. / 玩家此刻是否可以选择。 */
    public static boolean picking(View view, Phase phase) {
        return view.concerns() && view.picks() && phase == Phase.CHOOSING;
    }

    /** The locked member has a faction and a settled role even while the team is picking.
     * 队友还在选时，锁定的成员已经有阵营和身份。 */
    public static String phaseKey(View view, Phase phase) {
        if (phase != Phase.CHOOSING) {
            return "phase.reading";
        }
        if (picking(view, phase)) {
            return "phase.choosing";
        }
        return view.seat().signals() ? "phase.choosing_locked" : "phase.choosing_viewer";
    }

    public static List<Row> rows(View view, Phase phase) {
        if (!view.concerns()) {
            return List.of();
        }
        List<Row> rows = new ArrayList<>();
        if (picking(view, phase)) {
            options(rows, view);
            return List.copyOf(rows);
        }
        if (view.role() != null) {
            rows.add(Row.header(Section.YOUR_ROLE));
            rows.add(Row.of(Kind.ROLE, view.role()));
            if (view.startsAs() != null && !view.startsAs().equals(view.role())) {
                rows.add(Row.of(Kind.STARTS_AS, view.startsAs()));
            }
        } else if (view.picks()) {
            // The draw's result has not arrived yet: keep the offer readable instead of an empty column.
            // 抽签结果尚未到达：继续显示可选名单供阅读，而不是空栏。
            options(rows, view);
        }
        List<Identifier> traits = List.copyOf(new LinkedHashSet<>(view.traits()));
        if (!traits.isEmpty()) {
            rows.add(Row.header(Section.YOUR_TRAITS));
            traits.forEach(trait -> rows.add(Row.of(Kind.TRAIT, trait)));
        }
        List<Identifier> killerOptions = List.copyOf(new LinkedHashSet<>(view.killerOptions()));
        if (!killerOptions.isEmpty()) {
            rows.add(Row.header(Section.KILLER_OPTIONS));
            killerOptions.forEach(role -> rows.add(Row.of(Kind.KILLER_OPTION, role)));
        }
        return List.copyOf(rows);
    }

    private static void options(List<Row> rows, View view) {
        if (view.options().isEmpty()) {
            return;
        }
        rows.add(Row.header(Section.OPTIONS));
        for (int i = 0; i < view.options().size(); i++) {
            rows.add(new Row(Kind.OPTION, view.options().get(i), i, null));
        }
    }

    /**
     * The row to read after a sync: the row read before when it is still there, else the default (while picking, the
     * player's own pick or the first option; otherwise the role the player will play). -1 when nothing can be read.
     * 一次同步后应阅读的行：之前阅读的行仍在则保持，否则取默认（选择阶段为本人已选的身份或第一个可选身份；其余情况为将要扮演的
     * 身份）。没有可读的行时为 -1。
     */
    public static int select(List<Row> rows, @Nullable Row previous, View view, Phase phase) {
        if (previous != null) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).selectable() && rows.get(i).sameSubject(previous)) {
                    return i;
                }
            }
        }
        if (picking(view, phase)) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).kind() == Kind.OPTION && rows.get(i).option() == view.choice()) {
                    return i;
                }
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).kind() == Kind.ROLE) {
                return i;
            }
        }
        return step(rows, -1, 1);
    }

    /**
     * The selectable row {@code direction} (+1 / -1) steps from {@code selected}, skipping captions; stays put at
     * either end. 从 {@code selected} 朝 {@code direction}（+1 / -1）方向的下一可选行，跳过标题；到头则不动。
     */
    public static int step(List<Row> rows, int selected, int direction) {
        int step = direction < 0 ? -1 : 1;
        int from = selected < 0 && step < 0 ? rows.size() : selected;
        for (int i = from + step; i >= 0 && i < rows.size(); i += step) {
            if (rows.get(i).selectable()) {
                return i;
            }
        }
        return selected >= 0 && selected < rows.size() && rows.get(selected).selectable() ? selected : -1;
    }

    /**
     * Whether clicking "pick this" on {@code row} would send a pick: picks are open, the row is an offered role and it
     * is not the pick the server already holds. 对 {@code row} 点“选这个”是否会发送选择：选择开放、该行是可选身份，且不是
     * 服务端已记录的选择。
     */
    public static boolean canPick(View view, Phase phase, @Nullable Row row) {
        return row != null && picking(view, phase) && row.kind() == Kind.OPTION
                && row.option() >= 0 && row.option() < view.options().size() && row.option() != view.choice();
    }

    /** A request names the open guide, even when the server holds a different pick. Never reuse a stale index.
     * 请求点名的是正在阅读的可选身份，即使本人已选别的身份。重新发牌后不能沿用旧下标。 */
    public static int emoteOption(View view, @Nullable Row row, SelfSelectEmote emote) {
        if (emote.namesRole() && view.picks() && row != null && row.kind() == Kind.OPTION
                && row.option() >= 0 && row.option() < view.options().size()
                && view.options().get(row.option()).equals(row.id())) {
            return row.option();
        }
        return SelfSelectEmoteC2SPayload.NO_OPTION;
    }

    /** Whether {@code row} is the pick the server holds. / {@code row} 是否为服务端记录的选择。 */
    public static boolean picked(View view, Phase phase, Row row) {
        return picking(view, phase) && row.kind() == Kind.OPTION && row.option() == view.choice();
    }

    /** The offered role the server holds as the player's pick, or null. / 服务端记录的本人所选身份；没有则为 null。 */
    public static @Nullable Identifier choice(View view) {
        return view.choice() >= 0 && view.choice() < view.options().size() ? view.options().get(view.choice()) : null;
    }

    /** The offer survives the draw. Compare against the final role even if the player starts as someone else.
     * 抽签后仍有原名单。即使开局身份不同，也以最终身份对照原选择。 */
    public static Result result(View view, Phase phase) {
        if (phase != Phase.READING || !view.picks() || view.role() == null) {
            return Result.NONE;
        }
        Identifier picked = choice(view);
        if (picked == null) {
            return Result.RANDOM;
        }
        return picked.equals(view.role()) ? Result.WON : Result.LOST;
    }

    /** Mirror SelfSelectOpening.startsAsBewitched only for the option on display. Once dealt, the board decides.
     * 仅预览可选行时按 SelfSelectOpening.startsAsBewitched 判断（共犯也要晋升），发牌后只认同步的开局身份。 */
    public static @Nullable Promotion promotion(View view, Phase phase, @Nullable Row row) {
        if (picking(view, phase) && view.seat() == Seat.WITCH && row != null && row.kind() == Kind.OPTION
                && row.id() != null && !SparkDlcRoles.GRAND_WITCH_ID.equals(row.id())) {
            return new Promotion(SparkDlcRoles.BEWITCHED_ID, row.id());
        }
        return view.startsAs() != null && view.role() != null && !view.startsAs().equals(view.role())
                ? new Promotion(view.startsAs(), view.role()) : null;
    }

    /** SelfSelectRules.offer always puts the unlimited role last, including the Undercover's copy. A faction of one
     * member is offered its leading role alone (the Grand Witch, the Corrupt Cop), which is no unlimited role, so
     * the last row must also be one of the blank roles.
     * SelfSelectRules.offer 把不限人数的身份放在最后，卧底看到的副本也一样。只有一名成员的阵营只会看到核心身份（大魔女、黑警），
     * 它并非不限人数，因此末行还必须是白板身份之一。 */
    public static boolean unlimited(View view, Row row) {
        return switch (row.kind()) {
            case OPTION -> row.option() >= 0 && row.option() == view.options().size() - 1 && isBlank(row.id());
            case KILLER_OPTION -> !view.killerOptions().isEmpty() && view.killerOptions().getLast().equals(row.id());
            default -> false;
        };
    }

    /** The three roles any number of players may take: the plain Killer, the Accomplice and the Insider.
     * 不限人数的三个身份：普通杀手、共犯与内应。 */
    private static boolean isBlank(@Nullable Identifier role) {
        return WatheRoles.KILLER.identifier().equals(role) || SparkDlcRoles.ACCOMPLICE_ID.equals(role)
                || SparkDlcRoles.INSIDER_ID.equals(role);
    }

    /** A shared special goes to a draw. The last role is for everyone. Only visible requests count.
     * 多人同选特殊身份要抽签，末行不限人数。只看自己可见的队友意向。 */
    public static boolean contested(View view, List<Row> rows, List<SelfSelectChatLog.Member> members) {
        for (Row row : rows) {
            if (row.kind() == Kind.OPTION && row.option() == view.choice()) {
                return !unlimited(view, row) && wantedByOthers(row, members) > 0;
            }
        }
        return false;
    }

    /** The player's check and other members' requests are independent. / 自己的勾和队友的意向分别显示。 */
    public static int wantedByOthers(Row row, List<SelfSelectChatLog.Member> members) {
        if (row.kind() != Kind.OPTION) {
            return 0;
        }
        int count = 0;
        for (SelfSelectChatLog.Member member : members) {
            if (!member.self() && member.status() == SelfSelectChatLog.Status.PICKING && row.id().equals(member.role())) {
                count++;
            }
        }
        return count;
    }
}
