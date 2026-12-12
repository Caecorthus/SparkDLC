package dev.caecorthus.sparkdlc.client.input;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcConfigManager;
import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.input.InstinctKeyRules;
import dev.caecorthus.sparkdlc.input.InstinctToggleState;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;

/**
 * Owner 2026-12-11: a blocked press leaves the toggle alone, so an instinct that was on comes back by itself.
 * Check the press outside rendering, where per-target key releases (USEC, blackout, corpse mode) cannot swallow it.
 * 所有者 2026-12-11：封锁期间按键不改变开关，原本开启的本能解封后自动恢复。在渲染之外判断按下沿，
 * 避免 USEC、熄灯或尸体模式针对单个目标的临时松键吞掉输入。
 */
public final class InstinctKeyController {
    private static final InstinctToggleState STATE = new InstinctToggleState();
    private static boolean probing;

    private InstinctKeyController() {
    }

    public static boolean shouldHandle(String translationKey) {
        return InstinctKeyRules.shouldHandle(translationKey, SparkDLCClient.configManager() != null);
    }

    public static void keyChanged(boolean physicalDown) {
        SparkDlcConfigManager configManager = SparkDLCClient.configManager();
        if (configManager != null) {
            STATE.keyChanged(configManager.config().instinctKeyMode(), physicalDown, InstinctKeyController::usableNow);
        }
    }

    public static boolean effectivePressed(boolean physicalDown) {
        SparkDlcConfigManager configManager = SparkDLCClient.configManager();
        if (configManager == null || probing) {
            return physicalDown;
        }
        return STATE.effectivePressed(configManager.config().instinctKeyMode(), physicalDown);
    }

    private static boolean usableNow() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || WatheClient.instinctKeybind == null
                || !(WatheClient.isPlayerPlayingAndAlive() || WatheClient.canSeeSpectatorInformation())) {
            return false;
        }
        // Probe the actual press through Wathe and the key locks. Role-specific effects (e.g. Black Raven) use
        // the same key without killer rights. Obscure and swallowing veto highlights separately from the key.
        // 用真实按下状态询问 Wathe 和按键锁。黑羽鸦等职业无需杀手权限也会用此键。障眼和吞噬在按键之外拦截描边。
        probing = true;
        try {
            return WatheClient.isInstinctEnabled()
                    && !WitchInstinctSuppressionClientHooks.shouldSuppressInstinctHighlight()
                    && !WitchInstinctSuppressionClientHooks.shouldSuppressSwallowedInstinctHighlight(client.player);
        } finally {
            probing = false;
        }
    }

    public static void reset() {
        STATE.reset();
        probing = false;
    }
}
