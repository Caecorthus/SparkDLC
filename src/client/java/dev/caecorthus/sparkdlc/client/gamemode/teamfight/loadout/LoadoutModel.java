package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog.GunEntry;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Client only, the pure state of the loadout screen: the loadout being edited, the active section, and the type filter
 * and list scroll of each section. Every user action is one small method, so the rules can be tested without a screen.
 * The rules mirror the server's ({@code TeamFightLoadouts.sanitize}): a primary is any catalog gun that is not a
 * pistol, a secondary is a pistol, an attachment must be one the catalog allows for that gun and slot, at most one
 * melee weapon is carried, and the armor set must be one of the offered names. Attachments are not edited here: TACZ's
 * own refit screen does that (owner 2026-12-05), this model only keeps and shows them. Nothing here draws or touches
 * the client.
 * 仅客户端，配装界面的纯状态：正在编辑的配装、当前分区，以及各分区的类型筛选与列表滚动。每个用户操作都是一个小方法，无需界面即可
 * 测试规则。规则与服务端（{@code TeamFightLoadouts.sanitize}）一致：主武器是目录中任何非手枪的枪，副武器是手枪，配件必须是目录
 * 允许该枪该槽安装的配件，至多携带一件近战武器，护甲套必须是所提供的名称之一。配件不在这里编辑，而由 TACZ 自己的改装界面完成
 * （所有者 2026-12-05）；本模型只保留并展示它们。本类不绘制，也不接触客户端。
 */
public final class LoadoutModel {
    /** The filter value that shows every type. / 显示全部类型的筛选值。 */
    public static final String ALL = "";
    /** Known types first, in this order; a pack's own types follow alphabetically. / 已知类型按此顺序在前，枪包自定义类型按字母序在后。 */
    static final List<String> TYPE_ORDER = List.of("rifle", "smg", "dmr", "sniper", "shotgun", "mg");
    /** The melee weapons, the radio group of the gear page, in {@link GearItem} order. / 近战武器，即随身装备页的单选组，按 {@link GearItem} 顺序。 */
    public static final List<GearItem> MELEE = gear(true);
    /** The tools and consumables, the toggles of the gear page, in {@link GearItem} order. / 工具与消耗品，即随身装备页的开关，按 {@link GearItem} 顺序。 */
    public static final List<GearItem> TOOLS = gear(false);

    /** The four parts of a loadout, one rail tab each. / 配装的四个部分，各占左栏一个标签。 */
    public enum Section {
        PRIMARY,
        SECONDARY,
        GEAR,
        ARMOR;

