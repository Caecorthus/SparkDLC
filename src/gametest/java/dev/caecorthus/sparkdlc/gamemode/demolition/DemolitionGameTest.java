package dev.caecorthus.sparkdlc.gamemode.demolition;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.entity.PlantedBombEntity;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightLoadoutComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The demolition mode ({@code sparkdlc:demolition}): its pure rules, the saved forms of what it adds, the
 * administrator command that names the attacking team, and rounds played by fake players (kits without the static
 * rope, the bomb as an item, the opening freeze, the held plant, the fuse, the defusal, the fallen watching their
 * team and every way a round ends).
 * <p>
 * Rounds are walked by hand as in {@code TeamFightGameTest}, and for the same reason: Wathe's own start resets the
 * map and moves everyone, which a shared game-test world cannot take. So a round here is the mode's
 * {@code initializeGame}, then {@code ON_FINISH_INITIALIZE}, then ACTIVE, the mode's {@code tickServerGameLoop} per
 * round tick and {@code ON_FINISH_FINALIZE} after the stop, all inside one server tick, in a batch of their own, with
 * every global put back. Wathe's clock does not run inside one server tick, so the fuse is run out by setting it.
 * <p>
 * A demolition game is a match of rounds: a decided round is counted and, unless it decides the match, followed by a
 * pause and the next round in the same Wathe game. The match tests play their rounds end to end the same way (kills,
 * the deciding tick, the pause tick by tick), so the side switch and the early end are reached through the mode's own
 * round end and round start and never by writing the score.
 * <p>
 * The defusal is the one thing measured in server ticks (a held use button is a packet every few ticks), so its test
 * runs over real ticks in a batch of its own: there Wathe itself ticks the mode, and the test only clicks. The
 * defusal looks its player up through the player manager, hence the fake players registered there for that test.
 * <p>
 * Two things vanilla does in a player's own tick never happen to a fake player (Fabric's {@code FakePlayer.tick} is
 * empty, and {@code playerTick} is driven by a connection it does not have): an item in use does not age, and a
 * camera on another entity is neither followed nor released. So the held plant is driven through the bomb item's own
 * methods, in the order vanilla calls them, and the camera of the fallen is read after the mode's tick; the sneak key
 * not releasing a held camera ({@code ServerPlayerEntityTeamCameraMixin}) is beyond these tests.
 * <p>
 * 爆破模式（{@code sparkdlc:demolition}）的测试：纯规则、新增内容的存档形式、指定进攻队伍的管理员命令，以及由假玩家进行的对局
 * （不含静力绳的配装、作为物品的炸弹、开局定身、按住安放、引信、拆除、阵亡者观看己方以及对局结束的每一种方式）。
 * <p>
 * 原版在玩家自身 tick 中做的两件事不会发生在假玩家身上（Fabric 的 {@code FakePlayer.tick} 为空，{@code playerTick} 由它并不具备的
 * 连接驱动）：使用中的物品不会计时，位于其他实体上的视角既不会跟随也不会松开。因此“按住安放”按原版的调用顺序经由炸弹物品自身的方法
 * 驱动，阵亡者的视角则在模式 tick 之后读取；“潜行键不会松开被固定的视角”（{@code ServerPlayerEntityTeamCameraMixin}）不在这些
 * 测试的范围内。
 * <p>
 * 对局与 {@code TeamFightGameTest} 一样手动推进，原因也相同：Wathe 自己的开局会重置地图并移动所有人，共享的游戏测试世界承受不了。
 * 因此这里的一局是：模式的 {@code initializeGame}、{@code ON_FINISH_INITIALIZE}、切换为 ACTIVE、每个对局刻调用模式的
 * {@code tickServerGameLoop}、停止后的 {@code ON_FINISH_FINALIZE}，全部在同一个服务端刻内完成，放在单独的批次里，并恢复所有全局
 * 状态。Wathe 的时钟在同一个服务端刻内不会走动，因此引信靠直接设置来耗尽。
 * <p>
 * 一局爆破游戏是由多个回合组成的比赛：分出胜负的回合会被计分，除非它决出了比赛，否则经过一段间隔后在同一局 Wathe 游戏内开始
 * 下一回合。比赛相关的测试以同样的方式把回合从头打到尾（击杀、判定的那一刻、逐刻走完间隔），因此换边与提前结束都是经由模式自己的
 * 回合结束与回合开始到达的，从不直接改写比分。
 * <p>
 * 只有拆除以服务端刻计时（按住使用键相当于每隔几刻发来一个数据包），因此它的测试跨越真实的刻，放在自己的批次里：此时由 Wathe
 * 自己推进模式，测试只负责点击。拆除通过玩家管理器查找玩家，所以该测试会把假玩家登记到那里。
 */
