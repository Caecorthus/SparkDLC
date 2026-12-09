/*
 * Derived from StarRailExpress RivalBladesFxClient at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesFxS2CPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Client of {@code sparkdlc:rival_blades_fx} (spec §7.7–7.8): hit / hurt / shield-break / parry feedback, the
 * victory overlay and the winner's fireworks, and the intro cue (handed to {@link RivalBladesIntro}). Screen shake and
 * the black fade belong to the two duellists only; everyone else keeps the words, the edge flash and the particles.
 * {@code sparkdlc:rival_blades_fx} 的客户端（规格 §7.7–7.8）：命中 / 受伤 / 破盾 / 格挡反馈、胜利画面与胜者礼花，以及开场提示
 * （交给 {@link RivalBladesIntro}）。震屏与黑幕只属于两名决斗者；其他人只看到文字、边缘闪光与粒子。
 */
public final class RivalBladesFxClient {
    static final int VICTORY_TICKS = 110;
    private static final int VICTORY_SUBTITLE_COLOR = 0xFFE8B0;
    private static final int VICTORY_FIREWORKS_COLOR = 0xFFD166;

    private static int victoryTicks;
    private static int victoryColor = 0xFFFFFF;
    private static @Nullable UUID victoryWinner;

    private RivalBladesFxClient() {
    }

    static void reset() {
        victoryTicks = 0;
        victoryWinner = null;
    }

    static void cancelVictory() {
        victoryTicks = 0;
    }