        public boolean guns() {
            return this == PRIMARY || this == SECONDARY;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the centre shows. / 中间区域显示的内容。 */
    public enum View {
        GUNS,
        GEAR,
        ARMOR
    }

    /** Kinds of list rows; the NONE kinds empty the slot they stand for. / 列表行的种类；NONE 类清空所代表的槽位。 */
    public enum Kind {
        NO_GUN,
        GUN,
        NO_ARMOR,
        ARMOR
    }

    /** One list row; only the field of its kind is set. / 一行列表；只有与其种类对应的字段有值。 */
    public record Entry(Kind kind, @Nullable GunEntry gun, @Nullable ArmorSet armor) {
        static Entry of(Kind kind) {
            return new Entry(kind, null, null);
        }
    }

    private final GunCatalog catalog;
    private final List<ArmorSet> armorSets;
    private final List<GunEntry> primaries;
    private final List<GunEntry> secondaries;
    private final List<String> primaryTypes;
    private final List<String> secondaryTypes;
    private final EnumMap<Section, String> filters = new EnumMap<>(Section.class);
    private final EnumMap<Section, Integer> scrolls = new EnumMap<>(Section.class);
    private Loadout loadout;
    private Section section = Section.PRIMARY;
    private @Nullable List<Entry> entries;

    public LoadoutModel(GunCatalog catalog, List<ArmorSet> armorSets, Loadout initial) {
        this.catalog = catalog;
        this.armorSets = List.copyOf(armorSets);
        List<GunEntry> primary = new ArrayList<>();
        List<GunEntry> secondary = new ArrayList<>();
        for (GunEntry gun : catalog.guns()) {
            (gun.secondary() ? secondary : primary).add(gun);
        }
        this.primaries = List.copyOf(primary);
        this.secondaries = List.copyOf(secondary);
        this.primaryTypes = types(primaries);
        this.secondaryTypes = types(secondaries);
        this.loadout = sanitize(initial, catalog, this.armorSets);
    }

    // ---- rules / 规则 ----

    /**
     * The stored loadout as this screen can show it: a gun or set no longer offered reads as empty, and attachments
     * the catalog does not allow are dropped. Gear and its numbers are kept as they are (the record already bounds
     * them).
     * 本界面可以展示的已存配装：不再提供的枪或护甲套视为空，目录不允许的配件被去掉。随身装备及其数量保持原样（记录本身已做约束）。
     */
    static Loadout sanitize(Loadout loadout, GunCatalog catalog, List<ArmorSet> sets) {
        String armor = loadout.armorSet();
        boolean offered = sets.stream().anyMatch(set -> set.name().equals(armor));
        return new Loadout(clean(loadout.primary(), catalog, false), clean(loadout.secondary(), catalog, true),
                loadout.gear(), loadout.staticRopes(), loadout.grenades(), offered ? armor : "");
    }

    private static Optional<GunChoice> clean(Optional<GunChoice> choice, GunCatalog catalog, boolean secondary) {
        if (choice.isEmpty()) {
            return Optional.empty();
        }
        GunEntry gun = catalog.gun(choice.get().gunId());
        if (gun == null || gun.secondary() != secondary) {
            return Optional.empty();
        }
        GunChoice kept = GunChoice.bare(gun.id());
        for (Map.Entry<GunSlot, Identifier> attachment : choice.get().attachments().entrySet()) {
            if (catalog.allows(gun, attachment.getKey(), attachment.getValue())) {
                kept = kept.with(attachment.getKey(), attachment.getValue());
            }
        }
        return Optional.of(kept);
    }

    /** Types present in {@code guns}: known ones in {@link #TYPE_ORDER}, then the rest A-Z. / 出现的类型，排序见上。 */
    static List<String> types(List<GunEntry> guns) {
        TreeSet<String> rest = new TreeSet<>();
        for (GunEntry gun : guns) {
            rest.add(gun.type());
        }
        List<String> ordered = new ArrayList<>(rest.size());
        for (String known : TYPE_ORDER) {
            if (rest.remove(known)) {
                ordered.add(known);
            }
        }
        ordered.addAll(rest);
        return List.copyOf(ordered);
    }

    private static List<GearItem> gear(boolean melee) {
        List<GearItem> items = new ArrayList<>();
        for (GearItem item : GearItem.values()) {
            if (item.melee() == melee) {
                items.add(item);
            }
        }
        return List.copyOf(items);
    }

    // ---- queries / 查询 ----

    public Loadout loadout() {
        return loadout;
    }

    public Section section() {
        return section;
    }

    public View view() {
        return switch (section) {
            case PRIMARY, SECONDARY -> View.GUNS;
            case GEAR -> View.GEAR;
            case ARMOR -> View.ARMOR;
        };
    }

    /** Whether the server offered any gun at all (TACZ installed there). / 服务端是否提供了任何枪（即服务端装有 TACZ）。 */
    public boolean hasGuns() {
        return !catalog.guns().isEmpty();
    }

    public List<ArmorSet> armorSets() {
        return armorSets;
    }

    public GunCatalog catalog() {
        return catalog;
    }

    public List<GunEntry> guns(Section gunSection) {
        return gunSection == Section.SECONDARY ? secondaries : primaries;
    }

    /**
     * The filter chips of the active gun section: {@link #ALL} then each type, or none when the section has fewer
     * than two types (a filter would change nothing). 当前枪械分区的筛选标签：先 {@link #ALL} 再各类型；类型少于两种时没有标签。
     */
    public List<String> chips() {
        if (view() != View.GUNS) {
            return List.of();
        }
        List<String> types = section == Section.SECONDARY ? secondaryTypes : primaryTypes;
        if (types.size() < 2) {
            return List.of();
        }
        List<String> chips = new ArrayList<>(types.size() + 1);
        chips.add(ALL);
        chips.addAll(types);
        return chips;
    }

    public String filter() {
        return filters.getOrDefault(section, ALL);
    }

    public Optional<GunChoice> choice(Section gunSection) {
        return gunSection == Section.SECONDARY ? loadout.secondary() : loadout.primary();
    }

    public @Nullable GunEntry selectedGun(Section gunSection) {
        return choice(gunSection).map(choice -> catalog.gun(choice.gunId())).orElse(null);
    }

    /** Whether {@code slot} of the section's gun takes any attachment. / 该分区的枪的 {@code slot} 槽是否能装任何配件。 */
    public boolean slotUsable(Section gunSection, GunSlot slot) {
        GunEntry gun = selectedGun(gunSection);
        return gun != null && !catalog.attachmentsFor(gun, slot).isEmpty();
    }

    public @Nullable Identifier attachment(Section gunSection, GunSlot slot) {
        return choice(gunSection).map(choice -> choice.attachments().get(slot)).orElse(null);
    }

    /** The slots of the section's gun that hold an attachment, in {@link GunSlot} order. / 该分区的枪已装配件的槽位，按 {@link GunSlot} 顺序。 */
    public List<GunSlot> fittedSlots(Section gunSection) {
        List<GunSlot> fitted = new ArrayList<>();
        for (GunSlot slot : GunSlot.values()) {
            if (attachment(gunSection, slot) != null) {
                fitted.add(slot);
            }
        }
        return fitted;
    }

    public int attachedCount(Section gunSection) {
        return choice(gunSection).map(choice -> choice.attachments().size()).orElse(0);
    }

    public int usableSlotCount(Section gunSection) {
        int count = 0;
        for (GunSlot slot : GunSlot.values()) {
            if (slotUsable(gunSection, slot)) {
                count++;
            }
        }
        return count;
    }

    public @Nullable ArmorSet armorSet() {
        for (ArmorSet set : armorSets) {
            if (set.name().equals(loadout.armorSet())) {
                return set;
            }
        }
        return null;
    }

    public List<GearItem> carriedGear() {
        List<GearItem> carried = new ArrayList<>();
        for (GearItem item : GearItem.values()) {
            if (loadout.has(item)) {
                carried.add(item);
            }
        }
        return carried;
    }

    /**
     * The most kinds of gear one loadout can carry at once: one melee weapon and every tool.
     * 一份配装同时最多可携带的随身装备种数：一件近战武器加全部工具。
     */
    public static int maxCarried() {
        return (MELEE.isEmpty() ? 0 : 1) + TOOLS.size();
    }

    /** The melee weapon carried, or null. / 携带的近战武器，没有则为 null。 */
    public @Nullable GearItem melee() {
        return loadout.melee();
    }

    /** How many of {@code item} are carried. / {@code item} 的携带数量。 */
    public int gearCount(GearItem item) {
        return loadout.count(item);
    }

    /**
     * Whether a step of {@code delta} on {@code item}'s stepper changes anything: the item is carried and counted,
     * and the result stays within 1..its maximum (none is the toggle's job).
     * {@code item} 的步进器按 {@code delta} 步进是否有效：该道具已携带且计数，结果仍在 1 到上限之间（不带由开关负责）。
     */
    public boolean canStep(GearItem item, int delta) {
        int next = loadout.count(item) + delta;
        return item.counted() && loadout.has(item) && next >= 1 && next <= item.maxCount();
    }

    /**
     * The rows of the centre list for a gun or armor view. Gun lists start with a NONE row; a gun section without any
     * gun, and the armor list without any set, are empty (the screen explains why). The gear page is no list.
     * 枪械或护甲视图中间列表的各行。枪械列表以 NONE 行开头；没有任何枪的枪械分区、没有任何护甲套的护甲列表为空（由界面说明原因）。
     * 随身装备页不是列表。
     */
    public List<Entry> entries() {
        if (entries == null) {
            entries = List.copyOf(buildEntries());
        }
        return entries;
    }

    private List<Entry> buildEntries() {
        List<Entry> rows = new ArrayList<>();
        switch (view()) {
            case GUNS -> {
                if (!hasGuns()) {
                    return rows;
                }
                rows.add(Entry.of(Kind.NO_GUN));
                String filter = filter();
                for (GunEntry gun : guns(section)) {
                    if (filter.equals(ALL) || gun.type().equals(filter)) {
                        rows.add(new Entry(Kind.GUN, gun, null));
                    }
                }
            }
            case ARMOR -> {
                if (armorSets.isEmpty()) {
                    return rows;
                }
                rows.add(Entry.of(Kind.NO_ARMOR));
                for (ArmorSet set : armorSets) {
                    rows.add(new Entry(Kind.ARMOR, null, set));
                }
            }
            case GEAR -> {
            }
        }
        return rows;
    }

    /** Whether {@code entry} is the current choice. / 该行是否为当前选择。 */
    public boolean selected(Entry entry) {
        return switch (entry.kind()) {
            case NO_GUN -> choice(section).isEmpty();
            case GUN -> entry.gun() != null && choice(section).map(c -> c.gunId().equals(entry.gun().id()))
                    .orElse(false);
            case NO_ARMOR -> armorSet() == null;
            case ARMOR -> entry.armor() != null && entry.armor().name().equals(loadout.armorSet());
        };
    }

    // ---- scroll / 滚动 ----

    /** The scroll of the list now shown, in panel pixels; the screen clamps it. / 当前列表的滚动量（面板像素），由界面夹取。 */
    public int scroll() {
        return scrolls.getOrDefault(section, 0);
    }

    public void setScroll(int scroll) {
        scrolls.put(section, scroll);
    }

    // ---- actions / 操作 ----

    public void selectSection(Section next) {
        section = next;
        entries = null;
    }

    public void setFilter(String type) {
        if (!section.guns() || type.equals(filter())) {
            return;
        }
        filters.put(section, type);
        scrolls.put(section, 0);
        entries = null;
    }

    /** Applies a click on a list row. / 处理对列表行的点击。 */
    public void press(Entry entry) {
        switch (entry.kind()) {
            case NO_GUN -> pickGun(null);
            case GUN -> pickGun(entry.gun() == null ? null : entry.gun().id());
            case NO_ARMOR -> pickArmor(null);
            case ARMOR -> pickArmor(entry.armor() == null ? null : entry.armor().name());
        }
    }

    /**
     * Picks the gun of the active gun section, or empties it with null. Picking the gun already held keeps its
     * attachments; any other gun starts bare, so no attachment of the old gun survives.
     * 为当前枪械分区选枪，null 则清空。选中已持有的枪时保留其配件；换成其他枪时从裸枪开始，旧枪的配件不会留下。
     */
    public void pickGun(@Nullable Identifier gunId) {
        if (!section.guns()) {
            return;
        }
        Optional<GunChoice> next;
        if (gunId == null) {
            next = Optional.empty();
        } else {
            GunEntry gun = catalog.gun(gunId);
            if (gun == null || gun.secondary() != (section == Section.SECONDARY)) {
                return;
            }
            Optional<GunChoice> current = choice(section);
            next = current.isPresent() && current.get().gunId().equals(gunId) ? current
                    : Optional.of(GunChoice.bare(gunId));
        }
        loadout = section == Section.SECONDARY ? loadout.withSecondary(next) : loadout.withPrimary(next);
        entries = null;
    }

    /**
     * One click on a gear item. A melee weapon acts as a radio button that may also be cleared: picking one replaces
     * the one carried, picking the carried one again leaves the loadout without a melee weapon (the record allows
     * none). A tool toggles; a counted tool that was not carried starts at its maximum (the record's
     * {@link Loadout#withGear} does that).
     * 点击一次随身装备。近战武器是可清空的单选按钮：选中一件会替换已携带的那件，再次点击已携带的那件则不带近战武器（记录允许不带）。
     * 工具为开关；原本未携带的计数道具从其上限开始（由记录的 {@link Loadout#withGear} 完成）。
     */
    public void pressGear(GearItem item) {
        loadout = loadout.withGear(item, !loadout.has(item));
    }

    /**
     * Steps the number of a carried counted item by {@code delta}, kept within 1..its maximum.
     * 按 {@code delta} 调整已携带计数道具的数量，保持在 1 到上限之间。
     */
    public void stepGear(GearItem item, int delta) {
        if (canStep(item, delta)) {
            loadout = loadout.withCount(item, loadout.count(item) + delta);
        }
    }

    /** Picks an offered armor set by name, or none with null. / 按名称选择所提供的护甲套，null 表示不选。 */
    public void pickArmor(@Nullable String name) {
        if (name == null) {
            loadout = loadout.withArmorSet("");
            return;
        }
        for (ArmorSet set : armorSets) {
            if (set.name().equals(name)) {
                loadout = loadout.withArmorSet(name);
                return;
            }
        }
    }
}