public final class DemolitionGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    // The round tests fire Wathe's round events on the shared world: no other test may be mid-flight then.
    // 对局测试会在共享世界上触发 Wathe 的对局事件：此时不能有其他测试正在进行。
    private static final String ROUND_BATCH = "demolition_round";
    // Alone in its batch: its game stays ACTIVE over real server ticks. / 独占一个批次：它的对局会在多个真实服务端刻内保持 ACTIVE。
    private static final String DEFUSE_BATCH = "demolition_defuse";

    private static final Identifier KNIFE = GameConstants.DeathReasons.KNIFE;
    private static final double EPSILON = 1.0E-9;

    // ---- the defusal's timeline, in test ticks / 拆除测试的时间线（测试刻） ----

    // A client repeats a held use every 4 ticks. / 客户端按住使用键时每 4 刻重复一次。
    private static final int CLICK_EVERY = 4;
    // Until here an attacker and a defender out of reach hold use, for longer than a defusal takes.
    // 在此之前由一名进攻方与一名够不着炸弹的防守方按住使用键，时长超过一次拆除所需。
    private static final int NEAR_AT = DemolitionRules.DEFUSE_TICKS + 20;
    private static final int AWAY_AT = NEAR_AT + DemolitionRules.DEFUSE_TICKS / 2;
    // Away for one click only: the clicks at the bomb before and after are close enough to count as one hold, so
    // it is the walking away, and not a gap, that has to start the defusal over.
    // 只离开一次点击的时间：前后两次在炸弹旁的点击间隔足够短，仍算作同一次按住；因此让拆除从头再来的只能是走开，而不是间隔过长。
    private static final int BACK_AT = AWAY_AT + CLICK_EVERY;
    private static final int LET_GO_AT = BACK_AT + DemolitionRules.DEFUSE_TICKS / 2;
    private static final int AGAIN_AT = LET_GO_AT + 2 * DemolitionRules.DEFUSE_GAP_TICKS;
    private static final int DEFUSED_AT = AGAIN_AT + DemolitionRules.DEFUSE_TICKS;
    // The first click of a stretch may be a few ticks late, and tests tick after the world.
    // 每一段的第一次点击可能晚几刻，且测试在世界之后 tick。
    private static final int DEFUSE_SLACK = CLICK_EVERY + 2;

    // ---- pure rules / 纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sidesWinnerAndDefuseBarFollowTheRules(TestContext test) {
        require(DemolitionRules.TEAMS == 2 && DemolitionRules.FUSE_TICKS == 40 * 20
                        && DemolitionRules.DEFUSE_TICKS == 4 * 20 && DemolitionRules.PLANT_TICKS == 4 * 20,
                "two teams, a 40 s fuse, a 4 s plant and a 4 s defusal");
        require(DemolitionRules.TRUCE_TICKS > 0 && DemolitionRules.TRUCE_TICKS < TeamFightRules.TRUCE_TICKS,
                "the truce of a demolition round is shorter than a team fight's");
        require(DemolitionRules.DEFUSE_GAP_TICKS >= CLICK_EVERY && DemolitionRules.DEFUSE_GAP_TICKS < DemolitionRules.DEFUSE_TICKS,
                "a held use button, one packet every " + CLICK_EVERY + " ticks, keeps a defusal going");

        require(DemolitionRules.attackers(1) == 1 && DemolitionRules.attackers(2) == 2, "a map names team 1 or 2");
        require(DemolitionRules.attackers(0) == DemolitionRules.DEFAULT_ATTACKERS
                        && DemolitionRules.attackers(3) == DemolitionRules.DEFAULT_ATTACKERS
                        && DemolitionRules.attackers(-1) == DemolitionRules.DEFAULT_ATTACKERS
                        && DemolitionRules.DEFAULT_ATTACKERS == 1, "anything else is team 1");
        require(DemolitionRules.defenders(1) == 2 && DemolitionRules.defenders(2) == 1, "the other team defends");

        int undecided = DemolitionRules.UNDECIDED;
        int draw = DemolitionRules.DRAW;
        // Not planted. / 未安放。
        require(DemolitionRules.winner(1, 2, 2, false, false) == undecided, "both sides alive with time left: undecided");
        require(DemolitionRules.winner(1, 0, 2, false, false) == 2 && DemolitionRules.winner(2, 0, 1, false, false) == 1,
                "no attacker alive before the plant: the defenders win");
        require(DemolitionRules.winner(1, 2, 0, false, false) == 1 && DemolitionRules.winner(2, 1, 0, false, false) == 2,
                "no defender alive: the attackers win");
        require(DemolitionRules.winner(1, 0, 0, false, false) == draw && DemolitionRules.winner(2, 0, 0, false, true) == draw,
                "nobody alive before the plant is a draw");
        require(DemolitionRules.winner(1, 2, 2, false, true) == 2 && DemolitionRules.winner(2, 1, 3, false, true) == 1,
                "time up before the plant: the defenders win");
        require(DemolitionRules.winner(1, 0, 1, false, true) == 2 && DemolitionRules.winner(1, 3, 0, false, true) == 1,
                "a side with nobody alive loses at time up too");
        // Planted: only the defenders' deaths count here; the blast and the defusal are decided where they happen.
        // 已安放：这里只看防守方是否全灭；爆炸与拆除在其发生处判定。
        require(DemolitionRules.winner(1, 0, 2, true, false) == undecided
                        && DemolitionRules.winner(2, 0, 1, true, false) == undecided,
                "dead attackers change nothing once the bomb is planted");
        require(DemolitionRules.winner(1, 2, 2, true, true) == undecided && DemolitionRules.winner(1, 0, 2, true, true) == undecided,
                "the clock of a planted bomb is the blast, not asked here");
        require(DemolitionRules.winner(1, 2, 0, true, false) == 1 && DemolitionRules.winner(2, 1, 0, true, false) == 2
                        && DemolitionRules.winner(1, 0, 0, true, false) == 1,
                "no defender alive after the plant: the attackers win, living or not");

        int cells = 8;
        require(DemolitionRules.defuseCells(0, cells) == 0 && DemolitionRules.defuseCells(-5, cells) == 0,
                "no progress fills no cell");
        require(DemolitionRules.defuseCells(DemolitionRules.DEFUSE_TICKS / 2, cells) == cells / 2, "halfway is half the bar");
        require(DemolitionRules.defuseCells(DemolitionRules.DEFUSE_TICKS - 1, cells) == cells - 1,
                "the last cell is filled by the last tick only");
        require(DemolitionRules.defuseCells(DemolitionRules.DEFUSE_TICKS, cells) == cells
                && DemolitionRules.defuseCells(10 * DemolitionRules.DEFUSE_TICKS, cells) == cells, "the bar never overflows");
        int previous = 0;
        for (int ticks = 0; ticks <= DemolitionRules.DEFUSE_TICKS; ticks++) {
            int filled = DemolitionRules.defuseCells(ticks, cells);
            require(filled >= previous, "the bar shrank at " + ticks);
            previous = filled;
        }

        // The plant's bar, over its own length. / 安放的进度条，按安放自己的时长计算。
        require(DemolitionRules.plantCells(0, cells) == 0 && DemolitionRules.plantCells(-5, cells) == 0,
                "no plant progress fills no cell");
        require(DemolitionRules.plantCells(DemolitionRules.PLANT_TICKS / 2, cells) == cells / 2,
                "half a plant is half the bar");
        require(DemolitionRules.plantCells(DemolitionRules.PLANT_TICKS - 1, cells) == cells - 1,
                "the last cell of a plant is filled by its last tick only");
        require(DemolitionRules.plantCells(DemolitionRules.PLANT_TICKS, cells) == cells
                && DemolitionRules.plantCells(10 * DemolitionRules.PLANT_TICKS, cells) == cells,
                "the plant's bar never overflows");
        require(DemolitionRules.plantCells(DemolitionRules.PLANT_TICKS, 0) == 0, "a bar without cells fills none");
        previous = 0;
        for (int ticks = 0; ticks <= DemolitionRules.PLANT_TICKS; ticks++) {
            int filled = DemolitionRules.plantCells(ticks, cells);
            require(filled >= previous && filled <= cells, "the plant's bar shrank or overflowed at " + ticks);
            previous = filled;
        }
        test.complete();
    }

    /**
     * The match: {@link DemolitionRules#TOTAL_ROUNDS} rounds at most, the sides switched after
     * {@link DemolitionRules#HALF_ROUNDS}, over as soon as one team cannot be caught any more.
     * 比赛：至多 {@link DemolitionRules#TOTAL_ROUNDS} 回合，{@link DemolitionRules#HALF_ROUNDS} 回合后换边，一旦某队已无法被
     * 追上即告结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMatchIsThirteenRoundsWithASideSwitchAndEndsOnceItIsOutOfReach(TestContext test) {
        int total = DemolitionRules.TOTAL_ROUNDS;
        int half = DemolitionRules.HALF_ROUNDS;
        int toWin = DemolitionRules.WIN_ROUNDS;
        int undecided = DemolitionRules.UNDECIDED;
        int draw = DemolitionRules.DRAW;
        require(total == 13 && toWin == 7 && half == 6 && DemolitionRules.INTERMISSION_TICKS == 5 * 20,
                "thirteen rounds, seven to win, the switch after six, a pause of 5 s");
        require(toWin == total / 2 + 1 && half == total - toWin && toWin < total,
                "seven wins are out of reach of the other team, and are reached before the last round");

        require(DemolitionRules.attackersOfRound(1, 1) == 1 && DemolitionRules.attackersOfRound(1, half) == 1,
                "the first attackers attack for the first half");
        require(DemolitionRules.attackersOfRound(1, half + 1) == 2 && DemolitionRules.attackersOfRound(1, total) == 2,
                "the other team attacks from the round after the switch to the last");
        require(DemolitionRules.attackersOfRound(2, 1) == 2 && DemolitionRules.attackersOfRound(2, half) == 2
                        && DemolitionRules.attackersOfRound(2, half + 1) == 1
                        && DemolitionRules.attackersOfRound(2, total) == 1, "the same when team 2 attacks first");
        for (int first = 1; first <= 2; first++) {
            int attackingRounds = 0;
            for (int round = 1; round <= total; round++) {
                int attackers = DemolitionRules.attackersOfRound(first, round);
                require(attackers == 1 || attackers == 2, "round " + round + " has an attacking team");
                attackingRounds += attackers == first ? 1 : 0;
            }
            require(attackingRounds == half, "the first attackers attack in " + half + " rounds: " + attackingRounds);
        }

        require(DemolitionRules.matchWinner(0, 0, 0) == undecided, "nothing is decided before the first round");
        require(DemolitionRules.matchWinner(7, 0, 7) == 1 && DemolitionRules.matchWinner(0, 7, 7) == 2,
                "seven rounds in a row win the match with six left");
        require(DemolitionRules.matchWinner(6, 0, 6) == undecided && DemolitionRules.matchWinner(0, 6, 6) == undecided,
                "six in a row can still be answered by seven");
        require(DemolitionRules.matchWinner(6, 6, 12) == undecided, "six all before the last round is open");
        require(DemolitionRules.matchWinner(7, 6, 13) == 1 && DemolitionRules.matchWinner(6, 7, 13) == 2,
                "the last round decides a match that was level");
        require(DemolitionRules.matchWinner(6, 4, 12) == 1 && DemolitionRules.matchWinner(4, 6, 12) == 2,
                "after rounds nobody won, a lead larger than the rounds left wins below seven");
        require(DemolitionRules.matchWinner(6, 4, 11) == undecided, "a lead of two with two rounds left is open");
        require(DemolitionRules.matchWinner(5, 5, 13) == draw && DemolitionRules.matchWinner(0, 0, 13) == draw,
                "level after the last round is a draw");
        require(DemolitionRules.matchWinner(6, 5, 13) == 1 && DemolitionRules.matchWinner(0, 1, 13) == 2,
                "any lead after the last round wins");
        require(DemolitionRules.matchWinner(5, 5, 20) == draw, "there is no round after the last");
        // Every score a match can reach: the winner is the team the other cannot catch, and only that.
        // 比赛可能出现的每一种比分：胜者是对手已无法追上的那支队伍，仅此而已。
        for (int played = 0; played <= total; played++) {
            int left = total - played;
            for (int one = 0; one <= played; one++) {
                for (int two = 0; one + two <= played; two++) {
                    int expected = one > two + left ? 1 : two > one + left ? 2 : left == 0 ? draw : undecided;
                    int winner = DemolitionRules.matchWinner(one, two, played);
                    require(winner == expected, one + ":" + two + " after " + played + " rounds is " + winner
                            + " instead of " + expected);
                    require(played == total || winner != draw, "a match is not drawn before its last round");
                    require(Math.max(one, two) < toWin || winner == (one > two ? 1 : 2),
                            toWin + " wins always win: " + one + ":" + two + " after " + played);
                }
            }
        }
        test.complete();
    }

    // ---- saved forms and the command / 存档形式与命令 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoundAndTheAttackingTeamSurviveASaveAndLoad(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();

        // Detached instances: the world's own components are not touched. / 使用独立实例：不触碰世界自身的组件。
        DemolitionRoundComponent running = new DemolitionRoundComponent(world);
        require(!running.active() && running.attackers() == 0 && running.defenders() == 0 && !running.planted()
                && running.bombPos() == null, "no round: no sides, no bomb");
        require(!reload(running, new DemolitionRoundComponent(world), lookup).active(), "no round is saved outside one");

        running.begin(2);
        DemolitionRoundComponent carried = reload(running, new DemolitionRoundComponent(world), lookup);
        require(carried.active() && carried.attackers() == 2 && carried.defenders() == 1 && !carried.planted()
                && carried.bombPos() == null, "a round whose bomb is still carried survives a save and load");

        Vec3d at = new Vec3d(12.5, 64.0, -7.5);
        running.plant(at);
        DemolitionRoundComponent planted = reload(running, new DemolitionRoundComponent(world), lookup);
        require(planted.active() && planted.attackers() == 2 && planted.planted() && at.equals(planted.bombPos()),
                "a planted bomb and its place survive a save and load: " + planted.bombPos());

        NbtCompound unknownTeam = new NbtCompound();
        unknownTeam.putInt("Attackers", 5);
        unknownTeam.putBoolean("Planted", true);
        DemolitionRoundComponent refused = new DemolitionRoundComponent(world);
        refused.readFromNbt(unknownTeam, lookup);
        require(!refused.active() && !refused.planted() && refused.bombPos() == null,
                "a saved attacking team that is neither 1 nor 2 is no round");

        running.clear();
        require(!running.active() && !running.planted() && running.bombPos() == null && running.defenders() == 0,
                "a cleared round is no round");
        running.clear();
        require(!reload(running, new DemolitionRoundComponent(world), lookup).active(), "clearing twice changes nothing");

        // The match: the round, who attacked first, the score and a running pause.
        // 比赛进度：第几回合、谁先攻、比分，以及进行中的间隔。
        DemolitionRoundComponent match = new DemolitionRoundComponent(world);
        require(match.roundNumber() == 0 && match.firstAttackers() == 0 && match.score(1) == 0 && match.score(2) == 0
                && !match.intermission() && match.intermissionTicks() == 0, "no match: no round, no score, no pause");
        match.begin(2);
        require(match.roundNumber() == 1 && match.firstAttackers() == 2 && match.attackers() == 2 && match.score(1) == 0
                && match.score(2) == 0 && !match.intermission(), "a match begins in round 1 at 0:0");
        NbtCompound firstRound = new NbtCompound();
        match.writeToNbt(firstRound, lookup);
        require(!firstRound.contains("Intermission"), "no pause is saved while a round is played");
        match.winRound(2);
        match.winRound(2);
        match.winRound(1);
        match.winRound(DemolitionRules.DRAW);
        match.winRound(0);
        match.winRound(3);
        require(match.score(1) == 1 && match.score(2) == 2 && match.score(0) == 0 && match.score(3) == 0,
                "only a team is given a round: " + match.score(1) + ":" + match.score(2));
        match.beginIntermission(37);
        DemolitionRoundComponent paused = reload(match, new DemolitionRoundComponent(world), lookup);
        require(paused.active() && paused.roundNumber() == 1 && paused.firstAttackers() == 2 && paused.attackers() == 2
                        && paused.score(1) == 1 && paused.score(2) == 2,
                "the round, the first attackers and the score survive a save and load: round " + paused.roundNumber()
                        + ", " + paused.score(1) + ":" + paused.score(2));
        require(paused.intermission() && paused.intermissionTicks() == 37,
                "a running pause survives with the ticks it has left: " + paused.intermissionTicks());
        for (int left = 36; left >= 1; left--) {
            require(!paused.tickIntermission() && paused.intermissionTicks() == left, "the pause runs: " + left + " left");
        }
        require(paused.tickIntermission() && !paused.intermission() && !paused.tickIntermission(),
                "the pause runs out once, in its last tick");
        match.beginIntermission(0);
        require(match.intermission() && match.intermissionTicks() == 1, "a pause lasts a tick at least");

        // Past the switch: the attackers of the round are no longer the first attackers.
        // 换边之后：当前回合的进攻方不再是最初的进攻方。
        for (int number = 2; number <= DemolitionRules.HALF_ROUNDS + 1; number++) {
            match.nextRound();
            require(match.roundNumber() == number && !match.intermission() && !match.planted()
                            && match.attackers() == DemolitionRules.attackersOfRound(2, number),
                    "round " + number + " begins unplanted, without a pause, with its attackers");
        }
        match.plant(at);
        DemolitionRoundComponent switched = reload(match, new DemolitionRoundComponent(world), lookup);
        require(switched.roundNumber() == DemolitionRules.HALF_ROUNDS + 1 && switched.attackers() == 1
                        && switched.defenders() == 2 && switched.firstAttackers() == 2 && switched.score(1) == 1
                        && switched.score(2) == 2 && switched.planted() && at.equals(switched.bombPos())
                        && !switched.intermission(),
                "a match past its switch survives a save and load: round " + switched.roundNumber() + ", team "
                        + switched.attackers() + " attacks, team " + switched.firstAttackers() + " did first");
        match.nextRound();
        require(!match.planted() && match.bombPos() == null && match.score(1) == 1 && match.score(2) == 2,
                "the next round is unplanted again and keeps the score");

        // A round saved before the match existed (the attacking team and the plant only) is its first round.
        // 在比赛出现之前存盘的对局（只有进攻队伍与是否已安放）就是比赛的第一回合。
        NbtCompound oldFormat = new NbtCompound();
        oldFormat.putInt("Attackers", 2);
        oldFormat.putBoolean("Planted", false);
        DemolitionRoundComponent old = new DemolitionRoundComponent(world);
        old.readFromNbt(oldFormat, lookup);
        require(old.active() && old.attackers() == 2 && old.roundNumber() == 1 && old.firstAttackers() == 2
                        && old.score(1) == 0 && old.score(2) == 0 && !old.intermission() && !old.planted(),
                "a save of the old format reads as round 1 at 0:0: round " + old.roundNumber());
        // What was loaded before is not kept by a load that names less. / 此前读入的内容不会因为新读入的存档内容较少而残留。
        paused.readFromNbt(oldFormat, lookup);
        require(paused.roundNumber() == 1 && paused.score(1) == 0 && paused.score(2) == 0 && !paused.intermission(),
                "a load replaces the match that was there");
        paused.readFromNbt(new NbtCompound(), lookup);
        require(!paused.active() && paused.roundNumber() == 0 && paused.firstAttackers() == 0 && paused.score(2) == 0,
                "and an empty save is no match");
        match.clear();
        require(match.roundNumber() == 0 && match.firstAttackers() == 0 && match.score(1) == 0 && match.score(2) == 0
                && !match.intermission(), "a cleared match has no round and no score");

        // The teams' round starts over for the next round of a match: a new truce, the same teams.
        // 队伍所在的对局为比赛的下一回合重新开始：新的非交战时间，队伍不变。
        Map<UUID, Integer> matchTeams = Map.of(UUID.randomUUID(), 1, UUID.randomUUID(), 2);
        TeamFightRoundComponent replayed = new TeamFightRoundComponent(world);
        replayed.begin(matchTeams, 2, DemolitionRules.TRUCE_TICKS);
        for (int tick = 0; tick < DemolitionRules.TRUCE_TICKS; tick++) {
            replayed.tick();
        }
        require(!replayed.truce() && replayed.ticks() == DemolitionRules.TRUCE_TICKS, "the truce of the first round ran out");
        replayed.restart();
        require(replayed.active() && replayed.truce() && replayed.ticks() == 0 && !replayed.decided()
                        && replayed.truceTicks() == DemolitionRules.TRUCE_TICKS && replayed.teams().equals(matchTeams),
                "a restarted round is in its truce again, with the teams it had");

        // The mode's own set-up of a map: two spawn points at most, the attacking team, nothing saved until set.
        // 本模式自己的地图设置：至多两个出生点、进攻队伍，未设置时什么也不保存。
        DemolitionMapComponent map = new DemolitionMapComponent(world);
        NbtCompound untouched = new NbtCompound();
        map.writeToNbt(untouched, lookup);
        require(map.attackers() == 0 && map.spawnPoints().isEmpty() && untouched.isEmpty()
                        && reload(map, new DemolitionMapComponent(world), lookup).attackers() == 0,
                "a map names no attacking team and no spawn point until it is told one: " + untouched);
        map.setAttackers(2);
        TeamFightMapComponent.SpawnPoint attackersPoint = new TeamFightMapComponent.SpawnPoint(1.5, 64.0, 2.5, 90.0F, 5.0F);
        TeamFightMapComponent.SpawnPoint defendersPoint = new TeamFightMapComponent.SpawnPoint(9.5, 65.0, 8.5, -90.0F, 0.0F);
        require(map.addSpawnPoint(attackersPoint) == 1 && map.addSpawnPoint(defendersPoint) == 2
                        && map.addSpawnPoint(attackersPoint) == 0,
                "the mode's two teams get a spawn point each and there is no third: " + map.spawnPoints());
        DemolitionMapComponent reloaded = reload(map, new DemolitionMapComponent(world), lookup);
        require(reloaded.attackers() == 2 && reloaded.spawnPoints().equals(List.of(attackersPoint, defendersPoint)),
                "the map's attacking team and spawn points survive a save and load: " + reloaded.spawnPoints());
        require(!map.removeSpawnPoint(3) && !map.removeSpawnPoint(0) && map.removeSpawnPoint(1)
                        && map.spawnPoints().equals(List.of(defendersPoint)),
                "removing team 1's point moves the other one up: " + map.spawnPoints());
        map.clearSpawnPoints();
        map.setAttackers(-3);
        require(map.spawnPoints().isEmpty() && map.attackers() == 0 && DemolitionRules.attackers(map.attackers()) == 1,
                "never a negative team");

        // The teams' round keeps the length of its truce, which is this mode's own; a team fight's is not written.
        // 队伍所在的对局会保存非交战时间的长度（本模式有自己的值）；团队战自己的长度不会写入存档。
        Map<UUID, Integer> members = Map.of(UUID.randomUUID(), 1, UUID.randomUUID(), 2);
        TeamFightRoundComponent teams = new TeamFightRoundComponent(world);
        teams.begin(members, 2, DemolitionRules.TRUCE_TICKS);
        TeamFightRoundComponent resumed = reload(teams, new TeamFightRoundComponent(world), lookup);
        require(resumed.active() && resumed.truce() && resumed.truceTicks() == DemolitionRules.TRUCE_TICKS,
                "the truce of a demolition round survives a save and load: " + resumed.truceTicks());
        teams.begin(members, 2);
        NbtCompound plain = new NbtCompound();
        teams.writeToNbt(plain, lookup);
        require(teams.truceTicks() == TeamFightRules.TRUCE_TICKS && !plain.contains("TruceTicks")
                        && reload(teams, new TeamFightRoundComponent(world), lookup).truceTicks() == TeamFightRules.TRUCE_TICKS,
                "a team fight round is saved as before, with its own truce");
        test.complete();
    }

    /**
     * {@code /sparkdlc demolition} through the dispatcher (owner 2026-12-13: the mode's commands are its own): the
     * attacking team and the two spawn points it stores are the demolition mode's, the team fight's set-up of the
     * same map is neither read nor changed by it, and {@code /sparkdlc teamFight} changes nothing of the mode's.
     * {@code teamFight attackers}, where the attacking team was set before, is still the same command.
     * 经由命令分发器执行 {@code /sparkdlc demolition}（所有者 2026-12-13：本模式的指令归它自己）：它保存的进攻队伍与两个出生点属于
     * 爆破模式，同一张地图的团队战设置既不被它读取也不被它修改，{@code /sparkdlc teamFight} 也不会改动本模式的任何设置。
     * 此前用来设定进攻队伍的 {@code teamFight attackers} 仍是同一条命令。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDemolitionCommandSetsUpTheModeOnItsOwn(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        DemolitionMapComponent map = DemolitionMapComponent.KEY.get(world);
        TeamFightMapComponent teamFight = TeamFightMapComponent.KEY.get(world);
        MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(world);
        NbtCompound mapBefore = new NbtCompound();
        NbtCompound teamFightBefore = new NbtCompound();
        NbtCompound areasBefore = new NbtCompound();
        map.writeToNbt(mapBefore, lookup);
        teamFight.writeToNbt(teamFightBefore, lookup);
        areas.writeToNbt(areasBefore, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            teamFight.readFromNbt(new NbtCompound(), lookup);
            areas.setPlayArea(new Box(100.0, 60.0, 100.0, 200.0, 90.0, 200.0));
            // The administrator stands in the play area; a command source's rotation: x is the pitch, y the yaw.
            // 管理员站在游玩区域内；命令源的朝向：x 为俯仰，y 为偏航。
            Vec3d standing = new Vec3d(150.5, 70.0, 150.5);
            Vec2f facing = new Vec2f(15.0F, 90.0F);
            ServerCommandSource admin = source(world, 4).withPosition(standing).withRotation(facing);
            ServerCommandSource plain = source(world, 0).withPosition(standing).withRotation(facing);
            require(map.attackers() == 0 && map.spawnPoints().isEmpty(), "a fresh map has no demolition set-up");

            require(run(dispatcher, admin, "sparkdlc demolition attackers 2") == 2 && map.attackers() == 2,
                    "team 2 attacks on this map: " + map.attackers());
            require(run(dispatcher, admin, "sparkdlc demolition attackers 1") == 1 && map.attackers() == 1,
                    "team 1 attacks again: " + map.attackers());
            for (String refused : List.of("sparkdlc demolition attackers 0", "sparkdlc demolition attackers 3",
                    "sparkdlc demolition attackers")) {
                require(failure(dispatcher, admin, refused) != null && map.attackers() == 1, "'" + refused + "' is refused");
            }
            // The spelling published before the split is the same command. / 拆分之前发布的写法是同一条命令。
            require(run(dispatcher, admin, "sparkdlc teamFight attackers 2") == 2 && map.attackers() == 2,
                    "the old spelling still names the mode's attacking team: " + map.attackers());

            TeamFightMapComponent.SpawnPoint typed = new TeamFightMapComponent.SpawnPoint(110.0, 61.0, 190.5, 90.0F, 15.0F);
            TeamFightMapComponent.SpawnPoint stood = new TeamFightMapComponent.SpawnPoint(150.5, 70.0, 150.5, 90.0F, 15.0F);
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint list") == 0, "an empty map lists nothing");
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint 110 61 190.5") == 1
                            && map.spawnPoints().equals(List.of(typed)),
                    "the first spawn point is team 1's, at the typed coordinates: " + map.spawnPoints());
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint") == 2
                            && map.spawnPoints().equals(List.of(typed, stood)),
                    "the second is team 2's, where the administrator stands: " + map.spawnPoints());
            require(failure(dispatcher, admin, "sparkdlc demolition spawnPoint") != null
                            && failure(dispatcher, admin, "sparkdlc demolition spawnPoint 0 0 0") != null
                            && map.spawnPoints().equals(List.of(typed, stood)),
                    "the mode has two teams: a third spawn point is refused");
            CommandSyntaxException full = failure(dispatcher, admin, "sparkdlc demolition spawnPoint 0 0 0");
            require(full != null && "commands.sparkdlc.demolition.spawn.full".equals(key(full.getRawMessage())),
                    "and it is refused for being the third, before its place is looked at: " + full);
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint list") == 2, "the list counts the spawn points");
            require(run(dispatcher, admin, "sparkdlc demolition") == 1, "without an argument the set-up is shown");
            // What each mode's command says, by message: the mode's sides and its two points here, nothing of the
            // mode under the team fight's.
            // 两种模式的指令各自显示什么（按消息核对）：这里是本模式的攻守与两个出生点，团队战的指令之下没有本模式的任何内容。
            List<Text> shown = new ArrayList<>();
            ServerCommandSource reader = source(world, 4, shown).withPosition(standing).withRotation(facing);
            require(run(dispatcher, reader, "sparkdlc demolition") == 1, "the set-up is shown to whoever asks");
            require(keys(shown).equals(List.of("commands.sparkdlc.demolition.info.sides",
                            "commands.sparkdlc.demolition.spawn.entry", "commands.sparkdlc.demolition.spawn.entry",
                            "commands.sparkdlc.demolition.info.operator")),
                    "the mode's command shows the sides, both spawn points and where the Operator is set: " + keys(shown));
            require(Arrays.equals(arguments(shown.get(0)), new Object[] {2, 1})
                            && Arrays.equals(arguments(shown.get(1)), new Object[] {1, "110.0", "61.0", "190.5"})
                            && Arrays.equals(arguments(shown.get(2)), new Object[] {2, "150.5", "70.0", "150.5"}),
                    "with team 2 attacking and each team's point: " + Arrays.toString(arguments(shown.get(0))) + ", "
                            + Arrays.toString(arguments(shown.get(1))) + ", " + Arrays.toString(arguments(shown.get(2))));
            shown.clear();
            require(run(dispatcher, reader, "sparkdlc teamFight") == 1 && !shown.isEmpty(), "the team fight shows its own");
            for (String key : keys(shown)) {
                require(key.startsWith("commands.sparkdlc.teamfight.") && !key.contains("attackers"),
                        "the team fight's command shows nothing of this mode: " + keys(shown));
            }
            shown.clear();
            require(run(dispatcher, reader, "sparkdlc demolition spawnPoint remove 2") == 1
                            && keys(shown).equals(List.of("commands.sparkdlc.demolition.spawn.removed")),
                    "removing team 2's point moves nothing up: " + keys(shown));
            shown.clear();
            require(run(dispatcher, reader, "sparkdlc demolition spawnPoint") == 2
                            && keys(shown).equals(List.of("commands.sparkdlc.demolition.spawn.added"))
                            && map.spawnPoints().equals(List.of(typed, stood)),
                    "the second point completes the pair, with nothing more to say: " + keys(shown));
            shown.clear();
            require(teamFight.spawnPoints().isEmpty() && teamFight.teams() == 0,
                    "the team fight's set-up of the map is untouched: " + teamFight.spawnPoints());

            // The other way round: the team fight's command stores the team fight's points and nothing here.
            // 反过来：团队战的命令只保存团队战的出生点，不改动这里的任何内容。
            require(run(dispatcher, admin, "sparkdlc teamFight spawnPoint 120.5 61 120.5") == 1
                            && run(dispatcher, admin, "sparkdlc teamFight spawnPoint clear") == 1
                            && map.spawnPoints().equals(List.of(typed, stood)) && map.attackers() == 2,
                    "the team fight's spawn points come and go without the mode's: " + map.spawnPoints());

            require(run(dispatcher, reader, "sparkdlc demolition spawnPoint remove 1") == 1
                            && map.spawnPoints().equals(List.of(stood))
                            && keys(shown).equals(List.of("commands.sparkdlc.demolition.spawn.removed",
                                    "commands.sparkdlc.demolition.spawn.moved_up"))
                            && Arrays.equals(arguments(shown.get(1)), new Object[] {2, 1}),
                    "removing team 1's point moves team 2's up, and says so: " + map.spawnPoints() + " " + keys(shown));
            shown.clear();
            require(failure(dispatcher, admin, "sparkdlc demolition spawnPoint remove 2") != null
                            && failure(dispatcher, admin, "sparkdlc demolition spawnPoint remove 3") != null
                            && map.spawnPoints().equals(List.of(stood)), "a team without a spawn point has none to remove");
            require(failure(dispatcher, admin, "sparkdlc demolition spawnPoint 0 0 0") != null
                            && map.spawnPoints().equals(List.of(stood)), "a point outside the play area is refused");
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint clear") == 1 && map.spawnPoints().isEmpty()
                            && map.attackers() == 2, "clear removes the spawn points and keeps the attacking team");
            require(run(dispatcher, reader, "sparkdlc demolition spawnPoint") == 1
                            && keys(shown).equals(List.of("commands.sparkdlc.demolition.spawn.added",
                                    "commands.sparkdlc.demolition.spawn.incomplete")),
                    "a first point alone is saved with the note that it is not played on yet: " + keys(shown));
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint clear") == 1 && map.spawnPoints().isEmpty(),
                    "and cleared again");

            // Under the shared /sparkdlc root a refused subcommand is an unknown argument, not an unknown command.
            // 在共用的 /sparkdlc 根节点下，被拒绝的子命令是未知参数，而不是未知命令。
            for (String command : List.of("sparkdlc demolition", "sparkdlc demolition attackers 1",
                    "sparkdlc demolition spawnPoint", "sparkdlc teamFight attackers 1")) {
                CommandSyntaxException denied = failure(dispatcher, plain, command);
                require(denied != null
                                && denied.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument()
                                && map.attackers() == 2 && map.spawnPoints().isEmpty(),
                        "a player without the permission does not have '" + command + "': " + denied);
            }
        } finally {
            map.readFromNbt(mapBefore, lookup);
            teamFight.readFromNbt(teamFightBefore, lookup);
            areas.readFromNbt(areasBefore, lookup);
            areas.sync();
        }
        test.complete();
    }

    /**
     * A map saved before the two modes' set-ups were split (2026-12-13) keeps what the demolition mode had on it: the
     * team fight's spawn points of teams 1 and 2 and the attacking team become the mode's own, once, as they were when
     * the map was loaded. After that, and on a map saved since, the two modes share nothing.
     * 两种模式的设置拆分（2026-12-13）之前保存的地图保留爆破模式原有的内容：团队战第 1、2 队的出生点与进攻队伍按地图加载时的样子
     * 一次性成为本模式自己的设置。此后，以及在拆分之后保存的地图上，两种模式不再共用任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMapSavedBeforeTheSplitKeepsItsDemolitionSetUp(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        TeamFightMapComponent.SpawnPoint first = new TeamFightMapComponent.SpawnPoint(1.5, 64.0, 2.5, 90.0F, 0.0F);
        TeamFightMapComponent.SpawnPoint second = new TeamFightMapComponent.SpawnPoint(9.5, 64.0, 2.5, -90.0F, 12.5F);
        TeamFightMapComponent.SpawnPoint third = new TeamFightMapComponent.SpawnPoint(5.5, 64.0, 9.5, 0.0F, 0.0F);
        // What a build before the split wrote: the shared spawn points, the team limit, the attacking team.
        // 拆分之前的构建写下的内容：共用的出生点、队伍上限、进攻队伍。
        // Spelt key by key, as that build's writer did, never through today's writer.
        // 逐个键写出，与当时构建的写法一致，绝不经过今天的写入代码。
        NbtCompound before = new NbtCompound();
        before.put("SpawnPoints", preSplitSpawnPoints(first, second, third));
        before.putInt("Teams", 3);
        before.putInt("Attackers", 2);

        TeamFightMapComponent old = new TeamFightMapComponent(world);
        old.readFromNbt(before, lookup);
        require(old.spawnPoints().equals(List.of(first, second, third)) && old.teams() == 3,
                "the team fight's own set-up is read as before: " + old.spawnPoints());
        // Not taken yet: a save and a load later it is still owed, as it was first read, whatever the team fight's
        // own points became meanwhile.
        // 尚未取走：保存并重新读取之后它仍然欠着，内容与最初读出时相同，无论团队战自己的出生点其间变成了什么。
        old.removeSpawnPoint(1);
        NbtCompound resaved = new NbtCompound();
        old.writeToNbt(resaved, lookup);
        require(!resaved.contains("Attackers"), "the attacking team is not written in the old place again: " + resaved);
        TeamFightMapComponent restarted = new TeamFightMapComponent(world);
        restarted.readFromNbt(resaved, lookup);
        TeamFightMapComponent.DemolitionLegacy owed = restarted.takeDemolitionLegacy();
        require(owed != null && owed.spawnPoints().equals(List.of(first, second)) && owed.attackers() == 2,
                "the mode is owed the points of teams 1 and 2 and its attacking team: " + owed);
        require(restarted.takeDemolitionLegacy() == null && restarted.spawnPoints().equals(List.of(second, third)),
                "it is handed over once, and the team fight keeps its own points");
        NbtCompound settled = new NbtCompound();
        restarted.writeToNbt(settled, lookup);
        TeamFightMapComponent later = new TeamFightMapComponent(world);
        later.readFromNbt(settled, lookup);
        require(later.takeDemolitionLegacy() == null && later.spawnPoints().equals(List.of(second, third)),
                "a map saved since the split owes nothing");

        // A map with fewer than two points was not played on them, and one that never named a team names none.
        // 不足两个出生点的地图当时并不使用它们；从未指定过队伍的地图也不会凭空得到一个。
        NbtCompound onePoint = new NbtCompound();
        onePoint.put("SpawnPoints", preSplitSpawnPoints(first));
        TeamFightMapComponent lone = new TeamFightMapComponent(world);
        lone.readFromNbt(onePoint, lookup);
        require(lone.takeDemolitionLegacy() == null && lone.spawnPoints().equals(List.of(first)),
                "one spawn point and no attacking team: nothing is owed");
        onePoint.putInt("Attackers", 2);
        lone.readFromNbt(onePoint, lookup);
        TeamFightMapComponent.DemolitionLegacy onlyTeam = lone.takeDemolitionLegacy();
        require(onlyTeam != null && onlyTeam.spawnPoints().isEmpty() && onlyTeam.attackers() == 2,
                "the attacking team alone is owed: " + onlyTeam);

        // A map that never had either mode set up saves as it did before the split: being loaded by this build
        // changes neither its saved data nor the content digest a source map is compared by.
        // 从未设置过任何一种模式的地图，存档与拆分之前相同：被本构建加载不会改变它的存档数据，也不会改变比对源地图用的内容摘要。
        NbtCompound untouchedBefore = new NbtCompound();
        untouchedBefore.put("SpawnPoints", new NbtList());
        untouchedBefore.putInt("Teams", 0);
        TeamFightMapComponent untouched = new TeamFightMapComponent(world);
        untouched.readFromNbt(untouchedBefore, lookup);
        NbtCompound untouchedAfter = new NbtCompound();
        untouched.writeToNbt(untouchedAfter, lookup);
        require(untouchedAfter.equals(untouchedBefore), "an untouched map saves as before: " + untouchedAfter);
        NbtCompound loneAfter = new NbtCompound();
        TeamFightMapComponent single = new TeamFightMapComponent(world);
        NbtCompound singleBefore = new NbtCompound();
        singleBefore.put("SpawnPoints", preSplitSpawnPoints(first));
        singleBefore.putInt("Teams", 0);
        single.readFromNbt(singleBefore, lookup);
        single.writeToNbt(loneAfter, lookup);
        require(loneAfter.equals(singleBefore), "so does a map with one team spawn point: " + loneAfter);
        NbtCompound noDemolition = new NbtCompound();
        new DemolitionMapComponent(world).writeToNbt(noDemolition, lookup);
        require(noDemolition.isEmpty(), "and the mode's own component saves nothing while unset: " + noDemolition);

        // On the world itself: the first look at the mode's set-up takes it over; what the mode already has of its
        // own is never replaced.
        // 在世界本身上：第一次查看本模式的设置时即接过它；本模式已有的自己的设置绝不会被替换。
        DemolitionMapComponent map = DemolitionMapComponent.KEY.get(world);
        TeamFightMapComponent teamFight = TeamFightMapComponent.KEY.get(world);
        NbtCompound mapBefore = new NbtCompound();
        NbtCompound teamFightBefore = new NbtCompound();
        map.writeToNbt(mapBefore, lookup);
        teamFight.writeToNbt(teamFightBefore, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            teamFight.readFromNbt(before, lookup);
            teamFight.clearSpawnPoints();
            DemolitionMapComponent taken = DemolitionMapComponent.of(world);
            require(taken == map && map.spawnPoints().equals(List.of(first, second)) && map.attackers() == 2,
                    "the map's demolition set-up is what it was before the split: " + map.spawnPoints());
            require(teamFight.spawnPoints().isEmpty() && teamFight.takeDemolitionLegacy() == null,
                    "and the team fight's later changes did not reach it");
            map.clearSpawnPoints();
            require(DemolitionMapComponent.of(world).spawnPoints().isEmpty() && map.attackers() == 2,
                    "cleared spawn points do not come back");

            map.readFromNbt(new NbtCompound(), lookup);
            map.setAttackers(1);
            teamFight.readFromNbt(before, lookup);
            require(DemolitionMapComponent.of(world).attackers() == 1 && map.spawnPoints().isEmpty()
                            && teamFight.takeDemolitionLegacy() == null,
                    "a set-up of the mode's own is kept, and the old one is dropped");

            // The first thing to touch such a map may be a command, a writing one included: what the map had comes
            // over before the command changes anything, so naming the attackers does not cost the spawn points.
            // 最先碰到这种地图的可能是一条指令，包括会写入的指令：地图原有的设置先被接过，然后指令才做修改，
            // 因此指定进攻队伍不会丢掉出生点。
            CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
            ServerCommandSource admin = source(world, 4);
            record FirstTouch(String command, int result, List<TeamFightMapComponent.SpawnPoint> points, int attackers) {
            }
            for (FirstTouch touch : List.of(
                    new FirstTouch("sparkdlc demolition spawnPoint list", 2, List.of(first, second), 2),
                    new FirstTouch("sparkdlc demolition attackers 1", 1, List.of(first, second), 1),
                    // The spelling of before the split. / 拆分之前的写法。
                    new FirstTouch("sparkdlc teamFight attackers 1", 1, List.of(first, second), 1),
                    new FirstTouch("sparkdlc demolition spawnPoint clear", 2, List.of(), 2))) {
                map.readFromNbt(new NbtCompound(), lookup);
                teamFight.readFromNbt(before, lookup);
                int result = run(dispatcher, admin, touch.command());
                require(result == touch.result() && map.spawnPoints().equals(touch.points())
                                && map.attackers() == touch.attackers(),
                        "'" + touch.command() + "' as the first touch returns " + result + " and leaves "
                                + map.spawnPoints() + ", attackers " + map.attackers());
                require(teamFight.spawnPoints().equals(List.of(first, second, third)) && teamFight.teams() == 3
                                && teamFight.takeDemolitionLegacy() == null,
                        "'" + touch.command() + "' leaves the team fight's own set-up alone and nothing owed: "
                                + teamFight.spawnPoints());
            }

            // The usual map of before: two points and no attacking team ever named. The points come over just the
            // same; cleared by command they stay cleared, across a save and a load of both components as well (the
            // mode's component is then empty again, which is how a map looks that was never taken over).
            // 拆分之前最常见的地图：两个出生点，从未指定过进攻队伍。出生点同样会被接过；用指令清空之后它们保持清空，两个组件
            // 保存并重新读取之后也是如此（此时本模式的组件再次为空，与从未被接过的地图看起来一样）。
            NbtCompound pairOnly = new NbtCompound();
            pairOnly.put("SpawnPoints", preSplitSpawnPoints(first, second));
            pairOnly.putInt("Teams", 0);
            map.readFromNbt(new NbtCompound(), lookup);
            teamFight.readFromNbt(pairOnly, lookup);
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint list") == 2
                            && map.spawnPoints().equals(List.of(first, second)) && map.attackers() == 0,
                    "two points without an attacking team come over as well: " + map.spawnPoints());
            map.readFromNbt(new NbtCompound(), lookup);
            teamFight.readFromNbt(pairOnly, lookup);
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint clear") == 2 && map.spawnPoints().isEmpty()
                            && map.attackers() == 0, "they are cleared by command: " + map.spawnPoints());
            NbtCompound savedMap = new NbtCompound();
            NbtCompound savedTeamFight = new NbtCompound();
            map.writeToNbt(savedMap, lookup);
            teamFight.writeToNbt(savedTeamFight, lookup);
            map.readFromNbt(savedMap, lookup);
            teamFight.readFromNbt(savedTeamFight, lookup);
            require(run(dispatcher, admin, "sparkdlc demolition spawnPoint list") == 0 && map.spawnPoints().isEmpty()
                            && teamFight.spawnPoints().equals(List.of(first, second)),
                    "and stay cleared after a save and a load: " + map.spawnPoints());
        } finally {
            map.readFromNbt(mapBefore, lookup);
            teamFight.readFromNbt(teamFightBefore, lookup);
        }
        test.complete();
    }

    // ---- kits and the bomb as an item / 配装与作为物品的炸弹 ----

    /**
     * The static rope stays in the saved loadout and out of a demolition kit, while a plain team fight round, which
     * is no demolition round in any respect, still hands it out.
     * 静力绳保留在已保存的配装里，但不进入爆破模式的配装；普通团队战对局（在任何方面都不是爆破对局）照常发放它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void demolitionKitsLeaveTheStaticRopeOut(TestContext test) {
        Item rope = SparkDlcItems.staticRopeDeployer();
        Item bombItem = SparkDlcItems.demolitionBomb();
        Loadout saved = new Loadout(Optional.empty(), Optional.empty(),
                GearItem.KNIFE.bit() | GearItem.STATIC_ROPE.bit(), 3, 0, "");
        require(GearItem.STATIC_ROPE.item() == rope && saved.staticRopes() == 3, "the loadout carries three static ropes");

        try (Round plain = new Round(test, TeamFightService.MODE_ID)) {
            List<ServerPlayerEntity> players = plain.add(2);
            for (ServerPlayerEntity player : players) {
                TeamFightLoadoutComponent.KEY.get(player).setLoadout(saved);
                require(DemolitionService.mayPickUpBomb(player), "outside every round anybody may pick a bomb up");
            }
            plain.start();
            require(plain.round.active() && !plain.bomb.active() && !DemolitionService.isDemolition(plain.game),
                    "a team fight round is no demolition round");
            require(plain.round.truceTicks() == TeamFightRules.TRUCE_TICKS
                            && TeamFightService.truceTicks(plain.game) == TeamFightRules.TRUCE_TICKS,
                    "a team fight keeps its own truce: " + plain.round.truceTicks());
            for (ServerPlayerEntity player : players) {
                String name = player.getName().getString();
                require(count(player, rope) == 3 && count(player, WatheItems.KNIFE) == 1,
                        name + " gets the ropes of the loadout in a team fight, has " + count(player, rope));
                require(count(player, bombItem) == 0 && !DemolitionService.isFrozen(player)
                        && DemolitionService.mayPickUpBomb(player), "a team fight has no bomb and no freeze for " + name);
            }
        }

        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            List<ServerPlayerEntity> players = table.add(4);
            players.forEach(player -> TeamFightLoadoutComponent.KEY.get(player).setLoadout(saved));
            table.start();
            require(table.round.active() && table.round.teamCount() == 2 && table.team(1).size() == 2
                    && table.team(2).size() == 2, "four players in two teams: " + table.round.teams());
            require(table.round.truceTicks() == DemolitionRules.TRUCE_TICKS
                            && TeamFightService.truceTicks(table.game) == DemolitionRules.TRUCE_TICKS,
                    "a demolition round has the mode's own truce: " + table.round.truceTicks());
            for (ServerPlayerEntity player : players) {
                String name = player.getName().getString();
                require(count(player, rope) == 0, name + " gets no static rope in a demolition round");
                require(count(player, WatheItems.KNIFE) == 1, name + " gets the rest of the loadout");
                Loadout kept = TeamFightLoadoutComponent.KEY.get(player).loadout();
                require(saved.equals(kept), "the saved loadout keeps its ropes for the modes that allow them: " + kept);
            }
        }
        test.complete();
    }

    /**
     * Sides and the bomb right after the kits ({@code ON_FINISH_INITIALIZE}, fired in Wathe's own order: before the
     * game is ACTIVE), on a map whose attackers are team 2.
     * 配装发放之后（{@code ON_FINISH_INITIALIZE}，按 Wathe 自己的顺序触发：此时对局尚未 ACTIVE）的攻守与炸弹；地图的进攻方为第 2 队。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void oneLivingAttackerHoldsTheBombAfterTheKits(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.demolitionMap.setAttackers(2);
            List<ServerPlayerEntity> players = table.add(4);
            table.begin();
            require(table.bomb.active() && table.bomb.attackers() == 2 && table.bomb.defenders() == 1
                    && !table.bomb.planted() && table.bomb.bombPos() == null, "team 2 attacks, as the map says");
            table.finishInitialize();

            List<ServerPlayerEntity> carriers = holders(table.attackers(), bombItem);
            int bombs = 0;
            for (ServerPlayerEntity player : players) {
                bombs += count(player, bombItem);
            }
            require(carriers.size() == 1 && bombs == 1,
                    "exactly one attacker holds the one bomb after the kits: " + carriers.size() + " carriers, " + bombs
                            + " bombs");
            require(holders(table.defenders(), bombItem).isEmpty(), "no defender holds a bomb");
            require(droppedBombs(table.world).isEmpty(), "no bomb lies on the ground");
            ServerPlayerEntity carrier = carriers.getFirst();
            require(table.round.teamOf(carrier) == 2 && GameFunctions.isPlayerPlayingAndAlive(carrier),
                    "the carrier is a living member of team 2");

            // The carrier keeps it through the truce, and the check after the truce hands out no second one.
            // 携带者在整个非交战时间内都拿着它，非交战时间之后的检查也不会再发一颗。
            table.pastTruce();
            bombs = 0;
            for (ServerPlayerEntity player : players) {
                bombs += count(player, bombItem);
            }
            require(bombs == 1 && table.carrier() == carrier && droppedBombs(table.world).isEmpty(),
                    "the bomb of the kits is still the only one after the truce: " + bombs);
        }

        // A map that names no team: team 1 attacks. / 地图未指定队伍：第 1 队进攻。
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            require(table.demolitionMap.attackers() == 0 && table.bomb.attackers() == 1 && table.bomb.defenders() == 2,
                    "team 1 attacks on a map that names no team");
            require(holders(table.attackers(), bombItem).size() == 1 && holders(table.defenders(), bombItem).isEmpty(),
                    "the bomb is with team 1");
        }
        test.complete();
    }

    /**
     * The bomb as an item after the truce: the drop key (through the real packet handler, past Wathe's wrap that
     * swallows drops), who picks it up (through the real collision), the carrier's death, and the round putting a
     * lost bomb back and taking a defender's away.
     * 非交战时间之后作为物品的炸弹：丢弃键（经由真实的数据包处理，越过 Wathe 吞掉丢弃动作的包装）、谁能捡起（经由真实的碰撞）、
     * 携带者死亡，以及对局把丢失的炸弹补回、把防守方手里的收走。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theBombIsDroppedPickedUpByAttackersOnlyAndReplaced(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            ServerPlayerEntity outsider = table.add(1).getFirst();
            table.pastTruce();

            ServerPlayerEntity carrier = table.carrier();
            ServerPlayerEntity mate = other(table.attackers(), carrier);
            ServerPlayerEntity defender = table.defenders().get(0);
            require(DemolitionService.mayPickUpBomb(carrier) && DemolitionService.mayPickUpBomb(mate),
                    "a living attacker may pick the bomb up");
            require(!DemolitionService.mayPickUpBomb(defender) && !DemolitionService.mayPickUpBomb(outsider),
                    "a defender may not, nor somebody who is in no team");

            // The drop key: only the selected stack, and only when it is the bomb.
            // 丢弃键：只针对选中的物品堆，且只有它是炸弹时才生效。
            PlayerInventory inventory = carrier.getInventory();
            hold(carrier, bombItem);
            int bombSlot = inventory.selectedSlot;
            require(DemolitionService.mayDropSelectedBomb(carrier), "the carrier may drop the selected bomb");
            inventory.selectedSlot = (bombSlot + 1) % 9;
            require(!DemolitionService.mayDropSelectedBomb(carrier) && !DemolitionService.mayDropSelectedBomb(null),
                    "another selected stack is no bomb to drop");
            inventory.selectedSlot = bombSlot;
            carrier.networkHandler.onPlayerAction(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.DROP_ITEM,
                    BlockPos.ORIGIN, Direction.DOWN));
            require(count(carrier, bombItem) == 0 && droppedBombs(table.world).size() == 1,
                    "the drop key drops the bomb: " + count(carrier, bombItem) + " held, "
                            + droppedBombs(table.world).size() + " on the ground");

            ItemEntity dropped = droppedBombs(table.world).get(0);
            dropped.setPickupDelay(0);
            dropped.onPlayerCollision(defender);
            dropped.onPlayerCollision(outsider);
            require(dropped.isAlive() && count(defender, bombItem) == 0 && count(outsider, bombItem) == 0,
                    "a defender walks over the bomb");
            table.tick(DemolitionRules.BOMB_CHECK_INTERVAL);
            require(holders(table.connected(), bombItem).isEmpty() && droppedBombs(table.world).size() == 1,
                    "a bomb that lies on the ground is not replaced");
            dropped.onPlayerCollision(mate);
            require(count(mate, bombItem) == 1 && droppedBombs(table.world).isEmpty(), "an attacker picks the bomb up");

            // The carrier dies: the bomb is on the ground again, and the dead take nothing.
            // 携带者死亡：炸弹再次落地，死者什么也捡不了。
            kill(table, mate, defender);
            require(count(mate, bombItem) == 0 && droppedBombs(table.world).size() == 1,
                    "a dead carrier's bomb drops: " + droppedBombs(table.world).size() + " on the ground");
            require(!DemolitionService.mayPickUpBomb(mate), "the dead may not pick the bomb up");
            mate.setStackInHand(Hand.MAIN_HAND, new ItemStack(bombItem));
            require(!DemolitionService.mayDropSelectedBomb(mate), "a spectator drops nothing");
            mate.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);

            // Lost altogether: back to a living attacker at the next check. / 彻底丢失：下一次检查时交回一名存活的进攻方。
            droppedBombs(table.world).forEach(Entity::discard);
            table.tick(DemolitionRules.BOMB_CHECK_INTERVAL);
            require(count(carrier, bombItem) == 1 && droppedBombs(table.world).isEmpty(),
                    "a lost bomb goes to a living attacker again");

            defender.getInventory().insertStack(new ItemStack(bombItem));
            mate.getInventory().insertStack(new ItemStack(bombItem));
            table.tick(DemolitionRules.BOMB_CHECK_INTERVAL);
            require(count(defender, bombItem) == 0 && count(mate, bombItem) == 0 && count(carrier, bombItem) == 1
                    && droppedBombs(table.world).isEmpty(), "a bomb in a defender's or a dead player's hands is taken away");
            require(table.undecided() && !table.bomb.planted(), "the round goes on, the bomb unplanted");
        }
        test.complete();
    }

    // ---- the opening freeze / 开局定身 ----

    /**
     * The truce of this mode lasts {@link DemolitionRules#TRUCE_TICKS}, and for exactly as long every living player
     * of a team stands frozen and no bomb is planted; both end in the tick the round clock reaches it.
     * 本模式的非交战时间为 {@link DemolitionRules#TRUCE_TICKS}；恰好在这段时间内，队伍中每名存活的玩家都被定身，炸弹也无法安放；
     * 对局时钟到达该刻时二者同时结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void everyoneIsFrozenForTheTruceAndNoBombIsPlantedInIt(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            require(table.round.truce() && table.round.truceTicks() == DemolitionRules.TRUCE_TICKS,
                    "the round starts in the mode's own truce: " + table.round.truceTicks());
            // In the world, in no team. / 身在世界中，但不在任何队伍。
            ServerPlayerEntity outsider = table.add(1).getFirst();
            ServerPlayerEntity attacker = table.attackers().get(0);
            ItemStack spare = new ItemStack(bombItem);

            table.tick(1);
            for (ServerPlayerEntity player : players) {
                require(frozen(player), player.getName().getString() + " is frozen right after the start: speed "
                        + player.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) + ", jump "
                        + player.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH));
            }
            require(!DemolitionService.isFrozen(outsider) && free(outsider), "the freeze holds only the round's players");
            require(!DemolitionService.plant(attacker, table.world, table.site, Direction.UP, spare),
                    "planting is refused at the start of the truce");

            table.tick(DemolitionRules.TRUCE_TICKS - 1 - table.round.ticks());
            require(table.round.ticks() == DemolitionRules.TRUCE_TICKS - 1 && table.round.truce(),
                    "the truce holds until its last tick");
            for (ServerPlayerEntity player : players) {
                require(frozen(player), player.getName().getString() + " is frozen until the last tick of the truce");
            }
            require(!DemolitionService.plant(attacker, table.world, table.site, Direction.UP, spare)
                            && spare.getCount() == 1 && !table.bomb.planted() && plantedBombs(table.world).isEmpty(),
                    "planting is refused until the last tick of the truce");

            table.tick(1);
            require(table.round.ticks() == DemolitionRules.TRUCE_TICKS && !table.round.truce() && table.undecided(),
                    "the truce ends when the round clock reaches " + DemolitionRules.TRUCE_TICKS);
            for (ServerPlayerEntity player : players) {
                require(!DemolitionService.isFrozen(player) && free(player),
                        player.getName().getString() + " is free in the tick the truce ends");
            }
            // In that very tick a bomb is planted. The spare one stands in for the round's, which is put away first
            // so that one bomb stays in play.
            // 就在这一刻炸弹即可安放。这里用备用的那颗代替对局自己的炸弹，后者先被收走，使场上始终只有一颗。
            for (ServerPlayerEntity player : players) {
                player.getInventory().remove(DemolitionService::isBomb, -1, player.playerScreenHandler.getCraftingInput());
            }
            require(DemolitionService.plant(attacker, table.world, table.site, Direction.UP, spare) && spare.isEmpty()
                            && table.bomb.planted() && plantedBombs(table.world).size() == 1,
                    "planting is allowed from the tick the truce ends");
        }

        // A round that ends while its players stand frozen lets them go. / 玩家仍被定身时对局就结束：他们会被放开。
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            table.tick(3);
            require(frozen(players.get(0)) && frozen(players.get(3)), "the second round freezes its players too");
            table.finishFinalize();
            require(!table.bomb.active() && !table.round.active(), "the round is cleared");
            for (ServerPlayerEntity player : players) {
                require(!DemolitionService.isFrozen(player) && free(player),
                        player.getName().getString() + " is not left frozen by a round that ended early");
            }
        }
        test.complete();
    }

    // ---- the plant / 安放 ----

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theBombIsPlantedOnTopOfASiteAfterTheTruce(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            require(Blocks.TARGET.getDefaultState().isIn(DemolitionService.BOMB_SITES)
                            && !Blocks.STONE.getDefaultState().isIn(DemolitionService.BOMB_SITES),
                    "the target block, and not stone, is a bomb site by default");
            BlockPos site = table.site;
            BlockPos plainBlock = site.east(2);
            table.setBlock(plainBlock, Blocks.STONE.getDefaultState());
            require(DemolitionService.isBombSite(table.world, site, Direction.UP)
                    && !DemolitionService.isBombSite(table.world, site, Direction.NORTH)
                    && !DemolitionService.isBombSite(table.world, site, Direction.DOWN)
                    && !DemolitionService.isBombSite(table.world, plainBlock, Direction.UP),
                    "a bomb stands on the top of a site block and nowhere else");

            table.add(4);
            table.start();
            ServerPlayerEntity attacker = table.attackers().get(0);
            ServerPlayerEntity defender = table.defenders().get(0);
            ItemStack spare = new ItemStack(bombItem);
            int clock = table.time.getTime();

            table.tick(1);
            require(table.round.truce() && !DemolitionService.plant(attacker, table.world, site, Direction.UP, spare),
                    "planting is refused during the truce");
            table.pastTruce();
            require(!DemolitionService.plant(defender, table.world, site, Direction.UP, spare), "a defender plants nothing");
            require(!DemolitionService.plant(attacker, table.world, plainBlock, Direction.UP, spare),
                    "a block outside the bomb sites takes no bomb");
            require(!DemolitionService.plant(attacker, table.world, site, Direction.NORTH, spare)
                            && !DemolitionService.plant(attacker, table.world, site, Direction.DOWN, spare),
                    "only the top of a site takes the bomb");
            table.setBlock(site.up(), Blocks.STONE.getDefaultState());
            require(!DemolitionService.plant(attacker, table.world, site, Direction.UP, spare),
                    "a site whose top is blocked takes no bomb");
            table.setBlock(site.up(), Blocks.AIR.getDefaultState());
            require(spare.getCount() == 1 && !table.bomb.planted() && table.bomb.bombPos() == null
                            && plantedBombs(table.world).isEmpty() && table.time.getTime() == clock,
                    "a refused plant uses nothing up and changes nothing");

            // The plant itself, as it happens at the end of the held use (the held use has tests of its own below).
            // 真正的安放，即“按住使用”结束时发生的那一步（“按住使用”本身另有测试，见下文）。
            ServerPlayerEntity carrier = table.carrier();
            ItemStack carried = hold(carrier, bombItem);
            Vec3d stands = Vec3d.ofBottomCenter(site.up());
            require(DemolitionService.plant(carrier, table.world, site, Direction.UP, carried)
                            && count(carrier, bombItem) == 0 && carrier.getMainHandStack().isEmpty(),
                    "the plant uses the bomb up: " + count(carrier, bombItem) + " left");
            require(table.bomb.planted() && stands.equals(table.bomb.bombPos()),
                    "the round knows where the bomb stands: " + table.bomb.bombPos());
            List<? extends PlantedBombEntity> standing = plantedBombs(table.world);
            require(standing.size() == 1 && standing.get(0).getPos().squaredDistanceTo(stands) < EPSILON
                            && DemolitionService.isPlantedBomb(standing.get(0)),
                    "one planted bomb stands on the site: " + standing.size());
            require(table.time.getTime() == DemolitionRules.FUSE_TICKS && table.time.hasTime(),
                    "the round clock is the fuse: " + table.time.getTime());

            require(!DemolitionService.plant(attacker, table.world, site, Direction.UP, spare) && spare.getCount() == 1
                    && plantedBombs(table.world).size() == 1, "a round has one bomb to plant");
            for (ServerPlayerEntity player : table.connected()) {
                require(!DemolitionService.mayPickUpBomb(player), "nobody picks a bomb up once it is planted");
            }

            table.tick(DemolitionRules.BOMB_CHECK_INTERVAL);
            require(table.undecided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                            && holders(table.connected(), bombItem).isEmpty() && droppedBombs(table.world).isEmpty(),
                    "the round goes on, and a planted bomb is not handed out again");
            // Should the entity be gone, the round puts it back where it was planted. / 实体不见了时，对局会把它放回安放处。
            plantedBombs(table.world).forEach(Entity::discard);
            require(plantedBombs(table.world).isEmpty(), "the planted bomb's entity is gone");
            table.tick(1);
            List<? extends PlantedBombEntity> restored = plantedBombs(table.world);
            require(restored.size() == 1 && restored.get(0).getPos().squaredDistanceTo(stands) < EPSILON,
                    "the planted bomb is put back: " + restored.size());
        }
        test.complete();
    }

    /**
     * The held plant, by the three calls the bomb item makes: a start under the conditions of the plant itself, a
     * plant that goes on only while its attacker looks at the top of the same block within reach (an interruption
     * needs a new start), and an end that plants once.
     * “按住安放”，按炸弹物品所做的三次调用来测：开始的条件与安放本身相同；只有进攻方的准星在触及范围内一直对着同一方块的顶面时安放才
     * 继续（中断后必须重新开始）；结束时只安放一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aPlantIsStartedKeptWhileLookingAtTheSiteAndFinishedOnce(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            ServerWorld world = table.world;
            BlockPos site = table.site;
            BlockPos plainBlock = site.east(2);
            table.setBlock(plainBlock, Blocks.STONE.getDefaultState());
            table.add(6);
            table.start();
            ServerPlayerEntity carrier = table.carrier();
            List<ServerPlayerEntity> mates = new ArrayList<>(table.attackers());
            mates.remove(carrier);
            require(mates.size() == 2, "three attackers: " + table.round.teams());
            ServerPlayerEntity mate = mates.get(0);
            ServerPlayerEntity fallen = mates.get(1);
            ServerPlayerEntity defender = table.defenders().get(0);
            ItemStack stack = hold(carrier, bombItem);
            ItemStack spare = new ItemStack(bombItem);
            int clock = table.time.getTime();
            lookAtTop(carrier, site);
            lookAtTop(mate, site);
            lookAtTop(defender, site);

            table.tick(1);
            require(table.round.truce() && !DemolitionService.mayPlant(carrier, world, site, Direction.UP)
                            && !DemolitionService.startPlanting(carrier, world, site, Direction.UP)
                            && !DemolitionService.keepPlanting(carrier, 0), "no plant is started during the truce");
            table.pastTruce();
            require(DemolitionService.mayPlant(carrier, world, site, Direction.UP)
                            && DemolitionService.mayPlant(mate, world, site, Direction.UP),
                    "after the truce a living attacker may plant on the top of a site");

            // Every refusal of the plant refuses its start too. / 安放的每一种拒绝同样拒绝它的开始。
            require(!DemolitionService.mayPlant(defender, world, site, Direction.UP)
                            && !DemolitionService.startPlanting(defender, world, site, Direction.UP)
                            && !DemolitionService.keepPlanting(defender, 0), "a defender starts no plant");
            require(!DemolitionService.mayPlant(carrier, world, plainBlock, Direction.UP)
                            && !DemolitionService.startPlanting(carrier, world, plainBlock, Direction.UP),
                    "no plant is started on a block outside the bomb sites");
            require(!DemolitionService.startPlanting(carrier, world, site, Direction.NORTH)
                            && !DemolitionService.startPlanting(carrier, world, site, Direction.DOWN)
                            && !DemolitionService.mayPlant(carrier, world, site, Direction.NORTH),
                    "no plant is started on another face than the top");
            table.setBlock(site.up(), Blocks.STONE.getDefaultState());
            require(!DemolitionService.mayPlant(carrier, world, site, Direction.UP)
                            && !DemolitionService.startPlanting(carrier, world, site, Direction.UP),
                    "no plant is started on a site whose top is blocked");
            table.setBlock(site.up(), Blocks.AIR.getDefaultState());
            kill(table, fallen, defender);
            require(!DemolitionService.mayPlant(fallen, world, site, Direction.UP)
                    && !DemolitionService.startPlanting(fallen, world, site, Direction.UP), "the dead start no plant");
            require(!DemolitionService.keepPlanting(carrier, 0), "a refused start leaves nothing to keep going");
            require(!DemolitionService.finishPlanting(carrier, stack) && stack.getCount() == 1 && !table.bomb.planted(),
                    "nothing is finished that was not started");

            // A start plants nothing; the plant goes on while the attacker looks at the top of the site.
            // 开始并不安放任何东西；进攻方看着安放点顶面时安放才继续。
            require(DemolitionService.startPlanting(carrier, world, site, Direction.UP), "the carrier starts a plant");
            require(!table.bomb.planted() && plantedBombs(world).isEmpty() && stack.getCount() == 1
                    && table.time.getTime() == clock, "a start plants nothing yet");
            require(DemolitionService.keepPlanting(carrier, 0)
                            && DemolitionService.keepPlanting(carrier, DemolitionRules.PLANT_TICKS / 2),
                    "the plant goes on while its attacker looks down at the top of the site");

            // Eyes on the top of another block: over, and looking back does not resume it.
            // 准星移到另一个方块的顶面：安放中止，再看回来也不会接着进行。
            look(carrier, topOf(plainBlock));
            require(!DemolitionService.keepPlanting(carrier, DemolitionRules.PLANT_TICKS / 2 + 1),
                    "the plant stops once its attacker looks at another block");
            lookAtTop(carrier, site);
            require(!DemolitionService.keepPlanting(carrier, DemolitionRules.PLANT_TICKS / 2 + 2)
                            && !DemolitionService.finishPlanting(carrier, stack) && stack.getCount() == 1
                            && !table.bomb.planted() && plantedBombs(world).isEmpty(),
                    "a plant that stopped has to be started again");
            // Eyes off every block. / 准星不对着任何方块。
            require(DemolitionService.startPlanting(carrier, world, site, Direction.UP)
                    && DemolitionService.keepPlanting(carrier, 0), "the plant is started again");
            look(carrier, carrier.getEyePos().add(0.0, 3.0, 0.0));
            require(!DemolitionService.keepPlanting(carrier, 1), "the plant stops once its attacker looks up");
            lookAtTop(carrier, site);
            require(!DemolitionService.keepPlanting(carrier, 2), "and again a new start is needed");

            // Two attackers at the site: the first to hold out plants, the other's plant is over.
            // 两名进攻方同在安放点：先撑满时间的那个安放成功，另一个的安放随之作废。
            require(DemolitionService.startPlanting(mate, world, site, Direction.UP)
                    && DemolitionService.keepPlanting(mate, 0), "a teammate without the bomb may hold use on the site too");
            require(DemolitionService.startPlanting(carrier, world, site, Direction.UP), "the carrier starts once more");
            for (int done = 0; done < DemolitionRules.PLANT_TICKS; done++) {
                require(DemolitionService.keepPlanting(carrier, done) && !table.bomb.planted(),
                        "the plant goes on, unplanted, at tick " + done + " of " + DemolitionRules.PLANT_TICKS);
            }
            Vec3d stands = Vec3d.ofBottomCenter(site.up());
            require(DemolitionService.finishPlanting(carrier, stack) && stack.isEmpty() && count(carrier, bombItem) == 0,
                    "the end of the held use plants the bomb and uses it up");
            List<? extends PlantedBombEntity> standing = plantedBombs(world);
            require(table.bomb.planted() && stands.equals(table.bomb.bombPos()) && standing.size() == 1
                            && standing.get(0).getPos().squaredDistanceTo(stands) < EPSILON
                            && table.time.getTime() == DemolitionRules.FUSE_TICKS,
                    "the bomb stands where the plant began and the fuse runs: " + table.bomb.bombPos());

            require(!DemolitionService.finishPlanting(carrier, spare) && spare.getCount() == 1
                    && plantedBombs(world).size() == 1, "a second end without a start plants nothing");
            require(!DemolitionService.keepPlanting(mate, 1) && !DemolitionService.finishPlanting(mate, spare)
                            && spare.getCount() == 1 && plantedBombs(world).size() == 1,
                    "the teammate's plant is over with the bomb planted");
            require(!DemolitionService.mayPlant(mate, world, site, Direction.UP)
                            && !DemolitionService.startPlanting(mate, world, site, Direction.UP)
                            && !DemolitionService.startPlanting(carrier, world, site, Direction.UP),
                    "a round has one bomb to plant");
            require(table.undecided(), "the round goes on with its bomb planted");
        }
        test.complete();
    }

    /**
     * The same through the bomb item, as a right click and a held use button reach it. A fake player's item in use
     * does not age by itself (see the class comment), so the test makes vanilla's calls in vanilla's order: the click
     * ({@code useOnBlock}, which starts the use), one {@code usageTick} per tick with the time left, and
     * {@code finishUsing} when it has run out; {@code stopUsingItem} is the button let go.
     * 同样的流程经由炸弹物品进行，即右键与按住使用键所走的路径。假玩家使用中的物品不会自行计时（见类注释），因此测试按原版的顺序做出
     * 原版的调用：点击（{@code useOnBlock}，开始使用）、每刻一次带剩余时间的 {@code usageTick}、时间用完时的 {@code finishUsing}；
     * {@code stopUsingItem} 即松开按键。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void holdingUseOnASitePlantsTheBombAfterThePlantTime(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            ServerWorld world = table.world;
            BlockPos site = table.site;
            BlockPos plainBlock = site.east(2);
            table.setBlock(plainBlock, Blocks.STONE.getDefaultState());
            table.add(4);
            table.start();
            ServerPlayerEntity carrier = table.carrier();
            ItemStack stack = hold(carrier, bombItem);
            int half = DemolitionRules.PLANT_TICKS / 2;
            require(stack.getMaxUseTime(carrier) == DemolitionRules.PLANT_TICKS,
                    "the bomb is in use for the time of a plant: " + stack.getMaxUseTime(carrier));
            lookAtTop(carrier, site);

            table.tick(1);
            ActionResult inTruce = useOnTop(carrier, site);
            require(table.round.truce() && !inTruce.isAccepted() && !carrier.isUsingItem(),
                    "a click on the site during the truce starts no use: " + inTruce);
            table.pastTruce();
            stack = hold(carrier, bombItem);
            ActionResult onStone = useOnTop(carrier, plainBlock);
            require(!onStone.isAccepted() && !carrier.isUsingItem() && count(carrier, bombItem) == 1,
                    "a click on a block that is no site starts no use: " + onStone);

            // The click starts the use and plants nothing. / 点击开始使用，但不安放任何东西。
            ActionResult onSite = useOnTop(carrier, site);
            require(onSite == ActionResult.CONSUME && carrier.isUsingItem() && carrier.getActiveItem() == stack
                            && carrier.getActiveHand() == Hand.MAIN_HAND
                            && carrier.getItemUseTimeLeft() == DemolitionRules.PLANT_TICKS,
                    "a click on the site starts a use of " + DemolitionRules.PLANT_TICKS + " ticks: " + onSite + ", "
                            + carrier.getItemUseTimeLeft() + " left");
            require(count(carrier, bombItem) == 1 && !table.bomb.planted() && plantedBombs(world).isEmpty(),
                    "the click itself plants nothing");

            // Halfway the carrier looks away: the use ends, nothing is planted. / 进行到一半时携带者移开准星：使用结束，什么也没安放。
            for (int done = 0; done < half; done++) {
                stack.usageTick(world, carrier, DemolitionRules.PLANT_TICKS - done);
                require(carrier.isUsingItem() && !table.bomb.planted(), "the use goes on at tick " + done);
            }
            look(carrier, carrier.getEyePos().add(0.0, 3.0, 0.0));
            stack.usageTick(world, carrier, DemolitionRules.PLANT_TICKS - half);
            require(!carrier.isUsingItem() && !table.bomb.planted() && plantedBombs(world).isEmpty()
                    && count(carrier, bombItem) == 1, "looking away ends the use, and the bomb stays in hand");
            lookAtTop(carrier, site);
            require(!DemolitionService.keepPlanting(carrier, half), "the plant does not go on without a new click");

            // Halfway the carrier lets go. / 进行到一半时携带者松开按键。
            require(useOnTop(carrier, site) == ActionResult.CONSUME && carrier.isUsingItem(), "a new click starts over");
            for (int done = 0; done < half; done++) {
                stack.usageTick(world, carrier, DemolitionRules.PLANT_TICKS - done);
            }
            require(carrier.isUsingItem() && !table.bomb.planted(), "half a plant is no plant");
            carrier.stopUsingItem();
            require(!carrier.isUsingItem() && !table.bomb.planted() && plantedBombs(world).isEmpty()
                    && count(carrier, bombItem) == 1, "letting go halfway plants nothing");
            require(!DemolitionService.finishPlanting(carrier, stack) && !table.bomb.planted() && stack.getCount() == 1,
                    "a plant let go of cannot be finished");

            // The whole time: planted at its end and not a tick before. / 撑满全程：在结束时安放，一刻也不提前。
            require(useOnTop(carrier, site) == ActionResult.CONSUME && carrier.isUsingItem(), "the last click");
            for (int left = DemolitionRules.PLANT_TICKS; left >= 1; left--) {
                stack.usageTick(world, carrier, left);
                require(carrier.isUsingItem() && !table.bomb.planted() && plantedBombs(world).isEmpty(),
                        "nothing is planted with " + left + " ticks of the use left");
            }
            ItemStack remains = stack.finishUsing(world, carrier);
            carrier.clearActiveItem();
            Vec3d stands = Vec3d.ofBottomCenter(site.up());
            require(remains.isEmpty() && count(carrier, bombItem) == 0 && carrier.getMainHandStack().isEmpty(),
                    "the end of the use uses the bomb up: " + count(carrier, bombItem) + " left");
            require(table.bomb.planted() && stands.equals(table.bomb.bombPos()) && plantedBombs(world).size() == 1
                            && table.time.getTime() == DemolitionRules.FUSE_TICKS,
                    "the bomb is planted at the end of the use: " + table.bomb.bombPos());

            // Another bomb in hand changes nothing once one is planted. / 已有炸弹安放后，手里再有一颗也无济于事。
            carrier.setStackInHand(Hand.MAIN_HAND, new ItemStack(bombItem));
            ActionResult second = useOnTop(carrier, site);
            require(!second.isAccepted() && !carrier.isUsingItem() && plantedBombs(world).size() == 1,
                    "a click with a second bomb starts no use: " + second);
            carrier.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        }
        test.complete();
    }

    // ---- how a round ends / 对局如何结束 ----

    /**
     * Before the plant: a side with nobody alive loses, and when the time is up the defenders win. Each in a round
     * of its own, with team 2 attacking in the second.
     * 安放之前：无人存活的一方落败；时间耗尽时防守方获胜。每种情况各用一局，第二局由第 2 队进攻。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void beforeThePlantASideWithNobodyAliveLosesAndTimeIsTheDefenders(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.pastTruce();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, attackers.get(0), defenders.get(0));
            table.tick(1);
            require(table.undecided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "one attacker still lives");
            kill(table, attackers.get(1), defenders.get(0));
            table.tick(1);
            table.requireRoundWon(table.bomb.defenders(), "no attacker alive before the plant: the defenders win the round");
            // The pause counts down; the next round's own clock and truce wait for its end.
            // 间隔在倒计时；下一回合自己的时钟与非交战时间要等间隔结束。
            table.tick(3);
            require(table.round.ticks() == 0 && table.round.truce() && table.bomb.intermission()
                            && table.bomb.intermissionTicks() == DemolitionRules.INTERMISSION_TICKS - 3
                            && table.bomb.roundNumber() == 1 && table.bomb.score(table.bomb.defenders()) == 1,
                    "a decided round no longer ticks while the pause before the next one runs");
        }

        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.demolitionMap.setAttackers(2);
            table.add(4);
            table.start();
            table.pastTruce();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            require(table.bomb.attackers() == 2 && attackers.equals(table.team(2)), "team 2 attacks");
            kill(table, defenders.get(0), attackers.get(0));
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            table.requireRoundWon(2, "no defender alive: the attackers win the round");
        }

        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.pastTruce();
            table.tick(5);
            require(table.undecided(), "both sides alive with time left: the round goes on");
            table.time.setTime(0);
            table.tick(1);
            table.requireRoundWon(table.bomb.defenders(), "time up before the plant: the defenders win the round");
            require(plantedBombs(table.world).isEmpty() && !table.bomb.planted(), "no bomb was planted, none blew up");
        }
        test.complete();
    }

    /**
     * After the plant the attackers need nobody alive: their deaths do not end the round, and when the fuse (Wathe's
     * round clock) runs out the bomb blows up and they win.
     * 安放之后进攻方不需要有人存活：他们全灭并不结束对局；引信（Wathe 的对局时钟）耗尽时炸弹爆炸，进攻方获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void afterThePlantDeadAttackersChangeNothingAndTheFuseBlowsTheBombUp(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.plant();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, attackers.get(0), defenders.get(0));
            kill(table, attackers.get(1), defenders.get(0));
            table.tick(2 * DemolitionRules.BOMB_CHECK_INTERVAL);
            require(table.undecided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                            && table.bomb.planted() && plantedBombs(table.world).size() == 1,
                    "with every attacker dead the planted bomb still has to be defused");

            Map<UUID, Integer> healthBefore = new LinkedHashMap<>();
            for (ServerPlayerEntity defender : defenders) {
                require(defender.getPos().distanceTo(table.bomb.bombPos()) < DemolitionRules.BLAST_RADIUS,
                        "the defenders stand within the blast");
                healthBefore.put(defender.getUuid(), BodyHealthComponent.KEY.get(defender).totalHealth());
            }
            table.time.setTime(0);
            table.tick(1);
            table.requireRoundWon(table.bomb.attackers(), "the fuse ran out: the attackers win the round, dead as they are");
            require(plantedBombs(table.world).isEmpty(), "the bomb is gone with its blast");
            // The blast is caused by nobody and spares no side; how hard it hits is the attack core's business.
            // 爆炸不归属任何人，也不分敌我；伤害多少由攻击核心决定。
            boolean struck = false;
            for (ServerPlayerEntity defender : defenders) {
                struck |= table.game.isPlayerDead(defender.getUuid())
                        || BodyHealthComponent.KEY.get(defender).totalHealth() < healthBefore.get(defender.getUuid());
            }
            require(struck, "the blast hurts somebody who stands in the open next to the bomb");

            table.finishFinalize();
            table.requireCleared();
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void afterThePlantTheAttackersWinOnceNoDefenderLives(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.plant();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, defenders.get(0), attackers.get(0));
            table.tick(1);
            require(table.undecided(), "one defender can still defuse");
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            table.requireRoundWon(table.bomb.attackers(), "no defender alive after the plant: the attackers win the round");
            require(plantedBombs(table.world).size() == 1 && table.bomb.planted(),
                    "the bomb did not have to blow up for that, and stands through the pause");

            // What Wathe fires once it has finalized the game: the bomb left standing goes with it.
            // Wathe 完成游戏收尾后触发的事件：仍立着的炸弹随之消失。
            table.finishFinalize();
            table.requireCleared();
            for (ServerPlayerEntity player : table.connected()) {
                require(DemolitionService.mayPickUpBomb(player), "after the round anybody may pick a bomb up again");
            }
        }
        test.complete();
    }

    // ---- watching the own team / 观战己方队伍 ----

    /**
     * {@code TeamFightService.watchesTeammate}, in a plain team fight round (every mode played in its teams shares
     * it): only somebody who fell in the round and looks at a living member of the own team. A living Operator's
     * teammates are the instinct policy's business, not this method's.
     * 普通团队战对局中的 {@code TeamFightService.watchesTeammate}（以其队伍进行的各模式共用它）：只有在对局中阵亡、且看向己方存活
     * 成员的人才算。存活干员的队友由本能策略负责，不归这个方法管。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aFallenOperatorWatchesTheLivingOfTheOwnTeam(TestContext test) {
        try (Round table = new Round(test, TeamFightService.MODE_ID)) {
            table.add(6);
            table.start();
            // Watches the round without ever having been in a team. / 观战，但从未属于任何队伍。
            ServerPlayerEntity outsider = table.add(1).getFirst();
            outsider.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            table.pastTruce();
            List<ServerPlayerEntity> one = table.team(1);
            List<ServerPlayerEntity> two = table.team(2);
            require(one.size() == 3 && two.size() == 3, "six players are dealt three and three: " + table.round.teams());
            ServerPlayerEntity fallen = one.get(0);
            ServerPlayerEntity alsoFallen = one.get(1);
            ServerPlayerEntity mate = one.get(2);
            ServerPlayerEntity enemy = two.get(0);
            ServerPlayerEntity otherEnemy = two.get(1);

            require(!TeamFightService.watchesTeammate(fallen, mate), "a living Operator is no watcher");
            kill(table, fallen, enemy);
            kill(table, alsoFallen, enemy);
            require(fallen.isSpectator() && !GameFunctions.isPlayerPlayingAndAlive(fallen), "the fallen watch the round");

            require(TeamFightService.watchesTeammate(fallen, mate) && TeamFightService.watchesTeammate(alsoFallen, mate),
                    "the fallen watch a living member of their team");
            require(!TeamFightService.watchesTeammate(fallen, enemy), "a living enemy is no teammate");
            require(!TeamFightService.watchesTeammate(fallen, fallen), "nobody watches themselves");
            require(!TeamFightService.watchesTeammate(fallen, alsoFallen), "a dead teammate is not among the living");
            require(!TeamFightService.watchesTeammate(enemy, otherEnemy) && !TeamFightService.watchesTeammate(mate, fallen),
                    "a living Operator's teammates are the instinct policy's, not a watcher's");
            require(!TeamFightService.watchesTeammate(outsider, mate) && !TeamFightService.watchesTeammate(fallen, outsider),
                    "somebody in no team neither watches a teammate nor is one");
            require(!TeamFightService.watchesTeammate(fallen, new ItemEntity(table.world, mate.getX(), mate.getY(),
                    mate.getZ(), new ItemStack(WatheItems.KNIFE))), "only a player is a teammate");

            // What the demolition mode adds for its fallen is not the team fight's: the camera stays free here, and
            // everybody else keeps Wathe's role colours.
            // 爆破模式为阵亡者增加的内容不属于团队战：这里视角保持自由，其他人仍按 Wathe 的身份颜色显示。
            table.tick(2);
            require(table.undecided() && !DemolitionService.watchesOnlyTeam(fallen)
                            && !DemolitionService.holdsCamera(fallen) && fallen.getCameraEntity() == fallen
                            && alsoFallen.getCameraEntity() == alsoFallen,
                    "a plain team fight neither holds the camera of its fallen nor narrows their view to the team");

            table.finishFinalize();
            require(!table.round.active() && !TeamFightService.watchesTeammate(fallen, mate)
                    && !TeamFightService.watchesTeammate(alsoFallen, mate), "after the round there is no team to watch");
        }
        test.complete();
    }

    /**
     * Who died in a demolition round is put on the view of a living teammate by the mode's tick and kept there: the
     * sneak key (on the tick it goes down) moves to the next teammate, a camera taken anywhere else comes back, a
     * camera moved to another living teammate is accepted, a dead teammate is left for a living one, and with nobody
     * of the team alive the camera is free. The bomb is planted first, so that the round stays undecided when the
     * last attacker dies.
     * 在爆破对局中死亡的人会被模式的 tick 放到一名存活队友的视角上并留在那里：潜行键（按下的那一刻）切换到下一名队友；被带到别处的
     * 视角会回来；移到另一名存活队友身上的视角会被接受；所看的队友死亡后换到仍存活的队友；己方无人存活时视角恢复自由。测试先安放
     * 炸弹，这样最后一名进攻方死亡时对局仍未分出胜负。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theFallenWatchALivingTeammateAndSwitchWithTheSneakKey(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            List<ServerPlayerEntity> players = table.add(6);
            table.start();
            // Watches the round without ever having been in a team. / 观战，但从未属于任何队伍。
            ServerPlayerEntity outsider = table.add(1).getFirst();
            outsider.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            table.plant();
            List<ServerPlayerEntity> attackers = table.attackers();
            require(attackers.size() == 3 && table.defenders().size() == 3, "three against three: " + table.round.teams());
            ServerPlayerEntity fallen = attackers.get(0);
            ServerPlayerEntity first = attackers.get(1);
            ServerPlayerEntity second = attackers.get(2);
            ServerPlayerEntity enemy = table.defenders().get(0);

            table.tick(1);
            for (ServerPlayerEntity player : table.connected()) {
                require(player.getCameraEntity() == player && !DemolitionService.holdsCamera(player)
                                && !DemolitionService.watchesOnlyTeam(player),
                        player.getName().getString() + " is not held while nobody has died");
            }

            // The later teammate in the world's order stands nearer, so that "the nearest" is not "the first".
            // 让世界顺序中靠后的队友站得更近，以区分“最近的”与“第一个”。
            Vec3d at = fallen.getPos();
            first.refreshPositionAndAngles(at.x + 3.0, at.y, at.z, 0.0F, 0.0F);
            second.refreshPositionAndAngles(at.x + 1.0, at.y, at.z, 0.0F, 0.0F);
            kill(table, fallen, enemy);
            require(fallen.isSpectator() && !DemolitionService.holdsCamera(fallen),
                    "the mode's tick, not the death itself, takes the camera");
            ServerPlayerEntity nearest = fallen.squaredDistanceTo(second) < fallen.squaredDistanceTo(first) ? second : first;
            ServerPlayerEntity farther = nearest == second ? first : second;

            table.tick(1);
            require(fallen.getCameraEntity() == nearest && DemolitionService.holdsCamera(fallen),
                    "the fallen attacker watches the nearest living teammate: " + name(fallen.getCameraEntity()));
            require(DemolitionService.watchesOnlyTeam(fallen), "the instinct of the fallen shows the own team only");
            for (ServerPlayerEntity player : players) {
                if (player != fallen) {
                    require(player.getCameraEntity() == player && !DemolitionService.holdsCamera(player)
                                    && !DemolitionService.watchesOnlyTeam(player),
                            "the living, " + player.getName().getString() + " among them, keep their own view");
                }
            }
            require(outsider.getCameraEntity() == outsider && !DemolitionService.holdsCamera(outsider)
                    && !DemolitionService.watchesOnlyTeam(outsider), "a spectator who was in no team is not touched");
            table.tick(3);
            require(fallen.getCameraEntity() == nearest && DemolitionService.holdsCamera(fallen),
                    "the camera stays where it is while no key is pressed");

            // The sneak key: one switch on the tick it goes down, none while it is held. / 潜行键：按下的那一刻切换一次，按住期间不再切换。
            fallen.setSneaking(true);
            table.tick(1);
            require(fallen.getCameraEntity() == farther && DemolitionService.holdsCamera(fallen),
                    "the sneak key goes to the next living teammate: " + name(fallen.getCameraEntity()));
            table.tick(3);
            require(fallen.getCameraEntity() == farther, "a held sneak key does not switch again");
            fallen.setSneaking(false);
            table.tick(1);
            require(fallen.getCameraEntity() == farther, "letting the sneak key go does not switch");
            fallen.setSneaking(true);
            table.tick(1);
            require(fallen.getCameraEntity() == nearest, "the next press goes on, around to the first teammate again: "
                    + name(fallen.getCameraEntity()));
            fallen.setSneaking(false);
            table.tick(1);

            // A camera taken elsewhere comes back to the teammate watched before. / 被带到别处的视角会回到此前观看的队友身上。
            fallen.setCameraEntity(enemy);
            require(fallen.getCameraEntity() == enemy && DemolitionService.holdsCamera(fallen), "a click on an enemy");
            table.tick(1);
            require(fallen.getCameraEntity() == nearest, "a camera on an enemy is put back on the teammate watched: "
                    + name(fallen.getCameraEntity()));
            fallen.setCameraEntity(fallen);
            table.tick(1);
            require(fallen.getCameraEntity() == nearest && DemolitionService.holdsCamera(fallen),
                    "a camera let go of is put back on the teammate watched: " + name(fallen.getCameraEntity()));
            fallen.setCameraEntity(outsider);
            table.tick(1);
            require(fallen.getCameraEntity() == nearest, "a camera on somebody of no team is put back as well");

            // A click on another living teammate is a switch like the key's. / 点击另一名存活的队友，与按键切换等效。
            fallen.setCameraEntity(farther);
            table.tick(1);
            require(fallen.getCameraEntity() == farther && DemolitionService.holdsCamera(fallen),
                    "a camera moved to another living teammate stays there");
            fallen.setCameraEntity(enemy);
            table.tick(1);
            require(fallen.getCameraEntity() == farther, "and that teammate is the one watched from then on: "
                    + name(fallen.getCameraEntity()));

            // The teammate watched dies: both of the fallen watch the one who is left.
            // 所看的队友死亡：两名阵亡者都改看仅剩的那一名。
            kill(table, farther, enemy);
            table.tick(1);
            require(fallen.getCameraEntity() == nearest && farther.getCameraEntity() == nearest
                            && DemolitionService.holdsCamera(fallen) && DemolitionService.holdsCamera(farther)
                            && DemolitionService.watchesOnlyTeam(farther),
                    "with the teammate watched dead the camera moves to the one alive: " + name(fallen.getCameraEntity())
                            + ", " + name(farther.getCameraEntity()));
            require(nearest.getCameraEntity() == nearest && !DemolitionService.holdsCamera(nearest), "who lives is not held");
            // One teammate left: the key has nowhere else to go. / 只剩一名队友：按键无处可切。
            fallen.setSneaking(true);
            table.tick(1);
            require(fallen.getCameraEntity() == nearest, "with one teammate alive the sneak key stays on that one");
            fallen.setSneaking(false);

            // Nobody of the team alive: the camera is free; the planted bomb keeps the round going.
            // 己方无人存活：视角恢复自由；已安放的炸弹让对局继续。
            kill(table, nearest, enemy);
            table.tick(1);
            require(table.undecided() && table.bomb.planted(), "the round goes on for its planted bomb");
            for (ServerPlayerEntity attacker : attackers) {
                require(attacker.getCameraEntity() == attacker && !DemolitionService.holdsCamera(attacker),
                        attacker.getName().getString() + " is free with nobody of the team left to watch: "
                                + name(attacker.getCameraEntity()));
                require(DemolitionService.watchesOnlyTeam(attacker), "the fallen still see nobody but their team");
            }
            table.tick(3);
            require(fallen.getCameraEntity() == fallen && !DemolitionService.holdsCamera(fallen) && table.undecided(),
                    "and stays free");

            table.finishFinalize();
            table.requireCleared();
            for (ServerPlayerEntity player : table.connected()) {
                require(!DemolitionService.holdsCamera(player) && !DemolitionService.watchesOnlyTeam(player),
                        "after the round " + player.getName().getString() + " is held by nothing");
            }
        }
        test.complete();
    }

    /**
     * Each side watches its own, and the mode lets go of every camera when the round is decided and when it is over,
     * whichever comes first.
     * 双方各看各的；对局分出胜负时以及对局结束时（以先到者为准），模式放开所有视角。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void noCameraIsHeldOnceTheRoundIsDecidedOrOver(TestContext test) {
        // Decided by the clock. / 由时钟决出胜负。
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.pastTruce();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, attackers.get(0), defenders.get(0));
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            require(table.undecided(), "one of each side lives");
            require(attackers.get(0).getCameraEntity() == attackers.get(1) && DemolitionService.holdsCamera(attackers.get(0)),
                    "the fallen attacker watches the living attacker: " + name(attackers.get(0).getCameraEntity()));
            require(defenders.get(1).getCameraEntity() == defenders.get(0) && DemolitionService.holdsCamera(defenders.get(1)),
                    "the fallen defender watches the living defender: " + name(defenders.get(1).getCameraEntity()));
            require(DemolitionService.watchesOnlyTeam(attackers.get(0)) && DemolitionService.watchesOnlyTeam(defenders.get(1))
                            && !DemolitionService.watchesOnlyTeam(attackers.get(1))
                            && !DemolitionService.watchesOnlyTeam(defenders.get(0)),
                    "the fallen of either side see their own team only, the living are not concerned");

            table.time.setTime(0);
            table.tick(1);
            table.requireRoundWon(table.bomb.defenders(), "time up before the plant: the defenders win the round");
            for (ServerPlayerEntity player : table.connected()) {
                require(!DemolitionService.holdsCamera(player), "a decided round holds nobody's camera");
            }
            table.tick(3);
            require(!DemolitionService.holdsCamera(attackers.get(0)) && !DemolitionService.holdsCamera(defenders.get(1)),
                    "and takes none again while it waits for its end");
        }

        // Ended from outside while a camera is held. / 视角仍被固定时对局被外部结束。
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.pastTruce();
            ServerPlayerEntity fallen = table.attackers().get(0);
            ServerPlayerEntity mate = table.attackers().get(1);
            kill(table, fallen, table.defenders().get(0));
            table.tick(1);
            require(fallen.getCameraEntity() == mate && DemolitionService.holdsCamera(fallen)
                    && DemolitionService.watchesOnlyTeam(fallen), "the fallen attacker is held on the teammate");
            table.finishFinalize();
            table.requireCleared();
            for (ServerPlayerEntity player : table.connected()) {
                require(!DemolitionService.holdsCamera(player) && !DemolitionService.watchesOnlyTeam(player),
                        "a round that is over holds nobody's camera and narrows nobody's view");
            }
        }
        test.complete();
    }

    // ---- the match / 比赛 ----

    /**
     * A decided round is counted and pauses the match: nothing is planted in the pause, and its last tick begins the
     * next round, unplanted, in a new truce with the round's time on the clock. Two rounds are played, the second
     * with the bomb planted, which then stands through the pause and is gone with the round after it.
     * 分出胜负的回合会被计分并让比赛进入间隔：间隔期间无法安放，间隔的最后一刻开始下一回合——炸弹未安放，处于新的非交战时间内，时钟
     * 回到回合时间。这里连打两个回合，第二回合安放了炸弹：它在间隔期间仍立在那里，随下一回合的开始而消失。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aDecidedRoundIsCountedAndAPauseLeadsToTheNextRound(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            ServerWorld world = table.world;
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            int attacking = table.bomb.attackers();
            require(table.bomb.roundNumber() == 1 && table.bomb.firstAttackers() == attacking && table.bomb.score(1) == 0
                            && table.bomb.score(2) == 0 && !table.bomb.intermission()
                            && table.time.getTime() == table.roundTime,
                    "a match begins in round 1 at 0:0: round " + table.bomb.roundNumber());

            // Round 1: the attackers win it without planting. / 第 1 回合：进攻方未安放炸弹就赢下。
            table.winRound(attacking);
            table.requireRoundWon(attacking, "round 1 goes to the attackers");
            require(table.bomb.roundNumber() == 1 && table.bomb.attackers() == attacking,
                    "the pause belongs to the round just played");
            ServerPlayerEntity attacker = table.attackers().get(0);
            ItemStack spare = new ItemStack(bombItem);
            lookAtTop(attacker, table.site);
            require(GameFunctions.isPlayerPlayingAndAlive(attacker)
                            && !DemolitionService.mayPlant(attacker, world, table.site, Direction.UP)
                            && !DemolitionService.startPlanting(attacker, world, table.site, Direction.UP)
                            && !DemolitionService.keepPlanting(attacker, 0)
                            && !DemolitionService.plant(attacker, world, table.site, Direction.UP, spare)
                            && spare.getCount() == 1 && !table.bomb.planted() && plantedBombs(world).isEmpty(),
                    "nothing is planted in the pause between two rounds");

            table.tick(DemolitionRules.INTERMISSION_TICKS - 1);
            require(table.bomb.intermission() && table.bomb.intermissionTicks() == 1 && table.bomb.roundNumber() == 1
                            && table.round.truce() && table.round.ticks() == 0 && !table.undecided()
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "the pause lasts until its last tick, and the round's own clock waits: "
                            + table.bomb.intermissionTicks() + " left");
            for (ServerPlayerEntity player : players) {
                require(!DemolitionService.isFrozen(player), "nobody is frozen in the pause");
            }
            table.tick(1);
            require(!table.bomb.intermission() && table.bomb.roundNumber() == 2 && table.bomb.attackers() == attacking
                            && !table.bomb.planted() && table.bomb.bombPos() == null,
                    "after " + DemolitionRules.INTERMISSION_TICKS + " ticks round 2 has begun: round "
                            + table.bomb.roundNumber());
            require(table.round.active() && table.round.truce() && table.round.ticks() == 0 && table.undecided()
                            && table.round.truceTicks() == DemolitionRules.TRUCE_TICKS
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "round 2 begins in a truce of its own: round tick " + table.round.ticks());
            require(table.time.getTime() == table.roundTime && table.time.resetTime == table.roundTime,
                    "Wathe's clock is back at its reset time: " + table.time.getTime());
            require(table.bomb.score(attacking) == 1 && table.bomb.score(table.bomb.defenders()) == 0,
                    "the score is carried into round 2");

            // The truce of round 2 is a truce like the first: frozen, no plant. / 第 2 回合的非交战时间与第一回合的相同：定身，不能安放。
            table.tick(1);
            require(table.round.ticks() == 1 && table.round.truce(), "the round's clock runs again");
            for (ServerPlayerEntity player : players) {
                require(GameFunctions.isPlayerPlayingAndAlive(player) && frozen(player),
                        player.getName().getString() + " lives and stands frozen in the truce of round 2");
            }
            ServerPlayerEntity carrier = table.carrier();
            require(!DemolitionService.plant(carrier, world, table.site, Direction.UP, spare) && spare.getCount() == 1,
                    "planting is refused in the truce of round 2");
            table.tick(DemolitionRules.TRUCE_TICKS - 2);
            require(table.round.truce() && frozen(carrier), "the truce of round 2 lasts as long as the first");
            table.tick(1);
            require(!table.round.truce() && table.round.ticks() == DemolitionRules.TRUCE_TICKS
                            && !DemolitionService.isFrozen(carrier),
                    "and ends when the round's clock reaches " + DemolitionRules.TRUCE_TICKS);

            // Round 2: planted, then the attackers win it by the defenders' deaths; the bomb stands through the pause.
            // 第 2 回合：安放之后，进攻方因防守方全灭而赢下；炸弹在间隔期间仍立在那里。
            table.plant();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, defenders.get(0), attackers.get(0));
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            table.requireRoundWon(attacking, "round 2 goes to the attackers too");
            require(table.bomb.roundNumber() == 2 && table.bomb.planted() && plantedBombs(world).size() == 1,
                    "the planted bomb stands through the pause");
            // A click on it in the pause is nobody's defusal. / 间隔期间对它的点击不构成任何人的拆除。
            PlantedBombEntity standing = plantedBombs(world).get(0);
            standing.interact(defenders.get(0), Hand.MAIN_HAND);
            standing.interact(attackers.get(0), Hand.MAIN_HAND);
            table.tick(DemolitionRules.INTERMISSION_TICKS - 1);
            require(table.bomb.intermission() && table.bomb.roundNumber() == 2 && plantedBombs(world).size() == 1
                    && table.bomb.score(attacking) == 2, "and no click on it changes the pause");
            table.tick(1);
            require(table.bomb.roundNumber() == 3 && !table.bomb.intermission() && !table.bomb.planted()
                            && table.bomb.bombPos() == null && plantedBombs(world).isEmpty(),
                    "round 3 begins without the bomb of round 2: " + plantedBombs(world).size() + " standing");
            require(table.time.getTime() == table.roundTime && table.round.truce() && table.round.ticks() == 0,
                    "and with the round's time, not the fuse, on the clock: " + table.time.getTime());
            ServerPlayerEntity next = table.carrier();
            require(DemolitionService.mayPickUpBomb(next) && holders(table.defenders(), bombItem).isEmpty(),
                    "an attacker carries a new bomb, which may be picked up again");

            table.finishFinalize();
            table.requireCleared();
        }
        test.complete();
    }

    /**
     * The next round brings every team member back: alive, on the own view, whole with the Operator's part maxima,
     * with a new kit and the coins of before, where the round began; and the field is cleared of the last round's
     * bodies and dropped items, the bomb included, which is handed out anew. No usable pair of the mode's own spawn
     * points here, so everyone goes back to where they stood at the start of the match.
     * 下一回合让每名队伍成员恢复原状：存活、视角回到自己身上、按干员的部位上限恢复完好、领取新的配装并保留此前的金币、回到回合开始的
     * 位置；场上清除上一回合的尸体与掉落物（包括炸弹，它会重新发放）。这里爆破模式没有成对的可用出生点，因此所有人回到比赛开始时所站的位置。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theNextRoundBringsEveryoneBackWholeWithANewKit(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        Item rope = SparkDlcItems.staticRopeDeployer();
        Loadout saved = new Loadout(Optional.empty(), Optional.empty(),
                GearItem.KNIFE.bit() | GearItem.STATIC_ROPE.bit(), 3, 0, "");
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            ServerWorld world = table.world;
            table.settings.setPartMax(BodyPart.CHEST, 150);
            int[] operatorMax = TeamFightRules.defaultPartMax();
            operatorMax[BodyPart.CHEST.ordinal()] = 150;
            // The mode's own pair of spawn points is incomplete (team 1's only) while the team fight has a usable pair
            // on the same map: the mode borrows nothing, both teams start where Wathe puts them, in every round
            // (owner 2026-12-13: the two modes' set-ups are apart).
            // 本模式自己的出生点不成对（只有第 1 队的），而同一张地图上团队战有一对可用的出生点：本模式什么都不借用，
            // 每个回合两队都在 Wathe 安排的位置开局（所有者 2026-12-13：两种模式的设置互不相干）。
            Vec3d ownOnly = Vec3d.ofBottomCenter(table.anchor.add(0, 0, 5));
            table.demolitionMap.addSpawnPoint(new TeamFightMapComponent.SpawnPoint(ownOnly.x, ownOnly.y, ownOnly.z, 0.0F, 0.0F));
            List<Vec3d> notHere = new ArrayList<>(List.of(ownOnly));
            for (Vec3d spawn : List.of(Vec3d.ofBottomCenter(table.anchor.add(6, 0, 1)),
                    Vec3d.ofBottomCenter(table.anchor.add(1, 0, 6)))) {
                table.map.addSpawnPoint(new TeamFightMapComponent.SpawnPoint(spawn.x, spawn.y, spawn.z, 0.0F, 0.0F));
                notHere.add(spawn);
            }
            require(TeamFightService.usableSpawnPoints(world, table.map.spawnPoints(), DemolitionRules.TEAMS).size()
                            == DemolitionRules.TEAMS
                            && TeamFightService.usableSpawnPoints(world, table.demolitionMap.spawnPoints(),
                                    DemolitionRules.TEAMS).isEmpty(),
                    "the team fight's pair is usable, the mode's own is not a pair");
            List<ServerPlayerEntity> players = table.add(4);
            players.forEach(player -> TeamFightLoadoutComponent.KEY.get(player).setLoadout(saved));
            // Where everyone stands before the start (this fixture starts the mode without Wathe's own teleport): the
            // mode moves nobody at its start, and brings everyone back here for round 2.
            // 开局之前每个人所站的位置（本测试台启动模式时不经过 Wathe 自身的传送）：模式开局时不移动任何人，第 2 回合再把所有人带回这里。
            Map<UUID, Vec3d> startedAt = new LinkedHashMap<>();
            players.forEach(player -> startedAt.put(player.getUuid(), player.getPos()));
            table.start();
            for (ServerPlayerEntity player : players) {
                require(player.getPos().squaredDistanceTo(startedAt.get(player.getUuid())) < EPSILON,
                        player.getName().getString() + " is moved at the start without a pair of the mode's own, to "
                                + player.getPos());
                for (Vec3d spawn : notHere) {
                    require(player.getPos().squaredDistanceTo(spawn) > 0.25,
                            player.getName().getString() + " starts on a spawn point that is not the mode's pair: "
                                    + player.getPos());
                }
            }
            table.pastTruce();

            ServerPlayerEntity carrier = table.carrier();
            ServerPlayerEntity attacker = other(table.attackers(), carrier);
            ServerPlayerEntity fallen = table.defenders().get(0);
            ServerPlayerEntity survivor = table.defenders().get(1);
            int defending = table.bomb.defenders();

            // A defender falls, with a body, and is held on the view of the other. / 一名防守方阵亡并留下尸体，视角被固定在另一名防守方身上。
            GameFunctions.killPlayer(fallen, true, carrier, KNIFE);
            require(table.game.isPlayerDead(fallen.getUuid()) && fallen.isSpectator(), "a defender falls in round 1");
            table.tick(1);
            require(fallen.getCameraEntity() == survivor && DemolitionService.holdsCamera(fallen),
                    "and watches the other defender");
            // The survivor is wounded, loses the knife of the kit and walks off. / 幸存者负伤、丢了配装里的刀，并走到别处。
            BodyHealthComponent wounds = BodyHealthComponent.KEY.get(survivor);
            wounds.setHealth(BodyPart.LEFT_ARM, 5);
            wounds.setHealth(BodyPart.CHEST, 100);
            require(wounds.totalHealth() < wounds.totalMaxHealth(), "the surviving defender is wounded");
            survivor.getInventory().remove(stack -> stack.isOf(WatheItems.KNIFE), -1,
                    survivor.playerScreenHandler.getCraftingInput());
            require(count(survivor, WatheItems.KNIFE) == 0, "and has lost the knife");
            Vec3d elsewhere = startedAt.get(survivor.getUuid()).add(3.0, 0.0, 2.0);
            survivor.refreshPositionAndAngles(elsewhere.x, elsewhere.y, elsewhere.z, 45.0F, 10.0F);
            // The attackers fall: the carrier's bomb lies on the ground, next to something else that was dropped.
            // 进攻方阵亡：携带者的炸弹掉在地上，旁边还有别的掉落物。
            kill(table, attacker, survivor);
            kill(table, carrier, survivor);
            require(world.spawnEntity(new ItemEntity(world, elsewhere.x, elsewhere.y, elsewhere.z,
                    new ItemStack(WatheItems.KNIFE))), "something is dropped on the field");
            require(droppedBombs(world).size() == 1 && !bodies(table).isEmpty() && items(world).size() >= 2,
                    "round 1 leaves a bomb, a body and a dropped item behind: " + droppedBombs(world).size()
                            + " bombs, " + bodies(table).size() + " bodies, " + items(world).size() + " items");
            table.tick(1);
            table.requireRoundWon(defending, "round 1 goes to the defenders");

            // Coins are the match's, not the round's: set after the kills, which pay. / 金币属于整场比赛而不是某个回合：在击杀（有奖励）之后设置。
            for (int index = 0; index < players.size(); index++) {
                PlayerShopComponent.KEY.get(players.get(index)).setBalance(100 + index);
            }
            table.tick(DemolitionRules.INTERMISSION_TICKS - 1);
            require(table.game.isPlayerDead(fallen.getUuid()) && fallen.isSpectator()
                            && table.game.isPlayerDead(carrier.getUuid()) && !bodies(table).isEmpty()
                            && droppedBombs(world).size() == 1 && wounds.totalHealth() < wounds.totalMaxHealth(),
                    "nobody comes back and nothing is cleared before the pause is over");
            require(!DemolitionService.holdsCamera(fallen), "the pause holds nobody's camera");
            table.tick(1);
            require(table.bomb.roundNumber() == 2 && !table.bomb.intermission() && table.round.truce()
                    && table.round.ticks() == 0, "round 2 has begun");

            for (int index = 0; index < players.size(); index++) {
                ServerPlayerEntity player = players.get(index);
                String name = player.getName().getString();
                require(!table.game.isPlayerDead(player.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(player),
                        name + " lives in round 2");
                require(!player.isSpectator()
                                && player.interactionManager.getGameMode() == net.minecraft.world.GameMode.ADVENTURE,
                        name + " plays round 2 in adventure mode: " + player.interactionManager.getGameMode());
                require(player.getCameraEntity() == player && !DemolitionService.holdsCamera(player)
                                && !DemolitionService.watchesOnlyTeam(player),
                        name + " sees round 2 with the own eyes: " + name(player.getCameraEntity()));
                BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
                for (BodyPart part : BodyPart.values()) {
                    int max = operatorMax[part.ordinal()];
                    require(body.baseMaxHealth(part) == max && body.maxHealth(part) == max && body.health(part) == max,
                            name + "'s " + part.id() + " is " + body.health(part) + "/" + body.maxHealth(part)
                                    + " of " + body.baseMaxHealth(part) + " instead of " + max);
                }
                require(body.totalHealth() == body.totalMaxHealth(), name + " is whole: " + body.totalHealth());
                require(count(player, WatheItems.KNIFE) == 1 && count(player, rope) == 0,
                        name + " has the kit of the mode again, once: " + count(player, WatheItems.KNIFE)
                                + " knives, " + count(player, rope) + " ropes");
                require(saved.equals(TeamFightLoadoutComponent.KEY.get(player).loadout()),
                        "the saved loadout is the one the kit came from");
                require(PlayerShopComponent.KEY.get(player).getBalance() == 100 + index,
                        name + " keeps the coins: " + PlayerShopComponent.KEY.get(player).getBalance());
                require(player.getPos().squaredDistanceTo(startedAt.get(player.getUuid())) < EPSILON,
                        name + " stands where the match began, at " + player.getPos());
            }
            require(bodies(table).isEmpty() && items(world).isEmpty() && plantedBombs(world).isEmpty(),
                    "the field is cleared of round 1: " + bodies(table).size() + " bodies, " + items(world).size()
                            + " items");
            int bombs = 0;
            for (ServerPlayerEntity player : players) {
                bombs += count(player, bombItem);
            }
            require(bombs == 1 && holders(table.attackers(), bombItem).size() == 1
                            && holders(table.defenders(), bombItem).isEmpty() && droppedBombs(world).isEmpty(),
                    "one living attacker holds the one bomb of round 2: " + bombs);
            require(table.bomb.attackers() == DemolitionRules.defenders(defending), "the sides are those of round 1");

            // And round 2 is a round like the first: it is played and counted. / 第 2 回合与第一回合一样：照常进行并计分。
            int attacking = table.bomb.attackers();
            table.winRound(attacking);
            table.requireRoundWon(attacking, "round 2 goes to the attackers");
            require(table.bomb.roundNumber() == 2 && table.bomb.score(1) == 1 && table.bomb.score(2) == 1,
                    "one round each after two rounds");
        }
        test.complete();
    }

    /**
     * A round both sides die in is nobody's: it is played, not scored, and the match goes on to the next round. The
     * last death is one nobody caused, as the bomb's blast is.
     * 双方同归于尽的回合不记给任何一方：它算作已进行但不计分，比赛继续进入下一回合。最后一人的死亡不归属任何人，与炸弹爆炸造成的
     * 死亡相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aRoundBothSidesDieInIsPlayedAndScoredForNobody(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            table.pastTruce();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            kill(table, attackers.get(0), defenders.get(0));
            kill(table, defenders.get(0), attackers.get(1));
            kill(table, attackers.get(1), defenders.get(1));
            GameFunctions.killPlayer(defenders.get(1), false, null, KNIFE);
            require(table.game.isPlayerDead(defenders.get(1).getUuid()), "the last one dies by nobody's hand");
            table.tick(1);
            table.requireRoundWon(DemolitionRules.DRAW, "a round nobody survives is nobody's");
            require(table.bomb.score(1) == 0 && table.bomb.score(2) == 0 && table.bomb.roundNumber() == 1,
                    "nothing is scored for round 1");
            table.throughIntermission();
            require(table.bomb.roundNumber() == 2 && table.bomb.score(1) == 0 && table.bomb.score(2) == 0,
                    "round 2 begins at 0:0");
            for (ServerPlayerEntity player : players) {
                require(GameFunctions.isPlayerPlayingAndAlive(player), player.getName().getString() + " lives again");
            }
        }
        test.complete();
    }

    /**
     * The sides switch after {@link DemolitionRules#HALF_ROUNDS} rounds, on a map with a spawn point of the mode's own per team
     * and team 2 attacking first. For the first half every round keeps the sides and brings each team back to its own
     * spawn point; from the round after, the other team attacks, carries the bomb and starts where the attackers
     * start, so the two teams have changed places, and they stay so in the round after that. Every round is played
     * and ended by the mode.
     * {@link DemolitionRules#HALF_ROUNDS} 回合之后换边；地图为每支队伍设有出生点，由第 2 队先攻。上半场每个回合都保持攻守不变，并把
     * 各队送回自己的出生点；从其后的那一回合起，另一队进攻、携带炸弹，并在进攻方的出生点开局，于是两队互换了位置，再下一回合依然
     * 如此。每个回合都由模式自己进行并结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theSidesAndTheSpawnPointsSwitchAfterSixRounds(TestContext test) {
        Item bombItem = SparkDlcItems.demolitionBomb();
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            ServerWorld world = table.world;
            Vec3d[] spawns = {
                    Vec3d.ofBottomCenter(table.anchor.add(0, 0, 5)), Vec3d.ofBottomCenter(table.anchor.add(5, 0, 5))};
            float[] yaws = {90.0F, -90.0F};
            table.demolitionMap.setAttackers(2);
            for (int point = 0; point < spawns.length; point++) {
                table.demolitionMap.addSpawnPoint(new TeamFightMapComponent.SpawnPoint(spawns[point].x, spawns[point].y,
                        spawns[point].z, yaws[point], 0.0F));
            }
            require(TeamFightService.usableSpawnPoints(world, table.demolitionMap.spawnPoints(), DemolitionRules.TEAMS)
                            .size() == DemolitionRules.TEAMS, "both team spawn points are inside the play area");
            // The team fight's own points on the same map, the other way round and elsewhere: this mode never
            // stands anyone on them (owner 2026-12-13).
            // 同一张地图上团队战自己的出生点，顺序相反且位置不同：本模式绝不会把任何人送到那里（所有者 2026-12-13）。
            Vec3d[] teamFightSpawns = {
                    Vec3d.ofBottomCenter(table.anchor.add(6, 0, 1)), Vec3d.ofBottomCenter(table.anchor.add(1, 0, 6))};
            for (Vec3d spawn : teamFightSpawns) {
                table.map.addSpawnPoint(new TeamFightMapComponent.SpawnPoint(spawn.x, spawn.y, spawn.z, 0.0F, 0.0F));
            }
            require(TeamFightService.usableSpawnPoints(world, table.map.spawnPoints(), DemolitionRules.TEAMS)
                            .size() == DemolitionRules.TEAMS, "the team fight's points would be usable too");
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            int first = table.bomb.firstAttackers();
            int second = DemolitionRules.defenders(first);
            require(first == 2 && second == 1 && table.bomb.attackers() == 2, "team 2 attacks first, as the map says");
            // Who is in which team, as dealt: no later round deals anew. / 发牌时谁在哪一队：之后的任何回合都不会重新分队。
            Map<UUID, Integer> dealt = Map.copyOf(table.round.teams());
            require(dealt.size() == players.size(), "everyone is dealt a team: " + dealt);

            // The first half: the same sides, team n at spawn point n, whoever wins.
            // 上半场：攻守不变，第 n 队在第 n 个出生点，无论谁赢。
            for (int number = 1; number <= DemolitionRules.HALF_ROUNDS; number++) {
                require(table.bomb.roundNumber() == number && table.bomb.attackers() == first
                                && table.bomb.defenders() == second && table.bomb.firstAttackers() == first,
                        "team " + first + " attacks in round " + number + ": team " + table.bomb.attackers());
                require(dealt.equals(table.round.teams()), "the teams of round " + number + " are those dealt: "
                        + table.round.teams());
                require(holders(table.team(first), bombItem).size() == 1 && holders(table.team(second), bombItem).isEmpty(),
                        "the bomb of round " + number + " is with team " + first);
                requireTeamAt(table, 1, spawns[0], yaws[0], "round " + number);
                requireTeamAt(table, 2, spawns[1], yaws[1], "round " + number);
                scatter(players);
                int winner = number % 2 == 1 ? 1 : 2;
                table.winRound(winner);
                table.requireRoundWon(winner, "round " + number + " goes to team " + winner);
                table.throughIntermission();
            }
            int switchedRound = DemolitionRules.HALF_ROUNDS + 1;
            require(table.bomb.score(1) == DemolitionRules.HALF_ROUNDS / 2
                            && table.bomb.score(2) == DemolitionRules.HALF_ROUNDS / 2,
                    "the first half ends level: " + table.bomb.score(1) + ":" + table.bomb.score(2));

            // The round after, and the one after that: the other team attacks, from the attackers' spawn point.
            // 其后的那一回合以及再下一回合：另一队进攻，并从进攻方的出生点出发。
            for (int number = switchedRound; number <= switchedRound + 1; number++) {
                require(table.bomb.roundNumber() == number && table.bomb.attackers() == second
                                && table.bomb.defenders() == first && table.bomb.firstAttackers() == first,
                        "team " + second + " attacks in round " + number + ": team " + table.bomb.attackers());
                require(dealt.equals(table.round.teams()) && table.attackers().equals(table.team(second))
                                && table.defenders().equals(table.team(first)),
                        "the teams are the same, the sides are not: " + table.round.teams());
                require(holders(table.team(second), bombItem).size() == 1 && holders(table.team(first), bombItem).isEmpty()
                                && table.round.teamOf(table.carrier()) == second,
                        "the bomb of round " + number + " is with team " + second);
                // The attackers' point is the first attackers' (team 2's), the defenders' is the other one.
                // 进攻方的出生点是最初进攻方（第 2 队）的那个，防守方的是另一个。
                requireTeamAt(table, second, spawns[first - 1], yaws[first - 1], "round " + number);
                requireTeamAt(table, first, spawns[second - 1], yaws[second - 1], "round " + number);
                for (ServerPlayerEntity player : players) {
                    require(GameFunctions.isPlayerPlayingAndAlive(player) && !DemolitionService.mayPlant(player, world,
                            table.site, Direction.UP), "round " + number + " begins with everyone alive, in its truce");
                }
                if (number == switchedRound) {
                    scatter(players);
                    // The new defenders win it, as defenders do: by the attackers' deaths. / 新的防守方以防守方的方式赢下它：进攻方全灭。
                    table.winRound(first);
                    table.requireRoundWon(first, "round " + number + " goes to the defenders, team " + first);
                    table.throughIntermission();
                }
            }
            // And in that round the new attackers plant, the new defenders do not. / 在这一回合里，新的进攻方可以安放，新的防守方不行。
            table.pastTruce();
            require(DemolitionService.mayPlant(table.team(second).get(0), world, table.site, Direction.UP)
                            && !DemolitionService.mayPlant(table.team(first).get(0), world, table.site, Direction.UP)
                            && DemolitionService.mayPickUpBomb(table.team(second).get(0))
                            && !DemolitionService.mayPickUpBomb(table.team(first).get(0)),
                    "after the switch team " + second + " plants and team " + first + " does not");
        }
        test.complete();
    }

    /**
     * A map set up before the split is played as it was without anybody running a command first: the first round of
     * a match takes the old set-up over, the points of the team fight's teams 1 and 2 and the attacking team, as they
     * were read, whatever the team fight's own points became since.
     * 拆分之前设置好的地图，不必先执行任何指令就能照原样进行：比赛的第一回合接过旧设置——团队战第 1、2 队的出生点与进攻队伍，
     * 以读出时的内容为准，无论团队战自己的出生点此后变成了什么。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aMatchOnAMapOfBeforeTheSplitTakesItsOldSetUpOver(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            Vec3d[] spawns = {
                    Vec3d.ofBottomCenter(table.anchor.add(0, 0, 5)), Vec3d.ofBottomCenter(table.anchor.add(5, 0, 5))};
            float[] yaws = {90.0F, -90.0F};
            table.map.readFromNbt(preSplitMap(spawns, yaws, 2), table.lookup);
            // The team fight's own points move after the load. / 加载之后团队战自己的出生点换了位置。
            table.map.clearSpawnPoints();
            for (Vec3d spawn : List.of(Vec3d.ofBottomCenter(table.anchor.add(6, 0, 1)),
                    Vec3d.ofBottomCenter(table.anchor.add(1, 0, 6)))) {
                table.map.addSpawnPoint(new TeamFightMapComponent.SpawnPoint(spawn.x, spawn.y, spawn.z, 0.0F, 0.0F));
            }
            require(table.demolitionMap.spawnPoints().isEmpty() && table.demolitionMap.attackers() == 0,
                    "the mode has no set-up of its own yet");
            table.add(4);
            table.start();
            require(table.bomb.firstAttackers() == 2 && table.bomb.attackers() == 2,
                    "team 2 attacks, as the map said before the split: team " + table.bomb.attackers());
            requireTeamAt(table, 1, spawns[0], yaws[0], "round 1");
            requireTeamAt(table, 2, spawns[1], yaws[1], "round 1");
            require(table.demolitionMap.spawnPoints().size() == DemolitionRules.TEAMS
                            && table.demolitionMap.attackers() == 2 && table.map.takeDemolitionLegacy() == null
                            && table.map.spawnPoints().size() == 2,
                    "the old set-up is the mode's own now and owed no longer: " + table.demolitionMap.spawnPoints());
        }
        test.complete();
    }

    /**
     * A match that was going on when the server changed builds goes on as it was: its next round takes the map's old
     * set-up over and stands the teams on the old points, and the sides stay the match's own (they are saved with
     * the match, not read from the map again).
     * 服务器更换构建时正在进行的比赛照原样继续：它的下一回合接过地图的旧设置，把两队放到原来的出生点上；攻守仍是这场比赛自己的
     * （随比赛保存，不会再从地图读取）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aRunningMatchTakesTheOldSetUpOverAtItsNextRound(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            Vec3d[] spawns = {
                    Vec3d.ofBottomCenter(table.anchor.add(0, 0, 5)), Vec3d.ofBottomCenter(table.anchor.add(5, 0, 5))};
            float[] yaws = {90.0F, -90.0F};
            List<ServerPlayerEntity> players = table.add(4);
            table.start();
            int first = table.bomb.firstAttackers();
            require(first == 1 && table.demolitionMap.spawnPoints().isEmpty(), "team 1 attacks on a map that says nothing");
            scatter(players);
            table.winRound(1);
            table.requireRoundWon(1, "round 1 goes to team 1");
            // In the pause the map's set-up is where a build of before the split saved it; the team fight's own points
            // are gone since.
            // 回合间隙里，地图的设置位于拆分之前的构建保存它的位置；团队战自己的出生点此后已被清空。
            table.map.readFromNbt(preSplitMap(spawns, yaws, 2), table.lookup);
            table.map.clearSpawnPoints();
            table.throughIntermission();
            requireTeamAt(table, 1, spawns[0], yaws[0], "round 2");
            requireTeamAt(table, 2, spawns[1], yaws[1], "round 2");
            require(table.bomb.firstAttackers() == first && table.bomb.attackers() == first,
                    "the sides of a running match are the match's: team " + table.bomb.attackers());
            require(table.demolitionMap.spawnPoints().size() == DemolitionRules.TEAMS
                            && table.demolitionMap.attackers() == 2 && table.map.takeDemolitionLegacy() == null
                            && table.map.spawnPoints().isEmpty(),
                    "the old set-up is the mode's own now and owed no longer: " + table.demolitionMap.spawnPoints());
        }
        test.complete();
    }

    /**
     * {@link DemolitionRules#WIN_ROUNDS} rounds won end the match, and with it the Wathe game, before the last round
     * is reached: the team that defends first wins every round of the first half and, as attackers, the round after
     * the switch. Until then no round ends the game; after it nothing goes on, and the game's end clears the match.
     * 赢下 {@link DemolitionRules#WIN_ROUNDS} 回合即结束比赛，Wathe 游戏也随之结束，不必打到最后一回合：先守的队伍赢下上半场的每个
     * 回合，换边后又以进攻方赢下一回合。在此之前没有任何回合会结束游戏；在此之后不再有任何进展，游戏结束时比赛被清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void sevenRoundsWonEndTheMatchBeforeItsLastRound(TestContext test) {
        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            int champions = table.bomb.defenders();
            int losers = table.bomb.attackers();
            require(DemolitionRules.WIN_ROUNDS < DemolitionRules.TOTAL_ROUNDS, "the match can end early");
            for (int number = 1; number < DemolitionRules.WIN_ROUNDS; number++) {
                require(table.bomb.roundNumber() == number, "round " + number + " is played: " + table.bomb.roundNumber());
                table.winRound(champions);
                table.requireRoundWon(champions, number + " rounds won do not end the match");
                table.throughIntermission();
            }
            require(table.bomb.roundNumber() == DemolitionRules.WIN_ROUNDS
                            && table.bomb.score(champions) == DemolitionRules.WIN_ROUNDS - 1 && table.bomb.score(losers) == 0
                            && table.bomb.attackers() == champions,
                    "one round short of the match, team " + champions + " attacks: " + table.bomb.score(1) + ":"
                            + table.bomb.score(2) + " in round " + table.bomb.roundNumber());

            table.winRound(champions);
            table.requireMatchWon(champions, "the seventh round won wins the match for team " + champions);
            require(table.bomb.roundNumber() == DemolitionRules.WIN_ROUNDS
                            && table.bomb.score(champions) == DemolitionRules.WIN_ROUNDS
                            && table.bomb.score(losers) == 0 && table.bomb.active(),
                    "the match ended in round " + table.bomb.roundNumber() + " of " + DemolitionRules.TOTAL_ROUNDS);
            // Nothing goes on after the match: no pause, no next round. / 比赛结束后不再有任何进展：没有间隔，也没有下一回合。
            table.tick(DemolitionRules.INTERMISSION_TICKS + 5);
            require(table.bomb.roundNumber() == DemolitionRules.WIN_ROUNDS && !table.bomb.intermission()
                            && table.bomb.score(champions) == DemolitionRules.WIN_ROUNDS && table.round.decided()
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "a decided match waits for the end of its game");
            for (ServerPlayerEntity player : table.connected()) {
                require(!DemolitionService.holdsCamera(player) && !DemolitionService.isFrozen(player),
                        "a decided match holds nobody");
            }

            table.finishFinalize();
            table.requireCleared();
        }
        test.complete();
    }

    // ---- the defusal, over real server ticks / 跨越真实服务端刻的拆除 ----

    /**
     * A defusal is {@link DemolitionRules#DEFUSE_TICKS} server ticks of a living defender within reach clicking the
     * planted bomb at least every {@link DemolitionRules#DEFUSE_GAP_TICKS}. The timeline, in which Wathe ticks the
     * mode and this test only clicks (through the entity, as a right click does):
     * <ol>
     *     <li>until {@code NEAR_AT}: an attacker and the defender, who stands out of reach, click for longer than a
     *     defusal takes; nothing happens;</li>
     *     <li>from {@code NEAR_AT}: the defender stands at the bomb and clicks;</li>
     *     <li>from {@code AWAY_AT}: steps out of reach for the time of one click, still clicking: the progress is
     *     lost;</li>
     *     <li>from {@code BACK_AT}: back at the bomb, clicking: a new start;</li>
     *     <li>from {@code LET_GO_AT}: lets go for longer than the gap: the progress is lost;</li>
     *     <li>from {@code AGAIN_AT}: clicks again and defuses at {@code DEFUSED_AT}, not a tick earlier: had either
     *     interruption kept the progress, the bomb would have been defused long before.</li>
     * </ol>
     * 一次拆除是：一名存活且够得着的防守方连续 {@link DemolitionRules#DEFUSE_TICKS} 个服务端刻点击已安放的炸弹，相邻点击间隔不超过
     * {@link DemolitionRules#DEFUSE_GAP_TICKS}。时间线如下，其间由 Wathe 推进模式，本测试只负责点击（经由实体，与右键相同）：
     * <ol>
     *     <li>{@code NEAR_AT} 之前：一名进攻方与站在够不着之处的防守方点击，时长超过一次拆除所需；什么都不会发生；</li>
     *     <li>自 {@code NEAR_AT} 起：防守方站到炸弹旁并点击；</li>
     *     <li>自 {@code AWAY_AT} 起：走到够不着的地方（只有一次点击的时间），继续点击：进度作废；</li>
     *     <li>自 {@code BACK_AT} 起：回到炸弹旁，继续点击：重新开始；</li>
     *     <li>自 {@code LET_GO_AT} 起：松手超过允许的间隔：进度作废；</li>
     *     <li>自 {@code AGAIN_AT} 起：再次点击，并在 {@code DEFUSED_AT} 拆除成功，一刻也不会更早：若任一次中断保留了进度，炸弹早就
     *     被拆除了。</li>
     * </ol>
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = DEFUSE_BATCH, tickLimit = DEFUSED_AT + DEFUSE_SLACK + 40)
    public void aDefenderDefusesByHoldingUseAndAnInterruptionStartsOver(TestContext test) {
        Round table = new Round(test, DemolitionService.MODE_ID);
        table.guard(() -> {
            require(DEFUSED_AT + DEFUSE_SLACK < DemolitionRules.FUSE_TICKS, "the timeline fits into the fuse");
            require(2 * CLICK_EVERY <= DemolitionRules.DEFUSE_GAP_TICKS, "one missed click is no gap");
            table.add(4);
            // The defusal finds its player through the player manager. / 拆除通过玩家管理器查找玩家。
            table.online();
            table.start();
            table.plant();
            ServerPlayerEntity defender = table.defenders().get(0);
            Vec3d far = farFrom(table.bomb.bombPos());
            defender.refreshPositionAndAngles(far.x, far.y, far.z, 0.0F, 0.0F);
        });
        for (int tick = 1; tick <= DEFUSED_AT + DEFUSE_SLACK; tick++) {
            int now = tick;
            table.at(now, () -> defuseStep(test, table, now));
        }
    }

    // One step per test tick, and only one: runnables of the same tick run in no defined order.
    // 每个测试刻只有一个步骤：同一刻的多个任务没有确定的执行顺序。
    private static void defuseStep(TestContext test, Round table, int tick) {
        ServerPlayerEntity attacker = table.attackers().get(0);
        ServerPlayerEntity defender = table.defenders().get(0);

        // A defusal ends the round, not the match: the pause before the next round is what shows it. Wathe's clock
        // runs here, so of the pause only its beginning is asked.
        // 拆除结束的是回合而不是比赛：表现出来的就是下一回合前的间隔。这里 Wathe 的时钟在走，因此只检查间隔已经开始。
        if (table.bomb.intermission() || table.round.decided()) {
            require(tick >= DEFUSED_AT - 2, "the bomb was defused at test tick " + tick + ", " + defusePhase(tick));
            int defending = table.bomb.defenders();
            require(table.bomb.score(defending) == 1 && table.bomb.score(table.bomb.attackers()) == 0
                            && table.bomb.roundNumber() == 1 && table.bomb.intermission(),
                    "the defusal wins the round for the defenders: " + table.bomb.score(1) + ":" + table.bomb.score(2));
            require(table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && !table.round.decided()
                    && table.round.truce(), "the match goes on after one round, in a new truce");
            require(plantedBombs(table.world).isEmpty(), "a defused bomb is taken away");
            require(!table.game.isPlayerDead(attacker.getUuid()) && !table.game.isPlayerDead(defender.getUuid()),
                    "a defusal hurts nobody");
            table.finishFinalize();
            table.requireCleared();
            table.close();
            test.complete();
            return;
        }
        require(tick < DEFUSED_AT + DEFUSE_SLACK, "the bomb is not defused after " + DemolitionRules.DEFUSE_TICKS
                + " ticks of a defender holding use on it");
        require(table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && table.bomb.planted(),
                "the round runs with its bomb planted at test tick " + tick);

        Vec3d bombPos = table.bomb.bombPos();
        if (tick == NEAR_AT || tick == BACK_AT) {
            Vec3d near = bombPos.add(1.5, 0.0, 0.0);
            defender.refreshPositionAndAngles(near.x, near.y, near.z, 0.0F, 0.0F);
        } else if (tick == AWAY_AT) {
            Vec3d far = farFrom(bombPos);
            defender.refreshPositionAndAngles(far.x, far.y, far.z, 0.0F, 0.0F);
        }
        if (tick % CLICK_EVERY != 0) {
            return;
        }
        List<? extends PlantedBombEntity> standing = plantedBombs(table.world);
        require(standing.size() == 1, "one planted bomb stands at test tick " + tick + ": " + standing.size());
        PlantedBombEntity planted = standing.get(0);
        if (tick < NEAR_AT) {
            require(planted.interact(attacker, Hand.MAIN_HAND) == ActionResult.CONSUME, "the bomb takes a click");
        }
        if (tick < LET_GO_AT || tick >= AGAIN_AT) {
            planted.interact(defender, Hand.MAIN_HAND);
        }
    }

    private static String defusePhase(int tick) {
        if (tick <= NEAR_AT + DEFUSE_SLACK) {
            return "by the clicks of an attacker or of a defender out of reach";
        }
        if (tick < NEAR_AT + DemolitionRules.DEFUSE_TICKS - 2) {
            return "after less than a whole defusal";
        }
        if (tick < BACK_AT + DemolitionRules.DEFUSE_TICKS - 2) {
            return "although the defender had stepped out of reach in between";
        }
        return "although the defender had let go in between";
    }

    private static Vec3d farFrom(Vec3d bombPos) {
        return bombPos.add(0.0, DemolitionRules.DEFUSE_REACH + 3.0, 0.0);
    }

    // ---- helpers / 辅助 ----

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static List<ServerPlayerEntity> holders(List<ServerPlayerEntity> players, Item item) {
        List<ServerPlayerEntity> holders = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            if (count(player, item) > 0) {
                holders.add(player);
            }
        }
        return holders;
    }

    private static ServerPlayerEntity other(List<ServerPlayerEntity> players, ServerPlayerEntity player) {
        for (ServerPlayerEntity candidate : players) {
            if (candidate != player) {
                return candidate;
            }
        }
        throw new GameTestException(player.getName().getString() + " has no teammate");
    }

    /** Selects the hotbar slot that holds {@code item}, moving the stack there if need be. / 选中装有 {@code item} 的快捷栏位，必要时把物品堆移过去。 */
    private static ItemStack hold(ServerPlayerEntity player, Item item) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.main.size(); slot++) {
            ItemStack stack = inventory.main.get(slot);
            if (!stack.isOf(item)) {
                continue;
            }
            if (slot < 9) {
                inventory.selectedSlot = slot;
            } else {
                int selected = inventory.selectedSlot;
                inventory.main.set(slot, inventory.main.get(selected));
                inventory.main.set(selected, stack);
            }
            return stack;
        }
        throw new GameTestException(player.getName().getString() + " holds no " + item);
    }

    /** The middle of the top face of the block at {@code pos}. / {@code pos} 处方块顶面的中心。 */
    private static Vec3d topOf(BlockPos pos) {
        return Vec3d.ofCenter(pos).add(0.0, 0.5, 0.0);
    }

    /**
     * Turns the eyes of {@code player} to {@code target}, head included: the view of a living entity, and so its
     * raycast, follows the head's yaw.
     * 让 {@code player} 的视线转向 {@code target}，头部一并转动：生物的视线（以及由此发出的射线检测）取的是头部的偏航角。
     */
    private static void look(ServerPlayerEntity player, Vec3d target) {
        player.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES, target);
    }

    /**
     * Stands {@code player} beside the block at {@code pos}, feet level with its top, looking down at the middle of
     * that face from well within reach: where a planter stands.
     * 让 {@code player} 站在 {@code pos} 处方块旁边，双脚与其顶面齐平，从触及范围之内俯视该面的中心：这正是安放者所站的位置。
     */
    private static void lookAtTop(ServerPlayerEntity player, BlockPos pos) {
        Vec3d top = topOf(pos);
        player.refreshPositionAndAngles(top.x - 1.5, top.y, top.z, 0.0F, 0.0F);
        look(player, top);
    }

    /** A right click of {@code player} with the main hand on the top of the block at {@code pos}. / {@code player} 用主手对 {@code pos} 处方块顶面的一次右键。 */
    private static ActionResult useOnTop(ServerPlayerEntity player, BlockPos pos) {
        return player.getMainHandStack().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
                new BlockHitResult(topOf(pos), Direction.UP, pos, false)));
    }

    /** The bodies lying around the table. / 牌桌周围的尸体。 */
    private static List<PlayerBodyEntity> bodies(Round table) {
        return table.world.getEntitiesByClass(PlayerBodyEntity.class, new Box(table.anchor).expand(32.0),
                body -> !body.isRemoved());
    }

    /** Everything dropped in the world. / 世界中的所有掉落物。 */
    private static List<? extends ItemEntity> items(ServerWorld world) {
        return world.getEntitiesByType(EntityType.ITEM, item -> !item.isRemoved());
    }

    /**
     * Moves everybody a few blocks off, each somewhere else, so that standing at a spawn point again is the next
     * round's doing.
     * 把所有人各自挪开几格，这样再次站在出生点上只能是下一回合所为。
     */
    private static void scatter(List<ServerPlayerEntity> players) {
        for (int index = 0; index < players.size(); index++) {
            ServerPlayerEntity player = players.get(index);
            player.refreshPositionAndAngles(player.getX() + 1.5 + index, player.getY(), player.getZ() - 2.0, 0.0F, 0.0F);
        }
    }

    /**
     * Every member of {@code team} stands at {@code at}, facing {@code yaw}: where a round put them.
     * {@code team} 队的每名成员都站在 {@code at}，朝向 {@code yaw}：即回合开始时把他们放到的位置。
     */
    private static void requireTeamAt(Round table, int team, Vec3d at, float yaw, String description) {
        List<ServerPlayerEntity> members = table.team(team);
        require(!members.isEmpty(), description + ": team " + team + " has members");
        for (ServerPlayerEntity player : members) {
            require(player.getPos().squaredDistanceTo(at) < EPSILON && Math.abs(player.getYaw() - yaw) < 0.001F,
                    description + ": " + player.getName().getString() + " of team " + team + " stands at "
                            + player.getPos() + " facing " + player.getYaw() + " instead of " + at + " facing " + yaw);
        }
    }

    private static String name(@Nullable Entity entity) {
        return entity == null ? "nobody" : entity.getName().getString();
    }

    private static boolean frozen(ServerPlayerEntity player) {
        return DemolitionService.isFrozen(player)
                && Math.abs(player.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED)) < EPSILON
                && Math.abs(player.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH)) < EPSILON;
    }

    private static boolean free(ServerPlayerEntity player) {
        return player.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) > EPSILON
                && player.getAttributeValue(EntityAttributes.GENERIC_JUMP_STRENGTH) > EPSILON;
    }

    private static List<? extends PlantedBombEntity> plantedBombs(ServerWorld world) {
        return world.getEntitiesByType(SparkDlcEntities.plantedBomb(), Entity::isAlive);
    }

    private static List<? extends ItemEntity> droppedBombs(ServerWorld world) {
        return world.getEntitiesByType(EntityType.ITEM,
                item -> item.isAlive() && DemolitionService.isBomb(item.getStack()));
    }

    /**
     * A kill by a living player of the other team after the truce: the one kill no rule of the mode voids.
     * 非交战时间之后由对方队伍的存活玩家造成的击杀：本模式没有任何规则会判它无效。
     */
    private static void kill(Round table, ServerPlayerEntity victim, ServerPlayerEntity killer) {
        GameFunctions.killPlayer(victim, false, killer, KNIFE);
        require(table.game.isPlayerDead(victim.getUuid()),
                killer.getName().getString() + " kills " + victim.getName().getString());
    }

    private static Set<UUID> uuids(List<ServerPlayerEntity> players) {
        Set<UUID> uuids = new LinkedHashSet<>();
        players.forEach(player -> uuids.add(player.getUuid()));
        return uuids;
    }

    private static Set<UUID> winners(GameRoundEndComponent results) {
        Set<UUID> winners = new HashSet<>();
        for (GameRoundEndComponent.RoundEndData data : results.getPlayers()) {
            if (data.isWinner()) {
                winners.add(data.player().getId());
            }
        }
        return winners;
    }

    /** Saves {@code from} and loads the result into {@code into}, which is returned. / 保存 {@code from} 并读入 {@code into}，返回后者。 */
    private static <C extends org.ladysnake.cca.api.v3.component.Component> C reload(
            C from, C into, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound tag = new NbtCompound();
        from.writeToNbt(tag, lookup);
        into.readFromNbt(tag, lookup);
        return into;
    }

    /** A silent command source of the given permission level. / 具有指定权限等级、不输出任何内容的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level) {
        return new ServerCommandSource(CommandOutput.DUMMY, Vec3d.ZERO, Vec2f.ZERO, world, level, "DemolitionGameTest",
                Text.literal("DemolitionGameTest"), world.getServer(), null);
    }

    /** A command source whose feedback is kept, message by message. / 反馈被逐条记录下来的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, List<Text> shown) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                shown.add(message);
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return false;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, level, "DemolitionGameTest",
                Text.literal("DemolitionGameTest"), world.getServer(), null);
    }

    /** The translation key of a message, or its text when it has none. / 消息的翻译键；没有翻译键时为其文本。 */
    private static String key(com.mojang.brigadier.Message message) {
        return message instanceof Text text && text.getContent() instanceof TranslatableTextContent content
                ? content.getKey() : message.getString();
    }

    private static List<String> keys(List<Text> messages) {
        List<String> keys = new ArrayList<>();
        messages.forEach(message -> keys.add(key(message)));
        return keys;
    }

    private static Object[] arguments(Text message) {
        return message.getContent() instanceof TranslatableTextContent content ? content.getArgs() : new Object[0];
    }

    /**
     * What a build before the split saved for a map whose teams 1 and 2 spawn at {@code spawns}, facing {@code yaws},
     * and whose attacking team is {@code attackers}.
     * 拆分之前的构建为一张地图保存的内容：第 1、2 队出生在 {@code spawns}、朝向 {@code yaws}，进攻队伍为 {@code attackers}。
     */
    private static NbtCompound preSplitMap(Vec3d[] spawns, float[] yaws, int attackers) {
        TeamFightMapComponent.SpawnPoint[] points = new TeamFightMapComponent.SpawnPoint[spawns.length];
        for (int index = 0; index < spawns.length; index++) {
            points[index] = new TeamFightMapComponent.SpawnPoint(spawns[index].x, spawns[index].y, spawns[index].z,
                    yaws[index], 0.0F);
        }
        NbtCompound saved = new NbtCompound();
        saved.put("SpawnPoints", preSplitSpawnPoints(points));
        saved.putInt("Teams", 0);
        saved.putInt("Attackers", attackers);
        return saved;
    }

    /**
     * Team spawn points as a build before the split saved them: one compound per point, in team order.
     * 拆分之前的构建保存的团队出生点：每个出生点一个复合标签，按队伍顺序排列。
     */
    private static NbtList preSplitSpawnPoints(TeamFightMapComponent.SpawnPoint... points) {
        NbtList list = new NbtList();
        for (TeamFightMapComponent.SpawnPoint point : points) {
            NbtCompound saved = new NbtCompound();
            saved.putDouble("X", point.x());
            saved.putDouble("Y", point.y());
            saved.putDouble("Z", point.z());
            saved.putFloat("Yaw", point.yaw());
            saved.putFloat("Pitch", point.pitch());
            list.add(saved);
        }
        return list;
    }

    private static int run(CommandDispatcher<ServerCommandSource> dispatcher, ServerCommandSource source,
                           String command) {
        try {
            return dispatcher.execute(command, source);
        } catch (CommandSyntaxException failure) {
            throw new GameTestException("'" + command + "' failed: " + failure.getMessage());
        }
    }

    private static @Nullable CommandSyntaxException failure(CommandDispatcher<ServerCommandSource> dispatcher,
                                                            ServerCommandSource source, String command) {
        try {
            dispatcher.execute(command, source);
            return null;
        } catch (CommandSyntaxException failure) {
            return failure;
        }
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A table on the test world for one round of {@code modeId} (demolition, or the plain team fight for comparison):
     * that mode switched on, an empty role map, time on the clock, a play area around the test, a bomb site block,
     * the team fight's and the mode's own map set-up and the settings at their defaults, and every global the round touches remembered so that
     * {@link #close} puts it back. {@link #close} runs once, also when a later step asks for it again.
     * 测试世界上供 {@code modeId}（爆破模式，或用于对照的普通团队战）进行一局的牌桌：开启该模式、清空身份表、计时器留有时间、游玩区域
     * 围绕测试所在处、放好一个安放点方块、团队战与本模式各自的地图设置及全服设置取默认值，并记住对局会触及的每个全局状态，由 {@link #close} 恢复。
     * {@link #close} 只执行一次，之后的步骤再次调用也无妨。
     */
    private static final class Round implements AutoCloseable {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        final GameMode mode;
        final TeamFightRoundComponent round;
        final DemolitionRoundComponent bomb;
        final TeamFightMapComponent map;
        /** The demolition mode's own set-up of the map. / 爆破模式自己的地图设置。 */
        final DemolitionMapComponent demolitionMap;
        final TeamFightSettingsComponent settings;
        final HealthModeComponent healthMode;
        final GameTimeComponent time;
        final GameRoundEndComponent results;
        final MapVariablesWorldComponent areas;
        final BlockPos anchor;
        /** The bomb site of this table; a planted bomb stands on top of it. / 这张牌桌的安放点；安放后的炸弹立在它上面。 */
        final BlockPos site;
        /**
         * What Wathe's clock shows at the start of every round here: its reset time, as Wathe's own start sets it.
         * 这里每个回合开始时 Wathe 时钟显示的时间：即它的重置时间，与 Wathe 自己的开局所设相同。
         */
        final int roundTime = DemolitionRules.DEFAULT_MINUTES * 60 * 20;
        // The score the match should show, kept by {@link #requireRoundWon} and {@link #requireMatchWon}.
        // 比赛应有的比分，由 {@link #requireRoundWon} 与 {@link #requireMatchWon} 维护。
        private final int[] expectedScore = new int[DemolitionRules.TEAMS];
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previousGame = new NbtCompound();
        private final NbtCompound previousTime = new NbtCompound();
        private final NbtCompound previousResults = new NbtCompound();
        private final NbtCompound previousMap = new NbtCompound();
        private final NbtCompound previousDemolitionMap = new NbtCompound();
        private final NbtCompound previousSettings = new NbtCompound();
        private final NbtCompound previousAreas = new NbtCompound();
        private final boolean previousHealthMode;
        private final List<ServerPlayerEntity> connected = new ArrayList<>();
        private final Map<BlockPos, BlockState> replaced = new LinkedHashMap<>();
        private @Nullable Map<UUID, ServerPlayerEntity> online;
        private boolean initialized;
        private boolean finalized;
        private boolean closed;

        Round(TestContext test, Identifier modeId) {
            this.test = test;
            world = test.getWorld();
            lookup = world.getRegistryManager();
            MinecraftServer server = world.getServer();
            game = GameWorldComponent.KEY.get(world);
            round = TeamFightRoundComponent.KEY.get(world);
            bomb = DemolitionRoundComponent.KEY.get(world);
            map = TeamFightMapComponent.KEY.get(world);
            demolitionMap = DemolitionMapComponent.KEY.get(world);
            settings = TeamFightSettingsComponent.get(server);
            healthMode = HealthModeComponent.KEY.get(server.getScoreboard());
            time = GameTimeComponent.KEY.get(world);
            results = GameRoundEndComponent.KEY.get(world.getScoreboard());
            areas = MapVariablesWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            site = test.getAbsolutePos(new BlockPos(4, 1, 4));
            require(!round.active() && !bomb.active(), "no other round is running");
            mode = WatheGameModes.GAME_MODES.get(modeId);
            require(mode != null, modeId + " is a registered game mode");

            game.writeToNbt(previousGame, lookup);
            time.writeToNbt(previousTime, lookup);
            results.writeToNbt(previousResults, lookup);
            map.writeToNbt(previousMap, lookup);
            demolitionMap.writeToNbt(previousDemolitionMap, lookup);
            settings.writeToNbt(previousSettings, lookup);
            areas.writeToNbt(previousAreas, lookup);
            previousHealthMode = healthMode.isEnabled();

            game.clearRoleMap();
            game.setGameMode(mode);
            require(TeamFightService.isTeamFight(game)
                            && DemolitionService.isDemolition(game) == DemolitionService.MODE_ID.equals(modeId),
                    "the table plays " + modeId);
            // Without time on Wathe's clock the first tick would end the round; without a reset time the second round
            // of a match would start with none.
            // Wathe 计时器上没有时间的话，第一刻就会结束对局；没有重置时间的话，比赛的第二回合一开始就没有时间。
            time.setResetTime(roundTime);
            time.setTime(roundTime);
            map.readFromNbt(new NbtCompound(), lookup);
            demolitionMap.readFromNbt(new NbtCompound(), lookup);
            settings.readFromNbt(new NbtCompound(), lookup);
            // Wathe kills a living player below the play area's floor. / Wathe 会杀死低于游玩区域底部的存活玩家。
            areas.setPlayArea(new Box(anchor).expand(32.0));
            healthMode.setEnabled(true);
            setBlock(site, Blocks.TARGET.getDefaultState());
        }

        /** Sets a block that {@link #close} puts back. / 放置一个方块，{@link #close} 会把它恢复原状。 */
        void setBlock(BlockPos pos, BlockState state) {
            replaced.putIfAbsent(pos.toImmutable(), world.getBlockState(pos));
            world.setBlockState(pos, state);
        }

        /** Fake players standing in the world, all within reach of the site. / 站在世界中的假玩家，全部在安放点的可及范围内。 */
        List<ServerPlayerEntity> add(int count) {
            List<ServerPlayerEntity> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = connected.size();
                ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "demo-" + index));
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(index % 4, 0, index / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        List<ServerPlayerEntity> connected() {
            return List.copyOf(connected);
        }

        /**
         * Puts everyone added so far into the player manager's online lookup (as {@code NooseGameTest} does), where
         * the defusal looks its player up.
         * 把目前已加入的所有人登记到玩家管理器的在线索引（与 {@code NooseGameTest} 相同）；拆除正是在那里查找玩家。
         */
        void online() {
            if (online == null) {
                try {
                    var field = PlayerManager.class.getDeclaredField("playerMap");
                    field.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    Map<UUID, ServerPlayerEntity> lookedUp =
                            (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
                    online = lookedUp;
                } catch (ReflectiveOperationException exception) {
                    throw new AssertionError("no online player map", exception);
                }
            }
            for (ServerPlayerEntity player : connected) {
                online.put(player.getUuid(), player);
            }
        }

        /** The mode's start, through Wathe's entry, for everyone added so far. / 经由 Wathe 的入口为目前已加入的所有人执行模式的开局。 */
        void begin() {
            mode.initializeGame(world, game, List.copyOf(connected));
        }

        /** What Wathe does after the mode's start: the event, then ACTIVE. / Wathe 在模式开局之后所做的：触发事件，然后切换为 ACTIVE。 */
        void finishInitialize() {
            initialized = true;
            GameEvents.ON_FINISH_INITIALIZE.invoker().onFinishInitialize(world, game);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        void start() {
            begin();
            finishInitialize();
        }

        void finishFinalize() {
            finalized = true;
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
        }

        /** Round ticks through Wathe's entry, without the world ticking. / 经由 Wathe 的入口推进对局刻，世界本身不 tick。 */
        void tick(int ticks) {
            for (int i = 0; i < ticks; i++) {
                mode.tickServerGameLoop(world, game);
            }
        }

        /**
         * To the end of the truce and one bomb check further, so that whatever the round does about its bomb after
         * the truce has been done.
         * 推进到非交战时间结束，再多走一个炸弹检查周期：对局在非交战时间之后对炸弹要做的事此时都已做完。
         */
        void pastTruce() {
            tick(Math.max(0, round.truceTicks() - round.ticks()));
            tick(DemolitionRules.BOMB_CHECK_INTERVAL);
            require(round.active() && !round.truce() && undecided()
                    && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, "the truce is over and the round goes on");
        }

        /**
         * Whether the round being played is still to be decided: a decided round is either the pause before the next
         * one or, when it decided the match, the end of the game.
         * 正在进行的回合是否仍未分出胜负：已分出胜负的回合要么进入下一回合前的间隔，要么（决出比赛时）结束整局游戏。
         */
        boolean undecided() {
            return bomb.active() ? !round.decided() && !bomb.intermission() : !round.decided();
        }

        List<ServerPlayerEntity> team(int team) {
            List<ServerPlayerEntity> members = new ArrayList<>();
            for (ServerPlayerEntity player : connected) {
                if (round.teamOf(player) == team) {
                    members.add(player);
                }
            }
            return members;
        }

        List<ServerPlayerEntity> attackers() {
            return team(bomb.attackers());
        }

        List<ServerPlayerEntity> defenders() {
            return team(bomb.defenders());
        }

        /** The one living attacker who holds the bomb. / 持有炸弹的那一名存活进攻方。 */
        ServerPlayerEntity carrier() {
            List<ServerPlayerEntity> carriers = holders(attackers(), SparkDlcItems.demolitionBomb());
            require(carriers.size() == 1 && GameFunctions.isPlayerPlayingAndAlive(carriers.get(0)),
                    "one living attacker holds the bomb: " + carriers.size());
            return carriers.get(0);
        }

        /** Past the truce, the carrier plants the bomb on the site. / 非交战时间过后，由携带者把炸弹安放在安放点上。 */
        void plant() {
            pastTruce();
            ServerPlayerEntity carrier = carrier();
            ItemStack stack = hold(carrier, SparkDlcItems.demolitionBomb());
            require(DemolitionService.plant(carrier, world, site, Direction.UP, stack) && bomb.planted()
                            && plantedBombs(world).size() == 1 && time.getTime() == DemolitionRules.FUSE_TICKS,
                    "the carrier plants the bomb on the site");
        }

        // ---- the match / 比赛 ----

        /**
         * Plays the round out for {@code team}, bomb unplanted: past the truce, a living member of it kills everybody
         * who still lives on the other side, and the next mode tick decides the round. What that decision has to look
         * like is for {@link #requireRoundWon} or {@link #requireMatchWon} to say.
         * 在炸弹未安放的情况下让 {@code team} 队赢下当前回合：非交战时间过后，由该队一名存活成员击杀对方所有仍存活的人，下一个模式刻
         * 即判定该回合。判定结果应当是什么样子，由 {@link #requireRoundWon} 或 {@link #requireMatchWon} 检查。
         */
        void winRound(int team) {
            require(!bomb.intermission() && !bomb.planted() && !round.decided(), "a round is being played, unplanted");
            if (round.truce()) {
                pastTruce();
            }
            ServerPlayerEntity killer = null;
            for (ServerPlayerEntity player : team(team)) {
                if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                    killer = player;
                    break;
                }
            }
            require(killer != null, "somebody of team " + team + " lives to win round " + bomb.roundNumber());
            for (ServerPlayerEntity victim : team(DemolitionRules.defenders(team))) {
                if (!game.isPlayerDead(victim.getUuid())) {
                    kill(this, victim, killer);
                }
            }
            tick(1);
        }

        /**
         * The round just decided went to {@code winner} ({@link DemolitionRules#DRAW}: to nobody) without deciding the
         * match: it is counted, the game goes on, and the pause before the next round has just begun, in a truce of
         * its own with the clock counting it down.
         * 刚分出胜负的回合记给了 {@code winner}（{@link DemolitionRules#DRAW} 表示不记给任何一方），但尚未决出比赛：该回合已计分，
         * 游戏继续进行，下一回合前的间隔刚刚开始，处于自己的非交战时间内，时钟为它倒计时。
         */
        void requireRoundWon(int winner, String description) {
            if (winner >= 1 && winner <= expectedScore.length) {
                expectedScore[winner - 1]++;
            }
            require(bomb.score(1) == expectedScore[0] && bomb.score(2) == expectedScore[1],
                    description + ": the score is " + bomb.score(1) + ":" + bomb.score(2) + " instead of "
                            + expectedScore[0] + ":" + expectedScore[1]);
            require(bomb.active() && bomb.intermission()
                            && bomb.intermissionTicks() == DemolitionRules.INTERMISSION_TICKS,
                    description + ": the pause before the next round has not just begun, " + bomb.intermissionTicks()
                            + " ticks left");
            require(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && round.active() && !round.decided(),
                    description + ": the game does not go on, it is " + game.getGameStatus());
            require(round.truce() && round.ticks() == 0, description + ": the truce is not back, round tick " + round.ticks());
            require(time.getTime() == DemolitionRules.INTERMISSION_TICKS,
                    description + ": the clock does not count the pause down, it shows " + time.getTime());
        }

        /**
         * The pause between two rounds, to its last tick: that tick begins the next round, in its truce, with the
         * clock at the round's time again.
         * 把两回合之间的间隔走到最后一刻：这一刻开始下一回合，处于其非交战时间内，时钟重新回到回合时间。
         */
        void throughIntermission() {
            int number = bomb.roundNumber();
            require(bomb.intermission(), "the match is between two rounds after round " + number);
            tick(bomb.intermissionTicks());
            require(!bomb.intermission() && bomb.roundNumber() == number + 1 && !bomb.planted() && bomb.bombPos() == null,
                    "round " + (number + 1) + " begins when the pause runs out: round " + bomb.roundNumber());
            require(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && round.active() && !round.decided()
                            && round.truce() && round.ticks() == 0 && time.getTime() == roundTime,
                    "round " + (number + 1) + " begins in its truce with the round's time on the clock: round tick "
                            + round.ticks() + ", clock " + time.getTime());
            require(bomb.score(1) == expectedScore[0] && bomb.score(2) == expectedScore[1],
                    "the score is carried into round " + (number + 1) + ": " + bomb.score(1) + ":" + bomb.score(2));
        }

        /**
         * The round just decided went to {@code winner} and decided the match for that team: no pause, the Wathe game
         * stops with that team as its winners.
         * 刚分出胜负的回合记给了 {@code winner}，并为该队决出了比赛：没有间隔，Wathe 游戏以该队为胜者停止。
         */
        void requireMatchWon(int winner, String description) {
            expectedScore[winner - 1]++;
            require(bomb.score(1) == expectedScore[0] && bomb.score(2) == expectedScore[1],
                    description + ": the score is " + bomb.score(1) + ":" + bomb.score(2) + " instead of "
                            + expectedScore[0] + ":" + expectedScore[1]);
            require(!bomb.intermission(), description + ": a decided match has no next round to wait for");
            requireWinners(team(winner), description);
        }

        void requireWinners(List<ServerPlayerEntity> team, String description) {
            require(round.decided() && game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    description + ": the match is not decided");
            require(results.getPlayers().size() == round.teams().size() && winners(results).equals(uuids(team)),
                    description + ": the result names " + winners(results) + " instead of " + uuids(team));
        }

        /** After {@code ON_FINISH_FINALIZE}: no match, nobody frozen, no bomb standing. / {@code ON_FINISH_FINALIZE} 之后：没有比赛，无人被定身，没有立着的炸弹。 */
        void requireCleared() {
            require(!bomb.active() && bomb.attackers() == 0 && bomb.defenders() == 0 && !bomb.planted()
                    && bomb.bombPos() == null, "the demolition round is cleared");
            require(bomb.roundNumber() == 0 && bomb.firstAttackers() == 0 && bomb.score(1) == 0 && bomb.score(2) == 0
                    && !bomb.intermission() && bomb.intermissionTicks() == 0, "the match is cleared with it");
            require(!round.active() && round.teams().isEmpty(), "the teams are cleared");
            require(plantedBombs(world).isEmpty(), "no planted bomb is left standing");
            for (ServerPlayerEntity player : connected) {
                require(!DemolitionService.isFrozen(player), player.getName().getString() + " is not left frozen");
            }
        }

        // ---- steps of a test that runs over several server ticks / 跨多个服务端刻的测试步骤 ----

        /** Runs {@code body}; a failure closes the table before it is thrown on. / 执行 {@code body}；失败时先收拾牌桌再继续抛出。 */
        void guard(Runnable body) {
            try {
                body.run();
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        void at(long tick, Runnable body) {
            test.runAtTick(tick, () -> guard(body));
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            // The round-start listeners of the whole mod ran: let their round-end halves run too. This is also what
            // lets go of frozen players and forgets a running defusal.
            // 整个模组的开局监听器都已运行：让它们的收尾部分也运行。被定身的玩家与进行中的拆除也是在这里被放开、被遗忘的。
            if (initialized && !finalized) {
                try {
                    finishFinalize();
                } catch (RuntimeException failure) {
                    LOGGER.warn("Demolition test clean-up: ON_FINISH_FINALIZE failed", failure);
                }
            }
            round.clear();
            bomb.clear();
            world.getEntitiesByType(SparkDlcEntities.plantedBomb(), entity -> true).forEach(Entity::discard);
            for (ServerPlayerEntity player : connected) {
                if (online != null) {
                    online.remove(player.getUuid(), player);
                }
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(16.0),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
            replaced.forEach(world::setBlockState);
            game.clearRoleMap();
            game.readFromNbt(previousGame, lookup);
            game.sync();
            time.readFromNbt(previousTime, lookup);
            results.readFromNbt(previousResults, lookup);
            map.readFromNbt(previousMap, lookup);
            demolitionMap.readFromNbt(previousDemolitionMap, lookup);
            settings.readFromNbt(previousSettings, lookup);
            areas.readFromNbt(previousAreas, lookup);
            areas.sync();
            healthMode.setEnabled(previousHealthMode);
        }
    }
}
