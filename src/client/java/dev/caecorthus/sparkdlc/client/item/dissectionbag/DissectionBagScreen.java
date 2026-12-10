package dev.caecorthus.sparkdlc.client.item.dissectionbag;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.dissectionbag.DissectionBagService;
import dev.caecorthus.sparkdlc.net.DissectionBagPickC2SPacket;
import dev.caecorthus.sparkdlc.net.OpenDissectionBagS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.List;
import java.util.UUID;

/**
 * The corpse's inventory as the 解剖袋 Dissection Bag shows it: a plain dark panel with one well per stack, nine to a
 * row, vanilla item tooltips on hover. A click on a stack asks the server for it and closes the screen; the server
 * decides and answers on the action bar. The screen closes itself when its player may no longer use the bag
 * ({@link DissectionBagService#mayUse}: the same holder gate as the server, never the role) or the corpse is gone or
 * out of reach. It does not pause the game. Flat filled shapes in the vending machine shop's colours, no texture.
 * 解剖袋展示的尸体背包：朴素的深色面板，每组物品一个格子，每行九个，悬停显示原版物品提示。点击一组物品即向服务端请求并关闭
 * 界面；由服务端决定，并在动作栏作答。玩家不能再使用解剖袋（{@link DissectionBagService#mayUse}：与服务端相同的持有者门槛，
 * 从不读取职业），或尸体消失、超出距离时，界面自动关闭。不暂停游戏。只用纯色填充，配色沿用售货机商店，不需要贴图。
 */
public final class DissectionBagScreen extends Screen {
    private static final int COLUMNS = 9;
    private static final int WELL = 20;
    private static final int GAP = 2;
    private static final int PADDING = 8;
    private static final int TITLE_HEIGHT = 14;

    private static final int PANEL = 0xF01A1E25;
    private static final int PANEL_BORDER = 0xFF5A6270;
    private static final int TITLE = 0xFFFFFFFF;
    private static final int WELL_BORDER = 0xFF4A5260;
    private static final int WELL_HOVER_BORDER = 0xFFFFFFFF;
    private static final int WELL_FILL = 0xFF14171D;
    private static final int WELL_HOVER_FILL = 0xFF323946;

    private final UUID bodyUuid;
    private final List<ItemStack> stacks;

    public DissectionBagScreen(OpenDissectionBagS2CPacket payload) {
        super(SparkDlcItems.dissectionBag().getName());
        this.bodyUuid = payload.bodyUuid();
        this.stacks = payload.stacks();
    }

    @Override
    public void tick() {
        if (client == null || client.player == null || !DissectionBagService.mayUse(client.player)
                || !corpseInReach()) {
            close();
        }
    }

    private boolean corpseInReach() {
        if (client == null || client.world == null || client.player == null) {
            return false;
        }
        for (Entity entity : client.world.getEntities()) {
            if (bodyUuid.equals(entity.getUuid())) {
                return entity.squaredDistanceTo(client.player)
                        <= DissectionBagService.REACH * DissectionBagService.REACH;
            }
        }
        return false;
    }

    private int columns() {
        return Math.min(COLUMNS, Math.max(1, stacks.size()));
    }

    private int rows() {
        return (stacks.size() + COLUMNS - 1) / COLUMNS;
    }

    private int gridWidth() {
        return columns() * (WELL + GAP) - GAP;
    }

    private int panelWidth() {
        return Math.max(gridWidth(), textRenderer.getWidth(title)) + PADDING * 2;
    }

    private int panelHeight() {
        return PADDING + TITLE_HEIGHT + rows() * (WELL + GAP) - GAP + PADDING;
    }

    private int wellX(int index) {
        return (width - gridWidth()) / 2 + (index % COLUMNS) * (WELL + GAP);
    }

    private int wellY(int index) {
        return (height - panelHeight()) / 2 + PADDING + TITLE_HEIGHT + (index / COLUMNS) * (WELL + GAP);
    }

    /** The stack index under the mouse, or -1. / 鼠标下的物品序号；没有则为 -1。 */
    private int indexAt(double mouseX, double mouseY) {
        for (int i = 0; i < stacks.size(); i++) {
            int x = wellX(i);
            int y = wellY(i);
            if (mouseX >= x && mouseX < x + WELL && mouseY >= y && mouseY < y + WELL) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int left = (width - panelWidth()) / 2;
        int top = (height - panelHeight()) / 2;
        context.fill(left, top, left + panelWidth(), top + panelHeight(), PANEL);
        context.drawBorder(left, top, panelWidth(), panelHeight(), PANEL_BORDER);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + PADDING, TITLE);
        int hovered = indexAt(mouseX, mouseY);
        for (int i = 0; i < stacks.size(); i++) {
            int x = wellX(i);
            int y = wellY(i);
            boolean hover = i == hovered;
            context.fill(x, y, x + WELL, y + WELL, hover ? WELL_HOVER_BORDER : WELL_BORDER);
            context.fill(x + 1, y + 1, x + WELL - 1, y + WELL - 1, hover ? WELL_HOVER_FILL : WELL_FILL);
            ItemStack stack = stacks.get(i);
            context.drawItem(stack, x + 2, y + 2);
            context.drawItemInSlot(textRenderer, stack, x + 2, y + 2);
        }
        if (hovered >= 0) {
            context.drawItemTooltip(textRenderer, stacks.get(hovered), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int index = button == 0 ? indexAt(mouseX, mouseY) : -1;
        if (index < 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        // The server re-checks everything and takes the corpse's own stack. / 服务端重新检查一切，并取走尸体自己的那组物品。
        ClientPlayNetworking.send(new DissectionBagPickC2SPacket(bodyUuid, stacks.get(index)));
        close();
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