    static void apply(RivalBladesFxS2CPayload payload) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null) {
            return;
        }
        float strength = MathHelper.clamp(payload.strength(), 0.0F, 1.5F);
        boolean duellist = RivalDuelWorldComponent.entry(self) != null;
        switch (payload.event()) {
            case RivalBladesFxS2CPayload.EVENT_INTRO_CUE -> RivalBladesIntro.begin(payload);
            case RivalBladesFxS2CPayload.EVENT_HIT -> {
                if (self.getUuid().equals(payload.actor())) {
                    RivalBladesFeedback.shake(0.14F + 0.22F * strength, 140L, false);
                    RivalBladesFeedback.punch(0.35F + 0.45F * strength);
                }
            }
            case RivalBladesFxS2CPayload.EVENT_HURT -> hurt(strength, false, duellist);
            case RivalBladesFxS2CPayload.EVENT_SHIELD_BREAK -> hurt(strength, true, duellist);
            case RivalBladesFxS2CPayload.EVENT_PARRY -> parry(client, payload, strength, duellist);
            case RivalBladesFxS2CPayload.EVENT_VICTORY -> victory(self, payload);
            case RivalBladesFxS2CPayload.EVENT_WINNER_FIREWORK -> fireworks(client, payload.origin());
            default -> {
            }
        }
    }

    private static void hurt(float strength, boolean shieldBroken, boolean duellist) {
        if (duellist) {
            RivalBladesFeedback.shake((shieldBroken ? 0.62F : 0.34F) + 0.30F * strength, shieldBroken ? 300L : 220L,
                    false);
            RivalBladesFeedback.punch(shieldBroken ? 1.25F : 0.85F);
        }
        RivalBladesFeedback.edgeFlash(shieldBroken ? 0xFFB347 : 0xFF4D4D, shieldBroken ? 620L : 360L,
                shieldBroken ? 0.95F : 0.62F);
    }

    private static void parry(MinecraftClient client, RivalBladesFxS2CPayload payload, float strength,
                              boolean duellist) {
        if (duellist) {
            RivalBladesFeedback.shake(0.45F + 0.55F * strength, 320L, true);
            RivalBladesFeedback.punch(1.4F);
        }
        RivalBladesFeedback.edgeFlash(0xFFF3B0, 420L, 0.85F);
        Vec3d origin = payload.origin();
        if (client.world == null || client.player == null || client.player.squaredDistanceTo(origin) > 40.0 * 40.0) {
            return;
        }
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2.0 * i / 16.0;
            double dx = Math.cos(angle) * 0.55;
            double dy = Math.sin(angle) * 0.55;
            client.world.addParticle(ParticleTypes.ELECTRIC_SPARK, origin.x + dx, origin.y + dy, origin.z, 0, 0, 0);
            if (i % 2 == 0) {
                client.world.addParticle(ParticleTypes.END_ROD, origin.x + dx * 0.6, origin.y + dy * 0.6, origin.z,
                        0, 0.02, 0);
            }
        }
    }

    private static void victory(ClientPlayerEntity self, RivalBladesFxS2CPayload payload) {
        victoryTicks = VICTORY_TICKS;
        victoryColor = payload.arg() & 0xFFFFFF;
        victoryWinner = payload.actor();
        // The winner, or the rival who just fell to it. / 胜者本人，或刚被其击败的宿敌。
        boolean duellist = self.getUuid().equals(payload.actor())
                || payload.actor().equals(RivalDuelWorldComponent.rivalOf(self));
        if (duellist) {
            RivalBladesFeedback.shake(0.9F, 520L, true);
            RivalBladesFeedback.fadeToBlack(0.55F);
            RivalBladesFeedback.punch(1.6F);
        }
        RivalBladesFeedback.edgeFlash(0xFFD166, 900L, 0.9F);
    }

    private static void fireworks(MinecraftClient client, Vec3d center) {
        if (client.world == null) {
            return;
        }
        for (int i = 0; i < 28; i++) {
            double angle = Math.PI * 2.0 * i / 28.0;
            double radius = 0.9 + (i % 4) * 0.25;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            client.world.addParticle(ParticleTypes.FIREWORK, x, center.y + 0.4, z, Math.cos(angle) * 0.05, 0.16,
                    Math.sin(angle) * 0.05);
            client.world.addParticle(ParticleTypes.END_ROD, x, center.y + 1.2 + (i % 3) * 0.3, z, 0, 0.10, 0);
        }
        for (int i = 0; i < 12; i++) {
            client.world.addParticle(ParticleTypes.TOTEM_OF_UNDYING, center.x, center.y + 0.4 + i * 0.22, center.z,
                    0, 0.05, 0);
        }
    }

    /** Client tick. / 客户端刻。 */
    static void tick() {
        if (victoryTicks > 0) {
            victoryTicks--;
        }
    }

    /** HUD pass: the victory words. / HUD 绘制：胜利文字。 */
    static void render(DrawContext context) {
        if (victoryTicks <= 0) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float progress = 1.0F - (float) victoryTicks / VICTORY_TICKS;
        float alpha = progress < 0.15F ? progress / 0.15F : MathHelper.clamp((1.0F - progress) / 0.35F, 0.0F, 1.0F);
        int a = Math.max(4, Math.round(alpha * 255.0F));
        int centerX = width / 2;
        int centerY = height / 2 - 30;
        String name = winnerName(client);
        Text title = name.isEmpty() ? Text.translatable("hud.sparkdlc.rival_blades.victory_generic")
                : Text.translatable("hud.sparkdlc.rival_blades.victory", name);
        context.getMatrices().push();
        context.getMatrices().translate(centerX, centerY, 0.0F);
        context.getMatrices().scale(2.0F, 2.0F, 1.0F);
        context.drawText(font, title, -font.getWidth(title) / 2, 0, a << 24 | victoryColor, true);
        context.getMatrices().pop();
        int sub = Math.max(4, Math.round(alpha * 200.0F)) << 24;
        context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.rival_blades.victory_subtitle"),
                centerX, centerY + 30, sub | VICTORY_SUBTITLE_COLOR);
        context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.rival_blades.victory_fireworks"),
                centerX, height - 70, sub | VICTORY_FIREWORKS_COLOR);
    }

    private static String winnerName(MinecraftClient client) {
        UUID winner = victoryWinner;
        if (winner == null) {
            return "";
        }
        if (client.world != null) {
            PlayerEntity player = client.world.getPlayerByUuid(winner);
            if (player != null) {
                return player.getName().getString();
            }
        }
        if (client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(winner);
            if (entry != null) {
                return entry.getProfile().getName();
            }
        }
        return "";
    }
}
