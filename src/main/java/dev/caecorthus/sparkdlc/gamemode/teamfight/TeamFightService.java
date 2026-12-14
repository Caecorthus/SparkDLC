package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenLoadoutS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveArmorSetsC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveLoadoutC2SPayload;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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
 * Instinct: an Operator's key outlines living teammates in green and nothing else; a fallen Operator watching the
 * round sees the living of the own team in green too, and everybody else in Wathe's role colours
 * ({@link #watchesTeammate}).
 * Voice (owner 2026-12-06): a mode built on the team fight may ask for team voice channels ({@link #addTeamMode};
 * the demolition mode does, the team fight itself does not). With Simple Voice Chat every member of such a round is
 * in the voice channel of the team and stays in it after death ({@link TeamVoice}).
 * Loadouts: {@code /sparkdlc loadOut} stores what a player starts with ({@link #saveLoadout}); the attachments of its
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
 * 本能：干员按键只以绿色勾勒存活的队友，其他一概不显示；阵亡后观战的干员同样以绿色看到己方存活的队友，其余的人则是 Wathe 的
 * 身份颜色（{@link #watchesTeammate}）。
 * 语音（所有者 2026-12-06）：建立在团队战之上的模式可以要求队伍语音频道（{@link #addTeamMode}；爆破模式要求，团队战本身不要求）。
 * 装有 Simple Voice Chat 时，这类对局的每名成员都在所属队伍的语音频道里，阵亡后也留在其中（{@link TeamVoice}）。
 * 配装：{@code /sparkdlc loadOut} 保存玩家的开局装备（{@link #saveLoadout}）；两把枪的配件在 TACZ 自己的改枪界面里、在为此借出的
 * 一把枪上装配（{@link TeamFightRefit}）。
 */
public final class TeamFightService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("team_fight");

    private static GameMode mode;
    // The other modes played in this class's teams (the demolition mode); identity, as Wathe's modes are singletons.
    // 以本类的队伍进行的其他模式（爆破模式）；按同一性比较，因为 Wathe 的模式都是单例。
    private static final Map<GameMode, TeamMode> TEAM_MODES = new IdentityHashMap<>();

    // What such a mode sets for itself: the gear left out of its kits, the length of its truce, and whether its
    // teams get voice channels.
    // 这类模式自行设定的内容：发放配装时不发的道具、非交战时间的长度，以及队伍是否有语音频道。
    private record TeamMode(Set<GearItem> bannedGear, int truceTicks, boolean teamVoice) {
    }

    /**
     * The team voice channels of the modes that ask for them (owner 2026-12-06: the demolition mode only),
     * implemented by the optional voice plugin ({@code voice.TeamVoiceGroups}); without Simple Voice Chat nothing is
     * installed and both calls do nothing.
     * 要求队伍语音频道的模式所用的频道（所有者 2026-12-06：仅爆破模式），由可选的语音插件实现（{@code voice.TeamVoiceGroups}）；
     * 没有 Simple Voice Chat 时不会安装任何实现，两个调用都什么也不做。
     */
    public interface TeamVoice {
        /** Puts {@code player} into the channel of {@code team}, whatever group they were in. / 把 {@code player} 放进 {@code team} 队的频道，无论此前在哪个分组。 */
        void join(ServerPlayerEntity player, int team);

        /** Takes {@code player} out of a team channel; any other group is left alone. / 把 {@code player} 移出队伍频道；其他分组不动。 */
        void leave(ServerPlayerEntity player);
    }

    private static final TeamVoice NO_VOICE = new TeamVoice() {
        @Override
        public void join(ServerPlayerEntity player, int team) {
        }

        @Override
        public void leave(ServerPlayerEntity player) {
        }
    };
    // How often the members of a round are put back into their channel: after joining late, reconnecting, leaving
    // the group by hand, or Wathe moving a dead player into its spectators' group.
    // 每隔多久把对局成员放回各自的频道：用于迟到加入、重新连接、手动退组，或 Wathe 把死者移入其旁观者分组之后。
    private static final int VOICE_CHECK_INTERVAL = 20;
    private static volatile TeamVoice teamVoice = NO_VOICE;

    private TeamFightService() {
    }

    /** Called by the voice plugin when Simple Voice Chat is present. / 装有 Simple Voice Chat 时由语音插件调用。 */
    public static void installTeamVoice(TeamVoice voice) {
        teamVoice = voice;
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

    /**
     * Whether the game is played in this class's teams: the team fight itself or a mode built on it
     * ({@link #addTeamMode}). Such a round has Operators, kits, the truce and friendly fire off.
     * 该对局是否以本类的队伍进行：团队战本身，或建立在它之上的模式（{@link #addTeamMode}）。这样的对局有干员、配装、非交战时间，
     * 且关闭友伤。
     */
    public static boolean isTeamFight(GameWorldComponent game) {
        GameMode current = game.getGameMode();
        return current != null && (current == mode || TEAM_MODES.containsKey(current));
    }

    /**
     * Makes {@code other} a mode played in this class's teams. Such a mode calls {@link #begin} from its
     * {@code initializeGame} and {@link #tickRound} from its game loop, and decides its own winner ({@link #finish}).
     * Its kits are handed out without {@code bannedGear}; the saved loadouts keep those items for the modes that
     * allow them. Its truce lasts {@code truceTicks} ({@link #truceTicks}). With {@code teamVoice} every member of
     * its rounds is kept in the voice channel of the team, dead or alive ({@link TeamVoice}).
     * 让 {@code other} 成为以本类队伍进行的模式。这样的模式在其 {@code initializeGame} 中调用 {@link #begin}，在其对局循环中调用
     * {@link #tickRound}，并自行判定胜者（{@link #finish}）。它发放配装时不发 {@code bannedGear}；已保存的配装仍保留这些道具，
     * 供允许它们的模式使用。它的非交战时间持续 {@code truceTicks}（{@link #truceTicks}）。{@code teamVoice} 为 true 时，其对局的
     * 每名成员无论生死都留在所属队伍的语音频道里（{@link TeamVoice}）。
     */
    public static void addTeamMode(GameMode other, Set<GearItem> bannedGear, int truceTicks, boolean teamVoice) {
        TEAM_MODES.put(other, new TeamMode(Set.copyOf(bannedGear), Math.max(1, truceTicks), teamVoice));
    }

    // Whether the mode of the game keeps its teams in voice channels. / 该对局所属模式是否让队伍留在语音频道里。
    private static boolean hasTeamVoice(GameWorldComponent game) {
        TeamMode settings = TEAM_MODES.get(game.getGameMode());
        return settings != null && settings.teamVoice();
    }

    /**
     * How long the truce of a round of the game's mode lasts: {@link TeamFightRules#TRUCE_TICKS}, or what a mode
     * built on the team fight set for itself. Known before the round begins, for whatever times its own opening by
     * the truce (the M67 lock).
     * 该对局所属模式一局的非交战时间长度：{@link TeamFightRules#TRUCE_TICKS}，或建立在团队战之上的模式自行设定的值。在对局开始
     * 之前即可得知，供按非交战时间安排自身开局阶段的功能使用（M67 的锁定）。
     */
    public static int truceTicks(GameWorldComponent game) {
        TeamMode settings = TEAM_MODES.get(game.getGameMode());
        return settings == null ? TeamFightRules.TRUCE_TICKS : settings.truceTicks();
    }

    // The loadout as the mode played in {@code world} hands it out. / 按 {@code world} 中所进行的模式实际发放的配装。
    private static Loadout issued(World world, Loadout loadout) {
        TeamMode settings = TEAM_MODES.get(GameWorldComponent.KEY.get(world).getGameMode());
        if (settings != null) {
            for (GearItem item : settings.bannedGear()) {
                loadout = loadout.withGear(item, false);
            }
        }
        return loadout;
    }

    // ---- round ----

    static void begin(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        TeamFightMapComponent map = TeamFightMapComponent.KEY.get(world);
        begin(world, game, players, map.teams(), map.spawnPoints());
    }

    /**
     * Begins a round with at most {@code teamLimit} teams on {@code spawnPoints}, the n-th being team n's: in a team
     * fight the map's own limit and team spawn points, in a mode built on it that mode's (the demolition mode keeps
     * its own two, owner 2026-12-13).
     * 以至多 {@code teamLimit} 支队伍、在 {@code spawnPoints}（第 n 个属于第 n 队）上开始一局：团队战中即地图自己的队伍上限与团队
     * 出生点，建立在它之上的模式则用该模式自己的（爆破模式有自己的两个出生点，所有者 2026-12-13）。
     */
    public static void begin(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players,
                             int teamLimit, List<TeamFightMapComponent.SpawnPoint> spawnPoints) {
        MinecraftServer server = world.getServer();
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(server);
        // The mode needs body health; a server that had it off gets it back off after the round.
        // 本模式需要部位血量；原本关闭它的服务器会在对局结束后恢复关闭。
        HealthModeComponent health = HealthModeComponent.KEY.get(server.getScoreboard());
        if (!health.isEnabled()) {
            health.setEnabled(true);
            settings.setHealthModeForced(true);
        }

        int teams = TeamFightRules.teamCount(teamLimit, spawnPoints.size(), players.size());
        List<ServerPlayerEntity> order = new ArrayList<>(players);
        Collections.shuffle(order, new Random(world.getRandom().nextLong()));

        // Points are stored in play-area coordinates (TeamFightMapPoints); should the map's areas have been changed
        // since, nobody is sent outside the round: the teams then start where Wathe put them.
        // 出生点以游玩区域坐标保存（TeamFightMapPoints）；若此后地图的区域被修改过，也不会把任何人送到对局之外：
        // 各队改在 Wathe 安排的位置开局。
        boolean useSpawnPoints = !usableSpawnPoints(world, spawnPoints, teams).isEmpty();
        if (!useSpawnPoints && spawnPoints.size() >= teams) {
            // Also the path of a mode built on the team fight, with that mode's own points. / 构建在团队战之上的模式（使用它自己的出生点）同样走这里。
            SparkDLC.LOGGER.warn("Round in {}: a team spawn point is outside the play area, teams start at "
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
        int truceTicks = truceTicks(game);
        TeamFightRoundComponent.KEY.get(world).begin(assigned, teams, truceTicks);

        for (ServerPlayerEntity player : order) {
            int team = assigned.get(player.getUuid());
            player.sendMessage(Text.translatable("message.sparkdlc.team_fight.team", team, teams,
                    truceTicks / 20).formatted(Formatting.GREEN), false);
            title(player, Text.translatable("message.sparkdlc.team_fight.team_title", team)
                            .formatted(Formatting.GREEN),
                    Text.translatable("message.sparkdlc.team_fight.team_subtitle", truceTicks / 20));
        }
    }

    /**
     * The first {@code teams} of {@code points} (a mode's team spawn points on this map), indexed by team - 1. Empty
     * when there are fewer, or when one of them is outside the play area as it is now: the teams then start where
     * Wathe put them.
     * {@code points}（某个模式在此地图上的团队出生点）中的前 {@code teams} 个，以“队伍编号 - 1”为下标。数量不足，或其中之一位于
     * 当前的游玩区域之外时为空：此时各队在 Wathe 安排的位置开局。
     */
    public static List<TeamFightMapComponent.SpawnPoint> usableSpawnPoints(
            ServerWorld world, List<TeamFightMapComponent.SpawnPoint> points, int teams) {
        if (teams < 1 || points.size() < teams) {
            return List.of();
        }
        for (int team = 0; team < teams; team++) {
            TeamFightMapComponent.SpawnPoint point = points.get(team);
            if (!TeamFightMapPoints.inPlayArea(world, point.x(), point.y(), point.z())) {
                return List.of();
            }
        }
        return List.copyOf(points.subList(0, teams));
    }

    static void tick(ServerWorld world, GameWorldComponent game) {
        TeamFightRoundComponent round = tickRound(world, game);
        if (round == null) {
            return;
        }
        GameTimeComponent time = GameTimeComponent.KEY.get(world);
        TeamFightZone.tick(world, round.ticks(), time.getTime());

        int[] alive = aliveByTeam(world, round);
        int[] kills = new int[round.teamCount()];
        for (int team = 1; team <= kills.length; team++) {
            kills[team - 1] = round.kills(team);
        }
        int winner = TeamFightRules.winner(alive, kills, !time.hasTime());
        if (winner != 0) {
            finish(world, round, winner, winner > 0
                    ? Text.translatable("message.sparkdlc.team_fight.win", winner).formatted(Formatting.GOLD)
                    : Text.translatable("message.sparkdlc.team_fight.draw").formatted(Formatting.GRAY));
        }
    }

    /**
     * The part of a round tick every team mode shares: the round clock and the truce with its countdown. Returns the
     * round while it still has to be decided, null otherwise (no round, not running, or already decided).
     * 各团队模式共用的那部分对局刻：对局时钟与非交战时间及其倒计时。对局仍待分出胜负时返回该对局，否则返回 null（没有对局、未在进行
     * 或已分出胜负）。
     */
    public static @Nullable TeamFightRoundComponent tickRound(ServerWorld world, GameWorldComponent game) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return null;
        }
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (!round.active() || round.decided()) {
            return null;
        }
        boolean wasTruce = round.truce();
        int ticks = round.tick();
        if (ticks % VOICE_CHECK_INTERVAL == 1 && hasTeamVoice(game)) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                int team = round.teamOf(player);
                if (team != 0) {
                    teamVoice.join(player, team);
                }
            }
        }
        if (wasTruce) {
            if (!round.truce()) {
                for (ServerPlayerEntity player : world.getPlayers()) {
                    title(player, Text.translatable("message.sparkdlc.team_fight.truce_over")
                            .formatted(Formatting.RED), Text.empty());
                }
            } else if (ticks % 20 == 0) {
                Text left = Text.translatable("message.sparkdlc.team_fight.truce",
                        (round.truceTicks() - ticks) / 20).formatted(Formatting.YELLOW);
                for (ServerPlayerEntity player : world.getPlayers()) {
                    player.sendMessage(left, true);
                }
            }
        }
        return round;
    }

    /** The living members of each team, indexed by team - 1. / 各队的存活成员数，以“队伍编号 - 1”为下标。 */
    public static int[] aliveByTeam(ServerWorld world, TeamFightRoundComponent round) {
        int[] alive = new int[round.teamCount()];
        for (ServerPlayerEntity player : world.getPlayers()) {
            int team = round.teamOf(player);
            if (team > 0 && team <= alive.length && GameFunctions.isPlayerPlayingAndAlive(player)) {
                alive[team - 1]++;
            }
        }
        return alive;
    }

    /**
     * Ends the round: {@code winner} is the winning team, or below 1 for a draw; {@code result} is announced to
     * everyone in chat and as a title.
     * 结束对局：{@code winner} 为获胜队伍，小于 1 为平局；{@code result} 会在聊天栏并以标题向所有人公告。
     */
    public static void finish(ServerWorld world, TeamFightRoundComponent round, int winner, Text result) {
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
        announce(world, result);
        for (ServerPlayerEntity player : world.getPlayers()) {
            title(player, result, Text.empty());
        }
        GameFunctions.stopGame(world);
    }

    /**
     * Starts the round over for the same teams inside the same Wathe game: the next round of a mode that plays
     * several rounds in one game (the demolition's match). Every team member who is online in {@code world}:
     * <ul>
     *     <li>is alive again: out of Wathe's dead set (Wathe has no "un-dead" method), back on the own camera and out
     *     of spectator mode;</li>
     *     <li>is whole again: status effects, Wathe's mood, poison and stamina, and Wathe's {@code ResetPlayer},
     *     whose listeners are the mod's whole per-round state of a player (wounds, a cooked grenade, an open refit's
     *     stash); the Operator's part maxima, which that reset takes back, are set again;</li>
     *     <li>gets the kit of the saved loadout anew, as a loadout saved in the truce does ({@link TeamFightKit#strip}
     *     and {@link TeamFightKit#give}): coins, the tablet and bought supplies stay.</li>
     * </ul>
     * Then the truce begins again ({@link TeamFightRoundComponent#restart}). Returns those players; where they stand
     * is the mode's to decide. A member who is offline is not touched and joins as Wathe left them.
     * 在同一局 Wathe 游戏内为同样的队伍重新开始一个回合：即在一局游戏内进行多个回合的模式（爆破模式的比赛）的下一回合。
     * 每名在 {@code world} 中在线的队伍成员：
     * <ul>
     *     <li>重新存活：移出 Wathe 的死亡名单（Wathe 没有“复活”方法），视角回到自己身上，并退出旁观模式；</li>
     *     <li>恢复完好：状态效果、Wathe 的心情、中毒与体力，以及 Wathe 的 {@code ResetPlayer}——它的监听器就是本模组为一名玩家
     *     保存的全部回合内状态（伤势、已拉环的手雷、进行中改装暂存的物品）；该重置会收回的干员部位上限随后重新设定；</li>
     *     <li>按已保存的配装重新领取装备，方式与在非交战时间内保存配装相同（{@link TeamFightKit#strip} 与
     *     {@link TeamFightKit#give}）：金币、平板与购买的补给保留。</li>
     * </ul>
     * 随后非交战时间重新开始（{@link TeamFightRoundComponent#restart}）。返回这些玩家；他们站在哪里由模式决定。不在线的成员不受
     * 影响，上线时保持 Wathe 留下的状态。
     */
    public static List<ServerPlayerEntity> restartRound(ServerWorld world, GameWorldComponent game) {
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        List<ServerPlayerEntity> members = new ArrayList<>();
        if (!round.active()) {
            return members;
        }
        HashSet<UUID> dead = ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers();
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(world.getServer());
        int[] partMax = settings.partMax();
        List<ArmorSet> armorSets = settings.armorSets();
        GunCatalog catalog = TeamFightLoadouts.catalog();
        boolean revived = false;
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            UUID id = player.getUuid();
            if (round.teamOf(id) == 0 || !game.hasAnyRole(id)) {
                continue;
            }
            // Before anything is taken away: what an open refit fitted becomes the loadout handed out below.
            // 必须先于收回任何物品：进行中的改装所装的配件会成为下面发放的配装。
            TeamFightRefit.close(player);
            TeamFightRefit.returnStash(player);

            revived |= dead.remove(id);
            player.stopRiding();
            player.stopUsingItem();
            if (player.getCameraEntity() != player) {
                player.setCameraEntity(player);
            }
            if (player.isSpectator()) {
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
            }
            player.clearStatusEffects();
            player.extinguish();
            player.setHealth(player.getMaxHealth());
            player.setAir(player.getMaxAir());
            player.fallDistance = 0.0F;
            PlayerMoodComponent.KEY.get(player).reset();
            PlayerPoisonComponent.KEY.get(player).reset();
            PlayerStaminaComponent.KEY.get(player).reset();
            ResetPlayer.EVENT.invoker().onReset(player);
            BodyHealthComponent.KEY.get(player).setBaseMaxHealth(partMax);

            TeamFightKit.strip(player);
            Loadout loadout = TeamFightLoadouts.orDefault(
                    TeamFightLoadoutComponent.KEY.get(player).loadout(), catalog, armorSets);
            TeamFightKit.give(player, issued(world, loadout), armorSets);
            round.setIssuedArmor(id, loadout.armorSet());
            members.add(player);
        }
        if (revived) {
            game.sync();
        }
        round.restart();
        return members;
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
            TeamFightKit.give(player, issued(world, loadout), armorSets);
            round.setIssuedArmor(player.getUuid(), loadout.armorSet());
        }
    }

    private static void afterRound(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        TeamFightZone.end(serverWorld);
        // Wathe's reset has already taken everybody out of their group; this is for whoever it did not reach. A
        // mode without team voice put nobody in a team channel, so there is nothing to leave.
        // Wathe 的重置已把所有人移出分组；这里处理它没有顾及的人。没有队伍语音的模式没有把任何人放进队伍频道，也就无可离开。
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            teamVoice.leave(player);
        }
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

    /**
     * Whether {@code viewer}, no longer alive in the round and watching it, looks at a living member of the team
     * they belonged to. The instinct policy above is not asked for a spectator, who gets Wathe's role colours; the
     * client outlines such a teammate in the teammate green instead (owner 2026-12-06), on the instinct key as
     * for the living. A spectator who was in no team sees role colours only.
     * {@code viewer} 是否已不在对局中存活、正在观战，并且看的是其原属队伍中一名存活的成员。上面的本能策略不会对旁观者生效，旁观者
     * 看到的是 Wathe 的身份颜色；客户端改以队友绿色勾勒这样的队友（所有者 2026-12-06），与存活者一样需要按住本能键。从未属于任何
     * 队伍的旁观者只会看到身份颜色。
     */
    public static boolean watchesTeammate(PlayerEntity viewer, Entity target) {
        return target instanceof PlayerEntity other && other != viewer
                && GameFunctions.isPlayerSpectatingOrCreative(viewer)
                && !GameFunctions.isPlayerPlayingAndAlive(viewer)
                && GameFunctions.isPlayerPlayingAndAlive(other)
                && TeamFightRoundComponent.KEY.get(viewer.getWorld()).sameTeam(viewer, other);
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(victim.getWorld());
        if (!round.active()) {
            return;
        }
        int victimTeam = round.teamOf(victim);
        // Wathe's kill has just moved the victim into its spectators' voice group; in a mode with team voice an
        // Operator stays with the team (owner 2026-12-06).
        // Wathe 的击杀刚把死者移入其旁观者语音分组；在有队伍语音的模式里，干员留在队伍里（所有者 2026-12-06）。
        if (victimTeam != 0 && hasTeamVoice(GameWorldComponent.KEY.get(victim.getWorld()))) {
            teamVoice.join(victim, victimTeam);
        }
        if (killer == null || killer == victim || round.decided()) {
            return;
        }
        int killerTeam = round.teamOf(killer);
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

    /** {@code /sparkdlc loadOut}: opens the loadout screen. / {@code /sparkdlc loadOut}：打开配装界面。 */
    public static void openLoadout(ServerPlayerEntity player) {
        GunCatalog catalog = TeamFightLoadouts.catalog();
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(player.server).armorSets();
        ServerPlayNetworking.send(player, new OpenLoadoutS2CPayload(catalog, armorSets, TeamFightLoadouts.orDefault(
                TeamFightLoadoutComponent.KEY.get(player).loadout(), catalog, armorSets)));
    }

    /** {@code /sparkdlc teamFight armorSet}: opens the armor set editor. / {@code /sparkdlc teamFight armorSet}：打开护甲套编辑界面。 */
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
            TeamFightKit.give(player, issued(player.getWorld(), loadout), armorSets);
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

    public static void announce(ServerWorld world, Text message) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(message, false);
        }
    }

    public static void title(ServerPlayerEntity player, Text title, Text subtitle) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
