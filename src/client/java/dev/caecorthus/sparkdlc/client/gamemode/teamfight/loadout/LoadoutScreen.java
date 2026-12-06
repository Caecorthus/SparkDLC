package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Entry;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.Section;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutModel.View;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutPaint.State;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TeamFightRefitClient;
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
 * centre lists what the active tab can hold (guns with type filters, the armor sets) or, for gear, the melee weapons
 * as one radio group (none or one, owner 2026-12-05) above the tool toggles, whose counted items have a 1..max
 * stepper; the right pane details the choice (the gun with its ammunition, a read-only summary of its attachments and
 * the Refit button, the carried gear, the pieces of the armor set). Attachments are fitted on TACZ's own refit screen
 * (owner 2026-12-05): Refit hands the current loadout to {@code TeamFightRefitClient.request}, which saves it on the
 * server, and closes; the server reopens this screen when the refit screen closes. The player edits a local copy
 * ({@link LoadoutModel}) of their own loadout; Confirm (or Enter) sends one {@code SaveLoadoutC2SPayload} and closes,
 * Cancel or Esc closes without sending. The server checks the loadout again and answers in chat. Gun and attachment
 * icons come from {@code TaczGuns}, built once per gun, fitted gun or attachment and cached here; a stack TACZ cannot
 * build falls back to a dashed socket and the id's path. Armor pieces are the administrators' uploaded stacks, drawn
 * as they are (glint included) with the vanilla item tooltip. Geometry is {@link LoadoutLayout}, shapes
 * {@link LoadoutPaint}; all text uses {@code gui.sparkdlc.team_fight.loadout.*}.
 * 仅客户端。团队战配装界面（{@code /sparkdlc:loadOut}），采用团队战蓝图配色的「战术简报单」。左栏四个标签（主武器、副武器、
 * 随身装备、护甲）一眼概括整套装备；中间列出当前标签可选的内容（带类型筛选的枪械、护甲套），随身装备页则把近战武器作为一个单选组
 * （不带或一件，所有者 2026-12-05）放在工具开关之上，计数道具带 1..上限 的步进器；右侧展示所选内容的详情（枪械及其弹药、只读配件
 * 摘要与改装按钮、已携带的随身装备、护甲套的各部件）。配件在 TACZ 自己的改装界面中安装（所有者 2026-12-05）：改装按钮把当前配装
 * 交给 {@code TeamFightRefitClient.request}（由其在服务端保存）并关闭本界面；改装界面关闭后服务端会重新打开本界面。玩家编辑的是
 * 自己配装的本地副本（{@link LoadoutModel}）；确认（或回车）发送一个 {@code SaveLoadoutC2SPayload} 并关闭，取消或 Esc 关闭且不
 * 发送。服务端会再次校验配装并在聊天栏答复。枪械与配件图标来自 {@code TaczGuns}，每把枪、每种改装组合、每个配件只构建一次并缓存
 * 在本界面；TACZ 无法构建的物品堆以虚线插座和 id 路径代替。护甲部件是管理员上传的物品堆，按原样绘制（含附魔光效）并显示原版物品
 * 提示。几何见 {@link LoadoutLayout}，图形见 {@link LoadoutPaint}；所有文字使用 {@code gui.sparkdlc.team_fight.loadout.*}。
 */
public final class LoadoutScreen extends Screen {
    static final String KEY = "gui.sparkdlc.team_fight.loadout.";
    private static final String ELLIPSIS = "…";
    private static final int TOOLTIP_Z = 400;
    /** Lines after a tooltip's first wrap at this width. 提示框首行之后的各行按此宽度换行。 */
    private static final int TIP_WRAP = 180;
    private static final Section[] SECTIONS = Section.values();
    private static final GunSlot[] SLOTS = GunSlot.values();
    private static final List<GearItem> MELEE = LoadoutModel.MELEE;
    private static final List<GearItem> TOOLS = LoadoutModel.TOOLS;
    private static final ArmorPiece[] PIECES = ArmorPiece.values();

