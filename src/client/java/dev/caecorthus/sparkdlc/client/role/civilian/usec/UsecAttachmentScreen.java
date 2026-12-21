package dev.caecorthus.sparkdlc.client.role.civilian.usec;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.BoltStatus;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Button;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Card;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Part;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.PartKind;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Room;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Row;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentPaint.ButtonState;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoItem;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAttachmentRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecMagazineContents;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecMagazineItem;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleItem;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleState;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecSuppressorItem;
import dev.caecorthus.sparkdlc.role.civilian.usec.net.UsecAttachmentC2SPacket;
import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentLayout.*;

/**
 * The AXMC travel case. A plain screen over the inventory, reading the rifle and parts from the client on each
 * refresh. Each press sends one server-validated action. Wait for an inventory change or a short timeout before
 * accepting another, so a double click cannot swap twice. Cursor loading remains a separate inventory action.
 * AXMC 枪盒。覆盖在背包上的普通界面，每次刷新从客户端读取步枪与零件。每次点击只发送一个由服务端验证的动作，
 * 等背包更新或短暂超时才接受下一次点击，防止双击换两次。光标装填仍由背包单独处理。
 */
public final class UsecAttachmentScreen extends Screen implements LimitedInventoryArmorSlots.DrawsInventoryBelow {
    static final String KEY = "gui.sparkdlc.usec_attachment.";
    /** Ticks the buttons wait for the server's answer before re-enabling. 按钮等待服务端回应的刻数，超时后重新启用。 */
    static final int PENDING_TICKS = 10;
    private static final String ELLIPSIS = "…";

    private final @Nullable Screen parent;
    private final int rifleSlot;
    private UsecAttachmentLayout layout = UsecAttachmentLayout.of(PANEL_W, PANEL_H);
    private View view = View.EMPTY;
    private @Nullable View pendingFrom;
    private int pendingTicks;
    private int scroll;
    private final Map<UsecAmmoType, ItemStack> chamberIcons = new EnumMap<>(UsecAmmoType.class);
    private @Nullable ItemStack magazineIcon;
    private @Nullable ItemStack suppressorIcon;

    /**
     * One frame's inputs: the rifle and its name, the normalised parts with their live stacks, and the room
     * approximation. 一帧的输入：步枪及其名称、规范化后的零件及其实时物品堆、空位近似。
     */
    private record View(UsecRifleState rifle, Text rifleName, List<Part> parts, List<ItemStack> stacks, Room room) {
        static final View EMPTY = new View(UsecRifleState.EMPTY, Text.empty(), List.of(), List.of(), Room.NONE);

        /** Pending-latch identity: state only, never stack instances. 等待锁的比较依据：只比较状态，不比较物品堆实例。 */
        boolean sameState(@Nullable View other) {
            return other != null && rifle.equals(other.rifle) && parts.equals(other.parts) && room.equals(other.room);
        }
    }

    public UsecAttachmentScreen(@Nullable Screen parent, int rifleSlot) {
        super(Text.translatable(KEY + "screen"));
        this.parent = parent;
        this.rifleSlot = rifleSlot;
    }

    public int rifleSlot() {
        return rifleSlot;
    }

    @Override
    protected void init() {
        layout = UsecAttachmentLayout.of(width, height);
        refresh();
        scroll = clampScroll(scroll, view.parts().size());
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---- lifecycle / 生命周期 ----

    @Override
    public void tick() {
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null) {
            return;
        }
        // Same rule as Wathe's LimitedHandledScreen.tick: close outright during a fade or once dead.
        // 与 Wathe 的 LimitedHandledScreen.tick 相同：淡入淡出期间或死亡后直接关闭。
        if (GameWorldComponent.KEY.get(player.getWorld()).getFade() > 0 || !player.isAlive() || player.isRemoved()) {
            player.closeHandledScreen();
            return;
        }
        if (!(player.getInventory().getStack(rifleSlot).getItem() instanceof UsecRifleItem)) {
            close();
            return;
        }
        refresh();
        if (pendingTicks > 0) {
            pendingTicks = pendingFrom != null && !view.sameState(pendingFrom) ? 0 : pendingTicks - 1;
        }
        scroll = clampScroll(scroll, view.parts().size());
    }

    /** Returns to the parent inventory screen (Esc, inventory key). 返回父背包界面。 */
    @Override
    public void close() {
        if (client != null) {
            client.setScreen(parent);
        }
    }

