package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * The berserk Barbarian's instinct (owner 2026-12-09): while the form runs, a living Barbarian holding the instinct
 * key gets the killers' instinct light, asked by {@code InstinctLightGateMixin} next to the Devil's Sister's answer.
 * Light only: there is no instinct policy and no highlight of anybody, and it grants no killer rights. The form is
 * read from the owner-synced {@link BarbarianComponent}, which only a Barbarian ever has set.
 * 魔了形态中野人的本能（所有者 2026-12-09）：形态进行期间，存活的野人按住本能键时获得杀手式的本能亮度，由
 * {@code InstinctLightGateMixin} 询问，与恶魔之妹的回答并列。只有亮度：没有本能策略，不高亮任何人，也不授予杀手权限。形态读取自
 * 只同步给本人的 {@link BarbarianComponent}，只有野人才会被设置。
 */
public final class BarbarianInstinct {
    private BarbarianInstinct() {
    }

    /** Whether the local player gets the killers' instinct light now. / 本地玩家此刻是否获得杀手式本能亮度。 */
    public static boolean usesKillerStyleInstinctLight() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        return WatheClient.isInstinctEnabled()
                && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && BarbarianComponent.KEY.get(viewer).isBerserk();
    }
}
