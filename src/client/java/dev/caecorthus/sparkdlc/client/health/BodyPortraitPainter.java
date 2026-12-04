package dev.caecorthus.sparkdlc.client.health;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.health.condition.BodyConditionMarks;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Paints a player's front portrait ({@link BodyPortraitRules}): the skin drawn flat, each body part washed towards red
 * by its damage while the health mode is on, a destroyed part grey, and over each part the icons of its body
 * conditions ({@link BodyConditionMarks}). Shared by the inventory's 装备 panel (the local player, with a hovered
 * outline the panel draws itself) and the spectator health card ({@code client.health.spectator}, a living player
 * watched by a spectator; only what that spectator is synced shows, so a head state of another player, a status
 * effect, never does). Moved here unchanged from the inventory's {@code EquipmentPanelPainter} (2026-12-03). Display
 * only.
 * 绘制玩家正面像（{@link BodyPortraitRules}）：皮肤平铺，健康模式开启时各部位按受损程度叠加趋向红色的颜色，归零部位为灰色，并在各部位上
 * 画其伤病状态的图标（{@link BodyConditionMarks}）。由背包“装备”面板（本地玩家，悬停轮廓由面板自行绘制）与旁观者血量卡
 * （{@code client.health.spectator}，旁观者观看的存活玩家；只显示该旁观者被同步到的内容，因此其他玩家的头部状态即状态效果从不显示）
 * 共用。2026-12-03 从背包的 {@code EquipmentPanelPainter} 原样移至此处。仅用于展示。
 */
public final class BodyPortraitPainter {
    /** Where the outline copies of an icon go, in GUI pixels. / 图标轮廓副本的偏移（GUI 像素）。 */
    private static final int[][] OUTLINE_OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    private BodyPortraitPainter() {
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
     * Draws {@code portrait} with its top-left corner at ({@code x}, {@code y}), {@code scale} GUI pixels per skin
     * pixel ({@link BodyPortraitRules#WIDTH} x {@link BodyPortraitRules#HEIGHT} skin pixels in all), then its marks.
     * 以 ({@code x}, {@code y}) 为左上角、每皮肤像素 {@code scale} 个 GUI 像素绘制 {@code portrait}（共
     * {@link BodyPortraitRules#WIDTH} x {@link BodyPortraitRules#HEIGHT} 皮肤像素），然后绘制其标记。
     */
    public static void paint(DrawContext context, int originX, int originY, int scale, Portrait portrait) {
        int size = BodyPortraitRules.SKIN_SIZE;
        for (BodyPortraitRules.Piece piece : BodyPortraitRules.pieces(portrait.slim())) {
            BodyPortraitRules.Area area = piece.area();
            int x = originX + area.x() * scale;
            int y = originY + area.y() * scale;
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
        paintMarks(context, originX, originY, scale, portrait);
    }

    /**
     * The condition icons over their parts, after every part's wash so that a part never covers its neighbour's icon,
     * each effect's own status-effect sprite scaled to its slot, drawn without a background (owner 2026-12-01: the
     * black square is not needed on the portrait): first the pictogram's own shape shifted 1 px four ways, darkening
     * what is under it, which outlines it on any skin; then the pictogram. The white-on-black sprites
     * ({@link BodyConditionMarks#whiteOnBlack}) are used as masks: the outline darkens by the sprite's colour
     * ({@code dst * (1 - src)}) and the pictogram is added ({@code dst + src}), so their black adds and takes away
     * nothing (their black has zero alpha since 2026-12-04, which a mask does not read). The fracture sprites (coloured)
     * and vigor's (white) are drawn on transparent and go by their alpha. Destination alpha is left alone.
     * 在所有部位的叠加色之后把伤病图标画到各自部位上，使部位不会盖住相邻部位的图标；使用各效果自己的状态效果精灵，缩放到各自的槽位，
     * 不画底色（所有者 2026-12-01：正面像上不需要黑底）：先把图形本身向四个方向各偏移 1 像素、压暗其下方，从而在任何皮肤上勾出轮廓；
     * 再画图形。黑底白图的精灵（{@link BodyConditionMarks#whiteOnBlack}）作为遮罩使用：轮廓按精灵颜色压暗（{@code dst * (1 - src)}），
     * 图形以相加方式绘制（{@code dst + src}），因此其黑色既不增加也不减少任何东西（自 2026-12-04 起其黑色 alpha 为 0，遮罩不读取
     * alpha）。骨折精灵（彩色）与活力精灵（白色）为透明底，按其 alpha 处理。目标 alpha 不变。
     */
    private static void paintMarks(DrawContext context, int originX, int originY, int scale, Portrait portrait) {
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
                int x = originX + slot.x();
                int y = originY + slot.y();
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
}