    private void refresh() {
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null) {
            view = View.EMPTY;
            return;
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack rifle = inventory.getStack(rifleSlot);
        List<Part> raw = new ArrayList<>();
        for (int slot = 0; slot <= UsecAttachmentRules.OFFHAND_SLOT; slot++) {
            if (!UsecAttachmentRules.isActionSlot(slot)) {
                continue;
            }
            ItemStack stack = inventory.getStack(slot);
            if (stack.getItem() instanceof UsecMagazineItem) {
                raw.add(Part.magazine(slot, UsecMagazineItem.contents(stack)));
            } else if (stack.getItem() instanceof UsecAmmoItem ammo) {
                raw.add(Part.rounds(slot, ammo.ammoType(), stack.getCount()));
            } else if (stack.getItem() instanceof UsecSuppressorItem) {
                raw.add(Part.suppressor(slot));
            }
        }
        List<Part> parts = UsecAttachmentModel.collect(raw, rifleSlot);
        List<ItemStack> stacks = new ArrayList<>(parts.size());
        for (Part part : parts) {
            stacks.add(inventory.getStack(part.slot()));
        }
        view = new View(UsecRifleState.read(rifle), rifle.getName(), parts, List.copyOf(stacks), room(inventory));
    }

    /**
     * Room prediction through the server's own shown-slot rule ({@link UsecAttachmentRules#releaseSlot}, A7): an empty
     * shown slot or empty offhand, and per round type a shown stack with room.
     * 通过服务端同一显示栏位规则（{@link UsecAttachmentRules#releaseSlot}，A7）预测空位：空的显示栏位或空的副手，以及每种弹种
     * 是否有尚有空余的显示中物品堆。
     */
    private static Room room(PlayerInventory inventory) {
        boolean freeSlot = UsecAttachmentRules.releaseSlot(slot -> false,
                slot -> inventory.getStack(slot).isEmpty()) != UsecAttachmentRules.NO_ROOM;
        Set<UsecAmmoType> roundRoom = EnumSet.noneOf(UsecAmmoType.class);
        for (UsecAmmoType type : UsecAmmoType.values()) {
            if (UsecAttachmentRules.releaseSlot(slot -> {
                ItemStack stack = inventory.getStack(slot);
                return stack.getItem() instanceof UsecAmmoItem ammo && ammo.ammoType() == type
                        && stack.getCount() < stack.getMaxCount();
            }, slot -> false) != UsecAttachmentRules.NO_ROOM) {
                roundRoom.add(type);
            }
        }
        return new Room(freeSlot, roundRoom);
    }

