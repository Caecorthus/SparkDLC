package dev.caecorthus.sparkdlc.client.hud.rolecard;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.client.render.MobileGlProfile;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;

/**
 * A first-person prop, not an inventory stack. Only the name and reveal are personal; the QR encodes “SPARKDLC:07”.
 * 第一人称演出道具，不进入背包。姓名和阵营按本人显示，二维码只含固定文字“SPARKDLC:07”。
 */
final class BoardingPass {
    private static final Identifier PHONE = SparkDLC.id("textures/gui/boarding/phone.png");
    private static final Identifier CODE = SparkDLC.id("textures/gui/boarding/code.png");
    private static final String KEY = "hud.sparkdlc.boarding.";
    private static final int INK = 0xFF091D36;
    private static final int MINT = 0xFF00856F;
    private static final Identifier BACK = SparkDLC.id("textures/gui/boarding/phone_back.png");
    private static final Identifier BADGE = SparkDLC.id("textures/gui/boarding/credential.png");
    private static final int CHECK_PHONE = DrawPreview.ENTRANCE_TICKS + 3 * 20;
    private static final int RAISE_TICKS = 19;
    static final int PHONE_READY = CHECK_PHONE + RAISE_TICKS;
    private static final int LOWER_TICKS = 15;
    private static final float READING_HEIGHT = 0.82F;

    private BoardingPass() {
    }

