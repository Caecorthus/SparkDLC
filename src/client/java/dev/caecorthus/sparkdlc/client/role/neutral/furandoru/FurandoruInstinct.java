package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * The client half of the Devil's Sister's own instinct (StarRailExpress {@code setCanUseInstinctAndNightVision}). Who
 * she sees and in which colour is the common instinct policy of {@code role.neutral.furandoru.FurandoruSightService}
 * (a keyed policy needs no killer rights); this class only adds the killers' instinct light while a living sister holds
 * the key, asked by {@code InstinctLightGateMixin} next to the Corrupt Cop's and the witch roles' answers. The rule is
 * {@link FurandoruRules#usesKillerStyleInstinctLight}; it grants no killer rights.
 * 恶魔之妹自身本能的客户端部分（StarRailExpress {@code setCanUseInstinctAndNightVision}）。她能看到谁、是什么颜色，由
 * {@code role.neutral.furandoru.FurandoruSightService} 的通用本能策略决定（需按键的策略不要求杀手权限）；本类只在存活的恶魔之妹
 * 按住本能键时补上杀手式的本能亮度，由 {@code InstinctLightGateMixin} 询问，与黑警、魔女职业的回答并列。规则见
 * {@link FurandoruRules#usesKillerStyleInstinctLight}；不授予杀手权限。
 */
public final class FurandoruInstinct {
    private FurandoruInstinct() {
    }

    /** Whether the local player gets the killers' instinct light now. / 本地玩家此刻是否获得杀手式本能亮度。 */
    public static boolean usesKillerStyleInstinctLight() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        return FurandoruRules.usesKillerStyleInstinctLight(
                GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer),
                WatheClient.isInstinctEnabled(),
                GameFunctions.isPlayerPlayingAndAlive(viewer));
    }
}