    private final LoadoutModel model;
    private LoadoutLayout layout = LoadoutLayout.of(PANEL_W, PANEL_H);
    private final Map<GunChoice, ItemStack> gunIcons = new HashMap<>();
    private final Map<Identifier, ItemStack> attachmentIcons = new HashMap<>();
    private final Map<GearItem, ItemStack> gearIcons = new EnumMap<>(GearItem.class);
    /** This frame's tooltip lines; the last hovered element wins. 本帧的提示行；以最后悬停的元素为准。 */
    private final List<Text> tip = new ArrayList<>();
    /**
     * This frame's hovered armor piece, shown with its vanilla tooltip instead of {@link #tip}; whichever was set last
     * wins. 本帧悬停的护甲部件，以原版物品提示代替 {@link #tip} 显示；以最后设置者为准。
     */
    private ItemStack tipStack = ItemStack.EMPTY;
    /** Panel-local mouse of this frame. 本帧的面板局部鼠标坐标。 */
    private double mouseX = -1;
    private double mouseY = -1;
    /** Screen mouse of this frame, for the vanilla tooltip. 本帧的屏幕鼠标坐标，供原版提示使用。 */
    private int screenMouseX;
    private int screenMouseY;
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

    /**
     * The set's own stack for {@code piece} ({@link ItemStack#EMPTY} when empty), only drawn, so not copied the way
     * {@link ArmorSet#piece} does for stacks that are handed out.
     * 该套护甲 {@code piece} 位置自己的物品堆（空位置为 {@link ItemStack#EMPTY}）；只用于绘制，因此不像发放物品的
     * {@link ArmorSet#piece} 那样复制。
     */
    private static ItemStack pieceStack(ArmorSet set, ArmorPiece piece) {
        return set.pieces().get(piece.ordinal());
    }

