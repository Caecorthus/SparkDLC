package dev.caecorthus.sparkdlc.client.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * The Pathogen Moment's bottom-right line (owner 2026-12-13, 「右下角可以看病原时刻开启进度」), a skill-zone element of
 * {@link CornerHudStack}, so it sits above the cooldown row NoellesRoles draws for the Pathogen. Living Pathogens only.
 * Until the moment starts it reads 「病原时刻：感染 x/y · 病毒 a/b」 from the server-synced
 * {@link PathogenMomentWorldComponent} (y = living non-Pathogens minus the quota, b = the quota); once it has started,
 * a short 「病原时刻」. Right-aligned; lifted above the hotbar column when it would reach it.
 * 病原时刻的右下角行（所有者 2026-12-13，「右下角可以看病原时刻开启进度」），是 {@link CornerHudStack} 技能区的元素，因此位于
 * NoellesRoles 为病原体绘制的冷却行之上。只对存活病原体显示。时刻开始前显示「病原时刻：感染 x/y · 病毒 a/b」，数据来自服务端
 * 同步的 {@link PathogenMomentWorldComponent}（y = 存活非病原体人数减名额，b = 名额）；开始后显示简短的「病原时刻」。右对齐；会伸入
 * 快捷栏列时抬升到其上方。
 */
final class PathogenMomentHud {
    static final String PROGRESS_KEY = "hud.sparkdlc.pathogen.moment_progress";
    static final String ACTIVE_KEY = "hud.sparkdlc.pathogen.moment_active";
    /** NoellesRoles' Pathogen lime. / NoellesRoles 病原体的亮绿色。 */
    private static final int PROGRESS_COLOR = 0xFF7FFF00;
    private static final int ACTIVE_COLOR = 0xFF1E8C1E;

    private PathogenMomentHud() {
    }

    static void render(CornerHudStack.Slot slot) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !PathogenVisibility.isPathogen(player)
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean trainHud = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || game.getFade() > 0 || !trainHud) {
            return;
        }
        PathogenMomentWorldComponent moment = PathogenMomentWorldComponent.KEY.get(client.world);
        Text text = moment.isActive()
                ? Text.translatable(ACTIVE_KEY)
                : Text.translatable(PROGRESS_KEY, moment.infected(), moment.infectedNeeded(), moment.carriers(),
                        moment.carriersNeeded());
        int color = moment.isActive() ? ACTIVE_COLOR : PROGRESS_COLOR;
        TextRenderer font = client.textRenderer;
        DrawContext context = slot.context();
        int width = context.getScaledWindowWidth();
        int textWidth = font.getWidth(text);
        int x = FiendDashHudRules.rowX(width, textWidth);
        int ceiling = FiendDashHudRules.overlapsHotbar(width, x) ? FiendDashHudRules.LIFTED_BOTTOM_OFFSET : 0;
        int y = slot.row(font.fontHeight, ceiling);
        context.drawTextWithShadow(font, text, x, y, color);
    }
}
