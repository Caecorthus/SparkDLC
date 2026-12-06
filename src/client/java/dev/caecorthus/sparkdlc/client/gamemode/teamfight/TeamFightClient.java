package dev.caecorthus.sparkdlc.client.gamemode.teamfight;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetScreen;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutScreen;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TeamFightRefitClient;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Client half of the team fight mode: the two screens the server opens, {@code /sparkdlc:loadOut}'s loadout screen
 * and {@code /sparkdlc:teamFight armorSet}'s editor, and the refit of a loadout gun in TACZ's own refit screen
 * ({@code refit.TeamFightRefitClient}), and the teammate outline of a fallen Operator who watches the round.
 * Everything else of the mode reaches the client through synced components, vanilla titles and the vanilla world
 * border.
 * 团队战模式的客户端部分：由服务端打开的两个界面，即 {@code /sparkdlc:loadOut} 的配装界面与
 * {@code /sparkdlc:teamFight armorSet} 的编辑界面，以及在 TACZ 自己的改枪界面中改装配装枪械（{@code refit.TeamFightRefitClient}）。
 * 还有阵亡后观战的干员所看到的队友轮廓。模式的其余内容通过同步组件、原版标题与原版世界边界到达客户端。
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
        // A fallen Operator watching the round: the living of the own team in the teammate green, on the instinct
        // key; everybody else keeps Wathe's role colour (owner 2026-12-06). The faction instinct policies are not
        // asked for a spectator, so this is a listener of its own; it answers above Wathe's defaults and below
        // nothing that matters, since no other listener of the mod speaks for a dead spectator's view of a living
        // Operator. Runs several times per visible entity per frame: no allocation but the result.
        // 阵亡后观战的干员：按住本能键时以队友绿色看到己方存活的成员；其余的人保持 Wathe 的身份颜色（所有者 2026-12-06）。阵营本能
        // 策略不会对旁观者生效，因此这里是一个独立的监听器；模组里没有别的监听器为“死亡旁观者看存活干员”作答。每帧对每个可见实体
        // 运行数次：除结果外不做任何分配。
        GetInstinctHighlight.EVENT.register(target -> {
            PlayerEntity viewer = MinecraftClient.getInstance().player;
            return viewer != null && TeamFightService.watchesTeammate(viewer, target) ? SPECTATOR_TEAMMATE : null;
        });
    }

    private static final GetInstinctHighlight.HighlightResult SPECTATOR_TEAMMATE =
            GetInstinctHighlight.HighlightResult.withKeybind(TeamFightRules.TEAMMATE_COLOR,
                    TeamFightRules.INSTINCT_PRIORITY);
}
