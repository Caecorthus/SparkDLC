package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.net.SaveVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * The goods editor of one vending machine, for creative-mode operators. Left: one page of fifteen slots in the
 * machine's three-by-five layout (page 1 is the window), one slot selected, and the page arrows (the mouse wheel over
 * the grid turns pages too). There is always one blank page after the last page with goods, so a map maker can keep
 * adding; it disappears again when left empty. Gaps stay gaps. Right: the selected slot's count, currency, price and Clear, and below them the
 * player's own inventory; clicking a stack there copies it (count and components) into the selected slot and the
 * player keeps it. A slot keeps its currency and price while it is empty, so they can be set before the goods.
 * Right-clicking a slot clears it. Done sends the goods page by page (a client payload is limited to 32 KiB); Cancel
 * and Esc drop the changes. The server checks the editor's rights, reach and values again on save.
 * <p>
 * 一台售货机的货品编辑界面，供创造模式管理员使用。左侧：按售货机三列五层排列的一页十五个货位（第 1 页即橱窗），同一时间选中
 * 一个，下方是翻页箭头（在网格上滚动鼠标滚轮也能翻页）。最后一页有货的页之后总有一页空白页，便于地图作者继续添加；留空时它会
 * 再次消失。中间的空位保持为空。右侧：选中货位
 * 的数量、货币、价格与清空按钮，其下是玩家自己的物品栏；点击其中的物品会把它（含数量与组件）复制到选中的货位，玩家的物品保留
 * 不动。货位为空时仍保留货币与价格，因此可以先定价再放货。右键货位将其清空。完成会逐页发送货品（客户端数据包限制在 32 KiB）；取消与 Esc 放弃修改。
 * 保存时服务端会再次校验编辑权限、距离与数值。
 */
public final class VendingEditorScreen extends Screen {
    private static final String KEY = VendingGui.KEY + "editor.";
    private static final int CELL_WIDTH = 56;
    private static final int CELL_HEIGHT = 30;
    private static final int WELL = 20;
    private static final int GRID_WIDTH = CELL_WIDTH * VendingOffer.COLUMNS;
    private static final int GRID_HEIGHT = CELL_HEIGHT * VendingOffer.ROWS;
    private static final int INV_SLOT = 18;
    private static final int SIDE_WIDTH = INV_SLOT * PlayerInventory.getHotbarSize();
    private static final int GAP = 10;
    private static final int PANEL_WIDTH = 8 + GRID_WIDTH + GAP + SIDE_WIDTH + 8;
    private static final int CONTENT_TOP = 20;
    private static final int PANEL_HEIGHT = CONTENT_TOP + 220;
    /** Count step while Shift is held. / 按住 Shift 时的数量步长。 */
    private static final int SHIFT_STEP = 10;

    private static final int MAX_PAGES = VendingOffer.MAX_OFFERS / VendingOffer.PAGE_SIZE;
    /** Digits of the largest price. / 最高价格的位数。 */
    private static final int PRICE_DIGITS = Integer.toString(VendingOffer.MAX_PRICE).length();

    private final BlockPos pos;
    /** Every slot being edited, absolute index; slots past the end are empty. / 正在编辑的全部货位，按绝对序号；末尾之后的货位为空。 */
    private final List<VendingOffer> offers;
    private int page;
    /** Absolute slot, always on the shown page. / 绝对货位号，总在当前页上。 */
    private int selected;
    /** Set while the price field is filled from the selected slot, so it does not write back. / 用选中货位填充价格输入框期间置位，避免回写。 */
    private boolean syncingPrice;

    private ButtonWidget minusButton;
    private ButtonWidget plusButton;
    private ButtonWidget clearButton;
    private ButtonWidget currencyButton;
    private ButtonWidget doneButton;
    private ButtonWidget previousButton;
    private ButtonWidget nextButton;
    private TextFieldWidget priceField;

    public VendingEditorScreen(VendingMachineViewS2CPacket payload) {
        super(Text.translatable(KEY + "title"));
        this.pos = payload.pos();
        this.offers = new ArrayList<>(payload.offers());
    }

    private int left() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int top() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    private int sideLeft() {
        return left() + 8 + GRID_WIDTH + GAP;
    }

    private int contentTop() {
        return top() + CONTENT_TOP;
    }

    private int inventoryTop() {
        return contentTop() + 100;
    }

