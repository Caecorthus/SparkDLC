package dev.caecorthus.sparkdlc.client.inventory;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.BodyPartStatusLines;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.health.condition.BodyConditionMarks;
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
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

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
 * black square. A hovered portrait part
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
 * 精灵，由 {@link BodyPortraitRules#markSlots} 排布在各块的图标区域上（脚只有两个皮肤行高，其图标区域覆盖在腿的底部），带轮廓、不画黑底。悬停的正面像部位加 1 像素 BRASS_HI 轮廓；其提示框（{@link #partTooltip}）由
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
     * Whose portrait, and how it is tinted: {@code health} is the player's synced body health while the health mode is
     * on, null (untinted, no tooltip) while it is off; {@code marks} holds the condition icons of each part that has
     * any ({@link BodyConditionMarks#on}), empty while the health mode is off.
     * 正面像的主人及染色方式：健康模式开启时 {@code health} 为玩家同步的部位血量，关闭时为 null（不染色、无提示框）；{@code marks}
     * 为每个有伤病状态的部位的图标（{@link BodyConditionMarks#on}），健康模式关闭时为空。
     */
    public record Portrait(Identifier skin, boolean slim, @Nullable BodyHealthComponent health,
                           Map<BodyPart, List<RegistryEntry<StatusEffect>>> marks) {
        public static Portrait of(PlayerEntity player, boolean healthMode) {
            SkinTextures textures = player instanceof AbstractClientPlayerEntity client ? client.getSkinTextures() : null;
            Identifier skin = textures != null ? textures.texture()
                    : DefaultSkinHelper.getTexture();
            boolean slim = textures != null && textures.model() == SkinTextures.Model.SLIM;
            Map<BodyPart, List<RegistryEntry<StatusEffect>>> marks = new EnumMap<>(BodyPart.class);
            if (healthMode) {
                for (BodyPart part : BodyPart.values()) {
                    List<RegistryEntry<StatusEffect>> on = BodyConditionMarks.on(player, part);
                    if (!on.isEmpty()) {
                        marks.put(part, on);
                    }
                }
            }
            return new Portrait(skin, slim, healthMode ? BodyHealthComponent.KEY.get(player) : null, marks);
        }
    }

    /**
     * Draws {@code panel}. {@code armour} holds the head, chest, legs and feet slots, {@code headset} the headset slot;
     * {@code empty} holds the same five in that order (true draws the slot's empty icon: no item and no drag preview in
     * it); {@code hovered} is the portrait part under the mouse, or null.
     * 绘制面板。{@code armour} 依次为头、胸、腿、脚槽，{@code headset} 为耳机槽；{@code empty} 按同样顺序对应这五个槽（为真时
     * 画该槽的空槽图标：其中既无物品也无拖动预览）；{@code hovered} 为鼠标下的正面像部位，没有则为 null。
     */
    public static void paint(DrawContext context, TextRenderer font, InventoryScreenLayout.EquipmentPanel panel,
                             List<Slot> armour, Slot headset, boolean[] empty, Portrait portrait,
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
                    : BodyPortraitRules.damageWash(current, portrait.health().maxHealth(piece.part()));
            if ((wash >>> 24) != 0) {
                InventoryCardPaint.batch(context, () -> context.fill(x, y, x + w, y + h, wash));
            }
        }
        paintMarks(context, frame, scale, portrait);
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

    /** Where the outline copies of an icon go, in GUI pixels. / 图标轮廓副本的偏移（GUI 像素）。 */
    private static final int[][] OUTLINE_OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /**
     * The condition icons over their parts, after every part's wash so that a part never covers its neighbour's icon,
     * each effect's own status-effect sprite scaled to its slot, drawn without a background (owner 2026-12-01: the
     * black square is not needed on the portrait): first the pictogram's own shape shifted 1 px four ways, darkening
     * what is under it, which outlines it on any skin; then the pictogram. The white-on-black sprites
     * ({@link BodyConditionMarks#whiteOnBlack}) are used as masks: the outline darkens by the sprite's colour
     * ({@code dst * (1 - src)}) and the pictogram is added ({@code dst + src}), so their black adds and takes away
     * nothing. The fracture sprites (coloured) and vigor's (white) are drawn on transparent and go by their alpha. The
     * textures themselves (and the HUD's effect icons) stay as drawn. Destination alpha is left alone.
     * 在所有部位的叠加色之后把伤病图标画到各自部位上，使部位不会盖住相邻部位的图标；使用各效果自己的状态效果精灵，缩放到各自的槽位，
     * 不画底色（所有者 2026-12-01：正面像上不需要黑底）：先把图形本身向四个方向各偏移 1 像素、压暗其下方，从而在任何皮肤上勾出轮廓；
     * 再画图形。黑底白图的精灵（{@link BodyConditionMarks#whiteOnBlack}）作为遮罩使用：轮廓按精灵颜色压暗（{@code dst * (1 - src)}），
     * 图形以相加方式绘制（{@code dst + src}），因此其黑色既不增加也不减少任何东西。骨折精灵（彩色）与活力精灵（白色）为透明底，
     * 按其 alpha 处理。贴图本身（以及 HUD 的效果图标）保持原样。目标 alpha 不变。
     */
    private static void paintMarks(DrawContext context, InventoryScreenLayout.Rect frame, int scale, Portrait portrait) {
        if (portrait.marks().isEmpty()) {
            return;
        }
        RenderSystem.enableBlend();
        for (BodyPortraitRules.Piece piece : BodyPortraitRules.pieces(portrait.slim())) {
            List<RegistryEntry<StatusEffect>> marks = portrait.marks().get(piece.part());
            if (marks == null) {
                continue;
            }
            List<BodyPortraitRules.Area> slots = BodyPortraitRules.markSlots(piece.marks(), scale, marks.size());
            for (int i = 0; i < slots.size(); i++) {
                BodyPortraitRules.Area slot = slots.get(i);
                Sprite sprite = MinecraftClient.getInstance().getStatusEffectSpriteManager().getSprite(marks.get(i));
                boolean mask = BodyConditionMarks.whiteOnBlack(marks.get(i));
                int x = frame.x() + slot.x();
                int y = frame.y() + slot.y();
                RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ZERO,
                        mask ? GlStateManager.DstFactor.ONE_MINUS_SRC_COLOR : GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE);
                for (int[] offset : OUTLINE_OFFSETS) {
                    context.drawSprite(x + offset[0], y + offset[1], 0, slot.width(), slot.height(), sprite);
                }
                if (mask) {
                    RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE,
                            GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ONE);
                } else {
                    RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA,
                            GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ZERO,
                            GlStateManager.DstFactor.ONE);
                }
                context.drawSprite(x, y, 0, slot.width(), slot.height(), sprite);
            }
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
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