    private static int pieceCount(ArmorSet set) {
        return (int) set.pieces().stream().filter(stack -> !stack.isEmpty()).count();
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

    private Rect viewport() {
        return model.view() == View.GUNS ? LoadoutLayout.viewport(chipRows(chipRects(model.chips())))
                : LoadoutLayout.viewport(0);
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
        screenMouseX = mouseX;
        screenMouseY = mouseY;
        tip.clear();
        tipStack = ItemStack.EMPTY;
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
        // The vanilla item tooltip is drawn in screen space, unscaled, like any inventory's.
        // 原版物品提示在屏幕坐标中绘制、不随面板缩放，与任何物品栏一致。
        if (!tipStack.isEmpty() && client != null) {
            context.drawTooltip(textRenderer, Screen.getTooltipFromItem(client, tipStack), tipStack.getTooltipData(),
                    screenMouseX, screenMouseY);
        }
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
        label(context, Text.translatable(KEY + "tab.gear.count", carried.size(), LoadoutModel.maxCarried()), textX,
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
        List<ItemStack> pieces = new ArrayList<>(PIECES.length);
        for (ArmorPiece piece : PIECES) {
            ItemStack stack = pieceStack(set, piece);
            if (!stack.isEmpty()) {
                pieces.add(stack);
            }
        }
        // The chest piece speaks for the set when there is one. / 有胸甲时以胸甲代表整套。
        ItemStack chest = pieceStack(set, ArmorPiece.CHEST);
        ItemStack face = !chest.isEmpty() ? chest : pieces.isEmpty() ? ItemStack.EMPTY : pieces.getFirst();
        if (!face.isEmpty()) {
            item(context, face, well);
        }
        label(context, Text.literal(set.name()), textX, tab.y() + TAB_NAME_Y, width, TEXT, true);
        label(context, Text.translatable(KEY + "pieces", pieces.size()), textX, tab.y() + TAB_DETAIL_Y, width, MUTED,
                true);
        for (int index = 0; index < pieces.size(); index++) {
            mini(context, pieces.get(index), tab.x() + TAB_STRIP_X + index * MINI_PITCH, tab.y() + TAB_STRIP_Y);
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
            case GEAR -> {
                heading = Text.translatable(KEY + "list.gear");
                count = Text.translatable(KEY + "count.of", model.carriedGear().size(), LoadoutModel.maxCarried());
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
        if (view == View.GEAR) {
            renderGearPage(context);
            return;
        }
        if (view == View.GUNS) {
            renderChips(context);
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

    // ---- centre: gear page / 中间：随身装备页 ----

    /**
     * The gear page: the melee weapons as one radio group of tiles (at most one carried; clicking the carried one puts
     * it away), then the tools as toggle rows, a counted one with a 1..max stepper while carried.
     * 随身装备页：近战武器为一组单选卡片（至多携带一件；点击已携带的那件则放下），其下工具为开关行，计数道具携带时带 1..上限 的步进器。
     */
    private void renderGearPage(DrawContext context) {
        subhead(context, Text.translatable(KEY + "gear.melee"), MELEE_LABEL_Y);
        GearItem carried = model.melee();
        for (int index = 0; index < MELEE.size(); index++) {
            GearItem item = MELEE.get(index);
            Rect tile = LoadoutLayout.meleeTile(index, MELEE.size());
            boolean chosen = item == carried;
            boolean hovered = tile.contains(mouseX, mouseY);
            LoadoutPaint.meleeTile(context, tile, chosen ? State.CHOSEN : hovered ? State.HOT : State.ON);
            ItemStack stack = gearIcon(item);
            context.drawItem(stack, tile.x() + (tile.w() - 16) / 2, tile.y() + TILE_ICON_Y);
            OrderedText name = fit(stack.getName(), tile.w() - 4);
            text(context, name, tile.x() + (tile.w() - textRenderer.getWidth(name) + 1) / 2, tile.y() + TILE_NAME_Y,
                    chosen ? TEXT_HI : hovered ? TEXT : MUTED);
            if (hovered) {
                setTip(stack.getName(), Text.translatable(KEY + (chosen ? "gear.melee.drop" : "gear.melee.take")));
            }
        }
        subhead(context, Text.translatable(KEY + "gear.tools"), TOOLS_LABEL_Y);
        for (int index = 0; index < TOOLS.size(); index++) {
            renderToolRow(context, TOOLS.get(index), LoadoutLayout.toolRow(index));
        }
    }

    private void renderToolRow(DrawContext context, GearItem item, Rect row) {
        boolean carried = model.loadout().has(item);
        boolean stepper = carried && item.counted();
        Rect minus = LoadoutLayout.stepMinus(row);
        Rect plus = LoadoutLayout.stepPlus(row);
        boolean hovered = row.contains(mouseX, mouseY);
        boolean onStepper = stepper && (minus.contains(mouseX, mouseY) || plus.contains(mouseX, mouseY));
        LoadoutPaint.row(context, row, carried, hovered && !onStepper);
        LoadoutPaint.checkbox(context, LoadoutLayout.gearCheck(row), carried, hovered && !onStepper);
        ItemStack stack = gearIcon(item);
        context.drawItem(stack, row.x() + GEAR_ICON_X, row.y() + ROW_ICON_Y);
        int textX = row.x() + GEAR_TEXT_X;
        int right = row.right() - ROW_RIGHT_PAD;
        label(context, stack.getName(), textX, row.y() + ROW_LINE1_Y, right - textX, carried ? TEXT_HI : TEXT, true);
        Text state = item.counted()
                ? Text.translatable(KEY + (carried ? "gear.counted.on" : "gear.counted.off"), item.maxCount())
                : Text.translatable(KEY + (carried ? "gear.carried" : "gear.left"));
        int stateRight = stepper ? minus.x() - 4 : right;
        label(context, state, textX, row.y() + ROW_LINE2_Y, stateRight - textX, carried ? READY : FAINT, true);
        if (!stepper) {
            return;
        }
        step(context, item, minus, -1);
        step(context, item, plus, 1);
        Rect value = LoadoutLayout.stepValue(row);
        Text count = Text.literal(Integer.toString(model.gearCount(item)));
        text(context, count, value.x() + (value.w() - textRenderer.getWidth(count) + 1) / 2, value.y() + 1, TEXT_HI);
    }

    private void step(DrawContext context, GearItem item, Rect button, int delta) {
        State state = !model.canStep(item, delta) ? State.OFF
                : button.contains(mouseX, mouseY) ? State.HOT : State.ON;
        LoadoutPaint.stepButton(context, button, delta > 0, state);
    }

    /** A centre sub-heading with a rule running on to the list's right edge. 中间区域的小标题，细线延伸到列表右缘。 */
    private void subhead(DrawContext context, Text heading, int y) {
        OrderedText shown = fit(heading, listWidth() - 16);
        int width = textRenderer.getWidth(shown);
        text(context, shown, LIST_X0, y, MUTED);
        LoadoutPaint.subheadRule(context, LIST_X0 + width + SUBHEAD_GAP, LIST_X1, y);
    }

    private void renderRow(DrawContext context, Entry entry, Rect row, boolean hovered, boolean live) {
        boolean chosen = model.selected(entry);
        LoadoutPaint.row(context, row, chosen, hovered);
        int right = row.right() - ROW_RIGHT_PAD;
        int line1 = row.y() + ROW_LINE1_Y;
        int line2 = row.y() + ROW_LINE2_Y;
        int mark = chosen ? 10 : 0;
        if (chosen) {
            LoadoutPaint.check(context, right - 7, line1 + 1, CYAN);
        }
        int nameColor = chosen ? TEXT_HI : TEXT;
        switch (entry.kind()) {
            case NO_GUN, NO_ARMOR -> {
                int textX = row.x() + (entry.kind() == Kind.NO_ARMOR ? ARMOR_TEXT_X : ROW_TEXT_X);
                if (entry.kind() != Kind.NO_ARMOR) {
                    Rect icon = LoadoutLayout.rowIcon(row, ROW_ICON_X);
                    LoadoutPaint.socket(context, icon.x(), icon.y(), 16);
                }
                String which = entry.kind() == Kind.NO_GUN ? model.section().id() : "armor";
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
            case ARMOR -> {
                ArmorSet set = entry.armor();
                if (set == null) {
                    return;
                }
                int textX = row.x() + ARMOR_TEXT_X;
                int piecesX = LoadoutLayout.armorPiece(row, 0, PIECES.length).x();
                label(context, Text.literal(set.name()), textX, line1, piecesX - 6 - textX, nameColor, live);
                label(context, Text.translatable(KEY + "pieces", pieceCount(set)), textX, line2, piecesX - 6 - textX,
                        FAINT, live);
                for (ArmorPiece piece : PIECES) {
                    Rect at = LoadoutLayout.armorPiece(row, piece.ordinal(), PIECES.length);
                    ItemStack stack = pieceStack(set, piece);
                    if (stack.isEmpty()) {
                        LoadoutPaint.socket(context, at.x() + 4, at.y() + 4, 8);
                    } else {
                        context.drawItem(stack, at.x(), at.y());
                    }
                    if (live && at.contains(mouseX, mouseY)) {
                        if (stack.isEmpty()) {
                            setTip(pieceLabel(piece), Text.translatable(KEY + "piece.empty"));
                        } else {
                            setTipStack(stack);
                        }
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
        renderFitted(context, section, gun != null);
        renderRefit(context, section);
    }

    /**
     * The read-only attachment summary: one line per fitted slot (half-size icon, slot label, attachment name), or a
     * "no attachments" line. Hovering a line shows slot and attachment in full.
     * 只读配件摘要：每个已装槽位一行（半尺寸图标、槽位名、配件名），没有时显示「未安装配件」。悬停某行显示完整的槽位与配件名。
     */
    private void renderFitted(DrawContext context, Section section, boolean hasGun) {
        Text heading = Text.translatable(KEY + "detail.attachments");
        int countWidth = 0;
        if (hasGun) {
            Text count = Text.translatable(KEY + "count.of", model.attachedCount(section),
                    model.usableSlotCount(section));
            countWidth = textRenderer.getWidth(count);
            text(context, count, DETAIL_X1 - countWidth, FIT_LABEL_Y, FAINT);
        }
        label(context, heading, DETAIL_X0, FIT_LABEL_Y, detailWidth() - countWidth - 6, MUTED, true);
        LoadoutPaint.rule(context, DETAIL_X0, DETAIL_X1, FIT_RULE_Y);
        List<GunSlot> fitted = hasGun ? model.fittedSlots(section) : List.of();
        if (fitted.isEmpty()) {
            label(context, Text.translatable(KEY + "detail.fitted.none"), DETAIL_X0, FIT_Y + 1, detailWidth(), FAINT,
                    true);
            return;
        }
        // One label column for every line, as wide as the longest label shown, capped.
        // 所有行共用一列槽位名，宽度取所显示的最长名称，并设上限。
        int column = 0;
        for (GunSlot slot : fitted) {
            column = Math.max(column, textRenderer.getWidth(slotName(slot)));
        }
        column = Math.min(column, FIT_LABEL_MAX);
        for (int index = 0; index < fitted.size(); index++) {
            GunSlot slot = fitted.get(index);
            Identifier id = model.attachment(section, slot);
            if (id == null) {
                continue;
            }
            Rect line = LoadoutLayout.fitLine(index);
            ItemStack stack = attachmentIcon(id);
            if (stack.isEmpty()) {
                LoadoutPaint.socket(context, line.x(), line.y() + 1, 8);
            } else {
                mini(context, stack, line.x(), line.y() + 1);
            }
            int labelX = line.x() + FIT_TEXT_X;
            text(context, fit(slotName(slot), column), labelX, line.y() + 1, FAINT);
            int nameX = labelX + column + 4;
            text(context, fit(attachmentName(id), line.right() - nameX), nameX, line.y() + 1, TEXT);
            if (line.contains(mouseX, mouseY)) {
                setTip(slotName(slot), attachmentName(id));
            }
        }
    }

    /**
     * Why the Refit button of {@code section} cannot be used, or null when it can: no gun in that slot, or the
     * refit round trip is unavailable ({@code TeamFightRefitClient.canRefit}).
     * {@code section} 的改装按钮不可用的原因，可用时为 null：该槽位没有枪，或改装往返不可用（{@code TeamFightRefitClient.canRefit}）。
     */
    private @Nullable Text refitBlocker(Section section) {
        if (model.choice(section).isEmpty()) {
            return Text.translatable(KEY + "refit.no_gun");
        }
        if (!TeamFightRefitClient.canRefit()) {
            return Text.translatable(KEY + "refit.unavailable");
        }
        return null;
    }

    private void renderRefit(DrawContext context, Section section) {
        Rect refit = LoadoutLayout.refit();
        Text blocker = refitBlocker(section);
        boolean hovered = refit.contains(mouseX, mouseY);
        State state = blocker != null ? State.OFF : hovered ? State.HOT : State.ON;
        LoadoutPaint.refitButton(context, refit, state);
        // Wrench (7 px) and a 4 px gap, centred with the label. / 扳手（7 像素）加 4 像素间距，与文字一起居中。
        OrderedText shown = fit(Text.translatable(KEY + "refit"), refit.w() - 24);
        int total = 11 + textRenderer.getWidth(shown);
        int x = refit.x() + (refit.w() - total + 1) / 2;
        boolean off = state == State.OFF;
        LoadoutPaint.wrench(context, x, refit.y() + (refit.h() - 7) / 2, off ? OFF : CYAN);
        text(context, shown, x + 11, refit.y() + (refit.h() - 7) / 2, off ? OFF : TEXT_HI);
        Text hint = blocker != null ? blocker : Text.translatable(KEY + "refit.hint");
        label(context, hint, DETAIL_X0, REFIT_HINT_Y, detailWidth(), blocker != null ? WARN : FAINT, true);
        if (hovered) {
            setTip(Text.translatable(KEY + "refit"), blocker != null ? blocker : Text.translatable(KEY + "refit.tip"));
        }
    }

    private void renderGearDetail(DrawContext context) {
        List<GearItem> carried = model.carriedGear();
        Text count = Text.translatable(KEY + "count.of", carried.size(), LoadoutModel.maxCarried());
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
            Text name = gear.counted()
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
            ItemStack stack = pieceStack(set, piece);
            boolean hovered = row.contains(mouseX, mouseY);
            LoadoutPaint.well(context, well, stack.isEmpty() ? State.OFF : hovered ? State.HOT : State.ON);
            int textX = row.x() + PIECE_TEXT_X;
            int width = row.w() - PIECE_TEXT_X;
            text(context, fit(pieceLabel(piece), width), textX, row.y() + PIECE_LABEL_Y, FAINT);
            if (stack.isEmpty()) {
                text(context, Text.translatable(KEY + "piece.empty"), textX, row.y() + PIECE_NAME_Y, OFF);
                continue;
            }
            context.drawItem(stack, well.x() + 2, well.y() + 2);
            text(context, fit(stack.getName(), width), textX, row.y() + PIECE_NAME_Y, hovered ? TEXT_HI : TEXT);
            if (hovered) {
                setTipStack(stack);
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
        tipStack = ItemStack.EMPTY;
    }

    private void setTipStack(ItemStack stack) {
        tip.clear();
        tipStack = stack;
    }

    /**
     * The blueprint tooltip: the first line cut to the panel, every further line wrapped at {@link #TIP_WRAP}.
     * 蓝图风提示框：首行裁到面板宽度，其余各行按 {@link #TIP_WRAP} 换行。
     */
    private void renderTooltip(DrawContext context) {
        List<OrderedText> lines = new ArrayList<>();
        lines.add(fit(tip.getFirst(), PANEL_W - 24));
        for (int index = 1; index < tip.size(); index++) {
            lines.addAll(textRenderer.wrapLines(tip.get(index), TIP_WRAP));
        }
        int width = 0;
        for (OrderedText line : lines) {
            width = Math.max(width, textRenderer.getWidth(line));
        }
        int height = lines.size() == 1 ? 8 : 12 + (lines.size() - 1) * 10 - 2;
        int x = Math.max(8, Math.min(PANEL_W - 8 - width, (int) Math.floor(mouseX) + 12));
        int y = Math.max(8, Math.min(PANEL_H - 8 - height, (int) Math.floor(mouseY) - 12));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(0.0F, 0.0F, TOOLTIP_Z);
        LoadoutPaint.tooltip(context, x, y, width, height, lines.size() > 1);
        for (int index = 0; index < lines.size(); index++) {
            int lineY = index == 0 ? y : y + 12 + (index - 1) * 10;
            text(context, lines.get(index), x, lineY, index == 0 ? TEXT : MUTED);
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
        if (view == View.GEAR) {
            return gearClicked(x, y) || inside || super.mouseClicked(mouseX, mouseY, button);
        }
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
            // A disabled Refit button swallows the click; its hint says why. / 不可用的改装按钮吞掉点击，其提示说明原因。
            if (model.hasGuns() && LoadoutLayout.refit().contains(x, y)) {
                if (refitBlocker(model.section()) == null) {
                    refit();
                }
                return true;
            }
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
        return inside || super.mouseClicked(mouseX, mouseY, button);
    }

    /** A click on the gear page: a stepper first, then a tool row, then a melee tile. 随身装备页上的点击：先步进器，再工具行，再近战卡片。 */
    private boolean gearClicked(double x, double y) {
        int tool = LoadoutLayout.toolRowAt(x, y, TOOLS.size());
        if (tool >= 0) {
            GearItem item = TOOLS.get(tool);
            Rect row = LoadoutLayout.toolRow(tool);
            if (item.counted() && model.loadout().has(item)) {
                int delta = LoadoutLayout.stepMinus(row).contains(x, y) ? -1
                        : LoadoutLayout.stepPlus(row).contains(x, y) ? 1 : 0;
                if (delta != 0) {
                    if (model.canStep(item, delta)) {
                        model.stepGear(item, delta);
                        click();
                    }
                    return true;
                }
            }
            model.pressGear(item);
            click();
            return true;
        }
        int melee = LoadoutLayout.meleeTileAt(x, y, MELEE.size());
        if (melee >= 0) {
            model.pressGear(MELEE.get(melee));
            click();
            return true;
        }
        return false;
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
        if (model.view() != View.GEAR && viewport.contains(layout.localX(mouseX), layout.localY(mouseY))) {
            model.setScroll(LoadoutLayout.clampScroll(viewport, model.entries().size(),
                    model.scroll() - (int) Math.round(verticalAmount * ROW_H)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** Enter confirms; Esc (vanilla) cancels. 回车确认；Esc（原版行为）取消。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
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

    /**
     * Hands the loadout as it stands to the refit round trip and closes without a save of its own: the server stores
     * it, opens TACZ's refit screen on that gun and reopens this screen with the result when the refit screen closes.
     * 把当前配装交给改装往返流程并关闭，自身不再保存：服务端保存它、在该枪上打开 TACZ 改装界面，并在改装界面关闭后带着结果重新打开本界面。
     */
    private void refit() {
        click();
        TeamFightRefitClient.request(model.loadout(), model.section() == Section.SECONDARY);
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
            tipStack = ItemStack.EMPTY;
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