    @Override
    protected void init() {
        int side = sideLeft();
        int y = contentTop();
        Tooltip stepTooltip = Tooltip.of(Text.translatable(KEY + "count_hint", SHIFT_STEP));
        minusButton = addDrawableChild(ButtonWidget.builder(Text.literal("-"), button -> changeCount(-1))
                .dimensions(side + 42, y + 14, 20, 20).tooltip(stepTooltip).build());
        plusButton = addDrawableChild(ButtonWidget.builder(Text.literal("+"), button -> changeCount(1))
                .dimensions(side + 82, y + 14, 20, 20).tooltip(stepTooltip).build());
        clearButton = addDrawableChild(ButtonWidget.builder(Text.translatable(KEY + "clear"), button -> clear(selected))
                .dimensions(side + 108, y + 14, SIDE_WIDTH - 108, 20).build());
        currencyButton = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> cycleCurrency())
                .dimensions(side, y + 38, SIDE_WIDTH, 20).build());
        priceField = new TextFieldWidget(textRenderer, side + 42, y + 62, SIDE_WIDTH - 42, 20,
                Text.translatable(KEY + "price"));
        // One character more than the largest price has digits. The field shows "0" for an unset price, and a text
        // field refuses input past its length; with exactly as many characters as digits that "0" used one up, so
        // the largest price could not be typed without deleting it first. isPriceText keeps the number itself within
        // PRICE_DIGITS, and priceTyped drops the leading zero as soon as a digit joins it.
        // 比最高价格的位数多一个字符。未设价格时输入框显示“0”，而输入框会拒绝超出长度的输入；长度恰好等于位数时，这个“0”
        // 占去一位，不先删掉它就输不进最高价格。数字本身的位数由 isPriceText 限制在 PRICE_DIGITS 之内，priceTyped 则在
        // 有数字加入时立刻去掉前导零。
        priceField.setMaxLength(PRICE_DIGITS + 1);
        priceField.setTextPredicate(VendingEditorScreen::isPriceText);
        priceField.setPlaceholder(Text.literal("0").formatted(Formatting.DARK_GRAY));
        priceField.setChangedListener(this::priceTyped);
        addDrawableChild(priceField);

        int navY = y + GRID_HEIGHT + 4;
        previousButton = addDrawableChild(ButtonWidget.builder(Text.literal("\u25C0"), button -> setPage(page - 1))
                .dimensions(left() + 8, navY, 20, 20).build());
        nextButton = addDrawableChild(ButtonWidget.builder(Text.literal("\u25B6"), button -> setPage(page + 1))
                .dimensions(left() + 8 + GRID_WIDTH - 20, navY, 20, 20).build());

        int buttonsY = y + 184;
        doneButton = addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> save())
                .dimensions(width / 2 - 104, buttonsY, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.CANCEL, button -> close())
                .dimensions(width / 2 + 4, buttonsY, 100, 20).build());
        updateControls();
    }

    @Override
    public void tick() {
        if (client == null || client.player == null || !VendingMachineClient.machineStands(client, pos)) {
            close();
            return;
        }
        doneButton.active = VendingMachineClient.inReach(client, pos);
    }

    // ---- Editing / 编辑 ----

    private VendingOffer offer(int slot) {
        return slot >= 0 && slot < offers.size() ? offers.get(slot) : VendingOffer.EMPTY;
    }

    private void set(int slot, VendingOffer offer) {
        while (offers.size() <= slot) {
            offers.add(VendingOffer.EMPTY);
        }
        offers.set(slot, offer);
    }

    private VendingOffer current() {
        return offer(selected);
    }

    /**
     * Pages with goods, plus one blank page after them (up to the bound) so there is always room to add; one page for
     * an empty machine.
     * 有货的页数，再加其后一页空白页（不超过上限），总能继续添加；空售货机只有一页。
     */
    private int pageCount() {
        int last = offers.size() - 1;
        while (last >= 0 && offers.get(last).isEmpty()) {
            last--;
        }
        if (last < 0) {
            return 1;
        }
        return Math.min(MAX_PAGES, VendingOffer.pageCount(last + 1) + 1);
    }

    /** Shows {@code page} (clamped); the selection moves to its first slot unless it is already on it. / 显示 {@code page}（夹紧）；选中项若不在该页则移到其第一个货位。 */
    private void setPage(int page) {
        this.page = Math.clamp(page, 0, pageCount() - 1);
        int first = this.page * VendingOffer.PAGE_SIZE;
        if (selected < first || selected >= first + VendingOffer.PAGE_SIZE) {
            selected = first;
        }
        updateControls();
    }

    private void select(int slot) {
        selected = slot;
        updateControls();
    }

    /** An edit may remove the blank page being shown, so the page is clamped again. / 编辑可能让正在显示的空白页消失，因此重新夹紧页码。 */
    private void clear(int slot) {
        set(slot, VendingOffer.EMPTY);
        setPage(page);
    }

    private void changeCount(int direction) {
        VendingOffer offer = current();
        if (offer.isEmpty()) {
            return;
        }
        ItemStack stack = offer.stack().copy();
        int step = Screen.hasShiftDown() ? SHIFT_STEP : 1;
        stack.setCount(MathHelper.clamp(stack.getCount() + direction * step, 1, stack.getMaxCount()));
        set(selected, new VendingOffer(stack, offer.currency(), offer.price()));
        updateControls();
    }

    private void cycleCurrency() {
        VendingOffer offer = current();
        set(selected, new VendingOffer(offer.stack(), offer.currency().next(), offer.price()));
        updateControls();
    }

    /** What the price field accepts: digits only, at most {@link #PRICE_DIGITS} after any leading zeros; may be empty. / 价格输入框接受的内容：只有数字，去掉前导零后至多 {@link #PRICE_DIGITS} 位；可以为空。 */
    private static boolean isPriceText(String text) {
        return text.chars().allMatch(c -> c >= '0' && c <= '9') && withoutLeadingZeros(text).length() <= PRICE_DIGITS;
    }

    private static String withoutLeadingZeros(String digits) {
        int start = 0;
        while (start < digits.length() && digits.charAt(start) == '0') {
            start++;
        }
        return digits.substring(start);
    }

    /**
     * Takes the typed price (an empty field is 0) and makes the field show the number that was stored, without
     * leading zeros, so they never use up the field's length. An emptied field is left empty to type into. The text
     * field also calls this when only the cursor moved.
     * 采用输入的价格（空输入框为 0），并让输入框显示实际存下的数字、不带前导零，这样前导零不会占用输入框的长度。清空后的
     * 输入框保持为空以便继续输入。仅移动光标时输入框也会调用这里。
     */
    private void priceTyped(String text) {
        if (syncingPrice) {
            return;
        }
        String digits = withoutLeadingZeros(text);
        // At most PRICE_DIGITS digits (isPriceText), so this fits a long. / 至多 PRICE_DIGITS 位（isPriceText），long 放得下。
        int price = digits.isEmpty() ? 0 : (int) Math.min(Long.parseLong(digits), VendingOffer.MAX_PRICE);
        VendingOffer offer = current();
        set(selected, new VendingOffer(offer.stack(), offer.currency(), price));
        // A price alone makes the slot clearable; updateControls is not called here because it rewrites this field.
        // 只有价格也使货位可清空；这里不调用 updateControls，因为它会改写这个输入框。
        clearButton.active = !current().sameAs(VendingOffer.EMPTY);
        String shown = text.isEmpty() ? "" : Integer.toString(price);
        if (!shown.equals(text)) {
            syncingPrice = true;
            priceField.setText(shown);
            syncingPrice = false;
        }
    }

    /** A copy of the player's stack, count and components included; the player's own stack is untouched. / 玩家物品的副本，含数量与组件；玩家自己的物品不变。 */
    private void copyIntoSelected(ItemStack stack) {
        VendingOffer offer = current();
        set(selected, new VendingOffer(stack.copy(), offer.currency(), offer.price()));
        updateControls();
    }

    private void updateControls() {
        VendingOffer offer = current();
        boolean empty = offer.isEmpty();
        int count = offer.stack().getCount();
        minusButton.active = !empty && count > 1;
        plusButton.active = !empty && count < offer.stack().getMaxCount();
        clearButton.active = !offer.sameAs(VendingOffer.EMPTY);
        currencyButton.setMessage(Text.translatable(KEY + "currency", VendingGui.currencyName(offer.currency())));
        syncingPrice = true;
        priceField.setText(Integer.toString(offer.price()));
        syncingPrice = false;
        int pages = pageCount();
        previousButton.active = page > 0;
        nextButton.active = page < pages - 1;
    }

    /**
     * One packet per page, in order, each with the same total; the server resizes the machine to the total and writes
     * the page. An empty machine is one packet with total 0.
     * 每页一个数据包，按顺序发送，总数相同；服务端把售货机调整为该总数并写入这一页。空售货机发送一个总数为 0 的数据包。
     */
    private void save() {
        List<VendingOffer> all = VendingOffer.normalize(offers);
        int total = all.size();
        int start = 0;
        do {
            List<VendingOffer> pageOffers = List.copyOf(all.subList(start, Math.min(start + VendingOffer.PAGE_SIZE, total)));
            ClientPlayNetworking.send(new SaveVendingMachineC2SPacket(pos, start, total, pageOffers));
            start += VendingOffer.PAGE_SIZE;
        } while (start < total);
        close();
    }

    // ---- Layout and input / 布局与输入 ----

    /** Position of an absolute slot on the shown page. / 绝对货位在当前页上的位置。 */
    private int cellX(int slot) {
        return left() + 8 + (slot % VendingOffer.COLUMNS) * CELL_WIDTH;
    }

    private int cellY(int slot) {
        return contentTop() + (slot % VendingOffer.PAGE_SIZE / VendingOffer.COLUMNS) * CELL_HEIGHT;
    }

    private int firstSlot() {
        return page * VendingOffer.PAGE_SIZE;
    }

    /** Absolute slot under the mouse on the shown page, or -1. / 当前页鼠标下的绝对货位号，没有则为 -1。 */
    private int slotAt(double mouseX, double mouseY) {
        for (int slot = firstSlot(); slot < firstSlot() + VendingOffer.PAGE_SIZE; slot++) {
            if (VendingGui.inside(mouseX, mouseY, cellX(slot), cellY(slot), CELL_WIDTH, CELL_HEIGHT)) {
                return slot;
            }
        }
        return -1;
    }

    /** Main inventory rows first (indices 9..35), then the hotbar (0..8) a little lower, as in vanilla. / 先是主物品栏三行（索引 9..35），再是稍低一点的快捷栏（0..8），与原版一致。 */
    private int inventoryX(int index) {
        return sideLeft() + (index % PlayerInventory.getHotbarSize()) * INV_SLOT;
    }

    private int inventoryY(int index) {
        int hotbar = PlayerInventory.getHotbarSize();
        return index < hotbar
                ? inventoryTop() + 3 * INV_SLOT + 4
                : inventoryTop() + (index / hotbar - 1) * INV_SLOT;
    }

    private int inventoryAt(double mouseX, double mouseY) {
        for (int index = 0; index < PlayerInventory.MAIN_SIZE; index++) {
            if (VendingGui.inside(mouseX, mouseY, inventoryX(index), inventoryY(index), INV_SLOT, INV_SLOT)) {
                return index;
            }
        }
        return -1;
    }

    private ItemStack inventoryStack(int index) {
        return client != null && client.player != null ? client.player.getInventory().getStack(index) : ItemStack.EMPTY;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int slot = slotAt(mouseX, mouseY);
        if (slot >= 0 && (button == 0 || button == 1)) {
            if (button == 0) {
                select(slot);
            } else {
                clear(slot);
            }
            playClick();
            return true;
        }
        int index = inventoryAt(mouseX, mouseY);
        if (index >= 0 && button == 0 && !inventoryStack(index).isEmpty()) {
            copyIntoSelected(inventoryStack(index));
            playClick();
            return true;
        }
        return false;
    }

    /** The wheel over the grid turns pages. / 在网格上滚动鼠标滚轮翻页。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0.0
                && VendingGui.inside(mouseX, mouseY, left() + 8, contentTop(), GRID_WIDTH, GRID_HEIGHT + 24)) {
            setPage(page + (verticalAmount > 0.0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void playClick() {
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    // ---- Drawing / 绘制 ----

    /** Panel, glass and shelves under the widgets; {@code super.render} calls this first. / 面板、玻璃与货架画在控件之下；{@code super.render} 会先调用这里。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        VendingGui.drawPanel(context, left(), top(), PANEL_WIDTH, PANEL_HEIGHT);
        int gridLeft = left() + 8;
        int gridTop = contentTop();
        context.fill(gridLeft - 2, gridTop - 2, gridLeft + GRID_WIDTH + 2, gridTop + GRID_HEIGHT + 1, VendingGui.GLASS);
        for (int row = 0; row < VendingOffer.ROWS; row++) {
            int shelfY = gridTop + (row + 1) * CELL_HEIGHT - 2;
            context.fill(gridLeft - 2, shelfY, gridLeft + GRID_WIDTH + 2, shelfY + 2, VendingGui.SHELF);
        }
        int x = cellX(selected);
        int y = cellY(selected);
        context.fill(x, y, x + CELL_WIDTH, y + CELL_HEIGHT - 2, 0x40FFD34E);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int top = top();
        int side = sideLeft();
        int y = contentTop();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 7, VendingGui.TITLE);

        int hoveredSlot = slotAt(mouseX, mouseY);
        for (int slot = firstSlot(); slot < firstSlot() + VendingOffer.PAGE_SIZE; slot++) {
            VendingOffer offer = offer(slot);
            int x = cellX(slot);
            int cellY = cellY(slot);
            int wellX = x + (CELL_WIDTH - WELL) / 2;
            VendingGui.drawWell(context, wellX, cellY + 1, WELL, slot == hoveredSlot, slot == selected);
            if (!offer.isEmpty()) {
                VendingGui.drawStack(context, textRenderer, offer.stack(), wellX + 2, cellY + 3);
                context.drawCenteredTextWithShadow(textRenderer, VendingGui.priceLabel(textRenderer, offer, CELL_WIDTH - 2),
                        x + CELL_WIDTH / 2, cellY + WELL + 2, VendingGui.priceColor(offer, false));
            }
        }

        context.drawCenteredTextWithShadow(textRenderer, Text.translatable(VendingGui.KEY + "page", page + 1, pageCount()),
                left() + 8 + GRID_WIDTH / 2, y + GRID_HEIGHT + 10, VendingGui.LABEL);

        VendingOffer offer = current();
        Text selectedLine = offer.isEmpty()
                ? Text.translatable(KEY + "empty_slot", selected + 1)
                : Text.translatable(KEY + "selected", selected + 1, offer.stack().getName());
        context.drawTextWithShadow(textRenderer,
                Language.getInstance().reorder(textRenderer.trimToWidth(selectedLine, SIDE_WIDTH)), side, y + 2,
                VendingGui.LABEL);
        context.drawTextWithShadow(textRenderer, Text.translatable(KEY + "count"), side, y + 20, VendingGui.LABEL);
        context.drawCenteredTextWithShadow(textRenderer, offer.isEmpty() ? "-" : Integer.toString(offer.stack().getCount()),
                side + 72, y + 20, offer.isEmpty() ? VendingGui.HINT : VendingGui.TITLE);
        context.drawTextWithShadow(textRenderer, Text.translatable(KEY + "price"), side, y + 68, VendingGui.LABEL);
        context.drawTextWithShadow(textRenderer, Text.translatable(KEY + "inventory"), side, y + 89, VendingGui.LABEL);

        int hoveredIndex = inventoryAt(mouseX, mouseY);
        for (int index = 0; index < PlayerInventory.MAIN_SIZE; index++) {
            int x = inventoryX(index);
            int invY = inventoryY(index);
            ItemStack stack = inventoryStack(index);
            VendingGui.drawWell(context, x, invY, INV_SLOT, index == hoveredIndex && !stack.isEmpty(), false);
            if (!stack.isEmpty()) {
                VendingGui.drawStack(context, textRenderer, stack, x + 1, invY + 1);
            }
        }

        boolean inReach = client != null && VendingMachineClient.inReach(client, pos);
        Text status = inReach ? Text.translatable(KEY + "hint") : Text.translatable(KEY + "too_far");
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, y + 208,
                inReach ? VendingGui.HINT : VendingGui.WARNING);

        if (!offer(hoveredSlot).isEmpty()) {
            VendingOffer hovered = offer(hoveredSlot);
            List<Text> lines = VendingGui.itemTooltip(client, hovered.stack());
            lines.add(Text.empty());
            lines.add(Text.translatable(VendingGui.KEY + "price_line", VendingGui.price(hovered).copy()
                    .withColor(VendingGui.priceColor(hovered, false) & 0xFFFFFF)).formatted(Formatting.GRAY));
            lines.add(Text.translatable(KEY + "slot_hint").formatted(Formatting.YELLOW));
            VendingGui.drawTooltip(context, textRenderer, hovered.stack(), lines, mouseX, mouseY);
        } else if (hoveredIndex >= 0 && !inventoryStack(hoveredIndex).isEmpty()) {
            ItemStack stack = inventoryStack(hoveredIndex);
            List<Text> lines = VendingGui.itemTooltip(client, stack);
            lines.add(Text.empty());
            lines.add(Text.translatable(KEY + "copy_hint", selected + 1).formatted(Formatting.YELLOW));
            VendingGui.drawTooltip(context, textRenderer, stack, lines, mouseX, mouseY);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
