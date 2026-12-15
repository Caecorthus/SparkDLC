package dev.caecorthus.sparkdlc.client.input;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcConfigManager;
import dev.caecorthus.sparkdlc.input.InstinctKeyRules;
import dev.caecorthus.sparkdlc.input.InstinctToggleState;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;

/**
 * Owner 2026-12-13: the toggle is a virtual hold of Wathe's instinct key. In toggle mode a press flips the latch and
 * {@code isPressed} then reports the key down everywhere, exactly as if Alt were held: every gate Wathe and the mods
 * already apply to a held key (a Reality Anchor, fear, a stun, the blackout, obscure, a per-target release, a role
 * without killer rights) behaves the same, so a block hides the instinct and never changes the latch, and the instinct
 * comes back by itself when the block ends. No role list and no usability check is involved, so a press made during a
 * block simply counts, like holding Alt through it. The edge is observed at the key binding, outside rendering, where
 * the per-target key releases (USEC, blackout, a corpse-mode Morphling) cannot swallow it.
 * 所有者 2026-12-13：切换就是把 Wathe 的本能键变成“一直按住”。切换模式下按一次会翻转开关，之后 {@code isPressed}
 * 处处报告按键按下，与真的按住 Alt 完全一样：Wathe 与各模组原本施加在按住按键上的全部门槛（现实稳定锚、恐惧、眩晕、
 * 熄灯、障眼、逐目标松键、没有杀手权限的职业）行为不变，因此封锁只会隐藏本能、绝不改变开关，解封后自动恢复。
 * 不涉及职业名单，也没有可用性探测，封锁期间的按下照常生效，等同于一直按住度过封锁。按下沿在按键绑定处记录、
 * 位于渲染之外，因此 USEC、熄灯或尸体模式变形者针对单个目标的临时松键吞不掉它。
 */
public final class InstinctKeyController {
    private static final InstinctToggleState STATE = new InstinctToggleState();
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
            STATE.keyChanged(configManager.config().instinctKeyMode(), physicalDown, InstinctKeyController::inRound);
        }
    }

    public static boolean effectivePressed(boolean physicalDown) {
        SparkDlcConfigManager configManager = SparkDLCClient.configManager();
        if (forcedOn) {
            return true;
        }
        if (configManager == null) {
            return physicalDown;
        }
        return STATE.effectivePressed(configManager.config().instinctKeyMode(), physicalDown);
    }

    /**
     * Whether a press may flip the latch: the player is in a round, alive or spectating. Not a usability check (blocks
     * still count, see the class comment); it only keeps a lobby Alt (an Alt+Tab before the round) from switching the
     * next round's instinct on.
     * 按下能否翻转开关：玩家身处对局中（存活或观战）。这不是可用性检查（封锁期间的按下照常生效，见类注释），只是避免大厅里的
     * Alt（开局前的 Alt+Tab）悄悄打开下一局的本能。
     */
    private static boolean inRound() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && client.world != null
                && (WatheClient.isPlayerPlayingAndAlive() || WatheClient.canSeeSpectatorInformation());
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
        forcedOn = false;
    }
}