    // ---- input / 输入 ----

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (client != null && client.options.inventoryKey.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        boolean inside = PANEL.contains(x, y);
        if (button != 0) {
            return inside || super.mouseClicked(mouseX, mouseY, button);
        }
        for (Card card : Card.values()) {
            Rect area = station(card);
            if (area.contains(x, y)) {
                Button target = hit(area, cardButtons(card), x, y);
                if (target != null) {
                    press(target);
                }
                return true;
            }
        }
        if (TRAY.contains(x, y)) {
            int index = rowAt(y, scroll);
            if (index < view.parts().size()) {
                Button target = hit(row(index, scroll), rows().get(index).buttons(), x, y);
                if (target != null) {
                    press(target);
                }
            }
            return true;
        }
        return inside || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (TRAY.contains(layout.localX(mouseX), layout.localY(mouseY))) {
            scroll = clampScroll(scroll - (int) Math.signum(verticalAmount), view.parts().size());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** Sends one action for the server to validate, then latches until the inventory answers. 发送一个动作并等待回应。 */
    private void press(Button button) {
        if (!button.enabled() || pendingTicks > 0 || !ClientPlayNetworking.canSend(UsecAttachmentC2SPacket.ID)) {
            return;
        }
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
        ClientPlayNetworking.send(new UsecAttachmentC2SPacket(button.action(), button.primarySlot(),
                button.itemSlot()));
        pendingFrom = view;
        pendingTicks = PENDING_TICKS;
    }

    // ---- model / 模型 ----

    /** The rifle cooldown from the shared classifier. 共用分类器给出的步枪冷却。 */
    private UsecCooldowns.Status cooldown() {
        return client == null || client.player == null ? UsecCooldowns.Status.NONE
                : UsecBoltWatchClient.status(client.player);
    }

    private List<Button> cardButtons(Card card) {
        return UsecAttachmentModel.cardButtons(card, view.rifle(), rifleSlot, view.parts(), view.room());
    }

    private List<Row> rows() {
        return UsecAttachmentModel.rows(view.rifle(), rifleSlot, view.parts(), view.room());
    }

    // ---- render / 绘制 ----

    /**
     * The parent inventory stays visible behind the case: it is drawn with an off-screen mouse (no
     * hover or tooltip), the depth buffer is cleared so its item icons never show through, and the scrim goes on top.
     * Without a parent the in-game dim stands in. Vanilla {@code Screen.render} calls this once.
     * 父背包保留在枪盒后方：以屏幕外的鼠标位置绘制（无悬停与提示框），清空深度缓冲使其物品图标不会透出，再盖上
     * 遮罩。没有父界面时改用游戏内暗化。原版 {@code Screen.render} 只调用一次。
     */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (parent != null) {
            parent.render(context, -1, -1, delta);
            context.draw();
            RenderSystem.clear(GlConst.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        } else {
            renderInGameBackground(context);
        }
        UsecAttachmentPaint.scrim(context, width, height);
    }

    /**
     * The parent inventory drawn under the case ({@link #renderBackground}), so the HUD leaves the body figure to it.
     * 画在枪盒下方的父背包（{@link #renderBackground}），因此 HUD 把身体示意图交给它绘制。
     */
    @Override
    public @Nullable Screen inventoryBelow() {
        return parent;
    }

    /** The parent re-lays out with this screen, so returning to it needs no extra step. 父界面随本界面重新布局。 */
    @Override
    public void resize(MinecraftClient client, int width, int height) {
        if (parent != null) {
            parent.resize(client, width, height);
        }
        super.resize(client, width, height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(layout.originX(), layout.originY(), 0.0F);
        matrices.scale((float) layout.scale(), (float) layout.scale(), 1.0F);
        UsecAttachmentPaint.shadow(context);
        UsecAttachmentRifleArt.draw(context, view.rifle());
        renderHeader(context);
        ItemStack tooltip = ItemStack.EMPTY;
        for (Card card : Card.values()) {
            Rect area = station(card);
            renderStation(context, card, area, x, y);
            if (icon(area).contains(x, y)) {
                tooltip = stationStack(card);
            }
        }
        List<Row> rows = rows();
        int end = Math.min(scroll + VISIBLE_ROWS, rows.size());
        renderTray(context, end);
        for (int i = scroll; i < end; i++) {
            Rect area = row(i, scroll);
            renderRow(context, area, rows.get(i), x, y);
            if (icon(area).contains(x, y)) {
                tooltip = view.stacks().get(i);
            }
        }
        matrices.pop();
        if (!tooltip.isEmpty()) {
            context.drawItemTooltip(textRenderer, tooltip, mouseX, mouseY);
        }
    }

    private void renderHeader(DrawContext context) {
        text(context, fit(view.rifleName(), 108), 17, 11, UsecAttachmentPaint.TEXT);
        UsecCooldowns.Status cooldown = cooldown();
        BoltStatus status = UsecAttachmentModel.boltStatus(view.rifle(), cooldown,
                pendingTicks > 0 ? PENDING_TICKS - pendingTicks : UsecAttachmentModel.NO_PENDING_ACTION);
        int color = UsecAttachmentPaint.statusColor(status);
        int right = PANEL_W - 16;
        if (status == BoltStatus.BOLTING || status == BoltStatus.LOCKED) {
            int remaining = cooldown.remaining();
            int tenths = UsecAttachmentModel.tenthsCeil(remaining);
            Text seconds = status == BoltStatus.BOLTING
                    ? Text.translatable(KEY + "status.tenths", tenths / 10, tenths % 10)
                    : Text.translatable(KEY + "status.seconds", UsecAttachmentModel.secondsCeil(remaining));
            right -= textRenderer.getWidth(seconds);
            text(context, seconds, right, 13, color);
            right -= 70;
            UsecAttachmentPaint.gauge(context, right,
                    UsecAttachmentModel.progress(remaining, UsecAttachmentModel.gaugeTotal(cooldown)), color);
            right -= 6;
        }
        Text label = Text.translatable(KEY + "status." + status.name().toLowerCase(Locale.ROOT));
        int start = right - textRenderer.getWidth(label);
        UsecAttachmentPaint.lamp(context, start - 10, color);
        text(context, label, start, 13, color);
    }

    private void renderStation(DrawContext context, Card card, Rect area, double x, double y) {
        UsecRifleState rifle = view.rifle();
        boolean hovered = area.contains(x, y);
        UsecAttachmentPaint.stationPlate(context, area, hovered);
        if (hovered) {
            UsecAttachmentPaint.highlight(context, UsecAttachmentRifleArt.location(card, rifle.suppressor()));
        }
        boolean occupied = switch (card) {
            case CHAMBER -> rifle.chamber() != null;
            case MAGAZINE -> rifle.hasMagazine();
            case MUZZLE -> rifle.suppressor();
        };
        Rect well = icon(area);
        if (!occupied && card != Card.MAGAZINE) {
            well = new Rect(well.x(), well.y() + 11, well.w(), well.h());
        }
        UsecAttachmentPaint.iconWell(context, well, card, rifle.chamber(), occupied);
        int left = area.x() + 30;
        int top = well.y() + 2;
        text(context, Text.translatable(card.labelKey()), left, top, UsecAttachmentPaint.MUTED);
        switch (card) {
            case CHAMBER -> {
                UsecAmmoType type = rifle.chamber();
                if (type == null) {
                    text(context, Text.translatable(KEY + "chamber.empty"), left, top + 10, UsecAttachmentPaint.TEXT);
                } else {
                    text(context, Text.translatable(type.labelKey()), left, top + 10,
                            UsecAttachmentPaint.ammoColor(type));
                }
            }
            case MAGAZINE -> {
                if (rifle.magazine() == null) {
                    text(context, Text.translatable(KEY + "magazine.none"), left, top + 10, UsecAttachmentPaint.TEXT);
                } else {
                    text(context, count(rifle.magazine()), left, top + 10, UsecAttachmentPaint.TEXT);
                    renderOrder(context, rifle.magazine(), area.right() - 119, top + 3);
                }
            }
            case MUZZLE -> text(context, Text.translatable(KEY + (occupied ? "muzzle.fitted" : "muzzle.none")),
                    left, top + 10, UsecAttachmentPaint.TEXT);
        }
        renderButtons(context, area, cardButtons(card), x, y);
    }

    /** Reconstruct fitted stacks only for their tooltips. / 仅在显示提示框时还原已装配件的物品堆。 */
    private ItemStack stationStack(Card card) {
        UsecRifleState rifle = view.rifle();
        return switch (card) {
            case CHAMBER -> rifle.chamber() == null ? ItemStack.EMPTY
                    : chamberIcons.computeIfAbsent(rifle.chamber(), type -> new ItemStack(type.item()));
            case MAGAZINE -> {
                if (rifle.magazine() == null) {
                    yield ItemStack.EMPTY;
                }
                if (magazineIcon == null) {
                    magazineIcon = new ItemStack(SparkDlcItems.usecMagazine());
                }
                if (!UsecMagazineItem.contents(magazineIcon).equals(rifle.magazine())) {
                    UsecMagazineItem.setContents(magazineIcon, rifle.magazine());
                }
                yield magazineIcon;
            }
            case MUZZLE -> {
                if (!rifle.suppressor()) {
                    yield ItemStack.EMPTY;
                }
                if (suppressorIcon == null) {
                    suppressorIcon = new ItemStack(SparkDlcItems.usecSuppressor());
                }
                yield suppressorIcon;
            }
        };
    }

    private void renderTray(DrawContext context, int end) {
        int size = view.parts().size();
        text(context, Text.translatable(KEY + "parts"), 31, 147, UsecAttachmentPaint.GOLD);
        if (pendingTicks > 0) {
            text(context, Text.translatable(KEY + "status.waiting"), 94, 147, UsecAttachmentPaint.GOLD);
        } else if (view.rifle().hasMagazine() || size > 0 && view.parts().getFirst().kind() == PartKind.MAGAZINE) {
            text(context, Text.translatable(KEY + "notes.order"), 94, 147, UsecAttachmentPaint.MUTED);
        }
        if (size > VISIBLE_ROWS) {
            Text range = Text.translatable(KEY + "parts.count", scroll + 1, end, size);
            text(context, range, TRAY.right() - textRenderer.getWidth(range), 147, UsecAttachmentPaint.MUTED);
            UsecAttachmentPaint.scrollbar(context, thumb(scroll, size));
        }
        if (size == 0) {
            for (Card card : Card.values()) {
                Rect well = new Rect(PANEL_W / 2 - 11 + (card.ordinal() - 1) * 28, TRAY.y() + 12, 22, 20);
                UsecAttachmentPaint.iconWell(context, well, card, null, false);
            }
            Text empty = Text.translatable(KEY + "parts.empty");
            text(context, empty, (PANEL_W - textRenderer.getWidth(empty)) / 2, TRAY.y() + TRAY.h() / 2 + 5,
                    UsecAttachmentPaint.MUTED);
        }
    }

    private void renderRow(DrawContext context, Rect area, Row row, double x, double y) {
        UsecAttachmentPaint.trayRow(context, area, area.contains(x, y));
        Part part = row.part();
        int left = area.x() + 30;
        int top = area.y() + 7;
        switch (part.kind()) {
            case MAGAZINE -> {
                UsecAttachmentPaint.iconWell(context, icon(area), Card.MAGAZINE, null, true);
                UsecMagazineContents contents = part.contents() == null ? UsecMagazineContents.EMPTY : part.contents();
                text(context, Text.translatable(KEY + "row.magazine"), left, top, UsecAttachmentPaint.TEXT);
                text(context, count(contents), left + 24, top, UsecAttachmentPaint.MUTED);
                renderOrder(context, contents, left + 58, top - 1);
            }
            case ROUNDS -> {
                UsecAmmoType type = part.ammo();
                if (type != null) {
                    UsecAttachmentPaint.iconWell(context, icon(area), Card.CHAMBER, type, true);
                    text(context, Text.translatable(type.labelKey()), left, top, UsecAttachmentPaint.ammoColor(type));
                    text(context, Text.translatable(KEY + "count.items", part.count()), left + 24, top,
                            UsecAttachmentPaint.TEXT);
                    text(context, Text.translatable(KEY + "content." + type.id()), left + 58, top,
                            UsecAttachmentPaint.MUTED);
                }
            }
            case SUPPRESSOR -> {
                UsecAttachmentPaint.iconWell(context, icon(area), Card.MUZZLE, null, true);
                text(context, Text.translatable(KEY + "row.suppressor"), left, top, UsecAttachmentPaint.TEXT);
                text(context, Text.translatable(KEY + "content.suppressor"), left + 74, top, UsecAttachmentPaint.MUTED);
            }
        }
        renderButtons(context, area, row.buttons(), x, y);
    }

    private static Text count(UsecMagazineContents magazine) {
        return Text.translatable(KEY + "count.magazine", magazine.size(), UsecRules.MAGAZINE_CAPACITY);
    }

    /** The first pocket is the top of the stack, even for mixed loads. / 混装时也一样，最左格是弹匣最上面的一发。 */
    private void renderOrder(DrawContext context, UsecMagazineContents magazine, int start, int y) {
        List<UsecAmmoType> order = magazine.firingOrder();
        UsecAttachmentPaint.orderArrow(context, start - 12, y);
        for (int i = 0; i < UsecRules.MAGAZINE_CAPACITY; i++) {
            int x = start + i * PITCH;
            UsecAmmoType type = i < order.size() ? order.get(i) : null;
            UsecAttachmentPaint.pocket(context, x, y, type);
            if (type != null) {
                Text label = Text.translatable(type.labelKey());
                text(context, label, x + (21 - textRenderer.getWidth(label) + 1) / 2, y,
                        UsecAttachmentPaint.ammoColor(type));
            }
        }
    }

    private void renderButtons(DrawContext context, Rect area, List<Button> buttons, double x, double y) {
        for (Button action : buttons) {
            Rect rect = button(area, action.label());
            ButtonState state = !action.enabled() || pendingTicks > 0 ? ButtonState.OFF
                    : rect.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
            int color = UsecAttachmentPaint.buttonFace(context, rect, action.label(), state);
            Text label = Text.translatable(action.label().key());
            text(context, label, rect.x() + (rect.w() - textRenderer.getWidth(label) + 1) / 2, rect.y() + 5, color);
        }
    }

    private void text(DrawContext context, Text text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
    }

    private void text(DrawContext context, OrderedText text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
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
