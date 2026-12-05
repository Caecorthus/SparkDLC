package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Entry;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Section;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.View;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutPaint.State;
import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog.GunEntry;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveLoadoutC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TacticalPalette.*;

/**
 * Client only. The team fight loadout screen ({@code /sparkdlc:loadOut}), a "tactical briefing sheet" in the team fight
 * blueprint palette. A left rail of four tabs (primary, secondary, gear, armor) sums up the whole kit at a glance; the
 * centre lists what the active tab can hold (guns with type filters, the attachments of one slot, the gear toggles, the
 * armor sets); the right pane details the choice (the gun with its ammunition and six attachment slots, the carried
 * gear, the pieces of the armor set). The player edits a local copy ({@link LoadoutModel}); Confirm (or Enter) sends one
 * {@code SaveLoadoutC2SPayload} and closes, Cancel or Esc closes without sending. The server checks the loadout again
 * and answers in chat. Gun and attachment icons come from {@code TaczGuns}, built once per gun, fitted gun or
 * attachment and cached here; a stack TACZ cannot build falls back to a dashed socket and the id's path. Geometry is
 * {@link LoadoutLayout}, shapes {@link LoadoutPaint}; all text uses {@code gui.sparkdlc.team_fight.loadout.*}.
 * 仅客户端。团队战配装界面（{@code /sparkdlc:loadOut}），采用团队战蓝图配色的「战术简报单」。左栏四个标签（主武器、副武器、
 * 随身装备、护甲）一眼概括整套装备；中间列出当前标签可选的内容（带类型筛选的枪械、某一槽位的配件、随身装备开关、护甲套）；右侧
 * 展示所选内容的详情（枪械及其弹药与六个配件槽、已携带的随身装备、护甲套的各部件）。玩家编辑的是本地副本（{@link LoadoutModel}）；
 * 确认（或回车）发送一个 {@code SaveLoadoutC2SPayload} 并关闭，取消或 Esc 关闭且不发送。服务端会再次校验配装并在聊天栏答复。
 * 枪械与配件图标来自 {@code TaczGuns}，每把枪、每种改装组合、每个配件只构建一次并缓存在本界面；TACZ 无法构建的物品堆以虚线插座
 * 和 id 路径代替。几何见 {@link LoadoutLayout}，图形见 {@link LoadoutPaint}；所有文字使用
 * {@code gui.sparkdlc.team_fight.loadout.*}。
 */
public final class LoadoutScreen extends Screen {
    static final String KEY = "gui.sparkdlc.team_fight.loadout.";
    private static final String ELLIPSIS = "…";
    private static final int TOOLTIP_Z = 400;
    private static final Section[] SECTIONS = Section.values();
    private static final GunSlot[] SLOTS = GunSlot.values();
    private static final ArmorPiece[] PIECES = ArmorPiece.values();

    private final LoadoutModel model;
    private LoadoutLayout layout = LoadoutLayout.of(PANEL_W, PANEL_H);
    private final Map<GunChoice, ItemStack> gunIcons = new HashMap<>();
    private final Map<Identifier, ItemStack> attachmentIcons = new HashMap<>();
    private final Map<Identifier, ItemStack> pieceIcons = new HashMap<>();
    private final Map<GearItem, ItemStack> gearIcons = new EnumMap<>(GearItem.class);
    /** This frame's tooltip lines; the last hovered element wins. 本帧的提示行；以最后悬停的元素为准。 */
    private final List<Text> tip = new ArrayList<>();
    /** Panel-local mouse of this frame. 本帧的面板局部鼠标坐标。 */
    private double mouseX = -1;
    private double mouseY = -1;
    private boolean dragging;
    private double dragOffset;

    public LoadoutScreen(OpenLoadoutS2CPayload payload) {
        super(Text.translatable(KEY + "title"));
        this.model = new LoadoutModel(payload.catalog(), payload.armorSets(), payload.loadout());
    }

