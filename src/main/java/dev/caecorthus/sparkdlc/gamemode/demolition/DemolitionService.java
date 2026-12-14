package dev.caecorthus.sparkdlc.gamemode.demolition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.entity.PlantedBombEntity;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.item.grenade.BlastVictims;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.AttackOriginScope;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ShouldDropOnDeath;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The demolition mode, {@code sparkdlc:demolition} (owner 2026-12-06), built on the team fight: its Operators, kits,
 * loadouts, shop, friendly fire off and opening truce are {@link TeamFightService}'s, in exactly two teams. What this
 * mode adds:
 * <ul>
 *     <li><b>Sides</b>: one team attacks, the other defends. The attacking team is the map's
 *     ({@code /sparkdlc demolition attackers <team>}, team 1 when unset); players are dealt into the teams as in a
 *     team fight. What a map sets up for this mode is the mode's own ({@link DemolitionMapComponent}, owner
 *     2026-12-13): its two teams' spawn points ({@code /sparkdlc demolition spawnPoint}) are not the team
 *     fight's.</li>
 *     <li><b>Opening</b>: the truce lasts {@link DemolitionRules#TRUCE_TICKS} (10 s) here, and for as long nobody
 *     can walk or jump (two transient attribute modifiers); looking around, the loadout and the refit stay open,
 *     which is what the time is for.</li>
 *     <li><b>No ropes</b>: the static rope is left out of the kits of this mode.</li>
 *     <li><b>Bomb</b> ({@code sparkdlc:demolition_bomb}): one living attacker gets it with the kits. Its carrier may
 *     drop it with the drop key, it drops when its carrier dies, and only a living attacker picks it up. Should it
 *     be lost altogether, it goes to a living attacker again.</li>
 *     <li><b>Plant</b> ({@link #startPlanting}, {@link #plant}): after the truce a living attacker holds the use
 *     button on the top of a block of {@link #BOMB_SITES} for {@link DemolitionRules#PLANT_TICKS} (4 s; the bomb is
 *     an item in use for that long, as a brush is); letting go or looking away starts over. The bomb then stands
 *     there as a {@link PlantedBombEntity} and Wathe's round clock becomes the fuse,
 *     {@link DemolitionRules#FUSE_TICKS}, so everyone reads the countdown where the round time is shown.</li>
 *     <li><b>Sight</b>: attackers see the bomb through walls, on the ground and planted, without the instinct key
 *     (an instinct policy above the team fight's, which skips everything but teammates).</li>
 *     <li><b>Defuse</b> ({@link #defuseClick}): a living defender holds the use button on the planted bomb for
 *     {@link DemolitionRules#DEFUSE_TICKS}; letting go or walking away starts over.</li>
 *     <li><b>The fallen</b> (owner 2026-12-06): who died in the round watches it through the eyes of a living
 *     teammate and cannot fly off; the sneak key goes to the next teammate ({@link #holdsCamera}). On the instinct
 *     key such a spectator sees the living of the own team and nobody else ({@link #watchesOnlyTeam}). With nobody of
 *     the team left alive the camera is free. A spectator who was in no team is not touched.</li>
 *     <li><b>Voice</b>: the teams of this mode have voice channels ({@code TeamFightService.TeamVoice}); the plain
 *     team fight has none.</li>
 *     <li><b>End of a round</b> ({@link DemolitionRules#winner}): the blast (attackers win; a blast through the
 *     attack core at the bomb, caused by nobody, so it spares no side), the defusal (defenders win), a side with
 *     nobody alive, or the time running out before a plant (defenders win).</li>
 *     <li><b>Match</b> (owner 2026-12-06): one Wathe game is a match of at most
 *     {@link DemolitionRules#TOTAL_ROUNDS} rounds. A decided round is counted for its winner ({@link #endRound}) and
 *     the match is over once one team cannot be caught any more ({@link DemolitionRules#matchWinner}; level after
 *     the last round is a draw): only that ends the Wathe game. Otherwise the match pauses for
 *     {@link DemolitionRules#INTERMISSION_TICKS}, in the truce again so that nobody is hurt, and the next round
 *     begins ({@link #startNextRound}): the fallen live again, everyone is whole and gets a new kit
 *     ({@code TeamFightService.restartRound}), bomb, bodies and dropped items of the last round are gone, the clock
 *     is the round's again. After {@link DemolitionRules#HALF_ROUNDS} rounds the sides switch, and each team starts
 *     where the side it now plays does. The map itself is not reset between rounds.</li>
 * </ul>
 * 爆破模式 {@code sparkdlc:demolition}（所有者 2026-12-06），建立在团队战之上：干员、配装、商店、关闭友伤与开局的非交战时间都沿用
 * {@link TeamFightService}，且恰好两支队伍。本模式增加的内容：
 * <ul>
 *     <li><b>攻守</b>：一队进攻，另一队防守。进攻队伍由地图决定（{@code /sparkdlc demolition attackers <team>}，未设置时为
 *     第 1 队）；玩家分队方式与团队战相同。地图为本模式所做的设置归本模式自己（{@link DemolitionMapComponent}，所有者
 *     2026-12-13）：两支队伍的出生点（{@code /sparkdlc demolition spawnPoint}）不是团队战的出生点。</li>
 *     <li><b>开局</b>：本模式的非交战时间为 {@link DemolitionRules#TRUCE_TICKS}（10 秒），期间任何人都不能行走或跳跃（两个
 *     临时属性修饰符）；视角、配装与改枪照常可用，这段时间正是为此准备的。</li>
 *     <li><b>不带绳索</b>：本模式发放配装时不发静力绳。</li>
 *     <li><b>炸弹</b>（{@code sparkdlc:demolition_bomb}）：随配装发给一名存活的进攻方。携带者可以用丢弃键把它丢出，携带者死亡时
 *     掉落，只有存活的进攻方能捡起。万一彻底丢失，会重新交到一名存活的进攻方手中。</li>
 *     <li><b>安放</b>（{@link #startPlanting}、{@link #plant}）：非交战时间结束后，存活的进攻方对 {@link #BOMB_SITES} 中方块的
 *     顶面按住使用键 {@link DemolitionRules#PLANT_TICKS}（4 秒；这段时间里炸弹是一件“使用中”的物品，与刷子相同）；松手或移开准星
 *     则从头再来。随后炸弹以 {@link PlantedBombEntity} 立在那里，Wathe 的对局时钟随即成为引信
 *     （{@link DemolitionRules#FUSE_TICKS}），所有人都在显示对局时间的位置看到倒计时。</li>
 *     <li><b>透视</b>：进攻方无需按本能键即可隔墙看到炸弹（无论掉在地上还是已安放；这是一条优先级高于团队战的本能策略，后者会跳过
 *     队友以外的一切）。</li>
 *     <li><b>拆除</b>（{@link #defuseClick}）：存活的防守方对已安放的炸弹按住使用键 {@link DemolitionRules#DEFUSE_TICKS}；松手或
 *     走开则从头再来。</li>
 *     <li><b>阵亡者</b>（所有者 2026-12-06）：在对局中死亡的人通过一名存活队友的视角观战，不能自行飞走；潜行键切换到下一名队友
 *     （{@link #holdsCamera}）。按住本能键时，这样的旁观者只看到己方存活的队友，看不到其他任何人（{@link #watchesOnlyTeam}）。
 *     己方无人存活时视角恢复自由。从未属于任何队伍的旁观者不受影响。</li>
 *     <li><b>语音</b>：本模式的队伍有语音频道（{@code TeamFightService.TeamVoice}）；普通团队战没有。</li>
 *     <li><b>回合结束</b>（{@link DemolitionRules#winner}）：爆炸（进攻方获胜；爆炸经由攻击核心在炸弹处发生，不归属任何人，
 *     因此不分敌我）、拆除（防守方获胜）、一方无人存活，或安放之前时间耗尽（防守方获胜）。</li>
 *     <li><b>比赛</b>（所有者 2026-12-06）：一局 Wathe 游戏就是一场至多 {@link DemolitionRules#TOTAL_ROUNDS} 回合的比赛。分出
 *     胜负的回合记给胜者（{@link #endRound}），一旦某队已无法被追上，比赛即结束（{@link DemolitionRules#matchWinner}；最后一
 *     回合后比分持平则为平局）：只有这时才结束 Wathe 游戏。否则比赛暂停 {@link DemolitionRules#INTERMISSION_TICKS}（重新进入
 *     非交战时间，因此无人会受伤），随后开始下一回合（{@link #startNextRound}）：阵亡者复活，所有人恢复完好并领取新装备
 *     （{@code TeamFightService.restartRound}），上一回合的炸弹、尸体与掉落物清除，时钟重新成为回合时钟。
 *     {@link DemolitionRules#HALF_ROUNDS} 回合后攻守互换，各队在其当前所属一方的出生点开局。回合之间不重置地图本身。</li>
 * </ul>
 */
public final class DemolitionService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("demolition");
    /** The blocks whose top a bomb may be planted on; a data pack may change the list. / 顶面可以安放炸弹的方块；数据包可以修改这份列表。 */
    public static final TagKey<Block> BOMB_SITES = TagKey.of(RegistryKeys.BLOCK, SparkDLC.id("bomb_sites"));

    private static final Identifier FREEZE_SPEED_ID = SparkDLC.id("demolition_freeze_speed");
    private static final Identifier FREEZE_JUMP_ID = SparkDLC.id("demolition_freeze_jump");
    private static final int DEFUSE_BAR_CELLS = 8;

    private static GameMode mode;

    /**
     * A defender holding the use button on the bomb: the world, the server tick of the first click and of the last.
     * 一名对炸弹按住使用键的防守方：所在世界，以及第一次与最近一次点击的服务端刻。
     */
    private record Defusal(RegistryKey<World> world, int startTick, int lastTick) {
    }

    // Server thread only. / 仅服务端线程访问。
    private static final Map<UUID, Defusal> DEFUSALS = new HashMap<>();
    // An attacker holding the use button on a bomb site: the block whose top the bomb goes on. Server thread only.
    // 一名对安放点按住使用键的进攻方：炸弹将要立在其顶面的方块。仅服务端线程访问。
    private static final Map<UUID, BlockPos> PLANTINGS = new HashMap<>();
    // A refusal nobody is told about. / 不作任何提示的拒绝。
    private static final String SILENT = "";
    // The worlds whose players stand frozen, so that the end of the truce frees them once. Server thread only.
    // 玩家正被定身的世界，使非交战时间结束时只解除一次。仅服务端线程访问。
    private static final Set<RegistryKey<World>> FROZEN = new HashSet<>();

    /**
     * A fallen Operator held on a teammate's view: the teammate, and whether the sneak key was down on the last tick
     * (a switch happens when it goes down).
     * 一名被固定在队友视角上的阵亡干员：所观看的队友，以及上一刻潜行键是否按下（按下的那一刻切换）。
     */
    private record Watch(UUID target, boolean sneaking) {
    }

    // Server thread only. / 仅服务端线程访问。
    private static final Map<UUID, Watch> WATCHES = new HashMap<>();

    /**
     * Where a team member stood when the match began: the place of every later round on a map without usable team
     * spawn points. Not saved; after a restart such a map leaves everyone where they are.
     * 一名队伍成员在比赛开始时所站的位置：在没有可用队伍出生点的地图上，此后每个回合都回到这里。不存盘；重启之后，这样的地图
     * 让所有人留在原地。
     */
    private record Start(RegistryKey<World> world, Vec3d pos, float yaw, float pitch) {
    }

    // Server thread only. / 仅服务端线程访问。
    private static final Map<UUID, Start> STARTS = new HashMap<>();

    private DemolitionService() {
    }

    /** After {@code TeamFightService.register}: the bomb is handed out after the kits. / 须在 {@code TeamFightService.register} 之后：炸弹在配装之后发放。 */
    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new DemolitionGameMode(MODE_ID));
        TeamFightService.addTeamMode(mode, Set.of(GearItem.STATIC_ROPE), DemolitionRules.TRUCE_TICKS, true);

        SparkFactionApi.registerInstinctPolicy(DemolitionService::bombOutline);
        GameEvents.ON_FINISH_INITIALIZE.register(DemolitionService::handOutBomb);
        GameEvents.ON_FINISH_FINALIZE.register(DemolitionService::afterRound);
        ShouldDropOnDeath.EVENT.register((stack, victim) -> isBomb(stack));
        // A bomb on the ground waits for its side as long as the round lasts. / 掉在地上的炸弹在整局中等待己方来捡。
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof ItemEntity item && isBomb(item.getStack())) {
                item.setNeverDespawn();
            }
        });
        // Saved with the world like the teams; a round whose game is gone after a restart is dropped.
        // 与队伍一样随世界存盘；重启后游戏已不存在的对局会被丢弃。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
                GameWorldComponent game = GameWorldComponent.KEY.get(world);
                if (bomb.active() && (!isDemolition(game)
                        || game.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE)) {
                    bomb.clear();
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DEFUSALS.clear();
            PLANTINGS.clear();
            FROZEN.clear();
            WATCHES.clear();
            STARTS.clear();
        });
    }

    public static boolean isDemolition(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    public static boolean isBomb(ItemStack stack) {
        return stack.isOf(SparkDlcItems.demolitionBomb());
    }

    // ---- round ----

    static void begin(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        DemolitionMapComponent map = DemolitionMapComponent.of(world);
        TeamFightService.begin(world, game, players, DemolitionRules.TEAMS, map.spawnPoints());
        int attackers = DemolitionRules.attackers(map.attackers());
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        bomb.begin(attackers);

        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        STARTS.values().removeIf(start -> start.world() == world.getRegistryKey());
        for (ServerPlayerEntity player : players) {
            if (round.teamOf(player) != 0) {
                STARTS.put(player.getUuid(), new Start(world.getRegistryKey(), player.getPos(), player.getYaw(),
                        player.getPitch()));
            }
        }
        tellSides(world, round, bomb);
        TeamFightService.announce(world, Text.translatable("message.sparkdlc.demolition.match.brief",
                DemolitionRules.TOTAL_ROUNDS, DemolitionRules.WIN_ROUNDS, DemolitionRules.HALF_ROUNDS)
                .formatted(Formatting.YELLOW));
    }

    // The start of a round, to every team member: the side as a title. The first round explains the mode in chat; a
    // later one names the round and the score, and the round after the switch says that the sides changed.
    // 回合开始时发给每名队伍成员：以标题显示攻守。第一回合在聊天栏说明模式；之后的回合给出回合数与比分，换边后的那一回合还会
    // 说明攻守已互换。
    private static void tellSides(ServerWorld world, TeamFightRoundComponent round, DemolitionRoundComponent bomb) {
        int attackers = bomb.attackers();
        int number = bomb.roundNumber();
        boolean first = number <= 1;
        boolean switched = number == DemolitionRules.HALF_ROUNDS + 1;
        int truceSeconds = DemolitionRules.TRUCE_TICKS / 20;
        Text score = Text.translatable("message.sparkdlc.demolition.round", number, DemolitionRules.TOTAL_ROUNDS,
                bomb.score(1), bomb.score(2));
        Text scoreLine = score.copy().formatted(Formatting.YELLOW);
        for (ServerPlayerEntity player : world.getPlayers()) {
            int team = round.teamOf(player);
            if (team == 0) {
                // Somebody watching who is in no team still reads the score. / 不属于任何队伍的观战者同样能看到比分。
                if (!first) {
                    player.sendMessage(scoreLine, false);
                }
                continue;
            }
            // After the team fight's own title, which this one replaces: the side says more than the team number.
            // 在团队战自己的标题之后发送并取而代之：攻守比队伍编号更有用。
            boolean attacks = team == attackers;
            TeamFightService.title(player,
                    Text.translatable(attacks ? "message.sparkdlc.demolition.attackers"
                            : "message.sparkdlc.demolition.defenders", team)
                            .formatted(attacks ? Formatting.RED : Formatting.AQUA),
                    first ? Text.translatable(attacks ? "message.sparkdlc.demolition.attackers.goal"
                            : "message.sparkdlc.demolition.defenders.goal") : score);
            if (first) {
                player.sendMessage(Text.translatable(attacks ? "message.sparkdlc.demolition.attackers.brief"
                                : "message.sparkdlc.demolition.defenders.brief", truceSeconds,
                        DemolitionRules.FUSE_TICKS / 20, DemolitionRules.DEFUSE_TICKS / 20,
                        DemolitionRules.PLANT_TICKS / 20)
                        .formatted(Formatting.GREEN), false);
                continue;
            }
            player.sendMessage(scoreLine, false);
            if (switched) {
                player.sendMessage(Text.translatable(attacks ? "message.sparkdlc.demolition.switched.attackers"
                        : "message.sparkdlc.demolition.switched.defenders")
                        .formatted(attacks ? Formatting.RED : Formatting.AQUA), false);
            }
        }
    }

    static void tick(ServerWorld world, GameWorldComponent game) {
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        if (bomb.intermission()) {
            tickIntermission(world, game, bomb);
            return;
        }
        TeamFightRoundComponent round = TeamFightService.tickRound(world, game);
        if (round == null) {
            return;
        }
        if (!bomb.active()) {
            return;
        }
        freeze(world, round);
        tickSpectators(world, round);

        GameTimeComponent time = GameTimeComponent.KEY.get(world);
        if (bomb.planted()) {
            if (!time.hasTime()) {
                explode(world, round, bomb);
                return;
            }
            tickPlantedBomb(world, bomb, time.getTime());
            if (tickDefusals(world, round, bomb)) {
                return;
            }
        } else if (!round.truce() && round.ticks() % DemolitionRules.BOMB_CHECK_INTERVAL == 1) {
            // Not in the truce, and not in the tick that ends it: a refit may hold the carrier's stack aside and
            // gives it back at the end of that tick.
            // 非交战时间内不检查，结束它的那一刻也不检查：改装可能把携带者的物品堆暂存在一旁，并在那一刻结束时才归还。
            ensureBomb(world, game, round, bomb);
        }

        int[] alive = TeamFightService.aliveByTeam(world, round);
        int attackers = bomb.attackers();
        int winner = DemolitionRules.winner(attackers, aliveOf(alive, attackers), aliveOf(alive, bomb.defenders()),
                bomb.planted(), !time.hasTime());
        if (winner == DemolitionRules.UNDECIDED) {
            return;
        }
        if (winner == DemolitionRules.DRAW) {
            endRound(world, round, bomb, winner, "message.sparkdlc.team_fight.draw");
        } else if (winner == attackers) {
            endRound(world, round, bomb, winner, "message.sparkdlc.demolition.win.defenders_dead");
        } else {
            endRound(world, round, bomb, winner, aliveOf(alive, attackers) == 0
                    ? "message.sparkdlc.demolition.win.attackers_dead" : "message.sparkdlc.demolition.win.time_up");
        }
    }

    private static int aliveOf(int[] alive, int team) {
        return team >= 1 && team <= alive.length ? alive[team - 1] : 0;
    }

    /**
     * The round being played is decided: {@code winner} is a team, or {@link DemolitionRules#DRAW} for a round nobody
     * gets; {@code key} says how. The round is counted, and then either the match is over
     * ({@link DemolitionRules#matchWinner}), which ends the Wathe game through {@code TeamFightService.finish}, or the
     * pause before the next round begins: the truce is back at once, so nobody is hurt between two rounds, and the
     * clock counts the pause down.
     * 正在进行的回合已分出胜负：{@code winner} 为队伍编号，无人赢下该回合时为 {@link DemolitionRules#DRAW}；{@code key} 说明
     * 胜负方式。该回合计入比分，随后要么比赛结束（{@link DemolitionRules#matchWinner}），经由 {@code TeamFightService.finish}
     * 结束 Wathe 游戏；要么进入下一回合前的间隔：立即回到非交战时间，因此两回合之间无人会受伤，时钟为这段间隔倒计时。
     */
    private static void endRound(ServerWorld world, TeamFightRoundComponent round, DemolitionRoundComponent bomb,
                                 int winner, String key) {
        DEFUSALS.values().removeIf(defusal -> defusal.world() == world.getRegistryKey());
        forgetPlantings(world);
        releaseSpectators(world);
        Text result = winner > 0
                ? Text.translatable(key, winner).formatted(Formatting.GOLD)
                : Text.translatable(key).formatted(Formatting.GRAY);
        bomb.winRound(winner);
        int first = bomb.score(1);
        int second = bomb.score(2);
        int match = DemolitionRules.matchWinner(first, second, bomb.roundNumber());
        if (match != DemolitionRules.UNDECIDED) {
            TeamFightService.announce(world, result);
            TeamFightService.finish(world, round, match, match > 0
                    ? Text.translatable("message.sparkdlc.demolition.match.win", match, bomb.score(match),
                            bomb.score(DemolitionRules.defenders(match))).formatted(Formatting.GOLD)
                    : Text.translatable("message.sparkdlc.demolition.match.draw", first, second)
                            .formatted(Formatting.GRAY));
            return;
        }
        bomb.beginIntermission(DemolitionRules.INTERMISSION_TICKS);
        round.restart();
        GameTimeComponent.KEY.get(world).setTime(DemolitionRules.INTERMISSION_TICKS);
        Text score = Text.translatable("message.sparkdlc.demolition.score", first, second)
                .formatted(Formatting.YELLOW);
        TeamFightService.announce(world, result);
        TeamFightService.announce(world, score);
        for (ServerPlayerEntity player : world.getPlayers()) {
            TeamFightService.title(player, result, score);
        }
    }

    // One tick of the pause between two rounds; the round itself does not tick, so its truce does not run down.
    // 两回合间隔的一刻；回合本身不计时，因此其非交战时间不会流逝。
    private static void tickIntermission(ServerWorld world, GameWorldComponent game, DemolitionRoundComponent bomb) {
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !round.active() || round.decided()) {
            return;
        }
        if (bomb.tickIntermission()) {
            startNextRound(world, game, round, bomb);
        } else if (bomb.intermissionTicks() % 20 == 0) {
            Text left = Text.translatable("message.sparkdlc.demolition.next_round", bomb.intermissionTicks() / 20)
                    .formatted(Formatting.YELLOW);
            for (ServerPlayerEntity player : world.getPlayers()) {
                player.sendMessage(left, true);
            }
        }
    }

    /**
     * The pause is over: the next round of the match. What the last round left on the field is removed (the planted
     * bomb, bodies, dropped items, as Wathe's own reset removes them), every team member lives again, is whole and
     * gets a new kit in a new truce ({@code TeamFightService.restartRound}), each team stands at the spawn point of
     * the side it plays now, the clock is the round's again and a bomb goes to an attacker.
     * 间隔结束：比赛的下一回合。清除上一回合留在场上的东西（已安放的炸弹、尸体、掉落物，与 Wathe 自己的重置所清除的相同），
     * 每名队伍成员复活、恢复完好，并在新的非交战时间里领取新装备（{@code TeamFightService.restartRound}），各队站到其当前所属
     * 一方的出生点，时钟重新成为回合时钟，炸弹交给一名进攻方。
     */
    private static void startNextRound(ServerWorld world, GameWorldComponent game, TeamFightRoundComponent round,
                                       DemolitionRoundComponent bomb) {
        bomb.nextRound();
        for (PlantedBombEntity entity : plantedBombs(world)) {
            entity.discard();
        }
        for (PlayerBodyEntity body : world.getEntitiesByType(WatheEntities.PLAYER_BODY, Entity::isAlive)) {
            body.discard();
        }
        for (ItemEntity item : world.getEntitiesByType(EntityType.ITEM, Entity::isAlive)) {
            item.discard();
        }

        List<ServerPlayerEntity> members = TeamFightService.restartRound(world, game);
        // The spawn points belong to the sides: the attackers start where the first attackers did.
        // 出生点属于攻守双方：进攻方在最初的进攻方出生的地方开局。
        List<TeamFightMapComponent.SpawnPoint> spawns = TeamFightService.usableSpawnPoints(world,
                DemolitionMapComponent.of(world).spawnPoints(), DemolitionRules.TEAMS);
        int attackersPoint = bomb.firstAttackers();
        int defendersPoint = DemolitionRules.defenders(attackersPoint);
        for (ServerPlayerEntity player : members) {
            // Every round hands the bomb out anew. / 每个回合都重新发放炸弹。
            takeBomb(player);
            if (!spawns.isEmpty()) {
                TeamFightMapComponent.SpawnPoint point = spawns.get(
                        (round.teamOf(player) == bomb.attackers() ? attackersPoint : defendersPoint) - 1);
                player.teleport(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
                continue;
            }
            Start start = STARTS.get(player.getUuid());
            if (start != null && start.world() == world.getRegistryKey()) {
                player.teleport(world, start.pos().x, start.pos().y, start.pos().z, start.yaw(), start.pitch());
            }
        }
        GameTimeComponent.KEY.get(world).reset();
        ensureBomb(world, game, round, bomb);
        tellSides(world, round, bomb);
    }

    private static void afterRound(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        boolean was = bomb.active();
        if (was) {
            bomb.clear();
        }
        DEFUSALS.values().removeIf(defusal -> defusal.world() == world.getRegistryKey());
        forgetPlantings(serverWorld);
        releaseSpectators(serverWorld);
        STARTS.values().removeIf(start -> start.world() == world.getRegistryKey());
        if (FROZEN.remove(world.getRegistryKey()) || was) {
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                setFrozen(player, false);
            }
        }
        if (was) {
            for (PlantedBombEntity entity : plantedBombs(serverWorld)) {
                entity.discard();
            }
        }
    }

    // ---- the opening freeze ----

    // Applied again every tick of the truce: a transient modifier is gone after a relog or a restart.
    // 非交战时间内每刻重新施加：临时修饰符在重新登录或重启后就不在了。
    private static void freeze(ServerWorld world, TeamFightRoundComponent round) {
        if (round.truce()) {
            FROZEN.add(world.getRegistryKey());
            for (ServerPlayerEntity player : world.getPlayers()) {
                setFrozen(player, round.teamOf(player) != 0 && GameFunctions.isPlayerPlayingAndAlive(player));
            }
        } else if (FROZEN.remove(world.getRegistryKey())) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                setFrozen(player, false);
            }
        }
    }

    /** Whether the opening freeze holds {@code player} right now. / 开局定身此刻是否正作用于 {@code player}。 */
    public static boolean isFrozen(PlayerEntity player) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(FREEZE_SPEED_ID);
    }

    private static void setFrozen(ServerPlayerEntity player, boolean frozen) {
        setFrozen(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, FREEZE_SPEED_ID, frozen);
        setFrozen(player, EntityAttributes.GENERIC_JUMP_STRENGTH, FREEZE_JUMP_ID, frozen);
    }

    private static void setFrozen(ServerPlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id,
                                  boolean frozen) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null || instance.hasModifier(id) == frozen) {
            return;
        }
        if (frozen) {
            instance.addTemporaryModifier(new EntityAttributeModifier(id, -1.0,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else {
            instance.removeModifier(id);
        }
    }

    // ---- the fallen watch their team ----

    /**
     * Whether this mode holds {@code player}'s camera on a teammate right now; vanilla then does not let the sneak
     * key release it ({@code mixin.gamemode.demolition.ServerPlayerEntityTeamCameraMixin}), since here that key goes
     * to the next teammate.
     * 本模式此刻是否把 {@code player} 的视角固定在队友身上；此时原版不会因潜行键而松开视角
     * （{@code mixin.gamemode.demolition.ServerPlayerEntityTeamCameraMixin}），因为这里该键用于切换到下一名队友。
     */
    public static boolean holdsCamera(ServerPlayerEntity player) {
        return WATCHES.containsKey(player.getUuid());
    }

    /**
     * Whether {@code viewer} died in a demolition round and watches it: such a spectator's instinct shows the living
     * of the own team (in the teammate green, {@code TeamFightService.watchesTeammate}) and nobody else (owner
     * 2026-12-06), instead of Wathe's role colours for everyone. Asked on the client; both components are synced. A
     * spectator who was in no team keeps Wathe's view.
     * {@code viewer} 是否在爆破对局中死亡并正在观战：这样的旁观者的本能只显示己方存活的队友（队友绿色，
     * {@code TeamFightService.watchesTeammate}），不显示其他任何人（所有者 2026-12-06），而不是 Wathe 那样以身份颜色显示所有人。
     * 在客户端询问；两个组件都会同步。从未属于任何队伍的旁观者保持 Wathe 的视野。
     */
    public static boolean watchesOnlyTeam(PlayerEntity viewer) {
        World world = viewer.getWorld();
        return DemolitionRoundComponent.KEY.get(world).active()
                && TeamFightRoundComponent.KEY.get(world).teamOf(viewer) != 0
                && GameFunctions.isPlayerSpectatingOrCreative(viewer)
                && !GameFunctions.isPlayerPlayingAndAlive(viewer);
    }

    // Every tick of an undecided round: whoever died in it is put on, and kept on, the view of a living teammate.
    // Vanilla moves a spectator with the entity watched and would release the camera on the sneak key (refused while
    // {@link #holdsCamera}); a camera taken elsewhere (the spectator menu's teleport, a click on somebody of the
    // other team) comes back on the next tick, and a click on a living teammate is simply a switch.
    // 未分胜负的对局每刻执行：在对局中死亡的人被放到一名存活队友的视角上，并一直留在那里。原版会让旁观者随所观看的实体移动，并在
    // 按下潜行键时松开视角（{@link #holdsCamera} 期间被拒绝）；被带到别处的视角（旁观者菜单的传送、点击了另一队的人）下一刻就会
    // 回来，而点击一名存活的队友就是一次切换。
    private static void tickSpectators(ServerWorld world, TeamFightRoundComponent round) {
        List<ServerPlayerEntity> living = null;
        for (ServerPlayerEntity player : world.getPlayers()) {
            int team = round.teamOf(player);
            if (team == 0 || !player.isSpectator() || GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (living == null) {
                living = world.getPlayers(GameFunctions::isPlayerPlayingAndAlive);
            }
            List<ServerPlayerEntity> mates = new ArrayList<>();
            for (ServerPlayerEntity other : living) {
                if (round.teamOf(other) == team) {
                    mates.add(other);
                }
            }
            UUID id = player.getUuid();
            Watch watch = WATCHES.get(id);
            if (mates.isEmpty()) {
                // Nobody of the team is left to watch: the camera is free. / 己方已无人可看：视角恢复自由。
                if (watch != null) {
                    WATCHES.remove(id);
                    if (player.getCameraEntity() != player) {
                        player.setCameraEntity(player);
                    }
                }
                continue;
            }
            boolean sneaking = player.isSneaking();
            Entity camera = player.getCameraEntity();
            int at = mates.indexOf(camera);
            ServerPlayerEntity target;
            if (at < 0) {
                target = watchedOrNearest(player, watch, mates);
            } else if (sneaking && watch != null && !watch.sneaking()) {
                target = mates.get((at + 1) % mates.size());
            } else {
                target = mates.get(at);
            }
            if (camera != target) {
                player.setCameraEntity(target);
            }
            boolean changed = watch == null || !watch.target().equals(target.getUuid());
            if (changed) {
                player.sendMessage(Text.translatable("message.sparkdlc.demolition.spectate", target.getDisplayName())
                        .formatted(Formatting.YELLOW), true);
            }
            if (changed || watch.sneaking() != sneaking) {
                WATCHES.put(id, new Watch(target.getUuid(), sneaking));
            }
        }
    }

    // The teammate watched before, if still alive; else the nearest one, which for a fresh death is whoever stood
    // closest. / 此前观看的队友（若仍存活）；否则取最近的一名，对刚阵亡的人而言就是离得最近的队友。
    private static ServerPlayerEntity watchedOrNearest(ServerPlayerEntity player, @Nullable Watch watch,
                                                      List<ServerPlayerEntity> mates) {
        ServerPlayerEntity nearest = mates.get(0);
        for (ServerPlayerEntity mate : mates) {
            if (watch != null && mate.getUuid().equals(watch.target())) {
                return mate;
            }
            if (player.squaredDistanceTo(mate) < player.squaredDistanceTo(nearest)) {
                nearest = mate;
            }
        }
        return nearest;
    }

    // The round is decided or the match over: nobody is held any more. A camera still on a teammate stays there until its
    // owner lets go with the sneak key, or Wathe's reset takes everyone out of spectator mode.
    // 对局已分胜负或已结束：不再固定任何人。仍在队友身上的视角会保持到其主人按潜行键松开，或 Wathe 的重置让所有人退出旁观模式。
    private static void releaseSpectators(ServerWorld world) {
        if (WATCHES.isEmpty()) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            WATCHES.remove(player.getUuid());
        }
        // Whoever is left belongs to no loaded player of any world with a round still held. / 剩下的条目不属于任何仍被固定的在线玩家。
        MinecraftServer server = world.getServer();
        WATCHES.keySet().removeIf(id -> server.getPlayerManager().getPlayer(id) == null);
    }

    // ---- the bomb as an item ----

    private static void handOutBomb(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld) || !isDemolition(game)) {
            return;
        }
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        if (bomb.active() && !bomb.planted()) {
            ensureBomb(serverWorld, game, TeamFightRoundComponent.KEY.get(world), bomb);
        }
    }

    /**
     * Takes the bomb from whoever may not hold it (a defender, the dead) and, when no living attacker holds one and
     * none lies in the world, gives one to a living attacker.
     * 从不该持有炸弹的人（防守方、死者）手中收回炸弹；若没有存活的进攻方持有炸弹，世界里也没有掉落的炸弹，则交给一名存活的进攻方。
     *
     * <p>A living attacker is judged by the game's own lists, not by {@code isPlayerPlayingAndAlive}: the first call
     * comes with the kits, from Wathe's {@code ON_FINISH_INITIALIZE}, when the game is not yet marked as running.</p>
     * <p>存活的进攻方按对局自身的名单判断，而不是 {@code isPlayerPlayingAndAlive}：第一次调用随配装发生，来自 Wathe 的
     * {@code ON_FINISH_INITIALIZE}，此时对局尚未被标记为进行中。</p>
     */
    private static void ensureBomb(ServerWorld world, GameWorldComponent game, TeamFightRoundComponent round,
                                   DemolitionRoundComponent bomb) {
        boolean held = false;
        List<ServerPlayerEntity> attackers = new ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            boolean may = round.teamOf(player) == bomb.attackers() && game.hasAnyRole(player.getUuid())
                    && !game.isPlayerDead(player.getUuid()) && !player.isSpectator();
            if (may) {
                attackers.add(player);
            }
            if (holdsBomb(player)) {
                if (may) {
                    held = true;
                } else {
                    takeBomb(player);
                }
            }
        }
        if (held || attackers.isEmpty()
                || !world.getEntitiesByType(EntityType.ITEM, item -> item.isAlive() && isBomb(item.getStack()))
                .isEmpty()) {
            return;
        }
        ServerPlayerEntity carrier = attackers.get(world.getRandom().nextInt(attackers.size()));
        ItemStack stack = new ItemStack(SparkDlcItems.demolitionBomb());
        if (!carrier.getInventory().insertStack(stack)) {
            carrier.dropItem(stack, false);
        }
        carrier.sendMessage(Text.translatable("message.sparkdlc.demolition.carrier").formatted(Formatting.RED), true);
        for (ServerPlayerEntity player : attackers) {
            player.sendMessage(Text.translatable("message.sparkdlc.demolition.carrier_is", carrier.getDisplayName())
                    .formatted(Formatting.YELLOW), false);
        }
    }

    private static boolean holdsBomb(ServerPlayerEntity player) {
        return player.getInventory().containsAny(DemolitionService::isBomb)
                || isBomb(player.currentScreenHandler.getCursorStack());
    }

    private static void takeBomb(ServerPlayerEntity player) {
        player.getInventory().remove(DemolitionService::isBomb, -1, player.playerScreenHandler.getCraftingInput());
        if (isBomb(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        }
    }

    /**
     * Whether {@code player} may drop the bomb with the drop key: it is the selected stack and the player is no
     * spectator. Asked on both sides; the client lets the key through, the server performs the drop.
     * {@code player} 是否可以用丢弃键丢出炸弹：炸弹是选中的物品堆，且玩家不是旁观者。两端都会询问；客户端据此放行按键，服务端据此
     * 执行丢弃。
     */
    public static boolean mayDropSelectedBomb(PlayerEntity player) {
        return player != null && !player.isSpectator() && isBomb(player.getMainHandStack());
    }

    /** The selected-slot drop Wathe would have swallowed. / 执行本会被 Wathe 吞掉的选中栏位丢弃。 */
    public static void dropSelectedBomb(ServerPlayerEntity player) {
        player.updateLastActionTime();
        player.dropSelectedItem(false);
    }

    /**
     * Whether {@code player} may pick the bomb up from the ground: anyone outside a demolition round, in one only a
     * living attacker.
     * {@code player} 是否可以从地上捡起炸弹：爆破对局之外任何人都可以，对局中只有存活的进攻方可以。
     */
    public static boolean mayPickUpBomb(PlayerEntity player) {
        World world = player.getWorld();
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        if (!bomb.active()) {
            return true;
        }
        return !bomb.planted() && TeamFightRoundComponent.KEY.get(world).teamOf(player) == bomb.attackers()
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    // ---- planting ----

    /** Whether a bomb may stand on that face: the top of a bomb site block. / 炸弹能否立在该面上：安放点方块的顶面。 */
    public static boolean isBombSite(World world, BlockPos pos, Direction side) {
        return side == Direction.UP && world.getBlockState(pos).isIn(BOMB_SITES);
    }

    // Why {@code player} may not plant the bomb on that face: null when nothing stands in the way, {@link #SILENT}
    // for a refusal nobody is told about, else the message. The conditions: a demolition round runs and is past its
    // truce, the bomb is not planted yet, the player is a living attacker, the face is a bomb site
    // ({@link #isBombSite}) and the space above it is free. Asked on both sides; every part of it is synced.
    // {@code player} 不能把炸弹安放在该面上的原因：没有阻碍时为 null，不作提示的拒绝为 {@link #SILENT}，否则为提示消息。条件：爆破
    // 对局正在进行且已过非交战时间、炸弹尚未安放、玩家是存活的进攻方、该面是安放点（{@link #isBombSite}）且其上方空间无阻挡。两端
    // 都会询问；其中每一项都是同步的。
    private static @Nullable String plantRefusal(PlayerEntity player, World world, BlockPos clicked, Direction side) {
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (!bomb.active() || bomb.planted() || bomb.intermission() || !round.active() || round.decided()
                || GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || round.teamOf(player) != bomb.attackers() || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return SILENT;
        }
        if (round.truce()) {
            return "message.sparkdlc.demolition.plant.truce";
        }
        if (!isBombSite(world, clicked, side)) {
            return "message.sparkdlc.demolition.plant.not_site";
        }
        BlockPos spot = clicked.up();
        if (!world.getBlockState(spot).getCollisionShape(world, spot).isEmpty()) {
            return "message.sparkdlc.demolition.plant.blocked";
        }
        return null;
    }

    /**
     * Whether {@code player} may plant the bomb on the {@code side} of the block at {@code clicked} right now. The
     * client asks to predict the held use; the server decides in {@link #startPlanting}.
     * {@code player} 此刻能否把炸弹安放在 {@code clicked} 处方块的 {@code side} 面上。客户端据此预测“按住使用”；服务端在
     * {@link #startPlanting} 中作出决定。
     */
    public static boolean mayPlant(PlayerEntity player, World world, BlockPos clicked, Direction side) {
        return plantRefusal(player, world, clicked, side) == null;
    }

    /**
     * {@code player} presses the use button with the bomb on the {@code side} of the block at {@code clicked}.
     * Returns whether a plant begins there (the caller then starts the item use, which lasts
     * {@link DemolitionRules#PLANT_TICKS}); a refusal the player can do something about is said on the action bar.
     * {@code player} 手持炸弹对 {@code clicked} 处方块的 {@code side} 面按下使用键。返回是否从这里开始安放（调用方随即开始物品的
     * “使用”，持续 {@link DemolitionRules#PLANT_TICKS}）；玩家能够纠正的拒绝原因会显示在动作栏。
     */
    public static boolean startPlanting(ServerPlayerEntity player, ServerWorld world, BlockPos clicked,
                                        Direction side) {
        String refusal = plantRefusal(player, world, clicked, side);
        if (refusal != null) {
            if (!refusal.isEmpty()) {
                refuse(player, refusal);
            }
            return false;
        }
        PLANTINGS.put(player.getUuid(), clicked.toImmutable());
        return true;
    }

    /**
     * One tick of the held use, {@code done} ticks into it. Returns whether the plant goes on: the player still may
     * plant there and still looks at the top of the same block within reach. Shows the progress on the action bar.
     * “按住使用”的一刻，已进行 {@code done} 刻。返回安放是否继续：玩家仍可在该处安放，且准星仍在触及范围内对着同一方块的顶面。
     * 进度显示在动作栏。
     */
    public static boolean keepPlanting(ServerPlayerEntity player, int done) {
        BlockPos site = PLANTINGS.get(player.getUuid());
        if (site == null) {
            return false;
        }
        ServerWorld world = player.getServerWorld();
        if (plantRefusal(player, world, site, Direction.UP) != null
                || !(player.raycast(player.getBlockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || hit.getSide() != Direction.UP
                || !hit.getBlockPos().equals(site)) {
            stopPlanting(player);
            return false;
        }
        int cells = DemolitionRules.plantCells(done, DEFUSE_BAR_CELLS);
        player.sendMessage(Text.translatable("message.sparkdlc.demolition.plant.progress",
                Text.literal("■".repeat(cells)).formatted(Formatting.RED),
                Text.literal("□".repeat(DEFUSE_BAR_CELLS - cells)).formatted(Formatting.DARK_GRAY))
                .formatted(Formatting.YELLOW), true);
        if (done % 10 == 0) {
            // Heard around the site: the defenders' cue. / 安放点周围都能听到：这是给防守方的提示。
            world.playSound(null, site.up(), SoundEvents.BLOCK_TRIPWIRE_CLICK_ON, SoundCategory.PLAYERS, 1.0F, 0.8F);
        }
        return true;
    }

    /** The held use ended early: the plant starts over next time. / “按住使用”提前结束：下次从头安放。 */
    public static void stopPlanting(ServerPlayerEntity player) {
        if (PLANTINGS.remove(player.getUuid()) != null) {
            refuse(player, "message.sparkdlc.demolition.plant.stopped");
        }
    }

    /**
     * The held use ran its full time: plants the bomb {@code stack} where the plant began ({@link #plant}).
     * “按住使用”已满时长：把炸弹 {@code stack} 安放在开始安放的位置（{@link #plant}）。
     */
    public static boolean finishPlanting(ServerPlayerEntity player, ItemStack stack) {
        BlockPos site = PLANTINGS.remove(player.getUuid());
        return site != null && plant(player, player.getServerWorld(), site, Direction.UP, stack);
    }

    private static void forgetPlantings(ServerWorld world) {
        if (!PLANTINGS.isEmpty()) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                PLANTINGS.remove(player.getUuid());
            }
        }
    }

    /**
     * Plants the bomb {@code stack} of {@code player} on the {@code side} of the block at {@code clicked}, at once:
     * the act at the end of the held use ({@link #finishPlanting}). Under the conditions of {@link #mayPlant} the
     * stack is used up, the bomb stands there and the round clock becomes the fuse. Returns whether the bomb was
     * planted; a refusal the player can do something about is said on the action bar.
     * 立即把 {@code player} 的炸弹 {@code stack} 安放在 {@code clicked} 处方块的 {@code side} 面上：这是“按住使用”结束时的动作
     * （{@link #finishPlanting}）。满足 {@link #mayPlant} 的条件时消耗物品堆，炸弹立在那里，对局时钟成为引信。返回是否已安放；玩家
     * 能够纠正的拒绝原因会显示在动作栏。
     */
    public static boolean plant(ServerPlayerEntity player, ServerWorld world, BlockPos clicked, Direction side,
                                ItemStack stack) {
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        String refusal = plantRefusal(player, world, clicked, side);
        if (refusal != null) {
            return !refusal.isEmpty() && refuse(player, refusal);
        }
        Vec3d pos = Vec3d.ofBottomCenter(clicked.up());
        if (spawnPlantedBomb(world, pos) == null) {
            return false;
        }
        stack.decrement(1);
        bomb.plant(pos);
        // The round clock is the fuse from here on: it is what the blast waits for and what every HUD shows.
        // 此后对局时钟就是引信：爆炸等的是它，所有人的 HUD 显示的也是它。
        GameTimeComponent.KEY.get(world).setTime(DemolitionRules.FUSE_TICKS);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundCategory.PLAYERS,
                4.0F, 0.5F);
        int seconds = DemolitionRules.FUSE_TICKS / 20;
        Text title = Text.translatable("message.sparkdlc.demolition.planted").formatted(Formatting.RED);
        for (ServerPlayerEntity other : world.getPlayers()) {
            boolean attacks = round.teamOf(other) == bomb.attackers();
            TeamFightService.title(other, title, Text.translatable(attacks
                    ? "message.sparkdlc.demolition.planted.attackers"
                    : "message.sparkdlc.demolition.planted.defenders", seconds, DemolitionRules.DEFUSE_TICKS / 20));
        }
        TeamFightService.announce(world, Text.translatable("message.sparkdlc.demolition.planted.chat",
                player.getDisplayName(), seconds).formatted(Formatting.RED));
        return true;
    }

    private static boolean refuse(ServerPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(key).formatted(Formatting.RED), true);
        return false;
    }

    private static @Nullable PlantedBombEntity spawnPlantedBomb(ServerWorld world, Vec3d pos) {
        PlantedBombEntity entity = SparkDlcEntities.plantedBomb().create(world);
        if (entity == null) {
            return null;
        }
        entity.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        return world.spawnEntity(entity) ? entity : null;
    }

    private static List<? extends PlantedBombEntity> plantedBombs(ServerWorld world) {
        return world.getEntitiesByType(SparkDlcEntities.plantedBomb(), Entity::isAlive);
    }

    /**
     * Whether {@code entity} is the planted bomb of the round of its world; one that is not removes itself.
     * {@code entity} 是否为其所在世界对局中已安放的炸弹；不是的会自行消失。
     */
    public static boolean isPlantedBomb(PlantedBombEntity entity) {
        Vec3d pos = DemolitionRoundComponent.KEY.get(entity.getWorld()).bombPos();
        return pos != null && entity.squaredDistanceTo(pos) < 1.0;
    }

    // Beeps faster as the fuse runs down, and puts the bomb back where it was planted should its entity be gone.
    // 引信越短蜂鸣越快；炸弹实体不见了时，把它放回安放处。
    private static void tickPlantedBomb(ServerWorld world, DemolitionRoundComponent bomb, int ticksLeft) {
        Vec3d pos = bomb.bombPos();
        if (pos == null) {
            return;
        }
        int interval = ticksLeft > 200 ? 20 : ticksLeft > 100 ? 10 : 5;
        if (ticksLeft % interval == 0) {
            world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(),
                    SoundCategory.PLAYERS, 3.0F, 2.0F);
        }
        if (ticksLeft % 20 == 0 && world.isChunkLoaded(BlockPos.ofFloored(pos)) && plantedBombs(world).isEmpty()) {
            spawnPlantedBomb(world, pos);
        }
    }

    // ---- defusing ----

    /**
     * A right click of {@code player} on the planted bomb; a held use button repeats it. Starts, or keeps going, the
     * defusal of a living defender of the bomb's round.
     * {@code player} 对已安放炸弹的一次右键；按住使用键会重复发送。开始或延续炸弹所属对局中一名存活防守方的拆除。
     */
    public static void defuseClick(ServerPlayerEntity player, PlantedBombEntity entity) {
        ServerWorld world = player.getServerWorld();
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(world);
        TeamFightRoundComponent round = TeamFightRoundComponent.KEY.get(world);
        if (!bomb.planted() || bomb.intermission() || round.decided() || !mayDefuse(player, round, bomb)
                || !isPlantedBomb(entity)) {
            return;
        }
        int now = world.getServer().getTicks();
        Defusal running = DEFUSALS.get(player.getUuid());
        boolean goesOn = running != null && running.world() == world.getRegistryKey()
                && now - running.lastTick() <= DemolitionRules.DEFUSE_GAP_TICKS;
        DEFUSALS.put(player.getUuid(), new Defusal(world.getRegistryKey(), goesOn ? running.startTick() : now, now));
    }

    private static boolean mayDefuse(ServerPlayerEntity player, TeamFightRoundComponent round,
                                     DemolitionRoundComponent bomb) {
        Vec3d pos = bomb.bombPos();
        return pos != null && round.teamOf(player) == bomb.defenders() && GameFunctions.isPlayerPlayingAndAlive(player)
                && player.squaredDistanceTo(pos) <= DemolitionRules.DEFUSE_REACH * DemolitionRules.DEFUSE_REACH;
    }

    // True when the bomb was defused and the round is decided. / 炸弹已被拆除、回合已分出胜负时返回 true。
    private static boolean tickDefusals(ServerWorld world, TeamFightRoundComponent round,
                                        DemolitionRoundComponent bomb) {
        if (DEFUSALS.isEmpty()) {
            return false;
        }
        int now = world.getServer().getTicks();
        Iterator<Map.Entry<UUID, Defusal>> entries = DEFUSALS.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<UUID, Defusal> entry = entries.next();
            Defusal defusal = entry.getValue();
            if (defusal.world() != world.getRegistryKey()) {
                continue;
            }
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(entry.getKey());
            if (player == null || player.getServerWorld() != world || !mayDefuse(player, round, bomb)
                    || now - defusal.lastTick() > DemolitionRules.DEFUSE_GAP_TICKS) {
                entries.remove();
                if (player != null) {
                    player.sendMessage(Text.translatable("message.sparkdlc.demolition.defuse.stopped")
                            .formatted(Formatting.RED), true);
                }
                continue;
            }
            int done = now - defusal.startTick();
            if (done >= DemolitionRules.DEFUSE_TICKS) {
                defused(world, round, bomb, player);
                return true;
            }
            int cells = DemolitionRules.defuseCells(done, DEFUSE_BAR_CELLS);
            player.sendMessage(Text.translatable("message.sparkdlc.demolition.defuse.progress",
                    Text.literal("■".repeat(cells)).formatted(Formatting.GREEN),
                    Text.literal("□".repeat(DEFUSE_BAR_CELLS - cells)).formatted(Formatting.DARK_GRAY))
                    .formatted(Formatting.AQUA), true);
            if (done % 10 == 0) {
                Vec3d pos = bomb.bombPos();
                if (pos != null) {
                    world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_TRIPWIRE_CLICK_ON,
                            SoundCategory.PLAYERS, 1.0F, 1.6F);
                }
            }
        }
        return false;
    }

    private static void defused(ServerWorld world, TeamFightRoundComponent round, DemolitionRoundComponent bomb,
                                ServerPlayerEntity player) {
        Vec3d pos = bomb.bombPos();
        if (pos != null) {
            world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS,
                    4.0F, 1.2F);
        }
        for (PlantedBombEntity entity : plantedBombs(world)) {
            entity.discard();
        }
        TeamFightService.announce(world, Text.translatable("message.sparkdlc.demolition.defused.chat",
                player.getDisplayName()).formatted(Formatting.AQUA));
        endRound(world, round, bomb, bomb.defenders(), "message.sparkdlc.demolition.win.defused");
    }

    // ---- the blast ----

    private static void explode(ServerWorld world, TeamFightRoundComponent round, DemolitionRoundComponent bomb) {
        Vec3d pos = bomb.bombPos();
        if (pos != null) {
            blast(world, pos);
        }
        endRound(world, round, bomb, bomb.attackers(), "message.sparkdlc.demolition.win.exploded");
    }

    // One blast through the attack core, like the M67's but larger and caused by nobody: no team is spared and no
    // kill is rewarded. No vanilla explosion, so no block breaks.
    // 经由攻击核心的一次爆炸，与 M67 相同但更大，且不归属任何人：不分队伍，也没有击杀奖励。不产生原版爆炸，因此不破坏方块。
    private static void blast(ServerWorld world, Vec3d pos) {
        List<? extends PlantedBombEntity> planted = plantedBombs(world);
        // The blast is measured from an entity; with the bomb's chunk unloaded a stand-in at its place serves.
        // 爆炸以一个实体为基准计算；炸弹所在区块未加载时，用一个位于原处的替身。
        PlantedBombEntity source = planted.isEmpty() ? SparkDlcEntities.plantedBomb().create(world) : planted.get(0);
        if (source == null) {
            return;
        }
        if (planted.isEmpty()) {
            source.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        }
        Vec3d center = source.getBoundingBox().getCenter();
        world.playSound(null, BlockPos.ofFloored(center), SparkDlcSounds.M67_EXPLODE, SoundCategory.PLAYERS,
                10.0F, 0.7F);
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 4, 2.0, 1.0, 2.0, 0);
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y, center.z, 200, 2.0, 1.0, 2.0, 0.2);
        SparkRoleApi.carveSmoke(world, center, DemolitionRules.BLAST_RADIUS);

        List<ServerPlayerEntity> candidates = List.copyOf(world.getPlayers(GameFunctions::isPlayerAliveAndSurvival));
        // The rays of the blast are cast here, once, before anyone is hurt. / 爆炸的射线在此一次性投出，早于任何人受伤。
        BlastVictims victims = GrenadeBlastService.victims(world, source, candidates, DemolitionRules.BLAST_RADIUS);
        Identifier reason = SparkDlcDeathReasons.DEMOLITION_BOMB;
        for (ServerPlayerEntity victim : victims.all()) {
            if (GameFunctions.isPlayerAliveAndSurvival(victim)) {
                AttackOriginScope.runBlast(center, () -> victims.settle(victim, DemolitionRules.BLAST_RAY_DAMAGE,
                        null, reason, () -> GameFunctions.killPlayer(victim, true, null, reason)));
            }
        }
        for (PlantedBombEntity entity : planted) {
            entity.discard();
        }
    }

    // ---- sight ----

    // Runs on every client several times per visible entity per frame: the entity test comes first.
    // 在每个客户端上对每个可见实体每帧运行数次：先做实体判断。
    private static FactionInstinctPolicy.@Nullable InstinctResult bombOutline(
            PlayerEntity viewer, Entity target, GameWorldComponent game) {
        if (!(target instanceof PlantedBombEntity)
                && !(target instanceof ItemEntity item && isBomb(item.getStack()))) {
            return null;
        }
        DemolitionRoundComponent bomb = DemolitionRoundComponent.KEY.get(viewer.getWorld());
        if (!bomb.active() || TeamFightRoundComponent.KEY.get(viewer.getWorld()).teamOf(viewer) != bomb.attackers()) {
            return null;
        }
        return FactionInstinctPolicy.InstinctResult.show(DemolitionRules.BOMB_COLOR, false,
                DemolitionRules.INSTINCT_PRIORITY);
    }
}
