package dev.caecorthus.sparkdlc.client.input;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcConfigManager;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.input.InstinctKeyRules;
import dev.caecorthus.sparkdlc.input.InstinctToggleState;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Adapter between the raw Wathe instinct key and this mod's hold/toggle setting.
 * 本模组 Wathe 本能键的按住/切换适配器。
 *
 * <p>Owner 2026-12-11: in toggle mode a press only flips the state when instinct can actually be used at that moment.
 * A Reality Anchor, a Grand Witch spell, a stun and the rest leave the state alone, so an instinct that was on comes
 * back by itself once the block ends; the player never has to press Alt again. The check runs at the end of the client
 * tick, outside entity rendering, so per-target key releases (USEC, blackout sight, a corpse-mode Morphling) cannot
 * swallow a press.
 * 所有者 2026-12-11：切换模式下，只有此刻确实可以使用本能时，按下才会翻转状态。现实稳定锚、大魔女法术、眩晕等封锁
 * 不会改变状态，原本开启的本能在封锁结束后自动恢复，玩家不必再次按 Alt。判定在客户端刻末尾、实体渲染之外进行，
 * 因此逐目标的松键（USEC、熄灯视野、尸体模式变形者）不会吞掉一次按下。
 */
public final class InstinctKeyController {
    private static final InstinctToggleState STATE = new InstinctToggleState();
    /** Set while {@link #usableNow()} asks the gates; the key then reports down. / 探测门禁期间为 true，此时按键报告为按下。 */
    private static boolean probing;

    private InstinctKeyController() {
    }

    public static boolean shouldHandle(String translationKey) {
        return InstinctKeyRules.shouldHandle(translationKey, SparkDLCClient.configManager() != null);
    }

    public static boolean effectivePressed(boolean physicalDown) {
        SparkDlcConfigManager configManager = SparkDLCClient.configManager();
        if (configManager == null) {
            return physicalDown;
        }
        InstinctKeyMode mode = configManager.config().instinctKeyMode();
        // The probe asks whether the gates would pass with instinct on, so it must not depend on the current state.
        // 探测询问的是“本能开启时门禁是否通过”，因此不能依赖当前状态。
        if (mode == InstinctKeyMode.TOGGLE && probing) {
            return true;
        }
        return STATE.effectivePressed(mode, physicalDown);
    }

    /**
     * End of the client tick: apply a press only if the instinct is usable right now. Runs outside entity rendering,
     * where the per-target key releases are inactive.
     * 客户端刻末尾：只有此刻本能可用时才应用一次按下。在实体渲染之外运行，此时逐目标的松键均未激活。
     */
    public static void tick(MinecraftClient client) {
        SparkDlcConfigManager configManager = SparkDLCClient.configManager();
        if (configManager == null || configManager.config().instinctKeyMode() != InstinctKeyMode.TOGGLE) {
            STATE.takePendingFlip();
            return;
        }
        if (!STATE.takePendingFlip() || !usableNow()) {
            return;
        }
        STATE.flip();
    }

    /**
     * Whether the local viewer belongs to a side that can use the instinct at all: a living killer or Impostor, a
     * custom faction that grants instinct, or a viewer who sees spectator information. Says nothing about temporary
     * blocks.
     * 本地观察者是否属于可以使用本能的一方：存活的杀手或内鬼、授予本能的第三方阵营，或可查看旁观信息的观察者。不包含临时封锁。
     */
    public static boolean canUseInstinct() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return false;
        }
        if (WatheClient.canSeeSpectatorInformation()) {
            return true;
        }
        if (!WatheClient.isPlayerPlayingAndAlive()) {
            return false;
        }
        return WatheClient.isKiller()
                || FactionInstinctRules.hasCustomInstinctViewer(player, GameWorldComponent.KEY.get(player.getWorld()));
    }

    /** The gates' answer with the key reported down, so the latched state does not influence the probe. / 按键报告为按下时门禁的答案，使锁定状态不影响探测。 */
    private static boolean usableNow() {
        if (!canUseInstinct()) {
            return false;
        }
        probing = true;
        try {
            return WatheClient.isInstinctEnabled();
        } finally {
            probing = false;
        }
    }

    public static void reset() {
        STATE.reset();
        probing = false;
    }
}
