/*
 * Derived from StarRailExpress RivalBladesHud at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleRules;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesClashStateS2CPayload;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The duellist's own HUD (spec §7.9), from its owner-synced {@link RivalBladesPlayerComponent} and the duel table:
 * <ul>
 *   <li>while DUELING, a bottom-left block above the status-effect row: the rival, the shields, the tier, the next
 *   tactical item and the combat time it still needs, and the out-of-combat state (no-penalty time left, the countdown to
 *   the next 2-shield loss, or the loss running);</li>
 *   <li>while the winner has not chosen: one line with the Role Skill 2 key that opens the choice again;</li>
 *   <li>during a clash: the tug bar from {@code sparkdlc:rival_blades_clash_state} with the key to press.</li>
 * </ul>
 * Hidden with F1, outside an active round, for spectators, and while the opening camera runs.
 * 决斗者本人的 HUD（规格 §7.9），读取仅本人同步的 {@link RivalBladesPlayerComponent} 与决斗表：
 * <ul>
 *   <li>决斗中：状态效果行上方的左下角区块，显示宿敌、护盾、阶位、下一件战术道具及还需交手的时间，以及脱战状态（剩余的不惩罚
 *   时间、距下次掉 2 层盾的倒计时，或惩罚进行中）；</li>
 *   <li>胜者尚未选择时：一行提示，写明重新打开选择的“职业技能 2”按键；</li>
 *   <li>拼刀时：依据 {@code sparkdlc:rival_blades_clash_state} 绘制的角力条与要按的键。</li>
 * </ul>
 * 按 F1、不在进行中的对局、旁观时以及开场镜头期间隐藏。
 */
public final class RivalBladesHud {
    private static final int LEFT = 12;
    private static final int GAP_ABOVE_MOODLES = 6;
    private static final int PANEL = 0x77101218;
    private static final int TARGET_COLOR = 0xFFFF5555;
    private static final int SHIELD_COLOR = 0xFF55FFFF;
    private static final int TIER_CRIMSON = 0xFFFF6677;
    private static final int TIER_AZURE = 0xFF66B2FF;
    private static final int ITEM_COLOR = 0xFFDDDDDD;
    private static final int GRACE_COLOR = 0xFF88CCFF;
    private static final int DRAIN_WARN = 0xFFFFAA33;
    private static final int DRAIN_DANGER = 0xFFFF4444;
    private static final int PENDING_COLOR = 0xFFFFD166;
    /** Show the drain countdown once this long without combat (StarRailExpress: 5 s). / 脱战这么久后显示倒计时。 */
    private static final int DRAIN_SHOW_AFTER_TICKS = 100;
    /** A clash state older than this is dropped (a lost end packet). / 超过此刻数未更新的拼刀状态被丢弃。 */
    private static final int CLASH_STALE_TICKS = 10;

    private record Line(Text text, int color) {
    }

    private static @Nullable RivalBladesClashStateS2CPayload clash;
    private static long clashReceivedAt;

    private RivalBladesHud() {
    }

    static void reset() {
        clash = null;
    }

    static void applyClash(RivalBladesClashStateS2CPayload state) {
        MinecraftClient client = MinecraftClient.getInstance();
        clash = state.active() ? state : null;
        clashReceivedAt = client.world == null ? 0L : client.world.getTime();
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden || RivalBladesIntro.cameraActive()) {
            return;
        }
        Duellist row = RivalDuelWorldComponent.entry(player);
        if (row == null) {
            clash = null;
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean trainHud = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || game.getFade() > 0 || !trainHud
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        TextRenderer font = client.textRenderer;
        RivalBladesClashStateS2CPayload state = clash;
        if (state != null) {
            if (client.world.getTime() - clashReceivedAt > CLASH_STALE_TICKS) {
                clash = null;
            } else {
                renderClash(context, font, state);
            }
        }
        if (row.phase() == Phase.DUELING) {
            drawLines(context, font, duelLines(client, row, RivalBladesPlayerComponent.KEY.get(player)));
        } else if (row.phase() == Phase.WON_PENDING) {
            drawLines(context, font, List.of(new Line(Text.translatable("hud.sparkdlc.rival_blades.pending",
                    SecondaryAbilityController.secondaryKeyText()), PENDING_COLOR)));
        }
    }

    private static List<Line> duelLines(MinecraftClient client, Duellist row, RivalBladesPlayerComponent duel) {
        List<Line> lines = new ArrayList<>(5);
        if (row.rival() != null) {
            lines.add(new Line(Text.translatable("hud.sparkdlc.rival_blades.target", name(client, row.rival())),
                    TARGET_COLOR));
        }
        lines.add(new Line(Text.translatable("hud.sparkdlc.rival_blades.shields", duel.shields()), SHIELD_COLOR));
        lines.add(new Line(Text.translatable("hud.sparkdlc.rival_blades.tier", duel.tier(), RivalBladesRules.MAX_TIER),
                row.side() == RivalBladesRules.SIDE_AZURE ? TIER_AZURE : TIER_CRIMSON));
        lines.add(new Line(itemLine(duel), ITEM_COLOR));
        Line drain = drainLine(duel);
        if (drain != null) {
            lines.add(drain);
        }
        return lines;
    }

