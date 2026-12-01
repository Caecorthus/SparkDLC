package dev.caecorthus.sparkdlc.client.inventory;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.BodyPartStatusLines;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.entity.player.PlayerEntity;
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
 * 商店 slots, with the screen's own {@code FAINT} outline {@link ExpressUi.Silhouette} in every empty well (owner
 * decision: not vanilla's slot texture or empty-armour sprites). A hovered portrait part gets a 1 px {@code BRASS_HI}
 * outline; its tooltip ({@link #partTooltip}) is drawn by the caller. Everything sits on
 * {@link InventoryScreenLayout.EquipmentPanel}'s rectangles. The items, durability bars, cooldown sweeps and the
 * {@link ExpressUi#hover} slot hover are drawn afterwards by {@code LimitedInventoryArmorSlotsMixin} through Wathe's own
 * {@code drawSlot}.
 * 在物品之下绘制局内背包的“装备”面板（规范 §2b）：标题为“装备”的面板、玩家自己的正面像（{@link BodyPortraitRules}：皮肤平铺，
 * 健康模式开启时各部位按受损程度叠加趋向红色的颜色，归零部位为灰色），以及其旁边的五个装备槽（头、胸、腿、脚、耳机；始终全部显示），
 * 使用界面自己的黄铜凹槽（{@link ExpressUi#well}，与“背包”“商店”槽相同），每个空凹槽中画界面自己的 FAINT 轮廓剪影
 * （所有者决定：不用原版槽位贴图或原版空护甲图标）。悬停的正面像部位加 1 像素 BRASS_HI 轮廓；其提示框（{@link #partTooltip}）由
 * 调用方绘制。全部位于 {@link InventoryScreenLayout.EquipmentPanel} 的矩形上。物品、耐久条、冷却扫光与
 * {@link ExpressUi#hover} 槽位悬停随后由 {@code LimitedInventoryArmorSlotsMixin} 经 Wathe 自己的 {@code drawSlot} 绘制。
 */
public final class EquipmentPanelPainter {
    private static final String TITLE_KEY = "screen.sparkdlc.inventory.equipment";
    private static final String PART_KEY = "screen.sparkdlc.inventory.body_part.";
    private static final String HP_KEY = "screen.sparkdlc.inventory.body_part.hp";
    /** Empty-well silhouettes in panel order: head, chest, legs, feet, headset. / 空凹槽剪影，按面板顺序。 */
    private static final ExpressUi.Silhouette[] SILHOUETTES = {
            ExpressUi.Silhouette.HEAD, ExpressUi.Silhouette.CHEST, ExpressUi.Silhouette.LEGS, ExpressUi.Silhouette.FEET,
            ExpressUi.Silhouette.HEADSET};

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
     * Draws {@code panel}. {@code empty} holds head, chest, legs, feet and headset in that order (true draws the
     * silhouette: no item and no drag preview in it); {@code hovered} is the portrait part under the mouse, or null.
     * 绘制面板。{@code empty} 依次为头、胸、腿、脚与耳机（为真时画剪影：其中既无物品也无拖动预览）；{@code hovered} 为鼠标下的
     * 正面像部位，没有则为 null。
     */
    public static void paint(DrawContext context, TextRenderer font, InventoryScreenLayout.EquipmentPanel panel,
                             boolean[] empty, Portrait portrait, @Nullable BodyPart hovered) {
        InventoryScreenLayout.Rect box = panel.bounds();
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(),
                Text.translatable(TITLE_KEY).getString(), null);
        paintPortrait(context, panel, portrait, hovered);
        int armour = panel.armourWells().size();
        for (int i = 0; i < armour; i++) {
            well(context, panel.armourWells().get(i), SILHOUETTES[i], empty[i]);
        }
        well(context, panel.headsetWell(), SILHOUETTES[armour], empty[armour]);
    }

    private static void well(DrawContext context, InventoryScreenLayout.Point well, ExpressUi.Silhouette silhouette,
                             boolean empty) {
        ExpressUi.well(context, well.x(), well.y());
        if (empty) {
            ExpressUi.silhouette(context, well.x(), well.y(), silhouette);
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
