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
    /** While true the key reads as held, for the instinct moodles' probe. / 为 true 时按键读作按住，供本能 moodle 探测。 */
    private static boolean forcedOn;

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
        if (forcedOn) {
            return true;
        }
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

    /**
     * {@code question} asked as if the instinct key were held (instinct moodles: would instinct work now?). Only the
     * raw key value changes: every input lock and every instinct gate still answers.
     * 在本能键视为按住的情况下询问 {@code question}（本能 moodle：此刻本能能否生效？）。只改变原始按键值：所有输入锁与本能
     * 入口照常作答。
     */
    public static boolean askWithKeyHeld(java.util.function.BooleanSupplier question) {
        boolean previous = forcedOn;
        forcedOn = true;
        try {
            return question.getAsBoolean();
        } finally {
            forcedOn = previous;
        }
    }

    /** Whether {@link #askWithKeyHeld} is running: no message may follow from it. / {@link #askWithKeyHeld} 是否正在执行：不得因此发出提示。 */
    public static boolean isKeyForced() {
        return forcedOn;
    }

    public static void reset() {
        STATE.reset();
        probing = false;
        forcedOn = false;
    }
}