    private static Text itemLine(RivalBladesPlayerComponent duel) {
        int stage = duel.itemGrantStage();
        int due = RivalBladesRules.nextItemGrantTicks(stage);
        if (due < 0) {
            return Text.translatable("hud.sparkdlc.rival_blades.items_refill");
        }
        Text item = switch (stage) {
            case 0 -> Text.translatable("hud.sparkdlc.rival_blades.slime_or_incendiary");
            case 1 -> name(duel.slimeFirst() ? SparkDlcItems.incendiaryGrenade() : SparkDlcItems.slimeGrenade());
            case 2 -> name(WatheItems.GRENADE);
            default -> name(WatheItems.REVOLVER);
        };
        int seconds = MathHelper.ceil(Math.max(0, due - duel.combatActiveTicks()) / 20.0F);
        return Text.translatable("hud.sparkdlc.rival_blades.next_item", item, seconds);
    }

    private static @Nullable Line drainLine(RivalBladesPlayerComponent duel) {
        int elapsed = duel.duelElapsedTicks();
        if (elapsed < RivalBladesRules.DRAIN_GRACE_TICKS) {
            int seconds = MathHelper.ceil((RivalBladesRules.DRAIN_GRACE_TICKS - elapsed) / 20.0F);
            return new Line(Text.translatable("hud.sparkdlc.rival_blades.grace", seconds), GRACE_COLOR);
        }
        int idle = duel.outOfCombatTicks();
        if (idle <= DRAIN_SHOW_AFTER_TICKS) {
            return null;
        }
        int remain = RivalBladesRules.DRAIN_AFTER_TICKS - idle;
        if (remain <= 0) {
            return new Line(Text.translatable("hud.sparkdlc.rival_blades.drain_active",
                    RivalBladesRules.DRAIN_INTERVAL_TICKS / 20, RivalBladesRules.DRAIN_SHIELDS), DRAIN_DANGER);
        }
        return new Line(Text.translatable("hud.sparkdlc.rival_blades.drain_soon", MathHelper.ceil(remain / 20.0F),
                RivalBladesRules.DRAIN_SHIELDS), remain > 100 ? DRAIN_WARN : DRAIN_DANGER);
    }

    private static void drawLines(DrawContext context, TextRenderer font, List<Line> lines) {
        if (lines.isEmpty()) {
            return;
        }
        int lineHeight = font.fontHeight + 3;
        int bottom = MoodleRules.rowY(context.getScaledWindowHeight()) - GAP_ABOVE_MOODLES - font.fontHeight;
        int top = bottom - (lines.size() - 1) * lineHeight;
        int widest = 0;
        for (Line line : lines) {
            widest = Math.max(widest, font.getWidth(line.text()));
        }
        context.fill(LEFT - 4, top - 4, LEFT + widest + 5, bottom + font.fontHeight + 3, PANEL);
        int y = top;
        for (Line line : lines) {
            context.drawTextWithShadow(font, line.text(), LEFT, y, line.color());
            y += lineHeight;
        }
    }

    private static void renderClash(DrawContext context, TextRenderer font, RivalBladesClashStateS2CPayload state) {
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2 - 58;
        int barW = 180;
        int barH = 12;
        int left = cx - barW / 2;
        context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.rival_blades.clash_title",
                state.opponentName()), cx, cy - 16, 0xFFFFD166);
        context.fill(left - 2, cy - 2, left + barW + 2, cy + barH + 2, 0xCC101218);
        float ratio = MathHelper.clamp((state.gauge() + 100.0F) / 200.0F, 0.05F, 0.95F);
        int split = left + Math.round(barW * ratio);
        boolean azure = state.mySide() == RivalBladesRules.SIDE_AZURE;
        context.fill(left, cy, split, cy + barH, azure ? 0xFF2D8BFF : 0xFFE63946);
        context.fill(split, cy, left + barW, cy + barH, azure ? 0xFFE63946 : 0xFF2D8BFF);
        context.fill(split - 1, cy - 2, split + 1, cy + barH + 2, 0xFFFFFFFF);
        float time = state.maxTicks() > 0
                ? MathHelper.clamp((float) state.remainingTicks() / state.maxTicks(), 0.0F, 1.0F) : 0.0F;
        context.fill(left, cy + barH + 3, left + Math.round(barW * time), cy + barH + 5, 0xFFFFD166);
        boolean right = state.expectedInput() == RivalBladesRules.CLASH_INPUT_B;
        Text prompt = Text.translatable(right ? "hud.sparkdlc.rival_blades.clash_right"
                : "hud.sparkdlc.rival_blades.clash_left", state.streak());
        context.drawCenteredTextWithShadow(font, prompt, cx, cy + barH + 10, right ? 0xFF55DDFF : 0xFFFF6677);
    }

    private static Text name(Item item) {
        return item.getName();
    }

    private static Text name(MinecraftClient client, UUID id) {
        if (client.world != null) {
            PlayerEntity player = client.world.getPlayerByUuid(id);
            if (player != null) {
                return player.getDisplayName();
            }
        }
        if (client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(id);
            if (entry != null) {
                return Text.literal(entry.getProfile().getName());
            }
        }
        return Text.literal("???");
    }
}