    static void draw(DrawContext context, ClientPlayerEntity player, float age, PlatformRoute route, Identifier faction) {
        boolean reveal = age >= DrawPreview.ENTRANCE_TICKS;
        boolean badge = !reveal && route == PlatformRoute.STAFF;
        if (!reveal && !badge && route != PlatformRoute.GATE) {
            return;
        }
        float start = reveal ? CHECK_PHONE : badge ? 33 : 24;
        float end = reveal ? DrawPreview.FACTION_TICKS - 4 : badge ? PlatformRoute.BADGE_READ + 24 : TicketGate.SCAN + 26;
        if (age <= start || age >= end) {
            return;
        }
        float travel = 1 - PlatformRoute.ease(age, start, start + RAISE_TICKS)
                + PlatformRoute.ease(age, end - LOWER_TICKS, end);
        boolean scanning = !reveal && !badge;
        int side = PlatformRoute.hand();
        float turn = scanning ? PlatformRoute.ease(age, 64, TicketGate.SCAN - 3) : 0;
        float roll = scanning ? -side * 180.0F * PlatformRoute.ease(age, 63, 81) : 0;
        float edgeOn = MathHelper.sin(Math.abs(roll) * MathHelper.RADIANS_PER_DEGREE);
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float size = reveal ? READING_HEIGHT : badge ? 0.44F : 0.65F - turn * 0.12F;
        float scale = Math.min(height * size / (badge ? 82 : 252), width * 0.78F / 128.0F);
        float offset = reveal ? 0 : badge ? -0.04F : 0.24F;
        float down = reveal ? 0.51F : badge ? 0.64F : 0.54F;
        if (turn > 0) {
            // Project the actual reader. Its screen position moves with the player's glance and the main arm.
            // 投影真实读头位置，随玩家低头和惯用手变化。
            Vector3f reader = new Vector3f(8 - side * TicketGate.READER_X, TicketGate.READER_Y, TicketGate.READER_Z);
            PlatformRoute.GATE.camera(Math.min(age, TicketGate.SCAN + 10)).transformPosition(reader);
            float factor = -0.5F / (reader.z * PlatformScene.HALF_FRAME);
            offset = MathHelper.lerp(turn, offset, side * reader.x * factor);
            down = MathHelper.lerp(turn, down, 0.47F - reader.y * factor);
        }
        // Roll inward before lowering onto the reader: left for a right hand, mirrored for a left hand.
        // 先向内翻腕，再压到读头上。右手向左，左手镜像。
        offset -= 0.14F * edgeOn;
        float grip = 62 - 46 * edgeOn;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        try {
            matrices.translate(width / 2.0F + side * height * (offset + travel * 0.24F), height * (down + travel), 320);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (travel * 24 - 2 - 16 * turn)));
            matrices.scale(scale, scale, 1.0F);
            matrices.translate(-64, badge ? -41 : -126, 0);
            float wrist = badge ? 68 : 157 - 25 * turn;
            arm(context, player, side, grip, wrist, badge ? 1 : READING_HEIGHT / size, turn);
            RenderSystem.enableBlend();
            if (badge) {
                credential(context, player);
            } else {
                phone(context, player, travel, roll, turn, reveal, faction);
            }
            context.draw();
        } finally {
            matrices.pop();
        }
    }

    private static void credential(DrawContext context, ClientPlayerEntity player) {
        context.drawTexture(BADGE, 0, 0, 128, 82, 0, 0, 512, 328, 512, 328);
        context.getMatrices().translate(0, 0, 2);
        PlayerSkinDrawer.draw(context, player.getSkinTextures(), 8, 31, 33);
        label(context, Text.translatable(KEY + "staff"), 84, 34, 72, 1.1F, INK);
        label(context, Text.literal(player.getGameProfile().getName()), 84, 48, 72, 1.0F, INK);
    }

    private static void phone(DrawContext context, ClientPlayerEntity player, float travel, float roll, float turn,
                              boolean reveal, Identifier faction) {
        MatrixStack matrices = context.getMatrices();
        matrices.translate(64, 126, 0);
        float lower = PlatformRoute.ease(turn, 0.45F, 1);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(travel * 18 - lower * 60));
        // Roll about the long edge. The side rail bridges the two faces without ever mirroring the QR.
        // 绕长轴侧翻。用侧边框衔接正反两面，不让二维码镜像。
        boolean back = Math.abs(roll) >= 90;
        if (roll != 0) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(roll));
            float side = Math.signum(roll);
            matrices.translate(-side * 62, 0, 0);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * 90));
            context.fill(-5, -116, 5, 116, 0xFF374A65);
            context.fill(-3, -116, -2, 116, 0xFF8699AE);
            matrices.pop();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(back ? roll - side * 180 : roll));
            matrices.translate(0, 0, 5);
        }
        matrices.translate(-64, -126, 0);
        if (back) {
            context.drawTexture(BACK, 0, 0, 128, 252, 0, 0, 256, 504, 256, 504);
            return;
        }
        context.drawTexture(PHONE, 0, 0, 128, 252, 0, 0, 512, 1008, 512, 1008);
        matrices.translate(0, 0, 2);
        ticket(context, player);
        if (reveal) {
            reveal(context, faction);
        } else {
            context.drawTexture(CODE, 24, 115, 80, 80, 0, 0, 320, 320, 320, 320);
            label(context, Text.translatable(KEY + "code"), 64, 207, 90, 1.0F, 0xFF1157C6);
        }
    }

    private static void reveal(DrawContext context, Identifier faction) {
        int color = SparkFactionApi.getFaction(faction).map(definition -> definition.color() | 0xFF000000).orElse(0xFFFFFFFF);
        String status = faction.equals(FactionIds.CIVILIAN) ? "checked" : "arrived";
        label(context, Text.translatable(KEY + status), 64, 171, 90, 1.0F, MINT);
        context.fill(16, 185, 112, 211, INK);
        Text name = factionName(faction).copy().withColor(color & 0xFFFFFF);
        label(context, Text.translatable(KEY + "faction", name), 64, 198, 90, 1.55F, 0xFFFFFFFF);
    }

    private static void arm(DrawContext context, ClientPlayerEntity player, int side, float grip,
                            float wrist, float modelScale, float turn) {
        if (!(MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(player)
                instanceof PlayerEntityRenderer renderer)) {
            return;
        }
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        try {
            matrices.translate(64 + side * grip, wrist, -128);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-side * (32.0F - 16.0F * turn)));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(24.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 22.0F));
            // Vanilla's arm extends from the shoulder to y=12 model pixels. Pin the wrist to the phone.
            // 原版手臂从肩部延伸至模型第 12 像素，把手腕固定在手机边缘。
            float scale = 258.0F * modelScale;
            matrices.scale(scale, -scale, scale);
            matrices.translate(side * 6.0F / 16.0F, -12.0F / 16.0F, 0.0F);
            if (side > 0) {
                renderer.renderRightArm(matrices, context.getVertexConsumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, player);
            } else {
                renderer.renderLeftArm(matrices, context.getVertexConsumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, player);
            }
            context.draw();
        } finally {
            matrices.pop();
        }
    }

    private static void ticket(DrawContext context, ClientPlayerEntity player) {
        label(context, Text.translatable(KEY + "app"), 54, 30, 42, 1.0F, 0xFFFFFFFF);
        label(context, Text.translatable(KEY + "ticket"), 98, 30, 36, 0.9F, 0xFFFFFFFF);
        label(context, Text.translatable(KEY + "train"), 48, 56, 61, 1.2F, 0xFFFFFFFF);
        label(context, Text.translatable(KEY + "platform"), 99, 73, 28, 1.0F, INK);
        PlayerSkinDrawer.draw(context, player.getSkinTextures(), 23, 90, 14);
        label(context, Text.literal(player.getGameProfile().getName()), 74, 97, 65, 1.1F, INK);
    }

    private static void label(DrawContext context, Text text, int x, int y, int width, float size, int color) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int length = font.getWidth(text);
        float scale = Math.min(MobileGlProfile.mobileGl() ? 1.0F : size, width / (float) Math.max(1, length));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 1);
        matrices.scale(scale, scale, 1.0F);
        context.drawText(font, text, -length / 2, -font.fontHeight / 2, color, false);
        matrices.pop();
    }

    private static Text factionName(Identifier faction) {
        if (faction.equals(FactionIds.CIVILIAN) || faction.equals(FactionIds.KILLER) || faction.equals(FactionIds.NEUTRAL)
                || faction.equals(SparkDlcFactions.JIAHAO) || faction.equals(SparkDlcFactions.WITCH)) {
            return Text.translatable("hud.sparkdlc.tarot.faction." + faction.getPath());
        }
        return SparkFactionApi.getFaction(faction)
                .map(definition -> Text.translatableWithFallback(definition.translationKeyPrefix(), faction.getPath()))
                .orElseGet(() -> Text.literal(faction.getPath()));
    }
}
