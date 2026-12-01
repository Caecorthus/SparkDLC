package dev.caecorthus.sparkdlc.client.inventory;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.BodyPartStatusLines;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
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
 * legs, feet, headset) drawn exactly as vanilla's inventory draws a slot (owner decision): the 18x18 slot cut from
 * vanilla's own {@code textures/gui/container/inventory.png}, and in an empty slot the slot's own vanilla background
 * sprite ({@code Slot.getBackgroundSprite}: vanilla's empty helmet / chestplate / leggings / boots icons, the headset
 * slot's {@code HeadsetSlot.EMPTY_SPRITE}), which Wathe's {@code drawSlot} only draws for hotbar slots. A hovered
 * portrait part gets a 1 px {@code BRASS_HI} outline; its tooltip ({@link #partTooltip}) is drawn by the caller.
 * Everything sits on {@link InventoryScreenLayout.EquipmentPanel}'s rectangles. The items, durability bars, cooldown
 * sweeps and vanilla's slot hover are drawn afterwards by {@code LimitedInventoryArmorSlotsMixin} through Wathe's own
 * {@code drawSlot}.
 * 在物品之下绘制局内背包的“装备”面板（规范 §2b）：标题为“装备”的面板、玩家自己的正面像（{@link BodyPortraitRules}：皮肤平铺，
 * 健康模式开启时各部位按受损程度叠加趋向红色的颜色，归零部位为灰色），以及其旁边按原版物品栏方式绘制的五个装备槽（头、胸、腿、脚、
 * 耳机；所有者决定）：取自原版 {@code textures/gui/container/inventory.png} 的 18x18 槽位，空槽中绘制该槽自己的原版背景精灵
 * （{@code Slot.getBackgroundSprite}：原版空头盔/胸甲/护腿/靴子图标，耳机槽为 {@code HeadsetSlot.EMPTY_SPRITE}）；Wathe 的
 * {@code drawSlot} 只为快捷栏槽绘制背景精灵。悬停的正面像部位加 1 像素 BRASS_HI 轮廓；其提示框（{@link #partTooltip}）由调用方绘制。
 * 全部位于 {@link InventoryScreenLayout.EquipmentPanel} 的矩形上。物品、耐久条、冷却扫光与原版槽位悬停随后由
 * {@code LimitedInventoryArmorSlotsMixin} 经 Wathe 自己的 {@code drawSlot} 绘制。
 */
public final class EquipmentPanelPainter {
    private static final String TITLE_KEY = "screen.sparkdlc.inventory.equipment";
    private static final String PART_KEY = "screen.sparkdlc.inventory.body_part.";
    private static final String HP_KEY = "screen.sparkdlc.inventory.body_part.hp";
    /**
     * Vanilla's survival inventory background; its helmet slot, (7, 7) 18x18, is one clean vanilla slot (dark top-left
     * edge, light bottom-right edge, grey inside). 原版生存物品栏背景；其头盔槽 (7, 7) 18x18 即一个完整的原版槽位。
     */
    private static final Identifier VANILLA_INVENTORY = Identifier.ofVanilla("textures/gui/container/inventory.png");
    private static final int VANILLA_SLOT_U = 7;
    private static final int VANILLA_SLOT_V = 7;

    private EquipmentPanelPainter() {
    }

    /**
     * Whose portrait, and how it is tinted: {@code health} is the player's synced body health while the health mode is
     * on, null (untinted, no tooltip) while it is off.
     * 正面像的主人及染色方式：健康模式开启时 {@code health} 为玩家同步的部位血量，关闭时为 null（不染色、无提示框）。
     */
    public record Portrait(Identifier skin, boolean slim, @Nullable BodyHealthComponent health) {
        public static Portrait of(PlayerEntity player, boolean healthMode) {
            SkinTextures textures = player instanceof AbstractClientPlayerEntity client ? client.getSkinTextures() : null;
            Identifier skin = textures != null ? textures.texture()
                    : DefaultSkinHelper.getTexture();
            boolean slim = textures != null && textures.model() == SkinTextures.Model.SLIM;
            return new Portrait(skin, slim, healthMode ? BodyHealthComponent.KEY.get(player) : null);
        }
    }

    /**
     * Draws {@code panel}. {@code armour} holds the head, chest, legs and feet slots, {@code headset} the headset slot;
     * {@code empty} holds the same five in that order (true draws the slot's vanilla empty icon: no item and no drag
     * preview in it); {@code hovered} is the portrait part under the mouse, or null.
     * 绘制面板。{@code armour} 依次为头、胸、腿、脚槽，{@code headset} 为耳机槽；{@code empty} 按同样顺序对应这五个槽（为真时
     * 画该槽的原版空槽图标：其中既无物品也无拖动预览）；{@code hovered} 为鼠标下的正面像部位，没有则为 null。
     */
    public static void paint(DrawContext context, TextRenderer font, InventoryScreenLayout.EquipmentPanel panel,
                             List<Slot> armour, Slot headset, boolean[] empty, Portrait portrait,
                             @Nullable BodyPart hovered) {
        InventoryScreenLayout.Rect box = panel.bounds();
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(),
                Text.translatable(TITLE_KEY).getString(), null);
        paintPortrait(context, panel, portrait, hovered);
        for (int i = 0; i < panel.armourWells().size(); i++) {
            vanillaSlot(context, panel.armourWells().get(i), armour.get(i), empty[i]);
        }
        vanillaSlot(context, panel.headsetWell(), headset, empty[panel.armourWells().size()]);
    }

    /**
     * One slot as vanilla's inventory draws it: the 18x18 slot of vanilla's inventory texture, and when {@code empty}
     * the slot's background sprite at the item position, as vanilla's {@code HandledScreen.drawSlot} does.
     * 按原版物品栏方式绘制一个槽位：原版物品栏贴图中的 18x18 槽位；{@code empty} 时在物品位置绘制该槽的背景精灵，与原版
     * {@code HandledScreen.drawSlot} 相同。
     */
    private static void vanillaSlot(DrawContext context, InventoryScreenLayout.Point well, Slot slot, boolean empty) {
        context.drawTexture(VANILLA_INVENTORY, well.x(), well.y(), VANILLA_SLOT_U, VANILLA_SLOT_V,
                InventoryScreenLayout.WELL, InventoryScreenLayout.WELL);
        Pair<Identifier, Identifier> icon = empty ? slot.getBackgroundSprite() : null;
        if (icon != null) {
            Sprite sprite = MinecraftClient.getInstance().getSpriteAtlas(icon.getFirst()).apply(icon.getSecond());
            context.drawSprite(well.x() + 1, well.y() + 1, 0, 16, 16, sprite);
        }
    }

    private static void paintPortrait(DrawContext context, InventoryScreenLayout.EquipmentPanel panel,
                                      Portrait portrait, @Nullable BodyPart hovered) {
        InventoryScreenLayout.Rect frame = panel.portrait();
        int scale = panel.portraitScale();
        int size = BodyPortraitRules.SKIN_SIZE;
        for (BodyPortraitRules.Piece piece : BodyPortraitRules.pieces(portrait.slim())) {
            BodyPortraitRules.Area area = piece.area();
            int x = frame.x() + area.x() * scale;
            int y = frame.y() + area.y() * scale;
            int w = area.width() * scale;
            int h = area.height() * scale;
            int current = portrait.health() == null ? 0 : portrait.health().health(piece.part());
            boolean destroyed = portrait.health() != null && BodyPortraitRules.destroyed(current);
            int tint = destroyed ? BodyPortraitRules.DESTROYED_TINT : BodyPortraitRules.NO_TINT;
            context.setShaderColor(((tint >> 16) & 0xFF) / 255.0F, ((tint >> 8) & 0xFF) / 255.0F, (tint & 0xFF) / 255.0F,
                    1.0F);
            BodyPortraitRules.Area base = piece.base();
            context.drawTexture(portrait.skin(), x, y, w, h, base.x(), base.y(), base.width(), base.height(), size, size);
            // The overlay layer (hat, jacket, sleeves, pants) is translucent where it is empty, like a player head's hat.
            // 外层（帽子、外套、袖子、裤子）空白处透明，与玩家头像的帽子层相同。
            RenderSystem.enableBlend();
            BodyPortraitRules.Area overlay = piece.overlay();
            context.drawTexture(portrait.skin(), x, y, w, h, overlay.x(), overlay.y(), overlay.width(), overlay.height(),
                    size, size);
            RenderSystem.disableBlend();
            context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            // A damaged part is washed towards red over its own colours (a multiply would only darken a dark skin); a
            // destroyed one is washed grey. 受损部位在自身颜色上叠加趋向红色的半透明色（乘色只会让深色皮肤更暗）；归零部位叠加灰色。
            int wash = portrait.health() == null ? 0 : destroyed ? BodyPortraitRules.DESTROYED_WASH
                    : BodyPortraitRules.damageWash(current, piece.part().maxHealth());
            if ((wash >>> 24) != 0) {
                InventoryCardPaint.batch(context, () -> context.fill(x, y, x + w, y + h, wash));
            }
        }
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
     * Tooltip of a portrait part: its name, {@code HP current / max} in the HUD's health colour (a destroyed part in
     * {@code FAINT}, since the HUD's black would vanish on the tooltip), then the {@link BodyPartStatusLines}.
     * 正面像部位的提示框：部位名、按 HUD 健康色着色的 {@code HP 当前 / 上限}（归零部位用 FAINT，因为 HUD 的黑色在提示框上看不见），
     * 然后是 {@link BodyPartStatusLines}。
     */
    public static List<Text> partTooltip(PlayerEntity player, BodyHealthComponent health, BodyPart part) {
        int current = health.health(part);
        int color = current <= 0 ? InventoryCardPaint.FAINT : BodyHealthHudRules.frameColor(current, part.maxHealth());
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable(PART_KEY + part.id()));
        lines.add(Text.translatable(HP_KEY, current, part.maxHealth()).withColor(color & 0xFFFFFF));
        lines.addAll(BodyPartStatusLines.lines(player, part));
        return lines;
    }
}
