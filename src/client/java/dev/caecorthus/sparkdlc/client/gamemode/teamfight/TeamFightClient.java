package dev.caecorthus.sparkdlc.client.gamemode.teamfight;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetScreen;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutScreen;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TeamFightRefitClient;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Client half of the team fight mode: the two screens the server opens, {@code /sparkdlc:loadOut}'s loadout screen
 * and {@code /sparkdlc:teamFight armorSet}'s editor, and the refit of a loadout gun in TACZ's own refit screen
 * ({@code refit.TeamFightRefitClient}). Everything else of the mode reaches the client through synced components,
 * vanilla titles and the vanilla world border.
 * 团队战模式的客户端部分：由服务端打开的两个界面，即 {@code /sparkdlc:loadOut} 的配装界面与
 * {@code /sparkdlc:teamFight armorSet} 的编辑界面，以及在 TACZ 自己的改枪界面中改装配装枪械（{@code refit.TeamFightRefitClient}）。
 * 模式的其余内容通过同步组件、原版标题与原版世界边界到达客户端。
 */
public final class TeamFightClient {
    private TeamFightClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OpenLoadoutS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    // The refit screen lists what this catalog offers. / 改枪界面列出的正是这份目录提供的配件。
                    TeamFightRefitClient.rememberCatalog(payload.catalog());
                    context.client().setScreen(new LoadoutScreen(payload));
                }));
        ClientPlayNetworking.registerGlobalReceiver(OpenArmorSetsS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new ArmorSetScreen(payload))));
        TeamFightRefitClient.register();
    }
}
