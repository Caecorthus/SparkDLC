/*
 * Derived from StarRailExpress SackGhostClient (renderRoleHud) and SackGhostEffects (renderVeil) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleRules;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationHud;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFx;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.RotationAxis;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the Sack Ghost's HUD by {@link SackGhostHudRules}: the two corner rows, the status panel and the gun warning
 * for the ghost itself, and the Veil's black hands for whoever a Veil art hit. One layer of
 * {@code RoleHudDispatcher.renderTail} (the {@code InGameHud.render} TAIL seam, which still runs under F1): the ghost's
 * texts hide on F1 through the rules, the Veil cover does not, since it is the art's blindness and not HUD text (the
 * Kidnapper control screen's precedent). Reads only what the server synced to this client: the local player's real
 * role, its owner-only {@link SackGhostComponent} and {@link SackGhostVictimComponent}. Texts are rebuilt once per
 * client tick, not per frame.
 * 按 {@link SackGhostHudRules} 绘制布袋鬼的 HUD：布袋鬼本人的角落两行、状态面板与枪械警示，以及被鬼遮眼诡物命中者看到的黑手。
 * 是 {@code RoleHudDispatcher.renderTail} 的一层（{@code InGameHud.render} TAIL 接缝，F1 下仍会执行）：布袋鬼的文字经由规则在
 * F1 时隐藏，鬼遮眼的遮挡不隐藏，因为它是诡物造成的失明而不是 HUD 文字（沿用迷药控制画面的先例）。只读取服务端同步给本客户端的
 * 内容：本地玩家的真实职业、仅本人同步的 {@link SackGhostComponent} 与 {@link SackGhostVictimComponent}。文字每客户端刻重建
 * 一次，而不是每帧。
 */
public final class SackGhostHud {
    private record Drawn(Text text, int width, int color) {
    }

    // Per-tick memo of the ghost's texts (render thread only). / 布袋鬼文字的每刻缓存（仅渲染线程）。
    private static long memoTick = Long.MIN_VALUE;
    private static Object memoLanguage;
    private static List<Drawn> cornerRows = List.of();
    private static List<Drawn> panelLines = List.of();
    /** Below 0: no bar. / 小于 0：没有进度条。 */
    private static float panelProgress;
    private static Drawn threat;
    private static Drawn danger;

    // The Veil's length as seen by this client (the server syncs only what is left). / 本客户端所见的鬼遮眼总时长。
    private static int veilTotal;
    private static int veilLastRemaining;

    private SackGhostHud() {
    }

    static void reset() {
        memoTick = Long.MIN_VALUE;
        memoLanguage = null;
        cornerRows = List.of();
        panelLines = List.of();
        threat = null;
        danger = null;
        veilTotal = 0;
        veilLastRemaining = 0;
    }

