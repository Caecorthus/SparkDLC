package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveArmorSetsC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveLoadoutC2SPayload;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The team fight mode, {@code sparkdlc:team_fight} (owner 2026-12-05). Every player is an Operator
 * ({@link OperatorRole}) in a team numbered from 1, the body-health system is on, guns are TACZ's. What a round is:
 * <ul>
 *     <li><b>Start</b> ({@link #begin}, inside Wathe's {@code initializeGame}): body health is switched on for the
 *     round if it was off, players are shuffled and dealt round robin into
 *     {@link TeamFightRules#teamCount} teams, each team stands at its spawn point of this map when the map has one per
 *     team, and every part's maximum becomes the Operator's ({@link TeamFightSettingsComponent#partMax}).</li>
 *     <li><b>Kit</b> ({@code ON_FINISH_INITIALIZE}, after Wathe's shops and letters and after the tablet, which every
 *     real role gets): {@link TeamFightRules#START_COINS} coins and the saved loadout ({@link TeamFightKit}).</li>
 *     <li><b>Truce</b>: for {@link TeamFightRules#TRUCE_TICKS} no player can affect another. After it teammates still
 *     cannot (friendly fire is off). Both are one {@code PlayerAffectPolicy}, so every guarded action and every
 *     body-health hit obeys it through the existing {@code faction_veto} immunity; a loadout saved during the truce is
 *     handed out at once.</li>
 *     <li><b>Kill</b>: {@link TeamFightRules#KILL_REWARD} coins to a killer of another team, and a kill for the
 *     team.</li>
 *     <li><b>Zone</b>: {@link TeamFightZone}.</li>
 *     <li><b>End</b> ({@link TeamFightRules#winner}): the last team with a living member, or when the time runs out
 *     the team with the most living members, then kills; else a draw. Wathe's round end screen names the winners'
 *     role, which is the same for every team, so the team number is announced by this class.</li>
 * </ul>
 * Instinct: an Operator's key outlines living teammates in green and nothing else.
 * Loadouts: {@code /sparkdlc:loadOut} stores what a player starts with ({@link #saveLoadout}); the attachments of its
 * two guns are fitted in TACZ's own refit screen, on a gun lent for that ({@link TeamFightRefit}).
 * <p>
 * 团队战模式 {@code sparkdlc:team_fight}（所有者 2026-12-05）。所有玩家都是干员（{@link OperatorRole}），分属从 1 开始编号的队伍，
 * 启用部位血量系统，枪械来自 TACZ。一局的构成：
 * <ul>
 *     <li><b>开局</b>（{@link #begin}，位于 Wathe 的 {@code initializeGame} 内）：若部位血量未开启则为本局开启；玩家洗牌后轮流分入
 *     {@link TeamFightRules#teamCount} 支队伍；地图为每支队伍都设了出生点时各队站到自己的出生点；各部位上限改为干员的数值
 *     （{@link TeamFightSettingsComponent#partMax}）。</li>
 *     <li><b>装备</b>（{@code ON_FINISH_INITIALIZE}，在 Wathe 的商店与信件之后，也在每个真实身份都会获得的平板之后）：
 *     {@link TeamFightRules#START_COINS} 金币与已保存的配装（{@link TeamFightKit}）。</li>
 *     <li><b>非交战时间</b>：{@link TeamFightRules#TRUCE_TICKS} 内玩家之间无法互相影响；之后队友之间依然不能（关闭友伤）。二者是同一条
 *     {@code PlayerAffectPolicy}，因此所有受守卫的动作和每一次部位伤害都经由现有的 {@code faction_veto} 免疫遵守它；非交战时间内
 *     保存的配装会立即发放。</li>
 *     <li><b>击杀</b>：击杀其他队伍的玩家获得 {@link TeamFightRules#KILL_REWARD} 金币，并为队伍记一次击杀。</li>
 *     <li><b>缩圈</b>：{@link TeamFightZone}。</li>
 *     <li><b>结束</b>（{@link TeamFightRules#winner}）：最后一支有存活成员的队伍获胜；时间耗尽时存活人数最多的队伍获胜，其次比击杀；
 *     否则平局。Wathe 的结算界面显示的是胜者的身份，而各队身份相同，因此队伍编号由本类另行公告。</li>
 * </ul>
 * 本能：干员按键只以绿色勾勒存活的队友，其他一概不显示。
 * 配装：{@code /sparkdlc:loadOut} 保存玩家的开局装备（{@link #saveLoadout}）；两把枪的配件在 TACZ 自己的改枪界面里、在为此借出的
 * 一把枪上装配（{@link TeamFightRefit}）。
 */
public final class TeamFightService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("team_fight");

    private static GameMode mode;

    private TeamFightService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new TeamFightGameMode(MODE_ID));

        PayloadTypeRegistry.playS2C().register(OpenLoadoutS2CPayload.ID, OpenLoadoutS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenArmorSetsS2CPayload.ID, OpenArmorSetsS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveLoadoutC2SPayload.ID, SaveLoadoutC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SaveLoadoutC2SPayload.ID, (payload, context) ->
                saveLoadout(context.player(), payload.loadout()));
        PayloadTypeRegistry.playC2S().register(SaveArmorSetsC2SPayload.ID, SaveArmorSetsC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SaveArmorSetsC2SPayload.ID, (payload, context) ->
                saveArmorSets(context.player(), payload.armorSets()));
        TeamFightRefit.register();

        SparkFactionApi.registerPlayerAffectPolicy(TeamFightService::canAffect);
        SparkFactionApi.registerInstinctPolicy(TeamFightService::instinctHighlight);
        KillPlayer.AFTER.register(TeamFightService::afterKill);
        GameEvents.ON_FINISH_INITIALIZE.register(TeamFightService::handOutKits);
        GameEvents.ON_FINISH_FINALIZE.register(TeamFightService::afterRound);
        TeamFightShop.register();
        // The round is saved with the world like Wathe's game; one whose game is gone after a restart is dropped,
        // so its teams do not go on deciding who may hurt whom in the lobby.
        // 对局与 Wathe 的游戏一样随世界存盘；重启后游戏已不存在的对局会被丢弃，以免它的队伍继续在大厅里决定谁能伤害谁。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
                GameWorldComponent game = GameWorldComponent.KEY.get(world);
                if (round.active() && (!isTeamFight(game)
                        || game.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE)) {
                    round.clear();
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> TeamFightZone.forgetAll());
    }

    public static boolean isTeamFight(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    // ---- round ----

    static void begin(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        MinecraftServer server = world.getServer();
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(server);
        // The mode needs body health; a server that had it off gets it back off after the round.
        // 本模式需要部位血量；原本关闭它的服务器会在对局结束后恢复关闭。
        HealthModeComponent health = HealthModeComponent.KEY.get(server.getScoreboard());
        if (!health.isEnabled()) {
            health.setEnabled(true);
            settings.setHealthModeForced(true);
        }

        TeamFightMapComponent map = TeamFightMapComponent.KEY.get(world);
        List<TeamFightMapComponent.SpawnPoint> spawnPoints = map.spawnPoints();
        int teams = TeamFightRules.teamCount(map.teams(), spawnPoints.size(), players.size());
        List<ServerPlayerEntity> order = new ArrayList<>(players);
        Collections.shuffle(order, new Random(world.getRandom().nextLong()));

        // Points are stored in play-area coordinates (TeamFightMapPoints); should the map's areas have been changed
        // since, nobody is sent outside the round: the teams then start where Wathe put them.
        // 出生点以游玩区域坐标保存（TeamFightMapPoints）；若此后地图的区域被修改过，也不会把任何人送到对局之外：
        // 各队改在 Wathe 安排的位置开局。
        boolean useSpawnPoints = spawnPoints.size() >= teams;
        for (int team = 0; useSpawnPoints && team < teams; team++) {
            TeamFightMapComponent.SpawnPoint point = spawnPoints.get(team);
            useSpawnPoints = TeamFightMapPoints.inPlayArea(world, point.x(), point.y(), point.z());
        }
        if (!useSpawnPoints && spawnPoints.size() >= teams) {
            SparkDLC.LOGGER.warn("Team fight in {}: a team spawn point is outside the play area, teams start at "
                    + "Wathe's spawn positions", world.getRegistryKey().getValue());
        }

        Map<UUID, Integer> assigned = new LinkedHashMap<>();
        int[] partMax = settings.partMax();
        for (int index = 0; index < order.size(); index++) {
            ServerPlayerEntity player = order.get(index);
            int team = TeamFightRules.teamOf(index, teams);
            assigned.put(player.getUuid(), team);
            // addRole stores the role without telling anybody; the event is what the rest of the mod listens to.
            // addRole 只存储身份而不通知任何人；模组其余部分监听的是这个事件。
            game.addRole(player, OperatorRole.ROLE);
            RoleAssigned.EVENT.invoker().assignRole(player, OperatorRole.ROLE);
            BodyHealthComponent.KEY.get(player).setBaseMaxHealth(partMax);
            if (useSpawnPoints) {
                TeamFightMapComponent.SpawnPoint point = spawnPoints.get(team - 1);
                player.teleport(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
            }
        }
        TeamFightRoundComponent.KEY.get(world).begin(assigned, teams);

        for (ServerPlayerEntity player : order) {
            int team = assigned.get(player.getUuid());
            player.sendMessage(Text.translatable("message.sparkdlc.team_fight.team", team, teams,
                    TeamFightRules.TRUCE_TICKS / 20).formatted(Formatting.GREEN), false);
            title(player, Text.translatable("message.sparkdlc.team_fight.team_title", team)
                            .formatted(Formatting.GREEN),
                    Text.translatable("message.sparkdlc.team_fight.team_subtitle", TeamFightRules.TRUCE_TICKS / 20));
        }
    }

    static void tick(ServerWorld world, GameWorldComponent game) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (!round.active() || round.decided()) {
            return;
        }
        boolean wasTruce = round.truce();
        int ticks = round.tick();
        if (wasTruce) {
            if (!round.truce()) {
                for (ServerPlayerEntity player : world.getPlayers()) {
                    title(player, Text.translatable("message.sparkdlc.team_fight.truce_over")
                            .formatted(Formatting.RED), Text.empty());
                }
            } else if (ticks % 20 == 0) {
                Text left = Text.translatable("message.sparkdlc.team_fight.truce",
                        (TeamFightRules.TRUCE_TICKS - ticks) / 20).formatted(Formatting.YELLOW);
                for (ServerPlayerEntity player : world.getPlayers()) {
                    player.sendMessage(left, true);
                }
            }
        }

        GameTimeComponent time = GameTimeComponent.KEY.get(world);
        TeamFightZone.tick(world, ticks, time.getTime());

        int[] alive = new int[round.teamCount()];
        int[] kills = new int[round.teamCount()];
        for (int team = 1; team <= kills.length; team++) {
            kills[team - 1] = round.kills(team);
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            int team = round.teamOf(player);
            if (team > 0 && team <= alive.length && GameFunctions.isPlayerPlayingAndAlive(player)) {
                alive[team - 1]++;
            }
        }
        int winner = TeamFightRules.winner(alive, kills, !time.hasTime());
        if (winner != 0) {
            finish(world, round, winner);
        }
    }

    private static void finish(ServerWorld world, TeamFightRoundComponent round, int winner) {
        round.markDecided();
        List<UUID> winners = new ArrayList<>();
        if (winner > 0) {
            round.teams().forEach((uuid, team) -> {
                if (team == winner) {
                    winners.add(uuid);
                }
            });
        }
        // The collection overload: the WinStatus one is rewritten for the murder mode's factions. With no winner
        // Wathe's end title stays empty and only the announcement below is shown.
        // 使用集合重载：WinStatus 重载会被谋杀模式的阵营逻辑改写。没有胜者时 Wathe 的结算标题留空，只显示下面的公告。
        GameRoundEndComponent.KEY.get(world.getScoreboard()).setRoundEndData(world, winners);
        Text result = winner > 0
                ? Text.translatable("message.sparkdlc.team_fight.win", winner).formatted(Formatting.GOLD)
                : Text.translatable("message.sparkdlc.team_fight.draw").formatted(Formatting.GRAY);
        announce(world, result);
        for (ServerPlayerEntity player : world.getPlayers()) {
            title(player, result, Text.empty());
        }
        GameFunctions.stopGame(world);
    }

    private static void handOutKits(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld) || !isTeamFight(game)) {
            return;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(serverWorld.getServer()).armorSets();
        GunCatalog catalog = TeamFightLoadouts.catalog();
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (round.teamOf(player) == 0) {
                continue;
            }
            PlayerShopComponent.KEY.get(player).setBalance(TeamFightRules.START_COINS);
            // Wathe's letter and room key belong to the murder story and would only take hotbar slots here (owner
            // 2026-12-05: no key at the start of a round).
            // Wathe 的信件与房间钥匙属于谋杀剧情，在这里只会占用快捷栏位（所有者 2026-12-05：开局不发钥匙）。
            player.getInventory().remove(stack -> stack.isOf(WatheItems.LETTER) || stack.isOf(WatheItems.KEY), -1,
                    player.playerScreenHandler.getCraftingInput());
            Loadout loadout = TeamFightLoadouts.orDefault(
                    TeamFightLoadoutComponent.KEY.get(player).loadout(), catalog, armorSets);
            TeamFightKit.give(player, loadout, armorSets);
            round.setIssuedArmor(player.getUuid(), loadout.armorSet());
        }
    }

    private static void afterRound(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        TeamFightZone.end(serverWorld);
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (round.active()) {
            round.clear();
        }
        MinecraftServer server = serverWorld.getServer();
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(server);
        if (settings.healthModeForced() && !anyRound(server)) {
            settings.setHealthModeForced(false);
            HealthModeComponent.KEY.get(server.getScoreboard()).setEnabled(false);
        }
    }

    private static boolean anyRound(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            if (TeamFightRoundComponent.KEY.get(world).active()) {
                return true;
            }
        }
        return false;
    }

    // ---- rules other features ask ----

    // Deny wins among the policies, and a player outside the round is none of this mode's business.
    // 各策略中“拒绝”优先；对局之外的玩家与本模式无关。
    private static boolean canAffect(PlayerEntity actor, PlayerEntity target, Identifier actionId,
                                     GameWorldComponent game) {
        if (actor == target) {
            return true;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(target.getWorld());
        if (!round.active()) {
            return true;
        }
        int actorTeam = round.teamOf(actor);
        int targetTeam = round.teamOf(target);
        if (actorTeam == 0 || targetTeam == 0) {
            return true;
        }
        return !round.truce() && actorTeam != targetTeam;
    }

    // Runs on every client several times per visible entity per frame: one map lookup for anybody who is no Operator.
    // 在每个客户端上对每个可见实体每帧运行数次：对非干员只做一次映射查找。
    private static FactionInstinctPolicy.@Nullable InstinctResult instinctHighlight(
            PlayerEntity viewer, Entity target, GameWorldComponent game) {
        if (!game.isRole(viewer, OperatorRole.ROLE)) {
            return null;
        }
        if (target instanceof PlayerEntity other && other != viewer
                && TeamFightRoundComponent.KEY.get(viewer.getWorld()).sameTeam(viewer, other)
                && !GameFunctions.isPlayerSpectatingOrCreative(other)) {
            return FactionInstinctPolicy.InstinctResult.show(TeamFightRules.TEAMMATE_COLOR, true,
                    TeamFightRules.INSTINCT_PRIORITY);
        }
        return FactionInstinctPolicy.InstinctResult.skip(TeamFightRules.INSTINCT_PRIORITY);
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        if (killer == null || killer == victim) {
            return;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(victim.getWorld());
        if (!round.active() || round.decided()) {
            return;
        }
        int killerTeam = round.teamOf(killer);
        int victimTeam = round.teamOf(victim);
        if (killerTeam == 0 || victimTeam == 0 || killerTeam == victimTeam) {
            return;
        }
        round.addKill(killerTeam);
        PlayerShopComponent.KEY.get(killer).addToBalance(TeamFightRules.KILL_REWARD);
        killer.sendMessage(Text.translatable("message.sparkdlc.team_fight.kill_reward",
                TeamFightRules.KILL_REWARD).formatted(Formatting.GOLD), true);
    }

    // ---- loadouts and armor sets ----

    /** The loadout {@code player} fights with: the saved one or the mode's default. / {@code player} 使用的配装：已保存的或模式默认的。 */
    static Loadout loadoutOf(ServerPlayerEntity player) {
        return TeamFightLoadouts.orDefault(TeamFightLoadoutComponent.KEY.get(player).loadout(),
                TeamFightLoadouts.catalog(), TeamFightSettingsComponent.get(player.server).armorSets());
    }

    /** {@code /sparkdlc:loadOut}: opens the loadout screen. / {@code /sparkdlc:loadOut}：打开配装界面。 */
    public static void openLoadout(ServerPlayerEntity player) {
        GunCatalog catalog = TeamFightLoadouts.catalog();
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(player.server).armorSets();
        ServerPlayNetworking.send(player, new OpenLoadoutS2CPayload(catalog, armorSets, TeamFightLoadouts.orDefault(
                TeamFightLoadoutComponent.KEY.get(player).loadout(), catalog, armorSets)));
    }

    /** {@code /sparkdlc:teamFight armorSet}: opens the armor set editor. / {@code /sparkdlc:teamFight armorSet}：打开护甲套编辑界面。 */
    public static void openArmorSets(ServerPlayerEntity player) {
        ServerPlayNetworking.send(player,
                new OpenArmorSetsS2CPayload(TeamFightSettingsComponent.get(player.server).armorSets()));
    }

    /**
     * Stores what of the sent loadout is allowed ({@link TeamFightLoadouts#sanitize}). An Operator who saves during
     * the truce of a running round gets the new kit at once; otherwise it is the kit of the next round.
     * 保存所发配装中被准许的部分（{@link TeamFightLoadouts#sanitize}）。在进行中对局的非交战时间内保存的干员会立即换上新装备；
     * 否则它是下一局的装备。
     */
    static void saveLoadout(ServerPlayerEntity player, Loadout wish) {
        tellLoadoutStored(player, storeLoadout(player, wish));
    }

    /**
     * {@link #saveLoadout} without its chat line, for a refit, which stores the loadout when it starts and again when
     * it ends and tells the player once. True when the new kit was handed out at once.
     * 不带聊天提示的 {@link #saveLoadout}，供改装使用：改装在开始与结束时各保存一次配装，只提示玩家一次。新装备已立即发放时返回 true。
     */
    static boolean storeLoadout(ServerPlayerEntity player, Loadout wish) {
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(player.server).armorSets();
        Loadout loadout = TeamFightLoadouts.sanitize(wish, TeamFightLoadouts.catalog(), armorSets);
        TeamFightLoadoutComponent.KEY.get(player).setLoadout(loadout);
        boolean now = fightsInTruce(player);
        if (now) {
            // A kit item an open refit keeps aside is taken back with the rest, or it would come back as a second one.
            // 进行中的改装暂存在一旁的装备物品要随其余装备一并收回，否则它之后会作为多出来的一件回到玩家手中。
            TeamFightRefit.returnStash(player);
            TeamFightKit.strip(player);
            TeamFightKit.give(player, loadout, armorSets);
            TeamFightRoundComponent.KEY.get(player.getWorld()).setIssuedArmor(player.getUuid(), loadout.armorSet());
        }
        return now;
    }

    /** The chat line of a stored loadout. / 配装保存后的聊天提示。 */
    static void tellLoadoutStored(ServerPlayerEntity player, boolean applied) {
        player.sendMessage(Text.translatable(applied ? "message.sparkdlc.team_fight.loadout_applied"
                : "message.sparkdlc.team_fight.loadout_saved").formatted(Formatting.GREEN), false);
    }

    /**
     * Whether {@code player} is a living Operator of a running round that is still in its truce: the time in which a
     * stored loadout is handed out at once, and in which a gun may be refitted during a round.
     * {@code player} 是否为进行中对局里存活的干员，且对局仍处于非交战时间：此时保存的配装会立即发放，对局中也只有此时可以改装枪械。
     */
    static boolean fightsInTruce(ServerPlayerEntity player) {
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(player.getWorld());
        return round.active() && round.truce() && round.teamOf(player) != 0
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * Stores the armor sets an administrator saved in the editor ({@link TeamFightLoadouts#editSets}): the pieces are
     * copied here from the administrator's own inventory and headset slot, or kept from the stored sets. The
     * permission is asked again here: the command that opened the editor proves nothing about who sends this packet.
     * 保存管理员在编辑界面保存的护甲套（{@link TeamFightLoadouts#editSets}）：部件在这里从管理员自己的背包与耳机槽复制，或沿用已保存
     * 的护甲套。这里会再次检查权限：打开编辑界面的命令并不能证明这个数据包由谁发出。
     */
    static void saveArmorSets(ServerPlayerEntity player, List<ArmorSetEdit> edits) {
        if (!SparkDlcPermissions.admin().test(player.getCommandSource())) {
            return;
        }
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(player.server);
        PlayerInventory inventory = player.getInventory();
        List<ArmorSet> kept = TeamFightLoadouts.editSets(settings.armorSets(), edits,
                slot -> slot == ArmorSetEdit.WORN_HEADSET ? HeadsetSlots.get(player)
                        : slot >= 0 && slot < inventory.size() ? inventory.getStack(slot) : ItemStack.EMPTY);
        settings.setArmorSets(kept);
        player.sendMessage(Text.translatable("message.sparkdlc.team_fight.armor_sets_saved", kept.size())
                .formatted(Formatting.GREEN), false);
    }

    // ---- messages ----

    static void announce(ServerWorld world, Text message) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(message, false);
        }
    }

    private static void title(ServerPlayerEntity player, Text title, Text subtitle) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
