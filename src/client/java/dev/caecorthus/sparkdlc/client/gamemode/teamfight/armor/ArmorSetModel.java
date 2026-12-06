package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/**
 * Client only, the pure state of the armor-set editor: the list being edited, kept as what will be sent
 * ({@link ArmorSetEdit}: the raw name as typed, the stored set it started from, and per {@link ArmorPiece} where the
 * server finds the piece), the selection, the inventory slot held on the cursor, the list scroll and the two-step
 * delete. One small method per user action, so the rules are testable without a screen. The rules mirror the
 * server's: at most {@link ArmorSet#MAX_SETS} sets; a name is 1..{@link Loadout#MAX_NAME_LENGTH} characters after
 * trimming and unique ignoring case; any item may stand in any place. Scroll maxima come from the layout, so the
 * screen passes them in.
 * 仅客户端，护甲套编辑界面的纯状态：正在编辑的列表按将要发送的形式保存（{@link ArmorSetEdit}：按输入保存的原始名称、它所基于的
 * 已保存护甲套，以及每个 {@link ArmorPiece} 由服务端到哪里取部件）、当前选中项、光标上拿着的背包栏位、列表滚动，以及两步删除。
 * 每个用户动作对应一个小方法，规则无需界面即可测试。规则与服务端一致：至多 {@link ArmorSet#MAX_SETS} 套；名称去除首尾空白后为
 * 1..{@link Loadout#MAX_NAME_LENGTH} 个字符，且忽略大小写不得重复；任何物品都可以放在任何位置。滚动上限来自布局，由界面传入。
 *
 * <p>The administrator's inventory is only a source and is never changed: holding a slot and dropping it on a place
 * just records the slot code, and the server copies that slot's stack on save. It is read through {@code inventory}
 * (an {@link ArmorSetEdit} slot code to the live stack, {@link ArmorSetEdit#WORN_HEADSET} included) every time a piece
 * is shown, because pickups may change it while the editor is open. A chosen slot that is now empty reads as
 * {@link Origin#MISSING}: it shows nothing, and the server would leave that place empty as well.
 * 管理员的背包只是来源，从不被改动：拿起某个栏位并放到某个位置上只记录栏位编码，保存时由服务端复制该栏位的物品堆。背包通过
 * {@code inventory}（把 {@link ArmorSetEdit} 栏位编码映射为实时物品堆，包括 {@link ArmorSetEdit#WORN_HEADSET}）在每次显示部件时
 * 读取，因为编辑界面打开期间拾取物品可能改变背包。所选栏位现已为空时读作 {@link Origin#MISSING}：不显示任何物品，服务端同样会把
 * 该位置留空。</p>
 */
public final class ArmorSetModel {
    /** How long an armed delete waits for its confirming click. 删除进入待确认后等待第二次点击的时长。 */
    public static final long DELETE_CONFIRM_MS = 3000L;
    /** {@code PlayerInventory} indices, as {@link ArmorSetEdit} names them. {@link ArmorSetEdit} 所用的背包下标。 */
    public static final int HOTBAR_SIZE = 9;
    public static final int MAIN_SIZE = 36;
    public static final int ARMOR_FEET = 36;
    public static final int ARMOR_HEAD = 39;
    public static final int OFF_HAND = 40;
    /** "No slot": nothing held, no cell. Not an {@link ArmorSetEdit} code. 「无栏位」：未拿任何东西或没有格子；不是 {@link ArmorSetEdit} 编码。 */
    public static final int NOTHING = Integer.MIN_VALUE;
    private static final ArmorPiece[] PIECES = ArmorPiece.values();

    /** Why a name cannot be saved. 名称无法保存的原因。 */
    public enum NameProblem {
        NONE,
        EMPTY,
        DUPLICATE
    }

    /**
     * Where the piece a place shows comes from: nothing, the stored set, a slot of the inventory, or a chosen slot that
     * is now empty. 某位置所显示部件的来源：无、已保存的护甲套、背包栏位，或现已为空的所选栏位。
     */
    public enum Origin {
        EMPTY,
        STORED,
        INVENTORY,
        MISSING
    }

    private static final class Entry {
        String name;
        /** The stored set's name, "" for a new set. 已保存护甲套的名称，新建的套为 ""。 */
        final String source;
        final @Nullable ArmorSet stored;
        final int[] slots = new int[PIECES.length];

        Entry(String name, @Nullable ArmorSet stored) {
            this.name = name;
            this.source = stored == null ? "" : stored.name();
            this.stored = stored;
            Arrays.fill(slots, stored == null ? ArmorSetEdit.EMPTY : ArmorSetEdit.KEEP);
        }
    }

