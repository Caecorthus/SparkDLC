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
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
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

        TeamFightMapComponent map = new TeamFightMapComponent(world);
        require(map.attackers() == 0 && reload(map, new TeamFightMapComponent(world), lookup).attackers() == 0,
                "a map names no attacking team until it is told one");
        map.setAttackers(2);
        require(reload(map, new TeamFightMapComponent(world), lookup).attackers() == 2,
                "the map's attacking team survives a save and load");
        map.setAttackers(-3);
        require(map.attackers() == 0 && DemolitionRules.attackers(map.attackers()) == 1, "never a negative team");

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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAttackersCommandNamesTheMapsAttackingTeam(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        TeamFightMapComponent map = TeamFightMapComponent.KEY.get(world);
        NbtCompound mapBefore = new NbtCompound();
        map.writeToNbt(mapBefore, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            ServerCommandSource admin = source(world, 4);
            ServerCommandSource plain = source(world, 0);
            require(map.attackers() == 0, "a fresh map names no attacking team");

            require(run(dispatcher, admin, "sparkdlc:teamFight attackers 2") == 2 && map.attackers() == 2,
                    "team 2 attacks on this map: " + map.attackers());
            require(run(dispatcher, admin, "sparkdlc:teamFight attackers 1") == 1 && map.attackers() == 1,
                    "team 1 attacks again: " + map.attackers());
            for (String refused : List.of("sparkdlc:teamFight attackers 0", "sparkdlc:teamFight attackers 3",
                    "sparkdlc:teamFight attackers")) {
                require(failure(dispatcher, admin, refused) != null && map.attackers() == 1, "'" + refused + "' is refused");
            }
            CommandSyntaxException denied = failure(dispatcher, plain, "sparkdlc:teamFight attackers 2");
            require(denied != null && denied.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand()
                    && map.attackers() == 1, "a player without the permission does not have the command: " + denied);
        } finally {
            map.readFromNbt(mapBefore, lookup);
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
            table.map.setAttackers(2);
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
            require(table.map.attackers() == 0 && table.bomb.attackers() == 1 && table.bomb.defenders() == 2,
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
            require(!table.round.decided() && !table.bomb.planted(), "the round goes on, the bomb unplanted");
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
            require(table.round.ticks() == DemolitionRules.TRUCE_TICKS && !table.round.truce() && !table.round.decided(),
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
            require(!table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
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
            require(!table.round.decided(), "the round goes on with its bomb planted");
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
            require(!table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "one attacker still lives");
            kill(table, attackers.get(1), defenders.get(0));
            table.tick(1);
            table.requireWinners(defenders, "no attacker alive before the plant: the defenders win");
            int ticksAtEnd = table.round.ticks();
            table.tick(3);
            require(table.round.ticks() == ticksAtEnd, "a decided round no longer ticks");
        }

        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.map.setAttackers(2);
            table.add(4);
            table.start();
            table.pastTruce();
            List<ServerPlayerEntity> attackers = table.attackers();
            List<ServerPlayerEntity> defenders = table.defenders();
            require(table.bomb.attackers() == 2 && attackers.equals(table.team(2)), "team 2 attacks");
            kill(table, defenders.get(0), attackers.get(0));
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            table.requireWinners(attackers, "no defender alive: the attackers win");
        }

        try (Round table = new Round(test, DemolitionService.MODE_ID)) {
            table.add(4);
            table.start();
            table.pastTruce();
            table.tick(5);
            require(!table.round.decided(), "both sides alive with time left: the round goes on");
            table.time.setTime(0);
            table.tick(1);
            table.requireWinners(table.defenders(), "time up before the plant: the defenders win");
            require(plantedBombs(table.world).isEmpty(), "no bomb was planted, none blew up");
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
            require(!table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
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
            table.requireWinners(attackers, "the fuse ran out: the attackers win, dead as they are");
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
            require(!table.round.decided(), "one defender can still defuse");
            kill(table, defenders.get(1), attackers.get(1));
            table.tick(1);
            table.requireWinners(attackers, "no defender alive after the plant: the attackers win");
            require(plantedBombs(table.world).size() == 1 && table.time.getTime() == DemolitionRules.FUSE_TICKS,
                    "the bomb did not have to blow up for that");

            // What Wathe fires once it has finalized the round: the bomb left standing goes with it.
            // Wathe 完成对局收尾后触发的事件：仍立着的炸弹随之消失。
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
            require(!table.round.decided() && !DemolitionService.watchesOnlyTeam(fallen)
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
            require(!table.round.decided() && table.bomb.planted(), "the round goes on for its planted bomb");
            for (ServerPlayerEntity attacker : attackers) {
                require(attacker.getCameraEntity() == attacker && !DemolitionService.holdsCamera(attacker),
                        attacker.getName().getString() + " is free with nobody of the team left to watch: "
                                + name(attacker.getCameraEntity()));
                require(DemolitionService.watchesOnlyTeam(attacker), "the fallen still see nobody but their team");
            }
            table.tick(3);
            require(fallen.getCameraEntity() == fallen && !DemolitionService.holdsCamera(fallen) && !table.round.decided(),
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
            require(!table.round.decided(), "one of each side lives");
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
            table.requireWinners(defenders, "time up before the plant: the defenders win");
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

        if (table.round.decided()) {
            require(tick >= DEFUSED_AT - 2, "the bomb was defused at test tick " + tick + ", " + defusePhase(tick));
            table.requireWinners(table.defenders(), "the defusal wins the round for the defenders");
            require(plantedBombs(table.world).isEmpty(), "a defused bomb is taken away");
            require(table.time.hasTime(), "the fuse had not run out");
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
     * the team fight's map and settings at their defaults, and every global the round touches remembered so that
     * {@link #close} puts it back. {@link #close} runs once, also when a later step asks for it again.
     * 测试世界上供 {@code modeId}（爆破模式，或用于对照的普通团队战）进行一局的牌桌：开启该模式、清空身份表、计时器留有时间、游玩区域
     * 围绕测试所在处、放好一个安放点方块、团队战的地图与设置取默认值，并记住对局会触及的每个全局状态，由 {@link #close} 恢复。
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
        final TeamFightSettingsComponent settings;
        final HealthModeComponent healthMode;
        final GameTimeComponent time;
        final GameRoundEndComponent results;
        final MapVariablesWorldComponent areas;
        final BlockPos anchor;
        /** The bomb site of this table; a planted bomb stands on top of it. / 这张牌桌的安放点；安放后的炸弹立在它上面。 */
        final BlockPos site;
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previousGame = new NbtCompound();
        private final NbtCompound previousTime = new NbtCompound();
        private final NbtCompound previousResults = new NbtCompound();
        private final NbtCompound previousMap = new NbtCompound();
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
            settings.writeToNbt(previousSettings, lookup);
            areas.writeToNbt(previousAreas, lookup);
            previousHealthMode = healthMode.isEnabled();

            game.clearRoleMap();
            game.setGameMode(mode);
            require(TeamFightService.isTeamFight(game)
                            && DemolitionService.isDemolition(game) == DemolitionService.MODE_ID.equals(modeId),
                    "the table plays " + modeId);
            // Without time on Wathe's clock the first tick would end the round. / Wathe 计时器上没有时间的话，第一刻就会结束对局。
            time.setTime(DemolitionRules.DEFAULT_MINUTES * 60 * 20);
            map.readFromNbt(new NbtCompound(), lookup);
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
            require(round.active() && !round.truce() && !round.decided()
                    && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, "the truce is over and the round goes on");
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

        void requireWinners(List<ServerPlayerEntity> team, String description) {
            require(round.decided() && game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    description + ": the round is not decided");
            require(results.getPlayers().size() == round.teams().size() && winners(results).equals(uuids(team)),
                    description + ": the round result names " + winners(results) + " instead of " + uuids(team));
        }

        /** After {@code ON_FINISH_FINALIZE}: no round, nobody frozen, no bomb standing. / {@code ON_FINISH_FINALIZE} 之后：没有对局，无人被定身，没有立着的炸弹。 */
        void requireCleared() {
            require(!bomb.active() && bomb.attackers() == 0 && bomb.defenders() == 0 && !bomb.planted()
                    && bomb.bombPos() == null, "the demolition round is cleared");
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
            settings.readFromNbt(previousSettings, lookup);
            areas.readFromNbt(previousAreas, lookup);
            areas.sync();
            healthMode.setEnabled(previousHealthMode);
        }
    }
}
