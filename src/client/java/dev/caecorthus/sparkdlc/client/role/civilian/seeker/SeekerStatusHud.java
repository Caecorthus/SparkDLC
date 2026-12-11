package dev.caecorthus.sparkdlc.client.role.civilian.seeker;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.civilian.seeker.remote.SeekerRemoteViewClient;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Language;

import java.util.List;

/**
 * The device holder's bottom-right status line (the car while it is out: deployed with its battery, or swallowed;
 * camera count; mark countdown), shown to whoever holds device state (a Seeker from the loadout on, anybody else once
 * a car or camera of theirs is out; no role is read). It reads only the local player's own owner-synced
 * {@code sparkdlc:seeker_status}; the server stays authoritative and other clients never receive these values. The
 * car item's cooldown is not read and has no segment (owner 2026-12-09: item cooldowns left the bottom-right corner,
 * which shows active-skill cooldowns only; the car's cooldown stays on its hotbar slot), so with the car in hand, no
 * camera and no mark nothing is drawn. The line never names a player, hides under F1 or without Wathe's HUD, and
 * yields to the CCTV/possession overlay. It is never part of the witch skill inventory panel.
 * 设备持有者右下角状态行（已投入使用的小车：已部署及其电量，或被吞下；摄像头数量；标记倒计时），对任何持有设备状态的人
 * 显示（搜寻者自获得开局装备起，其他人则在自己的小车或摄像头投入使用之后；不读取职业）。只读取本地玩家自己的、
 * 仅同步给拥有者的 {@code sparkdlc:seeker_status}；服务端保持权威，其他客户端永远收不到这些值。不读取小车物品的冷却，
 * 也没有对应片段（所有者 2026-12-09：物品冷却不再显示在右下角，右下角统一只显示主动技能的冷却；小车的冷却仍显示在它的
 * 快捷栏格子上），因此小车在手中、没有摄像头也没有标记时什么都不绘制。该行从不显示玩家名字，F1 或 Wathe HUD 隐藏时
 * 不显示，并让位于 CCTV/附身叠加层。它从不属于魔女技能背包面板。
 */
public final class SeekerStatusHud {
    private static boolean registered;
    // Render-thread cache of the last line: the Text is a pure function of the snapshot, the active Language (every
    // resource reload installs a new one) and the font renderer, so it is rebuilt and re-measured only when one changes.
    // 渲染线程上的上一行缓存：文本只取决于快照、当前 Language（每次资源重载都会换新实例）与字体渲染器，
    // 因此只在其中之一变化时重建并重新测量宽度。
    // The key also holds the font glyph options (`HudFontOptions`), which a toggle changes without a reload.
    // 键还包含字形选项（`HudFontOptions`），切换它们不会触发资源重载。
    private static SeekerHudRules.Snapshot cachedSnapshot;
    private static Language cachedLanguage;
    private static TextRenderer cachedRenderer;
    private static int cachedFontOptions = -1;
    private static Text cachedLine;
    private static int cachedWidth;

    private SeekerStatusHud() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        HudRenderCallback.EVENT.register(SeekerStatusHud::sparkdlc$render);
    }

    private static void sparkdlc$render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // HudRenderCallback still fires under F1, unlike Wathe's own HUD layer; follow both.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；两者都要遵循。
        boolean watheHud = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean remoteOverlay = SeekerRemoteViewClient.isActive() || SeekerClientState.isInSession();
        if (!SeekerHudRules.visible(SparkDlcServerConnection.isConfirmedServer(), client.options.hudHidden,
                watheHud, SeekerClientState.holdsDeviceState(), GameFunctions.isPlayerPlayingAndAlive(player),
                remoteOverlay)) {
            return;
        }
        if (SeekerClientState.own() == null) {
            return;
        }
        int markTicks = SeekerClientState.markTarget() == null ? 0 : SeekerClientState.markRemainingTicks();
        SeekerHudRules.Snapshot snapshot = new SeekerHudRules.Snapshot(SeekerClientState.carState(),
                SeekerClientState.carBattery(), SeekerClientState.cameraCount(), markTicks);
        TextRenderer renderer = client.textRenderer;
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        if (!snapshot.equals(cachedSnapshot) || language != cachedLanguage || renderer != cachedRenderer
                || fontOptions != cachedFontOptions) {
            List<SeekerHudRules.Segment> segments = SeekerHudRules.segments(snapshot);
            cachedLine = segments.isEmpty() ? null : compose(segments);
            cachedWidth = cachedLine == null ? 0 : renderer.getWidth(cachedLine);
            cachedSnapshot = snapshot;
            cachedLanguage = language;
            cachedRenderer = renderer;
            cachedFontOptions = fontOptions;
        }
        Text line = cachedLine;
        if (line == null) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int x = SeekerHudRules.lineX(width, cachedWidth);
        int y = SeekerHudRules.lineY(width, context.getScaledWindowHeight(), x, renderer.fontHeight);
        context.drawTextWithShadow(renderer, line, x, y, SeekerHudRules.BASE_COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    static Text compose(List<SeekerHudRules.Segment> segments) {
        MutableText line = Text.empty();
        for (int index = 0; index < segments.size(); index++) {
            if (index > 0) {
                line.append(Text.translatable(SeekerHudRules.SEPARATOR_KEY)
                        .setStyle(color(SeekerHudRules.SEPARATOR_COLOR)));
            }
            SeekerHudRules.Segment segment = segments.get(index);
            line.append(Text.translatable(segment.key(), segment.args().toArray()).setStyle(color(segment.color())));
        }
        return line;
    }

    private static Style color(int argb) {
        return Style.EMPTY.withColor(TextColor.fromRgb(argb & 0xFFFFFF));
    }
}
