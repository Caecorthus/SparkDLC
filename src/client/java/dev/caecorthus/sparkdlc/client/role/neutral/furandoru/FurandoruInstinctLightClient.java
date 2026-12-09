package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * The client half of the Devil's Sister's instinct night vision (StarRailExpress
 * {@code setCanUseInstinctAndNightVision}): while a living sister holds the instinct key, Wathe's instinct lightmap
 * lights the dark for her as it does for a killer. Asked by {@code InstinctLightGateMixin}, next to the Corrupt Cop's
 * and the witch roles' answers; it grants no killer rights. The rule is {@link FurandoruRules#usesKillerStyleInstinctLight}.
 * 恶魔之妹直觉夜视的客户端部分（StarRailExpress {@code setCanUseInstinctAndNightVision}）：存活的恶魔之妹按住直觉键时，Wathe 的
 * 直觉光照图像对杀手那样为她照亮黑暗。由 {@code InstinctLightGateMixin} 询问，与黑警、魔女职业的回答并列；不授予杀手权限。规则见
 * {@link FurandoruRules#usesKillerStyleInstinctLight}。
 */
public final class FurandoruInstinctLightClient {
    private FurandoruInstinctLightClient() {
    }

    public static boolean usesKillerStyleInstinctLight() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return false;
        }
        return FurandoruRules.usesKillerStyleInstinctLight(
                GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer),
                WatheClient.isInstinctEnabled(),
                GameFunctions.isPlayerPlayingAndAlive(viewer));
    }
}
