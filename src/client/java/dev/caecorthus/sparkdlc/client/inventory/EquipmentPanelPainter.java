package dev.caecorthus.sparkdlc.client.inventory;

import com.mojang.datafixers.util.Pair;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.BodyPartStatusLines;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitPainter;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.health.condition.BodyConditionMarks;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Paints the 装备 panel of the in-round inventory under its items (spec §2b): an {@link ExpressUi#panel} titled 装备,
 * the player's own front portrait ({@link BodyPortraitRules}: the skin drawn flat, each body part washed towards red by
 * its damage while the health mode is on, a destroyed part grey) and, beside it, the five equipment slots (head, chest,
 * legs, feet, headset; always all five) as the screen's own brass {@link ExpressUi#well}s, the same well as the 背包 and
 * 商店 slots; an empty well shows the slot's own empty icon as vanilla draws it ({@code Slot.getBackgroundSprite}:
 * vanilla's empty helmet / chestplate / leggings / boots sprites, and the headset slot's {@code HeadsetSlot.EMPTY_SPRITE},
 * the mod's own headset icon), which Wathe's {@code drawSlot} only draws for hotbar slots (owner decisions: brass
 * wells, not vanilla's slot texture; vanilla's icons, none drawn by us). Over each part go the icons of its body
 * conditions ({@link BodyConditionMarks}: bleeding and fractures on their parts, the player's states on the head; owner
 * 2026-12-01), the status effects' own sprites laid out by {@link BodyPortraitRules#markSlots} on each piece's mark
 * area (a foot's sits over the bottom of its leg, the foot being two skin rows tall), drawn outlined and without their
 * black square; the portrait and its icons are painted by the shared {@link BodyPortraitPainter}. A hovered portrait part
 * gets a 1 px {@code BRASS_HI} outline; its tooltip ({@link #partTooltip}) is drawn by the caller. Everything sits on
 * {@link InventoryScreenLayout.EquipmentPanel}'s rectangles. The items, durability bars, cooldown sweeps and the
 * {@link ExpressUi#hover} slot hover are drawn afterwards by {@code LimitedInventoryArmorSlotsMixin} through Wathe's own
 * {@code drawSlot}.
 * 在物品之下绘制局内背包的“装备”面板（规范 §2b）：标题为“装备”的面板、玩家自己的正面像（{@link BodyPortraitRules}：皮肤平铺，
 * 健康模式开启时各部位按受损程度叠加趋向红色的颜色，归零部位为灰色），以及其旁边的五个装备槽（头、胸、腿、脚、耳机；始终全部显示），
 * 使用界面自己的黄铜凹槽（{@link ExpressUi#well}，与“背包”“商店”槽相同）；空凹槽按原版方式绘制该槽自己的空槽图标
 * （{@code Slot.getBackgroundSprite}：原版空头盔/胸甲/护腿/靴子精灵，耳机槽为模组自己的耳机图标 {@code HeadsetSlot.EMPTY_SPRITE}），
 * Wathe 的 {@code drawSlot} 只为快捷栏槽绘制这些图标（所有者决定：黄铜凹槽而非原版槽位贴图；图标用原版的，不自己画）。各部位上画该部位
 * 伤病状态的图标（{@link BodyConditionMarks}：出血与骨折画在所在部位，玩家的状态画在头部；所有者 2026-12-01），使用状态效果自己的
 * 精灵，由 {@link BodyPortraitRules#markSlots} 排布在各块的图标区域上（脚只有两个皮肤行高，其图标区域覆盖在腿的底部），带轮廓、不画黑底；正面像及其图标由共用的 {@link BodyPortraitPainter} 绘制。悬停的正面像部位加 1 像素 BRASS_HI 轮廓；其提示框（{@link #partTooltip}）由
 * 调用方绘制。全部位于 {@link InventoryScreenLayout.EquipmentPanel} 的矩形上。物品、耐久条、冷却扫光与
 * {@link ExpressUi#hover} 槽位悬停随后由 {@code LimitedInventoryArmorSlotsMixin} 经 Wathe 自己的 {@code drawSlot} 绘制。
 */
public final class EquipmentPanelPainter {
    private static final String TITLE_KEY = "screen.sparkdlc.inventory.equipment";
    private static final String PART_KEY = "screen.sparkdlc.inventory.body_part.";
    private static final String HP_KEY = "screen.sparkdlc.inventory.body_part.hp";
    private EquipmentPanelPainter() {
    }

    /**
     * Draws {@code panel}. {@code armour} holds the head, chest, legs and feet slots, {@code headset} the headset slot;
     * {@code empty} holds the same five in that order (true draws the slot's empty icon: no item and no drag preview in
     * it); {@code hovered} is the portrait part under the mouse, or null.
     * 绘制面板。{@code armour} 依次为头、胸、腿、脚槽，{@code headset} 为耳机槽；{@code empty} 按同样顺序对应这五个槽（为真时
     * 画该槽的空槽图标：其中既无物品也无拖动预览）；{@code hovered} 为鼠标下的正面像部位，没有则为 null。
     */
    public static void paint(DrawContext context, TextRenderer font, InventoryScreenLayout.EquipmentPanel panel,
                             List<Slot> armour, Slot headset, boolean[] empty, BodyPortraitPainter.Portrait portrait,
                             @Nullable BodyPart hovered) {
        InventoryScreenLayout.Rect box = panel.bounds();
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(),
                Text.translatable(TITLE_KEY).getString(), null);
        paintPortrait(context, panel, portrait, hovered);
        for (int i = 0; i < panel.armourWells().size(); i++) {
            well(context, panel.armourWells().get(i), armour.get(i), empty[i]);
        }
        well(context, panel.headsetWell(), headset, empty[panel.armourWells().size()]);
    }

    /**
     * One brass well and, when {@code empty}, the slot's background sprite at the item position, drawn as vanilla's
     * {@code HandledScreen.drawSlot} draws it.
     * 一个黄铜凹槽；{@code empty} 时在物品位置绘制该槽的背景精灵，与原版 {@code HandledScreen.drawSlot} 的画法相同。
     */
    private static void well(DrawContext context, InventoryScreenLayout.Point well, Slot slot, boolean empty) {
        ExpressUi.well(context, well.x(), well.y());
        Pair<Identifier, Identifier> icon = empty ? slot.getBackgroundSprite() : null;
        if (icon != null) {
            Sprite sprite = MinecraftClient.getInstance().getSpriteAtlas(icon.getFirst()).apply(icon.getSecond());
            context.drawSprite(well.x() + 1, well.y() + 1, 0, 16, 16, sprite);
        }
    }

    private static void paintPortrait(DrawContext context, InventoryScreenLayout.EquipmentPanel panel,
                                      BodyPortraitPainter.Portrait portrait, @Nullable BodyPart hovered) {
        InventoryScreenLayout.Rect frame = panel.portrait();
        int scale = panel.portraitScale();
        BodyPortraitPainter.paint(context, frame.x(), frame.y(), scale, portrait);
        if (hovered != null) {
            for (BodyPortraitRules.Piece piece : BodyPortraitRules.pieces(portrait.slim())) {
                if (piece.part() == hovered) {
                    BodyPortraitRules.Area area = piece.area();
                    InventoryCardPaint.batch(context, () -> context.drawBorder(frame.x() + area.x() * scale - 1,
                            frame.y() + area.y() * scale - 1, area.width() * scale + 2, area.height() * scale + 2,
                            InventoryCardPaint.BRASS_HI));
                }
            }
        }
    }

    /**
     * The portrait part under the mouse, or null. / 鼠标下的正面像部位；没有则为 null。
     */
    public static @Nullable BodyPart partAt(InventoryScreenLayout.EquipmentPanel panel, boolean slim, double mouseX,
                                            double mouseY) {
        InventoryScreenLayout.Rect frame = panel.portrait();
        if (!frame.contains(mouseX, mouseY)) {
            return null;
        }
        double scale = panel.portraitScale();
        return BodyPortraitRules.partAt(slim, (mouseX - frame.x()) / scale, (mouseY - frame.y()) / scale);
    }

    /**
     * Where {@code part} is drawn on the portrait, in GUI pixels (the hovered outline goes one pixel outside it).
     * {@code part} 在正面像上的绘制位置（GUI 像素；悬停轮廓位于其外一像素）。
     */
    public static InventoryScreenLayout.Rect partBounds(InventoryScreenLayout.EquipmentPanel panel, boolean slim,
                                                        BodyPart part) {
        InventoryScreenLayout.Rect frame = panel.portrait();
        int scale = panel.portraitScale();
        for (BodyPortraitRules.Piece piece : BodyPortraitRules.pieces(slim)) {
            if (piece.part() == part) {
                BodyPortraitRules.Area area = piece.area();
                return new InventoryScreenLayout.Rect(frame.x() + area.x() * scale, frame.y() + area.y() * scale,
                        area.width() * scale, area.height() * scale);
            }
        }
        throw new IllegalArgumentException("no portrait piece for " + part);
    }

    /**
     * Tooltip of a portrait part: its name, {@code HP current / max} in the HUD's health colour (a destroyed part in
     * {@code FAINT}, since the HUD's black would vanish on the tooltip), then the {@link BodyPartStatusLines}.
     * 正面像部位的提示框：部位名、按 HUD 健康色着色的 {@code HP 当前 / 上限}（归零部位用 FAINT，因为 HUD 的黑色在提示框上看不见），
     * 然后是 {@link BodyPartStatusLines}。
     */
    public static List<Text> partTooltip(PlayerEntity player, BodyHealthComponent health, BodyPart part) {
        int current = health.health(part);
        int max = health.maxHealth(part);
        int color = current <= 0 ? InventoryCardPaint.FAINT : BodyHealthHudRules.frameColor(current, max);
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable(PART_KEY + part.id()));
        lines.add(Text.translatable(HP_KEY, current, max).withColor(color & 0xFFFFFF));
        lines.addAll(BodyPartStatusLines.lines(player, part));
        return lines;
    }
}