    private final List<ArmorSet> original;
    private final IntFunction<ItemStack> inventory;
    private final List<Entry> entries = new ArrayList<>();
    private int selected = -1;
    private int held = NOTHING;
    private boolean heldSticky;
    private int listScroll;
    private int armedIndex = -1;
    private long armedAt;

    /**
     * @param sets      the stored sets the server sent / 服务端发来的已保存护甲套
     * @param inventory an {@link ArmorSetEdit} slot code to the live stack there, never null (EMPTY for nothing) /
     *                  把 {@link ArmorSetEdit} 栏位编码映射为该处的实时物品堆，不为 null（没有则为 EMPTY）
     */
    public ArmorSetModel(List<ArmorSet> sets, IntFunction<ItemStack> inventory) {
        this.inventory = inventory;
        List<ArmorSet> kept = sets.size() > ArmorSet.MAX_SETS ? sets.subList(0, ArmorSet.MAX_SETS) : sets;
        original = List.copyOf(kept);
        for (ArmorSet set : original) {
            entries.add(new Entry(set.name(), set));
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

    /**
     * The {@link ArmorSetEdit} slot code a place of set {@code index} has: KEEP, EMPTY, WORN_HEADSET or 0-40.
     * 第 {@code index} 套某位置的 {@link ArmorSetEdit} 栏位编码：KEEP、EMPTY、WORN_HEADSET 或 0-40。
     */
    public int slot(int index, ArmorPiece piece) {
        return entries.get(index).slots[piece.ordinal()];
    }

    /**
     * The stored set's stack in a place, EMPTY for none or a new set; shared, do not modify.
     * 已保存护甲套在某位置的物品堆，没有或新建的套为 EMPTY；共享对象，不要修改。
     */
    public ItemStack stored(int index, ArmorPiece piece) {
        ArmorSet stored = entries.get(index).stored;
        return stored == null ? ItemStack.EMPTY : stored.pieces().get(piece.ordinal());
    }

    /**
     * The live stack at an inventory slot code, EMPTY for nothing or a code that is no slot; shared, do not modify.
     * 某背包栏位编码处的实时物品堆，没有或编码不是栏位时为 EMPTY；共享对象，不要修改。
     */
    public ItemStack stackAt(int slot) {
        if (slot < 0 && slot != ArmorSetEdit.WORN_HEADSET) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = inventory.apply(slot);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    public Origin origin(int index, ArmorPiece piece) {
        int slot = slot(index, piece);
        if (slot == ArmorSetEdit.KEEP) {
            return stored(index, piece).isEmpty() ? Origin.EMPTY : Origin.STORED;
        }
        if (slot == ArmorSetEdit.EMPTY) {
            return Origin.EMPTY;
        }
        return stackAt(slot).isEmpty() ? Origin.MISSING : Origin.INVENTORY;
    }

    /**
     * The stack a place will hold once saved, as far as this side can tell; EMPTY for nothing or a missing piece. A
     * piece from the inventory is one item of the slot's stack, as the server stores it. Do not modify.
     * 保存后该位置将持有的物品堆（就本端所知）；无或部件缺失时为 EMPTY。来自背包的部件是该栏位物品堆中的一个，与服务端保存的一致。
     * 不要修改。
     */
    public ItemStack display(int index, ArmorPiece piece) {
        return switch (origin(index, piece)) {
            case STORED -> stored(index, piece);
            case INVENTORY -> stackAt(slot(index, piece)).copyWithCount(1);
            case EMPTY, MISSING -> ItemStack.EMPTY;
        };
    }

    /** True when the selected set takes a piece from inventory slot {@code slot}. 选中套装有部件取自该背包栏位时为真。 */
    public boolean selectedUses(int slot) {
        if (!hasSelection()) {
            return false;
        }
        for (int used : entries.get(selected).slots) {
            if (used == slot) {
                return true;
            }
        }
        return false;
    }

    /** The first set with a {@link Origin#MISSING} piece, or -1. 第一套含有缺失部件的套装，没有则为 -1。 */
    public int firstMissing() {
        for (int index = 0; index < entries.size(); index++) {
            for (ArmorPiece piece : PIECES) {
                if (origin(index, piece) == Origin.MISSING) {
                    return index;
                }
            }
        }
        return -1;
    }

    // ---- set actions / 套装操作 ----

    /** Selects a set; lets go of what is held and disarms a pending delete. 选中一套；放开所拿之物并取消待确认的删除。 */
    public void select(int index) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        selected = index;
        letGo();
        armedIndex = -1;
    }

    /**
     * Appends an empty new set (no stored source) with the first free default name from {@code defaultName(n)},
     * counting up from the new set's number, and selects it. False when the list is full.
     * 追加一套空的新护甲（不基于已保存的护甲套），名称取 {@code defaultName(n)} 中从新套序号起第一个未被占用的默认名，并选中它。
     * 列表已满时返回 false。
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
        entries.add(new Entry(name, null));
        select(entries.size() - 1);
        return true;
    }

    /**
     * Renames the selected set to the raw text of the name box. The stored source stays, so the kept pieces survive
     * the rename. 把选中套装改为名称框中的原始文字。所基于的已保存护甲套不变，因此沿用的部件在改名后仍保留。
     */
    public void rename(String raw) {
        if (hasSelection()) {
            entries.get(selected).name = clip(raw);
        }
    }

    /**
     * The delete control: the first press arms it, a second press on the same set within {@link #DELETE_CONFIRM_MS}
     * deletes (the set is simply left out of what is sent). Returns true when a set was deleted.
     * 删除控件：第一次按下进入待确认，{@link #DELETE_CONFIRM_MS} 内对同一套再次按下才删除（该套只是不再出现在发送内容中）。
     * 删除了一套时返回 true。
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
        letGo();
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

    // ---- holding and dropping / 拿起与放下 ----

    /** The slot code held on the cursor, or {@link #NOTHING}. 光标上拿着的栏位编码，没有则为 {@link #NOTHING}。 */
    public int held() {
        return held;
    }

    public boolean holding() {
        return held != NOTHING;
    }

    /**
     * True when the held slot stays on the cursor after its button was released (a click, not a drag), until the
     * next click. 所拿栏位在松开按键后仍留在光标上（单击而非拖动），直到下一次点击时为真。
     */
    public boolean heldSticky() {
        return holding() && heldSticky;
    }

    /**
     * Takes an inventory slot onto the cursor (the inventory itself is not touched); false for an empty slot or
     * without a selected set. 把一个背包栏位拿到光标上（背包本身不受影响）；栏位为空或没有选中套装时返回 false。
     */
    public boolean grab(int slot) {
        if (!hasSelection() || stackAt(slot).isEmpty()) {
            return false;
        }
        held = slot;
        heldSticky = false;
        armedIndex = -1;
        return true;
    }

    /** The button went up over the cell it was pressed on: keep holding until the next click. 按键在按下的格子上松开：保持拿着直到下一次点击。 */
    public void stick() {
        if (holding()) {
            heldSticky = true;
        }
    }

    /** Puts the held slot in a place of the selected set and lets go. 把所拿的栏位放进选中套装的某个位置并放开。 */
    public void drop(ArmorPiece piece) {
        if (holding() && hasSelection()) {
            entries.get(selected).slots[piece.ordinal()] = held;
        }
        letGo();
    }

    public void letGo() {
        held = NOTHING;
        heldSticky = false;
    }

    /** Empties a place of the selected set. 清空选中套装的某个位置。 */
    public void clear(ArmorPiece piece) {
        if (hasSelection()) {
            entries.get(selected).slots[piece.ordinal()] = ArmorSetEdit.EMPTY;
        }
    }

    // ---- scrolling / 滚动 ----

    public int listScroll() {
        return listScroll;
    }

    public void setListScroll(int scroll, int max) {
        listScroll = ArmorSetLayout.clamp(scroll, max);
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

    /** The list as it is sent; a deleted set is simply not in it. 发送的列表；已删除的套装不在其中。 */
    public List<ArmorSetEdit> toEdits() {
        List<ArmorSetEdit> edits = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            List<Integer> slots = new ArrayList<>(PIECES.length);
            for (int slot : entry.slots) {
                slots.add(slot);
            }
            edits.add(new ArmorSetEdit(entry.name, entry.source, slots));
        }
        return edits;
    }

    /**
     * True when saving would change what is stored: a set added, deleted, moved or renamed, a piece that would differ
     * (an upload of an equal stack is no change), or a chosen slot that is now empty.
     * 保存会改变已存内容时为真：新增、删除、移动或改名了套装，某部件将会不同（上传相同的物品堆不算改动），或所选栏位现已为空。
     */
    public boolean dirty() {
        if (entries.size() != original.size()) {
            return true;
        }
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            ArmorSet stored = original.get(index);
            if (entry.stored != stored || !entry.name.strip().equals(stored.name())) {
                return true;
            }
            for (ArmorPiece piece : PIECES) {
                if (origin(index, piece) == Origin.MISSING
                        || !ItemStack.areEqual(display(index, piece), stored.pieces().get(piece.ordinal()))) {
                    return true;
                }
            }
        }
        return false;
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