    @Override
    protected void init() {
        layout = LoadoutLayout.of(width, height);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---- stacks and names / 物品堆与名称 ----

    private @Nullable RegistryWrapper.WrapperLookup registries() {
        return client == null || client.world == null ? null : client.world.getRegistryManager();
    }

    /** The gun as built with its attachments, cached per choice. 按所选配件构建的枪，按选择缓存。 */
    private ItemStack gunIcon(GunChoice choice) {
        ItemStack cached = gunIcons.get(choice);
        if (cached != null) {
            return cached;
        }
        RegistryWrapper.WrapperLookup registries = registries();
        if (registries == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = TaczGuns.isLoaded()
                ? TaczGuns.gunStack(choice.gunId(), choice.attachmentsByName(), registries) : ItemStack.EMPTY;
        gunIcons.put(choice, stack);
        return stack;
    }

    private ItemStack gunIcon(Identifier gunId) {
        return gunIcon(GunChoice.bare(gunId));
    }

    private ItemStack attachmentIcon(Identifier id) {
        return attachmentIcons.computeIfAbsent(id,
                key -> TaczGuns.isLoaded() ? TaczGuns.attachmentStack(key) : ItemStack.EMPTY);
    }

    private ItemStack pieceIcon(Identifier id) {
        return pieceIcons.computeIfAbsent(id, key -> Registries.ITEM.get(key).getDefaultStack());
    }

    private ItemStack gearIcon(GearItem item) {
        return gearIcons.computeIfAbsent(item, GearItem::stack);
    }

    private static Text nameOf(ItemStack stack, Identifier id) {
        return stack.isEmpty() ? Text.literal(id.getPath()) : stack.getName();
    }

    private Text gunName(Identifier id) {
        return nameOf(gunIcon(id), id);
    }

    private Text attachmentName(Identifier id) {
        return nameOf(attachmentIcon(id), id);
    }

    private Text pieceName(Identifier id) {
        return nameOf(pieceIcon(id), id);
    }

    /** A TACZ tab type; a pack's own type falls back to its capitalised name. TACZ 分类；枪包自定义分类回退为首字母大写的名称。 */
    private static Text typeLabel(String type) {
        String fallback = type.isEmpty() ? type : type.substring(0, 1).toUpperCase(Locale.ROOT) + type.substring(1);
        return Text.translatableWithFallback(KEY + "type." + type.toLowerCase(Locale.ROOT), fallback);
    }

    private static Text ammo(GunEntry gun) {
        return Text.translatable(KEY + "ammo", gun.magazine(), gun.reserve());
    }

    private static Text slotName(GunSlot slot) {
        return Text.translatable(KEY + "slot." + slot.id());
    }

    private static Text pieceLabel(ArmorPiece piece) {
        return Text.translatable(KEY + "piece." + piece.id());
    }

    // ---- geometry fed with text widths / 依赖文字宽度的几何 ----

    private Text chipLabel(String chip) {
        return chip.equals(LoadoutModel.ALL) ? Text.translatable(KEY + "filter.all") : typeLabel(chip);
    }

    private List<Rect> chipRects(List<String> chips) {
        int[] widths = new int[chips.size()];
        for (int index = 0; index < widths.length; index++) {
            widths[index] = textRenderer.getWidth(chipLabel(chips.get(index)));
        }
        return LoadoutLayout.chips(widths);
    }

    private Rect backRect() {
        // Arrow (3 px) and its gap before the label. / 箭头（3 像素）及其与标签的间距。
        return LoadoutLayout.back(6 + textRenderer.getWidth(Text.translatable(KEY + "back")));
    }

    private Rect viewport() {
        return switch (model.view()) {
            case GUNS -> LoadoutLayout.viewport(chipRows(chipRects(model.chips())));
            case ATTACHMENTS -> LoadoutLayout.viewport(1);
            case GEAR, ARMOR -> LoadoutLayout.viewport(0);
        };
    }

    private Rect confirmRect() {
        return LoadoutLayout.confirm(textRenderer.getWidth(Text.translatable(KEY + "confirm")));
    }

    private Rect cancelRect() {
        return LoadoutLayout.cancel(textRenderer.getWidth(Text.translatable(KEY + "cancel")),
                textRenderer.getWidth(Text.translatable(KEY + "confirm")));
    }

    private void clampScroll() {
        model.setScroll(LoadoutLayout.clampScroll(viewport(), model.entries().size(), model.scroll()));
    }

    // ---- render / 绘制 ----

    /** A flat scrim instead of vanilla's blur and dim. 用平涂遮罩代替原版的模糊与压暗。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        LoadoutPaint.scrim(context, width, height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        this.mouseX = layout.localX(mouseX);
        this.mouseY = layout.localY(mouseY);
        tip.clear();
        clampScroll();
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(layout.originX(), layout.originY(), 0.0F);
        matrices.scale((float) layout.scale(), (float) layout.scale(), 1.0F);
        LoadoutPaint.sheet(context);
        renderTitle(context);
        renderRail(context);
        renderList(context);
        switch (model.section()) {
            case PRIMARY, SECONDARY -> renderGunDetail(context);
            case GEAR -> renderGearDetail(context);
            case ARMOR -> renderArmorDetail(context);
        }
        renderFooter(context);
        if (!tip.isEmpty()) {
            renderTooltip(context);
        }
        matrices.pop();
    }

    private void renderTitle(DrawContext context) {
        Text form = Text.translatable(KEY + "form");
        int formX = PANEL_W - TITLE_RIGHT - textRenderer.getWidth(form);
        text(context, form, formX, TITLE_Y, FAINT);
        label(context, title, TITLE_X, TITLE_Y, formX - 8 - TITLE_X, TEXT_HI, true);
    }

    // ---- rail / 左栏 ----

    private void renderRail(DrawContext context) {
        int hovered = LoadoutLayout.tabAt(mouseX, mouseY, SECTIONS.length);
        for (Section section : SECTIONS) {
            Rect tab = LoadoutLayout.tab(section.ordinal());
            boolean active = model.section() == section;
            LoadoutPaint.tab(context, tab, active, hovered == section.ordinal());
            Text number = Text.literal(String.format(Locale.ROOT, "%02d", section.ordinal() + 1));
            int numberX = tab.right() - 5 - textRenderer.getWidth(number);
            text(context, number, numberX, tab.y() + TAB_LABEL_Y, active ? CYAN_DK : LINE_FAINT);
            label(context, Text.translatable(KEY + "section." + section.id()), tab.x() + TAB_LABEL_X,
                    tab.y() + TAB_LABEL_Y, numberX - 4 - tab.x() - TAB_LABEL_X, active ? CYAN : MUTED, true);
            switch (section) {
                case PRIMARY, SECONDARY -> renderGunTab(context, tab, section);
                case GEAR -> renderGearTab(context, tab);
                case ARMOR -> renderArmorTab(context, tab);
            }
        }
    }

    private void renderGunTab(DrawContext context, Rect tab, Section section) {
        Rect well = LoadoutLayout.tabWell(tab);
        GunEntry gun = model.selectedGun(section);
        Optional<GunChoice> choice = model.choice(section);
        LoadoutPaint.well(context, well, gun == null ? State.ON : State.CHOSEN);
        int textX = tab.x() + TAB_TEXT_X;
        int width = LoadoutLayout.tabTextWidth();
        if (gun == null || choice.isEmpty()) {
            text(context, Text.translatable(KEY + "tab.empty"), textX, tab.y() + TAB_NAME_Y, MUTED);
            label(context, Text.translatable(KEY + (model.hasGuns() ? "tab.empty.hint" : "tab.no_guns")), textX,
                    tab.y() + TAB_DETAIL_Y, width, FAINT, true);
            return;
        }
        item(context, gunIcon(choice.get()), well);
        label(context, gunName(gun.id()), textX, tab.y() + TAB_NAME_Y, width, TEXT, true);
        label(context, ammo(gun), textX, tab.y() + TAB_DETAIL_Y, width, MUTED, true);
        boolean[] usable = new boolean[SLOTS.length];
        boolean[] fitted = new boolean[SLOTS.length];
        for (GunSlot slot : SLOTS) {
            usable[slot.ordinal()] = model.slotUsable(section, slot);
            fitted[slot.ordinal()] = model.attachment(section, slot) != null;
        }
        int stripY = tab.y() + TAB_STRIP_Y + 1;
        LoadoutPaint.pips(context, tab.x() + TAB_STRIP_X, stripY, usable, fitted);
        Text count = Text.translatable(KEY + "count.of", model.attachedCount(section), model.usableSlotCount(section));
        text(context, count, tab.right() - 5 - textRenderer.getWidth(count), stripY - 1, FAINT);
    }

    private void renderGearTab(DrawContext context, Rect tab) {
        Rect well = LoadoutLayout.tabWell(tab);
        List<GearItem> carried = model.carriedGear();
        LoadoutPaint.well(context, well, carried.isEmpty() ? State.ON : State.CHOSEN);
        int textX = tab.x() + TAB_TEXT_X;
        int width = LoadoutLayout.tabTextWidth();
        if (carried.isEmpty()) {
            text(context, Text.translatable(KEY + "tab.empty"), textX, tab.y() + TAB_NAME_Y, MUTED);
            label(context, Text.translatable(KEY + "tab.gear.none"), textX, tab.y() + TAB_DETAIL_Y, width, FAINT,
                    true);
            return;
        }
        item(context, gearIcon(carried.getFirst()), well);
        label(context, Text.translatable(KEY + "tab.gear.count", carried.size(), GearItem.values().length), textX,
                tab.y() + TAB_NAME_Y, width, TEXT, true);
        label(context, gearIcon(carried.getFirst()).getName(), textX, tab.y() + TAB_DETAIL_Y, width, MUTED, true);
        for (int index = 0; index < carried.size(); index++) {
            mini(context, gearIcon(carried.get(index)), tab.x() + TAB_STRIP_X + index * MINI_PITCH,
                    tab.y() + TAB_STRIP_Y);
        }
    }

    private void renderArmorTab(DrawContext context, Rect tab) {
        Rect well = LoadoutLayout.tabWell(tab);
        ArmorSet set = model.armorSet();
        LoadoutPaint.well(context, well, set == null ? State.ON : State.CHOSEN);
        int textX = tab.x() + TAB_TEXT_X;
        int width = LoadoutLayout.tabTextWidth();
        if (set == null) {
            text(context, Text.translatable(KEY + "tab.empty"), textX, tab.y() + TAB_NAME_Y, MUTED);
            label(context, Text.translatable(KEY + (model.armorSets().isEmpty() ? "tab.armor.unavailable"
                    : "tab.armor.none")), textX, tab.y() + TAB_DETAIL_Y, width, FAINT, true);
            return;
        }
        List<Identifier> pieces = new ArrayList<>(PIECES.length);
        for (ArmorPiece piece : PIECES) {
            set.piece(piece).ifPresent(pieces::add);
        }
        // The chest piece speaks for the set when there is one. / 有胸甲时以胸甲代表整套。
        Identifier face = set.piece(ArmorPiece.CHEST).orElse(pieces.isEmpty() ? null : pieces.getFirst());
        if (face != null) {
            item(context, pieceIcon(face), well);
        }
        label(context, Text.literal(set.name()), textX, tab.y() + TAB_NAME_Y, width, TEXT, true);
        label(context, Text.translatable(KEY + "pieces", pieces.size()), textX, tab.y() + TAB_DETAIL_Y, width, MUTED,
                true);
        for (int index = 0; index < pieces.size(); index++) {
            mini(context, pieceIcon(pieces.get(index)), tab.x() + TAB_STRIP_X + index * MINI_PITCH,
                    tab.y() + TAB_STRIP_Y);
        }
    }

    // ---- centre list / 中间列表 ----

    private void renderList(DrawContext context) {
        View view = model.view();
        Section section = model.section();
        List<Entry> entries = model.entries();
        Text heading;
        Text count;
        switch (view) {
            case GUNS -> {
                heading = Text.translatable(KEY + "list." + section.id());
                count = Text.literal(Integer.toString(Math.max(0, entries.size() - 1)));
            }
            case ATTACHMENTS -> {
                GunSlot editing = model.editing();
                heading = Text.translatable(KEY + "list.attachments", editing == null ? Text.empty()
                        : slotName(editing));
                count = Text.literal(Integer.toString(Math.max(0, entries.size() - 1)));
            }
            case GEAR -> {
                heading = Text.translatable(KEY + "list.gear");
                count = Text.translatable(KEY + "count.of", model.carriedGear().size(), GearItem.values().length);
            }
            default -> {
                heading = Text.translatable(KEY + "list.armor");
                count = Text.literal(Integer.toString(model.armorSets().size()));
            }
        }
        int countWidth = textRenderer.getWidth(count);
        text(context, count, LIST_X1 - countWidth, HEADER_TEXT_Y, FAINT);
        label(context, heading, LIST_X0, HEADER_TEXT_Y, listWidth() - countWidth - 6, TEXT, true);
        LoadoutPaint.headerRule(context, LIST_X0, LIST_X1);
        if (view == View.GUNS) {
            renderChips(context);
        } else if (view == View.ATTACHMENTS) {
            renderBack(context);
        }
        Rect viewport = viewport();
        if (entries.isEmpty()) {
            Text why = view == View.ARMOR ? Text.translatable(KEY + "no_armor") : Text.translatable(KEY + "no_guns");
            note(context, why, viewport.x(), viewport.right(), viewport.y() + 24);
            return;
        }
        int scroll = model.scroll();
        boolean live = viewport.contains(mouseX, mouseY) && !dragging;
        int hovered = live ? LoadoutLayout.rowAt(viewport, mouseX, mouseY, scroll, entries.size()) : -1;
        context.enableScissor(layout.screenLeft(viewport.x()), layout.screenTop(viewport.y()),
                layout.screenRight(viewport.right()), layout.screenBottom(viewport.bottom()));
        for (int index = 0; index < entries.size(); index++) {
            Rect row = LoadoutLayout.row(viewport, index, scroll);
            if (row.bottom() <= viewport.y() || row.y() >= viewport.bottom()) {
                continue;
            }
            renderRow(context, entries.get(index), row, index == hovered, live);
        }
        context.disableScissor();
        Rect rod = LoadoutLayout.rod(viewport, entries.size());
        Rect thumb = LoadoutLayout.thumb(viewport, entries.size(), scroll);
        Rect grab = LoadoutLayout.rodHit(viewport, entries.size());
        if (rod != null && thumb != null && grab != null) {
            LoadoutPaint.scrollbar(context, rod, thumb, dragging || grab.contains(mouseX, mouseY));
        }
    }

    private void renderChips(DrawContext context) {
        List<String> chips = model.chips();
        List<Rect> rects = chipRects(chips);
        for (int index = 0; index < chips.size(); index++) {
            Rect chip = rects.get(index);
            boolean chosen = chips.get(index).equals(model.filter());
            State state = chosen ? State.CHOSEN : chip.contains(mouseX, mouseY) ? State.HOT : State.ON;
            LoadoutPaint.chip(context, chip, state);
            OrderedText label = fit(chipLabel(chips.get(index)), chip.w() - 2 * CHIP_PAD);
            int labelWidth = textRenderer.getWidth(label);
            text(context, label, chip.x() + (chip.w() - labelWidth + 1) / 2, chip.y() + CHIP_TEXT_Y,
                    LoadoutPaint.labelColor(state));
        }
    }

    private void renderBack(DrawContext context) {
        Rect back = backRect();
        State state = back.contains(mouseX, mouseY) ? State.HOT : State.ON;
        LoadoutPaint.chip(context, back, state);
        int color = state == State.HOT ? TEXT_HI : TEXT;
        LoadoutPaint.backArrow(context, back.x() + CHIP_PAD, back.y() + 3, color);
        text(context, fit(Text.translatable(KEY + "back"), back.w() - 2 * CHIP_PAD - 6), back.x() + CHIP_PAD + 6,
                back.y() + CHIP_TEXT_Y, color);
        GunEntry gun = model.selectedGun(model.section());
        if (gun != null) {
            int x = back.right() + 5;
            label(context, gunName(gun.id()), x, back.y() + CHIP_TEXT_Y, LIST_X1 - x, FAINT, true);
        }
    }

    private void renderRow(DrawContext context, Entry entry, Rect row, boolean hovered, boolean live) {
        boolean chosen = model.selected(entry);
        LoadoutPaint.row(context, row, chosen, hovered);
        int right = row.right() - ROW_RIGHT_PAD;
        int line1 = row.y() + ROW_LINE1_Y;
        int line2 = row.y() + ROW_LINE2_Y;
        int mark = chosen ? 10 : 0;
        if (chosen && entry.kind() != Kind.GEAR) {
            LoadoutPaint.check(context, right - 7, line1 + 1, CYAN);
        }
        int nameColor = chosen ? TEXT_HI : TEXT;
        switch (entry.kind()) {
            case NO_GUN, NO_ATTACHMENT, NO_ARMOR -> {
                int textX = row.x() + (entry.kind() == Kind.NO_ARMOR ? ARMOR_TEXT_X : ROW_TEXT_X);
                if (entry.kind() != Kind.NO_ARMOR) {
                    Rect icon = LoadoutLayout.rowIcon(row, ROW_ICON_X);
                    LoadoutPaint.socket(context, icon.x(), icon.y(), 16);
                }
                String which = switch (entry.kind()) {
                    case NO_GUN -> model.section().id();
                    case NO_ATTACHMENT -> "attachment";
                    default -> "armor";
                };
                label(context, Text.translatable(KEY + "none." + which), textX, line1, right - mark - textX,
                        chosen ? TEXT_HI : MUTED, live);
                label(context, Text.translatable(KEY + "none.hint." + which), textX, line2, right - textX, FAINT,
                        live);
            }
            case GUN -> {
                GunEntry gun = entry.gun();
                if (gun == null) {
                    return;
                }
                int textX = row.x() + ROW_TEXT_X;
                Rect icon = LoadoutLayout.rowIcon(row, ROW_ICON_X);
                icon(context, gunIcon(gun.id()), icon);
                label(context, gunName(gun.id()), textX, line1, right - mark - textX, nameColor, live);
                Text ammo = ammo(gun);
                int ammoWidth = textRenderer.getWidth(ammo);
                text(context, ammo, right - ammoWidth, line2, MUTED);
                tag(context, typeLabel(gun.type()), textX, line2, right - ammoWidth - 6 - textX);
            }
            case ATTACHMENT -> {
                if (entry.attachment() == null) {
                    return;
                }
                Identifier id = entry.attachment().id();
                int textX = row.x() + ROW_TEXT_X;
                icon(context, attachmentIcon(id), LoadoutLayout.rowIcon(row, ROW_ICON_X));
                label(context, attachmentName(id), textX, line1, right - mark - textX, nameColor, live);
                label(context, Text.literal(id.getNamespace()), textX, line2, right - textX, FAINT, live);
            }
            case GEAR -> {
                GearItem gear = entry.gear();
                if (gear == null) {
                    return;
                }
                LoadoutPaint.checkbox(context, LoadoutLayout.gearCheck(row), chosen, hovered);
                ItemStack stack = gearIcon(gear);
                context.drawItem(stack, row.x() + GEAR_ICON_X, row.y() + ROW_ICON_Y);
                int textX = row.x() + GEAR_TEXT_X;
                label(context, stack.getName(), textX, line1, right - textX, nameColor, live);
                Text state = gear.maxCount() > 1
                        ? Text.translatable(KEY + "gear.count", model.gearCount(gear), gear.maxCount())
                        : Text.translatable(KEY + (chosen ? "gear.carried" : "gear.left"));
                text(context, state, textX, line2, chosen ? READY : FAINT);
            }
            case ARMOR -> {
                ArmorSet set = entry.armor();
                if (set == null) {
                    return;
                }
                int textX = row.x() + ARMOR_TEXT_X;
                int piecesX = LoadoutLayout.armorPiece(row, 0, PIECES.length).x();
                label(context, Text.literal(set.name()), textX, line1, piecesX - 6 - textX, nameColor, live);
                int count = (int) set.pieces().stream().filter(Optional::isPresent).count();
                label(context, Text.translatable(KEY + "pieces", count), textX, line2, piecesX - 6 - textX, FAINT,
                        live);
                for (ArmorPiece piece : PIECES) {
                    Rect at = LoadoutLayout.armorPiece(row, piece.ordinal(), PIECES.length);
                    Optional<Identifier> id = set.piece(piece);
                    if (id.isEmpty()) {
                        LoadoutPaint.socket(context, at.x() + 4, at.y() + 4, 8);
                    } else {
                        icon(context, pieceIcon(id.get()), at);
                    }
                    if (live && at.contains(mouseX, mouseY)) {
                        setTip(pieceLabel(piece), id.isEmpty() ? Text.translatable(KEY + "piece.empty")
                                : pieceName(id.get()));
                    }
                }
            }
        }
    }

    // ---- detail / 详情 ----

    private void renderGunDetail(DrawContext context) {
        Section section = model.section();
        text(context, Text.translatable(KEY + "detail." + section.id()), DETAIL_X0, HEADER_TEXT_Y, TEXT);
        LoadoutPaint.headerRule(context, DETAIL_X0, DETAIL_X1);
        if (!model.hasGuns()) {
            note(context, Text.translatable(KEY + "detail.no_guns"), DETAIL_X0, DETAIL_X1, DETAIL_WELL_Y + 24);
            return;
        }
        GunEntry gun = model.selectedGun(section);
        Optional<GunChoice> choice = model.choice(section);
        Rect well = LoadoutLayout.detailWell();
        LoadoutPaint.bigWell(context, well);
        if (gun == null || choice.isEmpty()) {
            LoadoutPaint.socket(context, well.x() + (well.w() - 16) / 2, well.y() + (well.h() - 16) / 2, 16);
            text(context, Text.translatable(KEY + "detail.none"), DETAIL_X0, DETAIL_NAME_Y, MUTED);
            label(context, Text.translatable(KEY + "detail.none.hint"), DETAIL_X0, DETAIL_AMMO_Y, detailWidth(),
                    FAINT, true);
        } else {
            ItemStack stack = gunIcon(choice.get());
            if (stack.isEmpty()) {
                LoadoutPaint.socket(context, well.x() + (well.w() - 16) / 2, well.y() + (well.h() - 16) / 2, 16);
            } else {
                MatrixStack matrices = context.getMatrices();
                matrices.push();
                matrices.translate((float) bigIconX(), (float) bigIconY(), 0.0F);
                matrices.scale(BIG_SCALE, BIG_SCALE, 1.0F);
                context.drawItem(stack, 0, 0);
                matrices.pop();
            }
            label(context, gunName(gun.id()), DETAIL_X0, DETAIL_NAME_Y, detailWidth(), TEXT_HI, true);
            Text ammo = ammo(gun);
            Text ammoLabel = Text.translatable(KEY + "detail.ammo");
            int ammoWidth = textRenderer.getWidth(ammo);
            int ammoX = DETAIL_X1 - ammoWidth;
            text(context, ammo, ammoX, DETAIL_AMMO_Y, TEXT);
            int labelWidth = textRenderer.getWidth(ammoLabel);
            text(context, ammoLabel, ammoX - 4 - labelWidth, DETAIL_AMMO_Y, FAINT);
            tag(context, typeLabel(gun.type()), DETAIL_X0, DETAIL_AMMO_Y, ammoX - 4 - labelWidth - 6 - DETAIL_X0);
        }
        Text slotsLabel = Text.translatable(KEY + "detail.attachments");
        Text slotsCount = Text.translatable(KEY + "count.of", model.attachedCount(section),
                model.usableSlotCount(section));
        int slotsCountWidth = textRenderer.getWidth(slotsCount);
        text(context, slotsCount, DETAIL_X1 - slotsCountWidth, SLOTS_LABEL_Y, FAINT);
        label(context, slotsLabel, DETAIL_X0, SLOTS_LABEL_Y, detailWidth() - slotsCountWidth - 6, MUTED, true);
        LoadoutPaint.rule(context, DETAIL_X0, DETAIL_X1, SLOTS_RULE_Y);
        for (GunSlot slot : SLOTS) {
            renderSlot(context, section, slot, gun != null);
        }
        if (gun != null) {
            GunSlot editing = model.editing();
            Text hint = editing == null ? Text.translatable(KEY + "detail.hint")
                    : Text.translatable(KEY + "detail.hint.editing", slotName(editing));
            label(context, hint, DETAIL_X0, DETAIL_HINT_Y, detailWidth(), FAINT, true);
        }
    }

    private void renderSlot(DrawContext context, Section section, GunSlot slot, boolean hasGun) {
        Rect cell = LoadoutLayout.slot(slot.ordinal());
        Rect well = LoadoutLayout.slotWell(cell);
        boolean usable = model.slotUsable(section, slot);
        boolean editing = model.editing() == slot;
        boolean hovered = cell.contains(mouseX, mouseY);
        Identifier attachment = model.attachment(section, slot);
        State cellState = editing ? State.CHOSEN : usable && hovered ? State.HOT : State.ON;
        LoadoutPaint.slotCell(context, cell, cellState);
        State wellState = !usable ? State.OFF : attachment != null || editing ? State.CHOSEN
                : hovered ? State.HOT : State.ON;
        LoadoutPaint.well(context, well, wellState);
        if (attachment != null) {
            icon(context, attachmentIcon(attachment), new Rect(well.x() + 2, well.y() + 2, 16, 16));
        }
        int color = !usable ? OFF : editing ? CYAN : hovered ? TEXT : MUTED;
        OrderedText name = fit(slotName(slot), cell.w() - 2);
        int nameWidth = textRenderer.getWidth(name);
        text(context, name, cell.x() + (cell.w() - nameWidth + 1) / 2, cell.y() + SLOT_LABEL_Y, color);
        if (hovered && hasGun) {
            Text state = attachment != null ? attachmentName(attachment)
                    : Text.translatable(KEY + (usable ? "slot.empty" : "slot.none"));
            setTip(slotName(slot), state);
        }
    }

    private void renderGearDetail(DrawContext context) {
        List<GearItem> carried = model.carriedGear();
        Text count = Text.translatable(KEY + "count.of", carried.size(), GearItem.values().length);
        int countWidth = textRenderer.getWidth(count);
        text(context, count, DETAIL_X1 - countWidth, HEADER_TEXT_Y, FAINT);
        label(context, Text.translatable(KEY + "detail.gear"), DETAIL_X0, HEADER_TEXT_Y,
                detailWidth() - countWidth - 6, TEXT, true);
        LoadoutPaint.headerRule(context, DETAIL_X0, DETAIL_X1);
        if (carried.isEmpty()) {
            note(context, Text.translatable(KEY + "detail.gear.none"), DETAIL_X0, DETAIL_X1, DETAIL_LIST_Y + 24);
            return;
        }
        for (int index = 0; index < carried.size(); index++) {
            Rect row = LoadoutLayout.carriedRow(index);
            GearItem gear = carried.get(index);
            ItemStack stack = gearIcon(gear);
            context.drawItem(stack, row.x(), row.y() + 1);
            Text name = gear.maxCount() > 1
                    ? Text.translatable(KEY + "gear.times", stack.getName(), model.gearCount(gear))
                    : stack.getName();
            label(context, name, row.x() + CARRIED_TEXT_X, row.y() + CARRIED_TEXT_Y,
                    row.w() - CARRIED_TEXT_X, TEXT, true);
        }
    }

    private void renderArmorDetail(DrawContext context) {
        text(context, Text.translatable(KEY + "detail.armor"), DETAIL_X0, HEADER_TEXT_Y, TEXT);
        LoadoutPaint.headerRule(context, DETAIL_X0, DETAIL_X1);
        if (model.armorSets().isEmpty()) {
            note(context, Text.translatable(KEY + "no_armor"), DETAIL_X0, DETAIL_X1, DETAIL_LIST_Y + 24);
            return;
        }
        ArmorSet set = model.armorSet();
        if (set == null) {
            text(context, Text.translatable(KEY + "none.armor"), DETAIL_X0, SET_NAME_Y, MUTED);
            label(context, Text.translatable(KEY + "none.hint.armor"), DETAIL_X0, SET_NAME_Y + 11, detailWidth(),
                    FAINT, true);
            return;
        }
        label(context, Text.literal(set.name()), DETAIL_X0, SET_NAME_Y, detailWidth(), TEXT_HI, true);
        LoadoutPaint.rule(context, DETAIL_X0, DETAIL_X1, SET_RULE_Y);
        for (ArmorPiece piece : PIECES) {
            Rect row = LoadoutLayout.pieceRow(piece.ordinal());
            Rect well = LoadoutLayout.pieceWell(row);
            Optional<Identifier> id = set.piece(piece);
            LoadoutPaint.well(context, well, id.isPresent() ? State.ON : State.OFF);
            int textX = row.x() + PIECE_TEXT_X;
            int width = row.w() - PIECE_TEXT_X;
            label(context, pieceLabel(piece), textX, row.y() + PIECE_LABEL_Y, width, FAINT, true);
            if (id.isPresent()) {
                icon(context, pieceIcon(id.get()), new Rect(well.x() + 2, well.y() + 2, 16, 16));
                label(context, pieceName(id.get()), textX, row.y() + PIECE_NAME_Y, width, TEXT, true);
            } else {
                text(context, Text.translatable(KEY + "piece.empty"), textX, row.y() + PIECE_NAME_Y, OFF);
            }
        }
    }

    // ---- footer / 页脚 ----

    private void renderFooter(DrawContext context) {
        boolean canSend = ClientPlayNetworking.canSend(SaveLoadoutC2SPayload.ID);
        Rect confirm = confirmRect();
        Rect cancel = cancelRect();
        State confirmState = !canSend ? State.OFF : confirm.contains(mouseX, mouseY) ? State.HOT : State.ON;
        State cancelState = cancel.contains(mouseX, mouseY) ? State.HOT : State.ON;
        button(context, confirm, Text.translatable(KEY + "confirm"), confirmState, true);
        button(context, cancel, Text.translatable(KEY + "cancel"), cancelState, false);
        Text hint = Text.translatable(KEY + (canSend ? "hint" : "offline"));
        label(context, hint, HINT_X, HINT_Y, cancel.x() - 8 - HINT_X, canSend ? FAINT : ALERT, true);
    }

    private void button(DrawContext context, Rect rect, Text label, State state, boolean primary) {
        LoadoutPaint.button(context, rect, state, primary);
        OrderedText shown = fit(label, rect.w() - 4);
        int width = textRenderer.getWidth(shown);
        text(context, shown, rect.x() + (rect.w() - width + 1) / 2, rect.y() + BUTTON_TEXT_Y,
                LoadoutPaint.buttonText(state, primary));
    }

    // ---- small pieces / 小部件 ----

    /** A 16 px stack centred in {@code well}, or a dashed socket when TACZ could not build it. 居中绘制物品，无法构建时为虚线插座。 */
    private void item(DrawContext context, ItemStack stack, Rect well) {
        icon(context, stack, new Rect(well.x() + (well.w() - 16) / 2, well.y() + (well.h() - 16) / 2, 16, 16));
    }

    private void icon(DrawContext context, ItemStack stack, Rect at) {
        if (stack.isEmpty()) {
            LoadoutPaint.socket(context, at.x(), at.y(), 16);
        } else {
            context.drawItem(stack, at.x(), at.y());
        }
    }

    /** A half-size (8 px) item for the rail strips. 左栏底部条使用的半尺寸（8 像素）物品。 */
    private void mini(DrawContext context, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate((float) x, (float) y, 0.0F);
        matrices.scale(0.5F, 0.5F, 1.0F);
        context.drawItem(stack, 0, 0);
        matrices.pop();
    }

    /** A type tag at (x, y) cut to {@code maxWidth} overall. 位于 (x, y) 的类型标签，总宽不超过 maxWidth。 */
    private void tag(DrawContext context, Text type, int x, int y, int maxWidth) {
        OrderedText shown = fit(type, maxWidth - 2 * TAG_PAD);
        int width = textRenderer.getWidth(shown);
        if (width <= 0) {
            return;
        }
        LoadoutPaint.tag(context, x, y - 1, width);
        text(context, shown, x + TAG_PAD, y, FAINT);
    }

    /** Wrapped lines centred between x0 and x1 from y. 从 y 起、在 x0 与 x1 之间居中的换行文字。 */
    private void note(DrawContext context, Text note, int x0, int x1, int y) {
        int width = x1 - x0 - 12;
        LoadoutPaint.socket(context, x0 + (x1 - x0 - 16) / 2, y - 22, 16);
        List<OrderedText> lines = textRenderer.wrapLines(note, width);
        for (int index = 0; index < lines.size(); index++) {
            OrderedText line = lines.get(index);
            int lineWidth = textRenderer.getWidth(line);
            text(context, line, x0 + (x1 - x0 - lineWidth + 1) / 2, y + index * NOTE_LINE, MUTED);
        }
    }

    // ---- tooltip / 提示框 ----

    private void setTip(Text first, Text second) {
        tip.clear();
        tip.add(first);
        tip.add(second);
    }

    private void renderTooltip(DrawContext context) {
        int width = 0;
        for (Text line : tip) {
            width = Math.max(width, textRenderer.getWidth(line));
        }
        width = Math.min(width, PANEL_W - 24);
        int height = tip.size() == 1 ? 8 : 12 + (tip.size() - 1) * 10 - 2;
        int x = Math.max(8, Math.min(PANEL_W - 8 - width, (int) Math.floor(mouseX) + 12));
        int y = Math.max(8, Math.min(PANEL_H - 8 - height, (int) Math.floor(mouseY) - 12));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(0.0F, 0.0F, TOOLTIP_Z);
        LoadoutPaint.tooltip(context, x, y, width, height, tip.size() > 1);
        for (int index = 0; index < tip.size(); index++) {
            int lineY = index == 0 ? y : y + 12 + (index - 1) * 10;
            text(context, fit(tip.get(index), width), x, lineY, index == 0 ? TEXT : MUTED);
        }
        matrices.pop();
    }

    // ---- input / 输入 ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        boolean inside = LoadoutLayout.panel().contains(x, y);
        if (button != 0) {
            return inside || super.mouseClicked(mouseX, mouseY, button);
        }
        if (confirmRect().contains(x, y)) {
            confirm();
            return true;
        }
        if (cancelRect().contains(x, y)) {
            click();
            close();
            return true;
        }
        int tab = LoadoutLayout.tabAt(x, y, SECTIONS.length);
        if (tab >= 0) {
            model.selectSection(SECTIONS[tab]);
            click();
            return true;
        }
        View view = model.view();
        if (view == View.GUNS) {
            List<String> chips = model.chips();
            List<Rect> rects = chipRects(chips);
            for (int index = 0; index < chips.size(); index++) {
                if (rects.get(index).contains(x, y)) {
                    model.setFilter(chips.get(index));
                    click();
                    return true;
                }
            }
        } else if (view == View.ATTACHMENTS && backRect().contains(x, y)) {
            model.back();
            click();
            return true;
        }
        List<Entry> entries = model.entries();
        Rect viewport = viewport();
        Rect grab = LoadoutLayout.rodHit(viewport, entries.size());
        if (grab != null && grab.contains(x, y)) {
            Rect thumb = LoadoutLayout.thumb(viewport, entries.size(), model.scroll());
            if (thumb != null && y >= thumb.y() && y < thumb.bottom()) {
                dragOffset = y - thumb.y();
            } else {
                // A press on the rod centres the thumb there. / 点在滚动条上时把滑块中心移到该处。
                dragOffset = thumb == null ? 0 : thumb.h() / 2.0;
                model.setScroll(LoadoutLayout.scrollForThumb(viewport, entries.size(), y - dragOffset));
            }
            dragging = true;
            return true;
        }
        int row = LoadoutLayout.rowAt(viewport, x, y, model.scroll(), entries.size());
        if (row >= 0) {
            model.press(entries.get(row));
            click();
            return true;
        }
        if (model.section().guns()) {
            int slot = LoadoutLayout.slotAt(x, y, SLOTS.length);
            if (slot >= 0 && model.slotUsable(model.section(), SLOTS[slot])) {
                model.editSlot(SLOTS[slot]);
                click();
                return true;
            }
        }
        return inside || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            model.setScroll(LoadoutLayout.scrollForThumb(viewport(), model.entries().size(),
                    layout.localY(mouseY) - dragOffset));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        Rect viewport = viewport();
        if (viewport.contains(layout.localX(mouseX), layout.localY(mouseY))) {
            model.setScroll(LoadoutLayout.clampScroll(viewport, model.entries().size(),
                    model.scroll() - (int) Math.round(verticalAmount * ROW_H)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** Enter confirms; Backspace leaves the attachment list. 回车确认；退格键离开配件列表。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && model.view() == View.ATTACHMENTS) {
            model.back();
            click();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Sends the loadout once and closes; nothing comes back to the screen. 发送一次配装并关闭；不会有内容回到本界面。 */
    private void confirm() {
        if (!ClientPlayNetworking.canSend(SaveLoadoutC2SPayload.ID)) {
            return;
        }
        click();
        ClientPlayNetworking.send(new SaveLoadoutC2SPayload(model.loadout()));
        close();
    }

    private void click() {
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    // ---- text / 文字 ----

    private int text(DrawContext context, Text text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
        return textRenderer.getWidth(text);
    }

    private void text(DrawContext context, OrderedText text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
    }

    /**
     * Draws {@code text} cut to {@code width}; when it was cut and the mouse is on it ({@code live}), the full text
     * becomes the tooltip. 绘制裁到 width 的文字；被截断且鼠标位于其上（live）时，完整文字成为提示。
     */
    private void label(DrawContext context, Text text, int x, int y, int width, int color, boolean live) {
        text(context, fit(text, width), x, y, color);
        if (live && textRenderer.getWidth(text) > width && mouseX >= x && mouseX < x + width && mouseY >= y - 1
                && mouseY < y + 9) {
            tip.clear();
            tip.add(text);
        }
    }

    /** Trims styled text to {@code width}, ending in an ellipsis when cut. 把带样式文字裁到 width，被截断时以省略号结尾。 */
    private OrderedText fit(Text text, int width) {
        if (width <= 0) {
            return OrderedText.EMPTY;
        }
        if (textRenderer.getWidth(text) <= width) {
            return text.asOrderedText();
        }
        int ellipsis = textRenderer.getWidth(ELLIPSIS);
        if (ellipsis > width) {
            return OrderedText.EMPTY;
        }
        StringVisitable head = textRenderer.trimToWidth(text, width - ellipsis);
        return Language.getInstance().reorder(StringVisitable.concat(head, StringVisitable.plain(ELLIPSIS)));
    }
}