    /** The {@code RoleHudDispatcher.renderTail} layer. / {@code RoleHudDispatcher.renderTail} 的一层。 */
    public static void render(DrawContext context) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        renderGhost(context, client, player);
        renderVeil(context, client, player);
    }

    private static void renderGhost(DrawContext context, MinecraftClient client, ClientPlayerEntity player) {
        // Cheapest exit first: every other client leaves at the real-role check (getRole stays raw).
        // 先做开销最小的判断：其他所有客户端都在真实职业检查处返回（getRole 始终是真实身份）。
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (!SackGhostRules.isSackGhost(game.getRole(player))) {
            return;
        }
        SackGhostComponent ghost = SackGhostComponent.KEY.get(player);
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!SackGhostHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(), trainHudActive, true,
                GameFunctions.isPlayerPlayingAndAlive(player), NoellesTaotieSeekerBridge.isSwallowed(player),
                ghost.stage())) {
            return;
        }
        TextRenderer font = client.textRenderer;
        refresh(client, player, ghost, font);
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();

        // Corner rows: bottom up, lifted together by the widest. / 角落各行：自下而上，按最宽的一行一同抬升。
        int widest = 0;
        for (Drawn row : cornerRows) {
            widest = Math.max(widest, row.width());
        }
        for (int i = 0; i < cornerRows.size(); i++) {
            Drawn row = cornerRows.get(i);
            int y = SackGhostHudRules.rowY(i, width, height, widest, font.fontHeight);
            context.drawTextWithShadow(font, row.text(), SackGhostHudRules.rowX(width, row.width()), y, row.color());
            // Skill zone of the bottom-right HUD stack (rows go bottom up, so the last report is the top).
            // 右下角 HUD 堆叠的技能区（各行自下而上，因此最后一次上报即为顶部）。
            CornerHudStack.reportSkill(context, y);
        }

        renderPanel(context, client, font, width, height);

        if (threat != null) {
            MatrixStack matrices = context.getMatrices();
            float fit = SackGhostHudRules.threatFit(width, threat.width());
            // Under the realm timer panel and the task compass when either is up (both are top-centre HUD callbacks;
            // this frame's or the previous frame's reach). / 里世界倒计时面板或任务罗盘显示时排在其下方（两者都是顶部正中
            // 的 HUD 回调；取本帧或上一帧到达的位置）。
            int y = SackGhostHudRules.threatY(height,
                    Math.max(SackGhostRealmFx.panelBottom(), TaskNavigationHud.reachBottom()));
            matrices.push();
            matrices.translate((width - threat.width() * fit) / 2.0F, y, 0.0F);
            matrices.scale(fit, fit, 1.0F);
            context.drawTextWithShadow(font, threat.text(), 0, 0, threat.color());
            matrices.pop();
            if (danger != null) {
                float scale = SackGhostHudRules.DANGER_SCALE;
                matrices.push();
                matrices.translate((width - danger.width() * scale) / 2.0F,
                        y + SackGhostHudRules.DANGER_OFFSET_Y, 0.0F);
                matrices.scale(scale, scale, 1.0F);
                context.drawTextWithShadow(font, danger.text(), 0, 0, danger.color());
                matrices.pop();
            }
        }
    }

    private static void renderPanel(DrawContext context, MinecraftClient client, TextRenderer font, int width,
                                    int height) {
        if (panelLines.isEmpty()) {
            return;
        }
        int widest = 0;
        for (Drawn line : panelLines) {
            widest = Math.max(widest, line.width());
        }
        // Between the top-left corner block (figure, flag, tasks) and the bottom-left effect row.
        // 位于左上角区块（人形、旗帜、任务）与左下角效果行之间。
        SackGhostHudRules.Panel panel = SackGhostHudRules.panel(width, height, widest, panelLines.size(),
                font.fontHeight, TopLeftHud.reachBottom(), MoodleRules.rowY(height),
                SackGhostHudRules.panelScale(client.getWindow().getScaleFactor()));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(panel.x(), panel.y(), 0.0F);
        matrices.scale(panel.scale(), panel.scale(), 1.0F);
        int inner = panel.innerWidth();
        int padding = SackGhostHudRules.PANEL_PADDING;
        context.fill(0, 0, inner, panel.innerHeight(), SackGhostHudRules.PANEL_BACKGROUND);
        context.fill(0, 0, 1, panel.innerHeight(), SackGhostHudRules.PANEL_STRIPE);
        int y = padding;
        for (int i = 0; i < panelLines.size(); i++) {
            Drawn line = panelLines.get(i);
            float fit = SackGhostHudRules.lineFit(inner, line.width());
            matrices.push();
            matrices.translate(padding, y, 0.0F);
            matrices.scale(fit, fit, 1.0F);
            context.drawText(font, line.text(), 0, 0, line.color(), false);
            matrices.pop();
            y += font.fontHeight + SackGhostHudRules.PANEL_LINE_GAP;
            if (i == 0) {
                // The progress bar to the next stage hangs under the stage row. / 到下一阶段的进度条挂在阶段行下面。
                if (panelProgress >= 0.0F) {
                    int barWidth = inner - padding * 2;
                    context.fill(padding, y, padding + barWidth, y + SackGhostHudRules.BAR_HEIGHT,
                            SackGhostHudRules.BAR_BACKGROUND);
                    context.fill(padding, y, padding + Math.round(barWidth * panelProgress),
                            y + SackGhostHudRules.BAR_HEIGHT, SackGhostHudRules.BAR_COLOR);
                }
                y += SackGhostHudRules.BAR_BLOCK;
            }
        }
        matrices.pop();
    }

    /** Rebuilds the texts when the client tick or the language changed. / 客户端刻或语言变化时重建文字。 */
    private static void refresh(MinecraftClient client, ClientPlayerEntity player, SackGhostComponent ghost,
                                TextRenderer font) {
        // The HUD's own tick counter: it also runs while the world's time is frozen (time stop, /tick freeze), when the
        // crosshair target and the inventory still change. / HUD 自己的刻计数：世界时间被冻结（时停、/tick freeze）时它仍在
        // 走，而此时准星目标与背包仍会变化。
        long tick = client.inGameHud.getTicks();
        Object language = Language.getInstance();
        if (tick == memoTick && language == memoLanguage) {
            return;
        }
        memoTick = tick;
        memoLanguage = language;
        SackGhostHudRules.State state = new SackGhostHudRules.State(ghost.stage(), ghost.fear(), ghost.population(),
                ghost.drawCooldown(), ghost.realmCooldown(), ghost.realmOpen(), ghost.realmRemaining(),
                ghost.markCount(), ghost.escapeCooldown(), ghost.escapeRemaining(), ghost.shroudRemaining(),
                ghost.echoRemaining(), countArts(player), ghost.threat(), ghost.bodyThreat());

        List<Drawn> corner = new ArrayList<>(2);
        for (SackGhostHudRules.Line row : SackGhostHudRules.cornerRows(state)) {
            corner.add(drawn(row, font));
        }
        cornerRows = corner;

        List<Drawn> panel = new ArrayList<>(6);
        // A member of a Rain-Prayer Village round has no substitute death, and its stage follows the clock: no sanity
        // count, no progress. / 祈雨村对局的成员没有替死，其阶段跟随时钟：没有心情值计数，也没有进度。
        boolean village = RainVillageRoundComponent.KEY.get(client.world).isMember(player);
        for (SackGhostHudRules.Line line : SackGhostHudRules.panelLines(state, crosshairTarget(client, ghost))) {
            if (!village) {
                panel.add(drawn(line, font));
            } else if (panel.isEmpty()) {
                panel.add(drawn(SackGhostHudRules.stageOnlyLine(state), font));
            } else if (!line.key().equals(SackGhostHudRules.ESCAPE_READY_KEY)) {
                panel.add(drawn(line, font));
            }
        }
        panelLines = panel;
        panelProgress = village ? -1.0F : SackGhostHudRules.stageProgress(state);

        String threatKey = SackGhostHudRules.threatKey(state.threat(), state.bodyThreat());
        if (threatKey == null) {
            threat = null;
            danger = null;
        } else {
            Text text = Text.translatable(threatKey);
            threat = new Drawn(text, font.getWidth(text), SackGhostHudRules.THREAT_COLOR);
            if (SackGhostHudRules.showsDanger(state.threat())) {
                Text sign = Text.translatable(SackGhostHudRules.DANGER_KEY);
                danger = new Drawn(sign, font.getWidth(sign), SackGhostHudRules.DANGER_COLOR);
            } else {
                danger = null;
            }
        }
    }

    private static Drawn drawn(SackGhostHudRules.Line line, TextRenderer font) {
        List<Object> args = new ArrayList<>(4);
        switch (line.keyHint()) {
            case ABILITY -> args.add(SparkDLCClient.abilityKeyText());
            case SECONDARY -> args.add(SecondaryAbilityController.secondaryKeyText());
            case NONE -> {
            }
        }
        args.addAll(line.numbers());
        if (line.stateKey() != null) {
            args.add(Text.translatable(line.stateKey()));
        }
        Text text = Text.translatable(line.key(), args.toArray());
        return new Drawn(text, font.getWidth(text), line.color());
    }

    /**
     * The player under the crosshair as the ghost's synced target line knows it; anyone the server did not list (a
     * teammate, a spectator, someone too far) gives no line.
     * 准星下的玩家在布袋鬼同步的目标行中的状态；服务端没有列出的人（队友、旁观者、太远的人）不产生目标行。
     */
    private static SackGhostHudRules.Target crosshairTarget(MinecraftClient client, SackGhostComponent ghost) {
        if (client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof PlayerEntity aimed) {
            SackGhostComponent.TargetMood mood = ghost.targetMood(aimed.getId());
            if (mood != null) {
                return new SackGhostHudRules.Target(true, mood.hasRealMood() ? mood.san() : -1,
                        mood.virtualHealth(), mood.marked());
            }
        }
        return SackGhostHudRules.Target.NONE;
    }

    /**
     * Arts carried, as the server's cap counts them: every inventory slot and the cursor. Reads the item only.
     * 携带的诡物数，与服务端上限的统计方式一致：背包全部格子加鼠标上的物品。只读取物品本身。
     */
    private static int countArts(ClientPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int count = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isArt(inventory.getStack(slot))) {
                count++;
            }
        }
        if (isArt(player.currentScreenHandler.getCursorStack())) {
            count++;
        }
        return count;
    }

    private static boolean isArt(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof GhostArtItem;
    }

    /**
     * The Veil's cover for the local victim: two black hands (palm and five fingers each) closing from both screen
     * sides. Any player can be hit by a Veil, so no role is read; drawn under F1 too.
     * 本地受害者看到的鬼遮眼遮挡：两只黑手（各有手掌与五指）从屏幕两侧合拢。任何玩家都可能被鬼遮眼命中，因此不读取职业；
     * F1 下同样绘制。
     */
    private static void renderVeil(DrawContext context, MinecraftClient client, ClientPlayerEntity player) {
        int remaining = SackGhostVictimComponent.KEY.get(player).veilTicks();
        veilTotal = SackGhostHudRules.veilTotal(veilTotal, veilLastRemaining, remaining);
        veilLastRemaining = remaining;
        SackGhostHudRules.Veil veil = SackGhostHudRules.veil(remaining, veilTotal,
                client.getRenderTickCounter().getTickDelta(false));
        if (veil == null || player.isSpectator()) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int color = veil.color();
        float reach = veil.reach(width);
        int palm = (int) (reach * 0.67F);
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(0.0F, 0.0F, 500.0F);
        for (int side = -1; side <= 1; side += 2) {
            matrices.push();
            matrices.translate(side < 0 ? 0.0F : width, height * 0.5F, 0.0F);
            matrices.scale(side < 0 ? 1.0F : -1.0F, 1.0F, 1.0F);
            context.fill(0, -height, palm, height, color);
            // Five long fingers tighten one after another; the bent tips and the thumb keep it a hand.
            // 五根长指依次收紧；弯曲的指尖与拇指让它仍看得出是一只手。
            for (int finger = 0; finger < 5; finger++) {
                matrices.push();
                float spread = (finger - 2) * (height * 0.18F);
                matrices.translate(palm - 4, spread, 0.0F);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((finger - 2) * (9.0F - veil.close() * 4.0F)));
                int length = (int) (reach * (finger == 4 ? 0.42F : 0.61F - Math.abs(finger - 2) * 0.04F));
                int thick = Math.max(5, (int) (height * 0.1F));
                context.fill(-5, -thick, length, thick, color);
                matrices.translate(length - 3, 0.0F, 0.0F);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(finger < 2 ? 20.0F : -20.0F));
                context.fill(-2, -thick + 2, thick + 5, thick - 2, color);
                matrices.pop();
            }
            matrices.pop();
        }
        matrices.pop();
    }
}
