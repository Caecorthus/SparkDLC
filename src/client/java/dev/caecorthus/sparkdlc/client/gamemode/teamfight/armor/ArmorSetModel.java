package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * Client only, the pure state of the armor-set editor: the list being edited (raw names as typed, one item id or
 * nothing per {@link ArmorPiece}), the selection, the place whose picker is open with its search text, the two scroll
 * offsets and the two-step delete. One small method per user action, so the rules are testable without a screen. The
 * rules mirror the server's: at most {@link ArmorSet#MAX_SETS} sets; a name is 1..{@link Loadout#MAX_NAME_LENGTH}
 * characters after trimming and unique ignoring case. Scroll maxima come from the layout, so the screen passes them in.
 * 仅客户端，护甲套编辑界面的纯状态：正在编辑的列表（按输入保存的原始名称，每个 {@link ArmorPiece} 一个物品 id 或空）、当前
 * 选中项、打开了选择器的位置及其搜索文字、两个滚动偏移，以及两步删除。每个用户动作对应一个小方法，规则无需界面即可测试。
 * 规则与服务端一致：至多 {@link ArmorSet#MAX_SETS} 套；名称去除首尾空白后为 1..{@link Loadout#MAX_NAME_LENGTH} 个字符，
 * 且忽略大小写不得重复。滚动上限来自布局，由界面传入。
 */
public final class ArmorSetModel {
    /** How long an armed delete waits for its confirming click. 删除进入待确认后等待第二次点击的时长。 */
    public static final long DELETE_CONFIRM_MS = 3000L;
    private static final ArmorPiece[] PIECES = ArmorPiece.values();

    /** Why a name cannot be saved. 名称无法保存的原因。 */
    public enum NameProblem {
        NONE,
        EMPTY,
        DUPLICATE
    }

    /** One item a place may hold, with its display name for searching. 某位置可放的一个物品及其用于搜索的显示名。 */
    public record Candidate(Identifier id, String name) {
    }

    private static final class Entry {
        String name;
        final Identifier[] pieces = new Identifier[PIECES.length];

        Entry(String name) {
            this.name = name;
        }
    }

    private final List<ArmorSet> original;
    private final List<Entry> entries = new ArrayList<>();
    private int selected = -1;
    private @Nullable ArmorPiece picking;
    private String search = "";
    private int listScroll;
    private int gridScroll;
    private int armedIndex = -1;
    private long armedAt;

    public ArmorSetModel(List<ArmorSet> sets) {
        List<ArmorSet> kept = sets.size() > ArmorSet.MAX_SETS ? sets.subList(0, ArmorSet.MAX_SETS) : sets;
        original = List.copyOf(kept);
        for (ArmorSet set : original) {
            Entry entry = new Entry(set.name());
            for (ArmorPiece piece : PIECES) {
                entry.pieces[piece.ordinal()] = set.piece(piece).orElse(null);
            }
            entries.add(entry);
        }
        selected = entries.isEmpty() ? -1 : 0;
    }

    // ---- reading / 读取 ----

    public int size() {
        return entries.size();
    }

    public boolean canAdd() {
        return entries.size() < ArmorSet.MAX_SETS;
    }

    /** The selected index, or -1 when the list is empty. 选中项下标；列表为空时为 -1。 */
    public int selected() {
        return selected;
    }

    public boolean hasSelection() {
        return selected >= 0 && selected < entries.size();
    }

    /** The raw name as typed (not trimmed). 按输入保存的原始名称（未去空白）。 */
    public String name(int index) {
        return entries.get(index).name;
    }

    public String selectedName() {
        return hasSelection() ? entries.get(selected).name : "";
    }

    public @Nullable Identifier piece(int index, ArmorPiece piece) {
        return entries.get(index).pieces[piece.ordinal()];
    }

    public @Nullable Identifier selectedPiece(ArmorPiece piece) {
        return hasSelection() ? piece(selected, piece) : null;
    }

    /** True when all five places of the set are empty. 该套五个位置全空时为真。 */
    public boolean isEmpty(int index) {
        for (Identifier id : entries.get(index).pieces) {
            if (id != null) {
                return false;
            }
        }
        return true;
    }

    // ---- set actions / 套装操作 ----

    /** Selects a set; closes the picker and disarms a pending delete. 选中一套；关闭选择器并取消待确认的删除。 */
    public void select(int index) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        selected = index;
        picking = null;
        armedIndex = -1;
    }

    /**
     * Appends an empty set with the first free default name from {@code defaultName(n)}, counting up from the new
     * set's number, and selects it. False when the list is full.
     * 追加一套空护甲，名称取 {@code defaultName(n)} 中从新套序号起第一个未被占用的默认名，并选中它。列表已满时返回 false。
     */
    public boolean add(IntFunction<String> defaultName) {
        if (!canAdd()) {
            return false;
        }
        String name = "";
        for (int n = entries.size() + 1; n < entries.size() + 1 + 2 * ArmorSet.MAX_SETS; n++) {
            String candidate = clip(defaultName.apply(n));
            if (!nameTaken(candidate, -1)) {
                name = candidate;
                break;
            }
        }
        entries.add(new Entry(name));
        select(entries.size() - 1);
        return true;
    }

    /** Renames the selected set to the raw text of the name box. 把选中套装改为名称框中的原始文字。 */
    public void rename(String raw) {
        if (hasSelection()) {
            entries.get(selected).name = clip(raw);
        }
    }

    /**
     * The delete control: the first press arms it, a second press on the same set within {@link #DELETE_CONFIRM_MS}
     * deletes. Returns true when a set was deleted.
     * 删除控件：第一次按下进入待确认，{@link #DELETE_CONFIRM_MS} 内对同一套再次按下才删除。删除了一套时返回 true。
     */
    public boolean pressDelete(long now) {
        if (!hasSelection()) {
            return false;
        }
        if (!deleteArmed(now)) {
            armedIndex = selected;
            armedAt = now;
            return false;
        }
        entries.remove(selected);
        armedIndex = -1;
        picking = null;
        selected = entries.isEmpty() ? -1 : Math.min(selected, entries.size() - 1);
        return true;
    }

    public boolean deleteArmed(long now) {
        return armedIndex >= 0 && armedIndex == selected && now - armedAt <= DELETE_CONFIRM_MS;
    }

    /** The share of the confirmation window still left (1..0), 0 when not armed. 确认时限剩余比例（1..0），未待确认时为 0。 */
    public float deleteLeft(long now) {
        if (!deleteArmed(now)) {
            return 0.0F;
        }
        return 1.0F - (float) Math.max(0L, now - armedAt) / DELETE_CONFIRM_MS;
    }

    // ---- places and picker / 位置与选择器 ----

    public @Nullable ArmorPiece picking() {
        return picking;
    }

    /** Opens the picker for a place of the selected set, with an empty search. 为选中套装的某位置打开选择器，搜索清空。 */
    public void openPicker(ArmorPiece piece) {
        if (!hasSelection()) {
            return;
        }
        picking = piece;
        search = "";
        gridScroll = 0;
        armedIndex = -1;
    }

    public void closePicker() {
        picking = null;
    }

    /** Puts {@code id} (null: nothing) in the place being picked and returns to the set. 把 id 放入正在选择的位置并返回。 */
    public void pick(@Nullable Identifier id) {
        if (picking != null && hasSelection()) {
            entries.get(selected).pieces[picking.ordinal()] = id;
        }
        picking = null;
    }

    /** Empties a place of the selected set. 清空选中套装的某个位置。 */
    public void clear(ArmorPiece piece) {
        if (hasSelection()) {
            entries.get(selected).pieces[piece.ordinal()] = null;
        }
    }

    public String search() {
        return search;
    }

    /** New search text; the grid returns to its top. 新的搜索文字；网格回到顶部。 */
    public void setSearch(String text) {
        String next = text == null ? "" : text;
        if (!next.equals(search)) {
            search = next;
            gridScroll = 0;
        }
    }

    /**
     * The candidates matching the search: the name or the full id contains every space-separated word, ignoring case.
     * 匹配搜索的候选：名称或完整 id 包含每个以空格分隔的词（忽略大小写）。
     */
    public List<Candidate> filter(List<Candidate> candidates) {
        String[] words = search.strip().toLowerCase(Locale.ROOT).split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) {
            return candidates;
        }
        List<Candidate> matches = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (matches(candidate, words)) {
                matches.add(candidate);
            }
        }
        return matches;
    }

    private static boolean matches(Candidate candidate, String[] words) {
        String name = candidate.name().toLowerCase(Locale.ROOT);
        String id = candidate.id().toString();
        for (String word : words) {
            if (!name.contains(word) && !id.contains(word)) {
                return false;
            }
        }
        return true;
    }

    // ---- scrolling / 滚动 ----

    public int listScroll() {
        return listScroll;
    }

    public void setListScroll(int scroll, int max) {
        listScroll = ArmorSetLayout.clamp(scroll, max);
    }

    public int gridScroll() {
        return gridScroll;
    }

    public void setGridScroll(int scroll, int max) {
        gridScroll = ArmorSetLayout.clamp(scroll, max);
    }

    // ---- validation / 校验 ----

    public NameProblem problem(int index) {
        String key = key(entries.get(index).name);
        if (key.isEmpty()) {
            return NameProblem.EMPTY;
        }
        return nameTaken(entries.get(index).name, index) ? NameProblem.DUPLICATE : NameProblem.NONE;
    }

    /** The first set whose name cannot be saved, or -1. 第一套名称无法保存的套装，没有则为 -1。 */
    public int firstProblem() {
        for (int index = 0; index < entries.size(); index++) {
            if (problem(index) != NameProblem.NONE) {
                return index;
            }
        }
        return -1;
    }

    public boolean namesValid() {
        return firstProblem() < 0;
    }

    /** The list as it would be saved. 将要保存的列表。 */
    public List<ArmorSet> toSets() {
        List<ArmorSet> sets = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            List<Optional<Identifier>> pieces = new ArrayList<>(PIECES.length);
            for (Identifier id : entry.pieces) {
                pieces.add(Optional.ofNullable(id));
            }
            sets.add(new ArmorSet(entry.name, pieces));
        }
        return sets;
    }

    /** True when the list differs from what the server sent. 列表与服务端发来的不同时为真。 */
    public boolean dirty() {
        return !toSets().equals(original);
    }

    private boolean nameTaken(String name, int except) {
        String key = key(name);
        for (int index = 0; index < entries.size(); index++) {
            if (index != except && key(entries.get(index).name).equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static String key(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static String clip(String name) {
        String value = name == null ? "" : name;
        return value.length() > Loadout.MAX_NAME_LENGTH ? value.substring(0, Loadout.MAX_NAME_LENGTH) : value;
    }
}
