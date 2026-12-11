package dev.caecorthus.sparkdlc.client.role.killer.dio;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.killer.dio.DioComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioFedBodyComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Draws Dio's owner-only HUD ({@link DioHudRules}): the time-stop row in the corner slot, the feeds / Final Carnival
 * row above it, and the feed hint under the crosshair. Reads only the local player's real synced role, his owner-only
 * {@link DioComponent} (ticks counted against the client world clock, which stands still in a time stop like the
 * server's) and the everyone-synced mark on the body he looks at. Called by {@link DioClientModule} only on a
 * confirmed SparkDLC server. Role-owned presentation: never the {@code gui.sparkdlc.skills} panel.
 * 绘制迪奥仅本人可见的 HUD（{@link DioHudRules}）：角落位的时停行、其上的吸食 / 最后的狂欢行，以及准星下方的吸食提示。只读取
 * 本地玩家同步的真实职业、其仅本人同步的 {@link DioComponent}（刻数依据客户端世界时钟计算，它与服务端一样在时停中静止）以及他
 * 所看尸体上同步给所有人的标记。仅在已确认的 SparkDLC 服务器上由 {@link DioClientModule} 调用。属于职业自有展示：绝不进入
 * {@code gui.sparkdlc.skills} 面板。
 */
public final class DioHud {
    // Render-thread caches keyed on the line, the key text, the Language, the font renderer and the glyph options.
    // 渲染线程缓存，键为该行、按键文本、Language、字体渲染器与字形选项。
    private static final CachedHudText<DioHudRules.Line> TIME_STOP = cache();
    private static final CachedHudText<DioHudRules.Line> CARNIVAL = cache();

    private DioHud() {
    }

    private static CachedHudText<DioHudRules.Line> cache() {
        return new CachedHudText<>(DioHud::text, DioHudRules.Line::seconds,
                line -> DioHudRules.measuredSeconds(line.seconds()));
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // Cheapest exit first: every other client leaves at the real-role check (getRole stays raw).
        // 先做开销最小的判断：其他所有客户端都在真实职业检查处返回（getRole 始终是真实身份）。
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean dio = DioRules.isDio(game.getRole(player));
        if (!dio) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!DioHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(), trainHudActive, dio,
                GameFunctions.isPlayerPlayingAndAlive(player), NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        DioComponent state = DioComponent.KEY.get(player);
        long now = client.world.getTime();
        DioHudRules.Line lower = DioHudRules.timeStopLine(state.timeStopCooldownRemaining(now), state.charges());
        DioHudRules.Line upper = DioHudRules.carnivalLine(state.carnivalRemaining(now), state.carnivalActive(),
                state.carnivalReady(), state.feeds());
        TextRenderer renderer = client.textRenderer;
        TIME_STOP.update(lower, lower.keyHint() ? SparkDLCClient.abilityKeyText() : null, renderer);
        CARNIVAL.update(upper, null, renderer);
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int widest = Math.max(TIME_STOP.measuredWidth(), CARNIVAL.measuredWidth());
        context.drawTextWithShadow(renderer, TIME_STOP.text(), DioHudRules.rowX(width, TIME_STOP.width()),
                DioHudRules.rowY(0, width, height, widest, renderer.fontHeight), lower.color());
        int upperY = DioHudRules.rowY(1, width, height, widest, renderer.fontHeight);
        context.drawTextWithShadow(renderer, CARNIVAL.text(), DioHudRules.rowX(width, CARNIVAL.width()), upperY,
                upper.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, upperY);

        Text hint = hint(client, player, state);
        if (hint != null) {
            context.drawCenteredTextWithShadow(renderer, hint, width / 2, height / 2 + DioHudRules.HINT_OFFSET_Y,
                    DioHudRules.HINT_COLOR);
        }
    }

    private static @Nullable Text hint(MinecraftClient client, ClientPlayerEntity player, DioComponent state) {
        if (state.isFeeding()) {
            return Text.translatable(DioHudRules.FEEDING_KEY);
        }
        boolean body = client.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof PlayerBodyEntity;
        if (!body) {
            return null;
        }
        PlayerBodyEntity target = (PlayerBodyEntity) ((EntityHitResult) client.crosshairTarget).getEntity();
        return DioHudRules.showsFeedHint(false, player.getMainHandStack().isEmpty(), true,
                DioFedBodyComponent.isFed(target), player.squaredDistanceTo(target))
                ? Text.translatable(DioHudRules.FEED_HINT_KEY) : null;
    }

    private static Text text(DioHudRules.Line line, int seconds, @Nullable Text keyText) {
        if (line.keyHint()) {
            return Text.translatable(line.key(), keyText, line.count());
        }
        if (seconds >= 0 && line.count() >= 0) {
            return Text.translatable(line.key(), seconds, line.count());
        }
        if (seconds >= 0) {
            return Text.translatable(line.key(), seconds);
        }
        return line.count() >= 0 ? Text.translatable(line.key(), line.count()) : Text.translatable(line.key());
    }
}
