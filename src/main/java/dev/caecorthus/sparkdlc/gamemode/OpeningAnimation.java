package dev.caecorthus.sparkdlc.gamemode;

import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import net.minecraft.server.MinecraftServer;

/**
 * The server-wide opening animation switch, toggled by {@code /sparkdlc openingAnimation on|off} and saved with the
 * world in {@link dev.caecorthus.sparkdlc.component.MapControlComponent}. While it is off the round-start faction
 * preview (the boarding platform animation and the 15 s hold behind it) is skipped, so content tests start at once;
 * dual-select picks and the self-select sheet still run as usual.
 * 全服开场动画开关，由 {@code /sparkdlc openingAnimation on|off} 切换，随存档保存在
 * {@link dev.caecorthus.sparkdlc.component.MapControlComponent}。关闭时跳过开局阵容展示过场（登车站台动画及其后的 15 秒
 * 等待），测试内容可以直接开局；双选抉择与自有选择界面照常运行。
 */
public final class OpeningAnimation {
    private OpeningAnimation() {
    }

    /** Whether the opening animation is played; true when there is no server (client side). / 是否播放开场动画；无服务器（客户端）时为 true。 */
    public static boolean enabled(MinecraftServer server) {
        return server == null || MapControl.state(server).openingAnimation();
    }
}
