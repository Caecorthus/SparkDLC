package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Rain-Prayer Village mode ({@code sparkdlc:rain_village}): its pure rules, its role, the administrator command,
 * the saved and synced forms of its components, and rounds played by fake players. The class sits in the feature's
 * package so it reaches the package-private members (one runtime package under Knot).
 * <p>
 * As in {@code TeamFightGameTest}, a round is not started through {@code GameFunctions.startGame} /
 * {@code initializeGame}: Wathe's base start queues a map reset, changes game rules and the difficulty and removes
 * whoever is not in the ready area, which a shared game-test world cannot take. The round tests walk Wathe's own
 * order by hand (the mode's {@code initializeGame}, then {@code ON_FINISH_INITIALIZE}, then ACTIVE, the mode's
 * {@code tickServerGameLoop} per tick, and {@code ON_FINISH_FINALIZE} after the stop), all within one server tick, in
 * a batch of their own, and put every global back. The fake players stand inside the test structure.
 * <p>
 * 祈雨村模式（{@code sparkdlc:rain_village}）的测试：纯规则、它的身份、管理员命令、各组件的存档与同步形式，以及由假玩家进行的对局。
 * 本类放在功能所在的包中，以便访问包内可见的成员（Knot 下属于同一运行时包）。
 * <p>
 * 与 {@code TeamFightGameTest} 一样，对局不经 {@code GameFunctions.startGame} / {@code initializeGame} 启动：Wathe 的基础开局会
 * 排队重置地图、修改游戏规则与难度，并移走不在准备区内的玩家，共享的游戏测试世界承受不了这些。对局测试按 Wathe 自己的顺序手动走
 * 一遍（模式的 {@code initializeGame}、{@code ON_FINISH_INITIALIZE}、切换为 ACTIVE、每刻调用模式的 {@code tickServerGameLoop}、
 * 停止后的 {@code ON_FINISH_FINALIZE}），全部在同一个服务端刻内完成，放在单独的批次里，并恢复所有全局状态。假玩家站在测试结构之内。
 */
public final class RainVillageGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    // The round tests fire Wathe's round events on the shared world: no other test may be mid-flight then.
    // 对局测试会在共享世界上触发 Wathe 的对局事件：此时不能有其他测试正在进行。
    private static final String ROUND_BATCH = "rain_village_round";

    private static final Identifier KNIFE = GameConstants.DeathReasons.KNIFE;

    // ---- pure rules / 纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSoulCountFollowsTheMapAndThePlayers(TestContext test) {
        require(RainVillageRules.DEFAULT_MINUTES == 10 && RainVillageRules.MIN_PLAYERS == 2,
                "ten minutes and two players by default");
        int[][] byDefault = {{2, 1}, {3, 1}, {4, 1}, {7, 1}, {8, 2}, {11, 2}, {12, 3}, {16, 4}};
        for (int[] row : byDefault) {
            require(RainVillageRules.defaultSoulCount(row[0]) == row[1]
                            && RainVillageRules.soulCount(row[0], RainVillageRules.AUTO_SOULS) == row[1],
                    "an unset map gives " + row[0] + " players " + RainVillageRules.soulCount(row[0], 0) + " souls");
        }
        require(RainVillageRules.soulCount(8, 3) == 3 && RainVillageRules.soulCount(8, 1) == 1,
                "a configured count is taken as it is");
        require(RainVillageRules.soulCount(8, 7) == 7 && RainVillageRules.soulCount(8, 8) == 7
                        && RainVillageRules.soulCount(4, 100) == 3 && RainVillageRules.soulCount(2, 5) == 1,
                "a configured count always leaves one Operator");
        require(RainVillageRules.soulCount(8, -4) == 2, "a count below one is no setting");
        require(RainVillageRules.soulCount(1, 0) == 1 && RainVillageRules.soulCount(1, 3) == 1
                && RainVillageRules.soulCount(0, 3) == 0, "one player is the one soul; no players, no souls");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSideWithNobodyAliveLosesAndTheClockOnlyDraws(TestContext test) {
        require(RainVillageRules.result(3, 1, false) == RainVillageRules.Result.UNDECIDED
                && !RainVillageRules.Result.UNDECIDED.decided() && RainVillageRules.Result.UNDECIDED.winner() == null,
                "both sides alive with time left: undecided");
        require(RainVillageRules.result(3, 0, false) == RainVillageRules.Result.OPERATORS_WIN
                        && RainVillageRules.result(1, 0, true) == RainVillageRules.Result.OPERATORS_WIN
                        && RainVillageRules.Result.OPERATORS_WIN.winner() == RainVillageSide.OPERATORS,
                "no soul alive: the Operators win, whatever the clock says");
        require(RainVillageRules.result(0, 2, false) == RainVillageRules.Result.VENGEFUL_SOULS_WIN
                        && RainVillageRules.result(0, 1, true) == RainVillageRules.Result.VENGEFUL_SOULS_WIN
                        && RainVillageRules.Result.VENGEFUL_SOULS_WIN.winner() == RainVillageSide.VENGEFUL_SOULS,
                "no Operator alive: the Vengeful Souls win, whatever the clock says");
        require(RainVillageRules.result(0, 0, false) == RainVillageRules.Result.DRAW
                        && RainVillageRules.result(0, 0, true) == RainVillageRules.Result.DRAW,
                "nobody alive is a draw");
        require(RainVillageRules.result(5, 1, true) == RainVillageRules.Result.DRAW
                        && RainVillageRules.Result.DRAW.decided() && RainVillageRules.Result.DRAW.winner() == null,
                "both sides alive when the time is up: a draw, however many are left");

        require(RainVillageSide.OPERATORS.opposite() == RainVillageSide.VENGEFUL_SOULS
                && RainVillageSide.VENGEFUL_SOULS.opposite() == RainVillageSide.OPERATORS, "two sides, each other's");
        for (RainVillageSide side : RainVillageSide.values()) {
            require(RainVillageSide.byId(side.id()) == side && RainVillageSide.byOrdinal(side.ordinal()) == side,
                    side + " is found by its saved name and its synced number");
        }
        require(RainVillageSide.byId("") == null && RainVillageSide.byId(null) == null
                && RainVillageSide.byOrdinal(-1) == null && RainVillageSide.byOrdinal(2) == null,
                "anything else is no side");
        require("operators".equals(RainVillageSide.OPERATORS.id())
                && "vengeful_souls".equals(RainVillageSide.VENGEFUL_SOULS.id()), "the saved names are pinned");
        test.complete();
    }

    // ---- registration / 注册 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theModeAndItsRoleAreRegistered(TestContext test) {
        ServerWorld world = test.getWorld();
        GameMode mode = WatheGameModes.GAME_MODES.get(RainVillageService.MODE_ID);
        require("sparkdlc:rain_village".equals(RainVillageService.MODE_ID.toString())
                && mode instanceof RainVillageGameMode && mode.identifier.equals(RainVillageService.MODE_ID)
                && mode.defaultStartTime == 10 && mode.minPlayerCount == 2,
                "the mode is sparkdlc:rain_village, ten minutes, two players");

        Role spirit = VengefulSpiritRole.ROLE;
        require("sparkdlc:vengeful_spirit".equals(spirit.identifier().toString())
                        && SparkDlcRoles.vengefulSpirit() == spirit,
                "the role id is sparkdlc:vengeful_spirit");
        require(WatheRoles.ROLES.contains(spirit) && WatheRoles.SPECIAL_ROLES.contains(spirit),
                "a registered special role");
        require(!spirit.isInnocent() && !spirit.canUseKiller() && spirit.getMoodType() == Role.MoodType.NONE
                        && spirit.getMaxSprintTime() == -1 && spirit.canSeeTime(),
                "neither innocent nor killer, no mood, unlimited sprint, sees the time");
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (int players : new int[]{2, 12, 64}) {
            require(!spirit.shouldAppear(new RoleSelectionContext(world, game, List.of(), players, 2, 1, 1)),
                    "never drawn, also not with " + players + " players");
        }
        // Registered right after the Operator. / 紧接干员之后注册。
        require(WatheRoles.ROLES.indexOf(spirit) == WatheRoles.ROLES.indexOf(OperatorRole.ROLE) + 1,
                "registered right after the Operator");
        require(spirit.color() == RainVillageSide.VENGEFUL_SOULS.color()
                        && OperatorRole.ROLE.color() == RainVillageSide.OPERATORS.color(),
                "each side has the colour of its own role");
        test.complete();
    }

    // ---- saved and synced forms / 存档与同步形式 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMapSettingAndTheRoundSurviveASaveAndLoad(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();

        RainVillageMapComponent map = new RainVillageMapComponent(world);
        NbtCompound unset = new NbtCompound();
        map.writeToNbt(unset, lookup);
        require(map.souls() == RainVillageRules.AUTO_SOULS && unset.isEmpty(), "an unset map saves nothing: " + unset);
        map.setSouls(3);
        RainVillageMapComponent loadedMap = reload(map, new RainVillageMapComponent(world), lookup);
        require(loadedMap.souls() == 3, "the soul count is saved");
        map.setSouls(-2);
        require(map.souls() == RainVillageRules.AUTO_SOULS, "a count below one clears the setting");

        // A component of its own, not the world's: nothing is synced to anybody and no round is touched. Its own
        // save and sync forms are what is read here.
        // 使用独立的组件而非世界上的那个：不会向任何人同步，也不触及任何对局。这里读取的是它自己的存档与同步形式。
        UUID operator = UUID.randomUUID();
        UUID ghost = UUID.randomUUID();
        UUID spirit = UUID.randomUUID();
        Map<UUID, RainVillageSide> sides = new LinkedHashMap<>();
        sides.put(ghost, RainVillageSide.VENGEFUL_SOULS);
        sides.put(spirit, RainVillageSide.VENGEFUL_SOULS);
        sides.put(operator, RainVillageSide.OPERATORS);
        NbtCompound saved = new NbtCompound();
        saved.putBoolean("Decided", true);
        net.minecraft.nbt.NbtList members = new net.minecraft.nbt.NbtList();
        sides.forEach((id, side) -> {
            NbtCompound member = new NbtCompound();
            member.putUuid("Id", id);
            member.putString("Side", side.id());
            members.add(member);
        });
        // A member whose side no longer exists is left out. / 阵营已不存在的成员会被略去。
        NbtCompound stale = new NbtCompound();
        stale.putUuid("Id", UUID.randomUUID());
        stale.putString("Side", "villagers");
        members.add(stale);
        saved.put("Members", members);

        RainVillageRoundComponent round = new RainVillageRoundComponent(world);
        require(!round.active() && round.sides().isEmpty() && !round.decided(), "a new world has no round");
        NbtCompound empty = new NbtCompound();
        round.writeToNbt(empty, lookup);
        require(empty.isEmpty(), "nothing is saved outside a round: " + empty);
        round.readFromNbt(saved, lookup);
        require(round.active() && round.decided() && round.sides().equals(sides),
                "the saved round comes back with its sides: " + round.sides());
        require(round.sideOf(operator) == RainVillageSide.OPERATORS
                        && round.sideOf(ghost) == RainVillageSide.VENGEFUL_SOULS
                        && round.sideOf(UUID.randomUUID()) == null,
                "each member has its side, a stranger none");
        RainVillageRoundComponent again = reload(round, new RainVillageRoundComponent(world), lookup);
        require(again.active() && again.decided() && again.sides().equals(sides) && !again.healthModeForced(),
                "and is written as it was read");

        // The switch it owes is saved with the round, and on its own once the round is gone: the debt lasts until the
        // switch is given back. / 它欠下的开关随对局存盘，对局不在之后也单独保存：这笔账一直记到开关归还为止。
        round.setHealthModeForced(true);
        again = reload(round, new RainVillageRoundComponent(world), lookup);
        require(again.active() && again.healthModeForced(), "a round that turned the switch on comes back owing it");
        RainVillageRoundComponent over = new RainVillageRoundComponent(world);
        over.setHealthModeForced(true);
        NbtCompound owed = new NbtCompound();
        over.writeToNbt(owed, lookup);
        require(owed.getSize() == 1 && owed.getBoolean("HealthModeForced"), "the debt alone is saved: " + owed);
        again = reload(over, new RainVillageRoundComponent(world), lookup);
        require(!again.active() && again.healthModeForced(), "and read back without a round");
        round.setHealthModeForced(false);

        // The sync packet carries the sides, not the server's own "decided". / 同步数据包携带阵营，不含仅服务端的“已分胜负”。
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        round.writeSyncPacket(buf, null);
        RainVillageRoundComponent client = new RainVillageRoundComponent(world);
        client.applySyncPacket(buf);
        require(buf.readableBytes() == 0 && client.active() && client.sides().equals(sides) && !client.decided(),
                "a client receives the sides: " + client.sides());
        buf.release();
        require(new RainVillageRoundComponent(world).sides().isEmpty(), "a round is its own component's");
        test.complete();
    }

    // ---- the administrator command / 管理员命令 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAdministratorCommandSetsAndClearsTheSoulCount(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        RainVillageMapComponent map = RainVillageMapComponent.KEY.get(world);
        NbtCompound before = new NbtCompound();
        map.writeToNbt(before, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            List<String> answers = new ArrayList<>();
            ServerCommandSource admin = source(world, 4, answers);
            ServerCommandSource plain = source(world, 0, new ArrayList<>());

            require(run(dispatcher, admin, "sparkdlc rainVillage") == 1 && answers.size() == 1
                            && answers.getFirst().contains(String.valueOf(RainVillageRules.SOUL_DIVISOR)),
                    "without a setting the command names the default: " + answers);
            require(run(dispatcher, admin, "sparkdlc rainVillage souls 3") == 3 && map.souls() == 3,
                    "souls <count> sets the map's soul count");
            answers.clear();
            require(run(dispatcher, admin, "sparkdlc rainVillage") == 1 && answers.size() == 1
                    && answers.getFirst().contains("3"), "the command then names the count: " + answers);
            require(refused(dispatcher, admin, "sparkdlc rainVillage souls 0") && map.souls() == 3
                            && refused(dispatcher, admin, "sparkdlc rainVillage souls -1") && map.souls() == 3
                            && refused(dispatcher, admin, "sparkdlc rainVillage souls") && map.souls() == 3,
                    "a count below one, or none at all, is refused");
            require(run(dispatcher, admin, "sparkdlc rainVillage souls auto") == 1
                            && map.souls() == RainVillageRules.AUTO_SOULS,
                    "souls auto clears the setting");

            map.setSouls(2);
            require(refused(dispatcher, plain, "sparkdlc rainVillage")
                            && refused(dispatcher, plain, "sparkdlc rainVillage souls 5")
                            && refused(dispatcher, plain, "sparkdlc rainVillage souls auto") && map.souls() == 2,
                    "a player without the admin node can use none of it");
            // A new command: neither a colon root nor a former mod's root stands for it.
            // 这是一条新命令：既没有冒号根节点，也没有旧模组的根节点代表它。
            require(dispatcher.getRoot().getChild("sparkdlc:rainVillage") == null
                            && dispatcher.getRoot().getChild("rainVillage") == null,
                    "the command has no old spelling");
        } finally {
            map.readFromNbt(before, lookup);
        }
        test.complete();
    }

    // ---- rounds / 对局 ----

    /**
     * A configured soul count, the sides and roles it deals, body health for the members while the server-wide
     * switch stays off, friendly fire off, the instinct outline of the own side, and the end for the side that
     * survives.
     * 设定的怨魂数、据此分配的阵营与身份、全服开关保持关闭时成员的部位血量、关闭友伤、己方阵营的本能轮廓，以及存活一方的获胜结局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aRoundDealsSidesAndRolesAndEndsForTheSurvivingSide(TestContext test) {
        try (Round table = new Round(test)) {
            table.map.setSouls(2);
            table.settings.setPartMax(BodyPart.CHEST, 150);
            int[] operatorMax = TeamFightRules.defaultPartMax();
            operatorMax[BodyPart.CHEST.ordinal()] = 150;
            List<ServerPlayerEntity> players = table.add(6);
            ServerPlayerEntity outsider = FakePlayer.get(table.world, new GameProfile(UUID.randomUUID(), "rv-outsider"));
            for (ServerPlayerEntity player : players) {
                require(!BodyPoolCoverage.healthModeFor(player), "before the round nobody is on the body-health pool");
            }

            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            require(table.round.active() && !table.round.decided(), "the round runs");
            require(table.round.sides().keySet().equals(uuids(players)), "every player is in a side, nobody else");
            List<ServerPlayerEntity> operators = table.side(RainVillageSide.OPERATORS);
            List<ServerPlayerEntity> souls = table.side(RainVillageSide.VENGEFUL_SOULS);
            require(souls.size() == 2 && operators.size() == 4,
                    "six players with two configured souls: " + table.round.sides());
            require(!TeamFightRoundComponent.KEY.get(table.world).active(), "the mode is no team fight round");
            require(table.healthMode.isEnabled() && table.round.healthModeForced(),
                    "the round turns the server-wide body-health switch on and remembers that it did");

            List<ServerPlayerEntity> ghosts = table.withRole(SparkDlcRoles.sackGhost());
            List<ServerPlayerEntity> spirits = table.withRole(VengefulSpiritRole.ROLE);
            require(ghosts.size() == 1 && spirits.size() == 1 && souls.containsAll(ghosts)
                            && souls.containsAll(spirits),
                    "exactly one soul is the Sack Ghost, every other soul a Vengeful Spirit");
            require(SackGhostRules.isSackGhost(table.game.getRole(ghosts.getFirst())), "the Sack Ghost is the real one");
            for (ServerPlayerEntity player : players) {
                String name = player.getName().getString();
                boolean operator = operators.contains(player);
                require((table.game.getRole(player) == OperatorRole.ROLE) == operator,
                        name + " is an Operator exactly on the Operators' side");
                BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
                for (BodyPart part : BodyPart.values()) {
                    int max = operator ? operatorMax[part.ordinal()] : part.maxHealth();
                    require(body.baseMaxHealth(part) == max && body.maxHealth(part) == max && body.health(part) == max,
                            name + "'s " + part.id() + " is " + body.health(part) + "/" + body.maxHealth(part)
                                    + " of " + body.baseMaxHealth(part) + " instead of " + max);
                }
                require(BodyPoolCoverage.extraCovered(player) && BodyPoolCoverage.healthModeFor(player)
                                && BodyPoolCoverage.covers(player),
                        name + " is on the body-health pool");
            }
            require(!BodyPoolCoverage.extraCovered(outsider), "the mode's own rule covers nobody outside the round");

            // Friendly fire is off from the first tick; there is no truce. / 自第一刻起关闭友伤；没有非交战时间。
            for (ServerPlayerEntity actor : players) {
                for (ServerPlayerEntity target : players) {
                    boolean expected = actor == target || !table.round.sameSide(actor, target);
                    require(SparkFactionApi.allowsPlayerAction(actor, target, KNIFE) == expected,
                            actor.getName().getString() + " on " + target.getName().getString() + " should be "
                                    + (expected ? "allowed" : "refused"));
                }
            }
            require(SparkFactionApi.allowsPlayerAction(outsider, operators.getFirst(), KNIFE)
                            && SparkFactionApi.allowsPlayerAction(souls.getFirst(), outsider, KNIFE),
                    "the rule binds only the round's players");

            // Instinct: the own side in the side's colour, above the team fight's skip for an Operator viewer.
            // 本能：己方阵营以阵营颜色显示，优先级高于团队战对干员观察者的“跳过”。
            ServerPlayerEntity operator = operators.get(0);
            ServerPlayerEntity mate = operators.get(1);
            ServerPlayerEntity ghost = ghosts.getFirst();
            ServerPlayerEntity spirit = spirits.getFirst();
            FactionInstinctPolicy.InstinctResult sees = FactionInstinctRules.policyResultOrNull(operator, mate,
                    table.game);
            require(sees != null && !sees.skip() && sees.color() == RainVillageSide.OPERATORS.color()
                            && sees.requiresKeybind() && sees.priority() == RainVillageRules.INSTINCT_PRIORITY
                            && sees.priority() > TeamFightRules.INSTINCT_PRIORITY,
                    "an Operator sees a living Operator in the side's colour: " + sees);
            FactionInstinctPolicy.InstinctResult enemy = FactionInstinctRules.policyResultOrNull(operator, spirit,
                    table.game);
            require(enemy != null && enemy.skip() && enemy.priority() == TeamFightRules.INSTINCT_PRIORITY,
                    "an Operator's instinct shows no soul: " + enemy);
            FactionInstinctPolicy.InstinctResult soulSees = FactionInstinctRules.policyResultOrNull(spirit, ghost,
                    table.game);
            require(soulSees != null && !soulSees.skip() && soulSees.color() == RainVillageSide.VENGEFUL_SOULS.color()
                            && soulSees.requiresKeybind() && soulSees.priority() == RainVillageRules.INSTINCT_PRIORITY,
                    "a Vengeful Spirit sees the Sack Ghost in the side's colour: " + soulSees);
            FactionInstinctPolicy.InstinctResult ghostSees = FactionInstinctRules.policyResultOrNull(ghost, spirit,
                    table.game);
            require(ghostSees != null && ghostSees.color() == RainVillageSide.VENGEFUL_SOULS.color()
                            && ghostSees.priority() == RainVillageRules.INSTINCT_PRIORITY,
                    "the Sack Ghost sees a Vengeful Spirit in the side's colour: " + ghostSees);
            FactionInstinctPolicy.InstinctResult across = FactionInstinctRules.policyResultOrNull(spirit, operator,
                    table.game);
            require(across == null || across.priority() != RainVillageRules.INSTINCT_PRIORITY,
                    "the mode says nothing about the other side: " + across);
            FactionInstinctPolicy.InstinctResult self = FactionInstinctRules.policyResultOrNull(spirit, spirit,
                    table.game);
            require(self == null || self.priority() != RainVillageRules.INSTINCT_PRIORITY,
                    "the mode says nothing about the viewer: " + self);

            table.tick(5);
            require(!table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "both sides have a living member");

            // A kill inside a side is voided; one across the sides kills. / 阵营内的击杀无效；跨阵营的击杀生效。
            GameFunctions.killPlayer(mate, false, operator, KNIFE);
            GameFunctions.killPlayer(spirit, false, ghost, KNIFE);
            require(!table.game.isPlayerDead(mate.getUuid()) && !table.game.isPlayerDead(spirit.getUuid()),
                    "friendly fire is off: a kill inside a side is voided");
            GameFunctions.killPlayer(spirit, false, operator, KNIFE);
            require(table.game.isPlayerDead(spirit.getUuid()), "an Operator's kill of a soul kills");
            table.tick(1);
            require(!table.round.decided(), "one soul is still alive");

            // The Sack Ghost's own death-savers are its role's business; this test only needs it dead.
            // 布袋鬼自身的免死手段是其身份自己的事；本测试只需要它死亡。
            GameFunctions.killPlayer(ghost, false, operator, GameConstants.DeathReasons.GENERIC, true);
            require(table.game.isPlayerDead(ghost.getUuid()), "the Sack Ghost is dead");
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "with no soul alive the round is decided and Wathe is told to stop");
            require(table.results.getPlayers().size() == 6 && winners(table.results).equals(uuids(operators)),
                    "the round result names the Operators as the winners: " + winners(table.results));
            table.tick(3);
            require(table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING, "a decided round stays decided");

            // What Wathe fires once it has finalized the round. / Wathe 完成对局收尾后触发的事件。
            table.finishFinalize();
            require(!table.round.active() && table.round.sides().isEmpty() && !table.round.decided(),
                    "the round component is cleared");
            require(!table.healthMode.isEnabled() && !table.round.healthModeForced(),
                    "the round gives the server-wide switch back: off again, as the server had it");
            for (ServerPlayerEntity player : players) {
                require(!BodyPoolCoverage.extraCovered(player) && !BodyPoolCoverage.healthModeFor(player),
                        player.getName().getString() + " is off the body-health pool after the round");
            }
            require(SparkFactionApi.allowsPlayerAction(operator, mate, KNIFE), "former Operators are no side any more");
            require(FactionInstinctRules.policyResultOrNull(spirit, ghost, table.game) == null
                            || FactionInstinctRules.policyResultOrNull(spirit, ghost, table.game).priority()
                            != RainVillageRules.INSTINCT_PRIORITY,
                    "the side outline ends with the round");
            // Wathe resets every player when it finalizes; that ends the Operator's maxima.
            // Wathe 收尾时会重置每名玩家；干员的上限随之结束。
            ResetPlayer.EVENT.invoker().onReset(operator);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(operator);
            for (BodyPart part : BodyPart.values()) {
                require(body.baseMaxHealth(part) == part.maxHealth() && body.health(part) == part.maxHealth(),
                        "a reset gives " + part.id() + " its own maximum back");
            }
        }
        test.complete();
    }

    /**
     * The default soul count, the kits at {@code ON_FINISH_INITIALIZE} (fired for real, so every round-start listener
     * of the mod runs on a round of Operators, a Sack Ghost and Vengeful Spirits), the win of the Vengeful Souls, and
     * a draw when the time runs out.
     * 默认的怨魂数、{@code ON_FINISH_INITIALIZE} 时的装备（真实触发该事件，因此模组的每个开局监听器都会在由干员、布袋鬼与怨灵组成的
     * 对局上运行）、怨魂的获胜，以及时间耗尽时的平局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theDefaultCountKitsAndTheSoulsWin(TestContext test) {
        try (Round table = new Round(test)) {
            List<ServerPlayerEntity> players = table.add(8);
            table.begin();

            List<ServerPlayerEntity> operators = table.side(RainVillageSide.OPERATORS);
            List<ServerPlayerEntity> souls = table.side(RainVillageSide.VENGEFUL_SOULS);
            require(table.map.souls() == RainVillageRules.AUTO_SOULS && souls.size() == 2 && operators.size() == 6,
                    "eight players on an unset map: one in four is a soul: " + table.round.sides());
            List<ServerPlayerEntity> ghosts = table.withRole(SparkDlcRoles.sackGhost());
            List<ServerPlayerEntity> spirits = table.withRole(VengefulSpiritRole.ROLE);
            require(ghosts.size() == 1 && spirits.size() == 1 && table.withRole(OperatorRole.ROLE).equals(operators),
                    "one Sack Ghost, one Vengeful Spirit, six Operators");
            ServerPlayerEntity ghost = ghosts.getFirst();
            ServerPlayerEntity spirit = spirits.getFirst();

            // What Wathe's own start leaves before the event: a shop balance, the letter and the room key.
            // Wathe 自身的开局在该事件之前留下的东西：商店余额、信件与房间钥匙。
            for (ServerPlayerEntity player : players) {
                if (player != ghost) {
                    PlayerShopComponent.KEY.get(player).setBalance(7);
                }
                player.getInventory().insertStack(new ItemStack(WatheItems.LETTER));
                player.getInventory().insertStack(new ItemStack(WatheItems.KEY));
            }
            table.finishInitialize();

            for (ServerPlayerEntity player : operators) {
                String name = player.getName().getString();
                require(count(player, WatheItems.LETTER) == 0 && count(player, WatheItems.KEY) == 0,
                        name + " keeps neither the letter nor the room key");
                require(count(player, WatheItems.KNIFE) == 1, name + " gets the default team fight gear, a knife");
                require(coins(player) == 7, name + "'s coins are not changed: " + coins(player));
            }
            for (ServerPlayerEntity player : souls) {
                String name = player.getName().getString();
                require(count(player, WatheItems.LETTER) == 1 && count(player, WatheItems.KEY) == 1,
                        name + " keeps the letter and the room key");
                require(count(player, WatheItems.KNIFE) == 0, name + " gets no Operator kit");
            }
            // The Sack Ghost's own round start is not tied to the murder mode. / 布袋鬼自身的开局并不依赖谋杀模式。
            require(SackGhostComponent.KEY.get(ghost).started(), "the Sack Ghost's round has begun");
            require(coins(ghost) == SackGhostRules.START_BALANCE,
                    "the Sack Ghost starts with its own " + SackGhostRules.START_BALANCE + " coins: " + coins(ghost));
            require(count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                            && count(ghost, SparkDlcItems.ghostArt(GhostArt.PUSH)) == 1,
                    "the Sack Ghost holds its two starting arts");
            require(!SackGhostComponent.KEY.get(spirit).started() && coins(spirit) == 7
                            && count(spirit, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 0,
                    "a Vengeful Spirit has no kit of its own");

            // The Operators fall: the Vengeful Souls win. / 干员全部倒下：怨魂获胜。
            table.tick(1);
            require(!table.round.decided(), "both sides are alive");
            for (ServerPlayerEntity operator : operators) {
                GameFunctions.killPlayer(operator, false, spirit, KNIFE);
                require(table.game.isPlayerDead(operator.getUuid()),
                        operator.getName().getString() + " is killed by a soul");
            }
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "with no Operator alive the round is decided");
            require(table.results.getPlayers().size() == 8 && winners(table.results).equals(uuids(souls)),
                    "the round result names both souls as the winners: " + winners(table.results));
        }
        test.complete();
    }

    /**
     * When the time runs out with both sides alive, nobody wins.
     * 时间耗尽时双方都有人存活，则无人获胜。
     */
    /**
     * The whole body-health system is on for as long as a round runs (owner: "必须开启血量系统"): a server that had
     * the switch on keeps it on afterwards, a switch turned off under a running round is back on with the next tick,
     * and a round that owes the switch hands the debt to a team fight still running in another world.
     * 对局进行期间整套部位血量系统都开启（所有者：“必须开启血量系统”）：原本开着开关的服务器在对局后保持开启；进行中的对局里被
     * 关掉的开关在下一 tick 重新打开；欠着开关的对局结束时，会把这笔账转给另一个世界里仍在进行的团队战。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theRoundKeepsTheBodyHealthSwitchOn(TestContext test) {
        // A server with the switch already on: nothing is owed and nothing changes.
        // 开关本就开着的服务器：不欠任何东西，也不改变任何东西。
        try (Round table = new Round(test)) {
            table.healthMode.setEnabled(true);
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(table.healthMode.isEnabled() && !table.round.healthModeForced(),
                    "a switch that was on already is not the round's to give back");
            table.finishFinalize();
            require(table.healthMode.isEnabled() && !table.round.healthModeForced(),
                    "the server keeps the switch on after the round");
        }

        try (Round table = new Round(test)) {
            table.healthMode.setEnabled(true);
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            // Whatever turns it off in the middle of the round. / 对局中途无论是谁把它关掉。
            table.healthMode.setEnabled(false);
            table.tick(1);
            require(table.healthMode.isEnabled() && table.round.healthModeForced() && !table.round.decided(),
                    "the next tick turns the switch back on, and the round now owes it");

            // A team fight round in another world when this round ends: it inherits the debt in its own saved flag,
            // and the switch stays on for it.
            // 本局结束时另一个世界里有团队战对局：它在自己已保存的标记中接下这笔账，开关为它保持开启。
            ServerWorld elsewhere = null;
            for (ServerWorld other : table.world.getServer().getWorlds()) {
                if (other != table.world && !TeamFightRoundComponent.KEY.get(other).active()) {
                    elsewhere = other;
                    break;
                }
            }
            if (elsewhere != null) {
                TeamFightRoundComponent teamFight = TeamFightRoundComponent.KEY.get(elsewhere);
                teamFight.begin(Map.of(UUID.randomUUID(), 0), 1);
                try {
                    require(!table.settings.healthModeForced(), "the team fight owed nothing before");
                    table.finishFinalize();
                    require(table.healthMode.isEnabled() && !table.round.healthModeForced()
                                    && table.settings.healthModeForced(),
                            "the switch stays on for the team fight, which now owes it");
                } finally {
                    teamFight.clear();
                }
            } else {
                table.finishFinalize();
                require(!table.healthMode.isEnabled() && !table.round.healthModeForced(),
                        "the round turns off the switch it turned on");
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theTimeRunningOutIsADraw(TestContext test) {
        try (Round table = new Round(test)) {
            // More souls than the players allow: one Operator is kept. / 设定的怨魂数超过玩家所能容纳的：保留一名干员。
            table.map.setSouls(9);
            List<ServerPlayerEntity> players = table.add(3);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(table.side(RainVillageSide.VENGEFUL_SOULS).size() == 2
                            && table.side(RainVillageSide.OPERATORS).size() == 1
                            && table.withRole(SparkDlcRoles.sackGhost()).size() == 1
                            && table.withRole(VengefulSpiritRole.ROLE).size() == 1,
                    "three players with nine configured souls: two souls and one Operator: " + table.round.sides());

            table.tick(3);
            require(!table.round.decided(), "with time left the round goes on");
            table.time.setTime(0);
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "the time running out ends the round");
            require(table.results.getPlayers().size() == players.size() && winners(table.results).isEmpty(),
                    "a draw has no winners: " + winners(table.results));
        }
        test.complete();
    }

    // ---- helpers / 辅助 ----

    private static int coins(ServerPlayerEntity player) {
        return PlayerShopComponent.KEY.get(player).getBalance();
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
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

    /** A command source that records what it is told instead of broadcasting it. / 记录收到的消息而不广播的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, List<String> answers) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                answers.add(message.getString());
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return true;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, level, "RainVillageGameTest",
                Text.literal("RainVillageGameTest"), world.getServer(), null);
    }

    private static int run(CommandDispatcher<ServerCommandSource> dispatcher, ServerCommandSource source,
                           String command) {
        try {
            return dispatcher.execute(command, source);
        } catch (CommandSyntaxException failure) {
            throw new GameTestException("'" + command + "' failed: " + failure.getMessage());
        }
    }

    /**
     * Whether the command was refused: a command error, or Brigadier's result for "nothing done".
     * 命令是否被拒绝：抛出命令错误，或返回 Brigadier 表示“什么也没做”的结果。
     */
    private static boolean refused(CommandDispatcher<ServerCommandSource> dispatcher, ServerCommandSource source,
                                   String command) {
        try {
            return dispatcher.execute(command, source) == 0;
        } catch (CommandSyntaxException failure) {
            return true;
        }
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A Rain-Prayer Village table on the test world: the mode switched on, an empty role map, time on the clock, a
     * play area around the test, the mode's map at its defaults, the server-wide body-health switch off, and every
     * global the round touches remembered so that {@link #close} puts it back.
     * 测试世界上的一张祈雨村牌桌：开启祈雨村模式、清空身份表、计时器留有时间、游玩区域围绕测试所在处、本模式的地图取默认值、
     * 全服部位血量开关关闭，并记住对局会触及的每个全局状态，由 {@link #close} 恢复。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameMode mode;
        final RainVillageRoundComponent round;
        final RainVillageMapComponent map;
        final TeamFightSettingsComponent settings;
        final HealthModeComponent healthMode;
        final GameTimeComponent time;
        final GameRoundEndComponent results;
        final MapVariablesWorldComponent areas;
        final BlockPos anchor;
        private final RegistryWrapper.WrapperLookup lookup;
        private final NbtCompound previousGame = new NbtCompound();
        private final NbtCompound previousTime = new NbtCompound();
        private final NbtCompound previousResults = new NbtCompound();
        private final NbtCompound previousMap = new NbtCompound();
        private final NbtCompound previousSettings = new NbtCompound();
        private final NbtCompound previousAreas = new NbtCompound();
        private final boolean previousHealthMode;
        private final List<ServerPlayerEntity> connected = new ArrayList<>();
        private boolean initialized;
        private boolean finalized;

        Round(TestContext test) {
            world = test.getWorld();
            lookup = world.getRegistryManager();
            MinecraftServer server = world.getServer();
            game = GameWorldComponent.KEY.get(world);
            round = RainVillageRoundComponent.KEY.get(world);
            map = RainVillageMapComponent.KEY.get(world);
            settings = TeamFightSettingsComponent.get(server);
            healthMode = HealthModeComponent.KEY.get(server.getScoreboard());
            time = GameTimeComponent.KEY.get(world);
            results = GameRoundEndComponent.KEY.get(world.getScoreboard());
            areas = MapVariablesWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            require(!round.active(), "no other Rain-Prayer Village round is running");
            mode = WatheGameModes.GAME_MODES.get(RainVillageService.MODE_ID);
            require(mode instanceof RainVillageGameMode, "the Rain-Prayer Village mode is registered");

            game.writeToNbt(previousGame, lookup);
            time.writeToNbt(previousTime, lookup);
            results.writeToNbt(previousResults, lookup);
            map.writeToNbt(previousMap, lookup);
            settings.writeToNbt(previousSettings, lookup);
            areas.writeToNbt(previousAreas, lookup);
            previousHealthMode = healthMode.isEnabled();

            game.clearRoleMap();
            game.setGameMode(mode);
            require(RainVillageService.isRainVillage(game), "the table plays the Rain-Prayer Village mode");
            // Without time on Wathe's clock the first tick would end the round. / Wathe 计时器上没有时间的话，第一刻就会结束对局。
            time.setTime(RainVillageRules.DEFAULT_MINUTES * 60 * 20);
            map.readFromNbt(new NbtCompound(), lookup);
            settings.readFromNbt(new NbtCompound(), lookup);
            // The round is played where the test stands. / 对局就在测试所在处进行。
            areas.setPlayArea(new Box(anchor).expand(32.0));
            healthMode.setEnabled(false);
        }

        /**
         * Fake players standing in the world, inside the test structure, where the round's ticks find them.
         * 站在世界中、测试结构之内的假玩家，对局的每刻都能找到他们。
         */
        List<ServerPlayerEntity> add(int count) {
            List<ServerPlayerEntity> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = connected.size();
                ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "rv-" + index));
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(index % 4, 0, index / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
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

        List<ServerPlayerEntity> side(RainVillageSide side) {
            List<ServerPlayerEntity> members = new ArrayList<>();
            for (ServerPlayerEntity player : connected) {
                if (round.sideOf(player) == side) {
                    members.add(player);
                }
            }
            return members;
        }

        List<ServerPlayerEntity> withRole(Role role) {
            List<ServerPlayerEntity> holders = new ArrayList<>();
            for (ServerPlayerEntity player : connected) {
                if (game.getRole(player) == role) {
                    holders.add(player);
                }
            }
            return holders;
        }

        @Override
        public void close() {
            // The round-start listeners of the whole mod ran: let their round-end halves run too.
            // 整个模组的开局监听器都已运行：让它们的收尾部分也运行。
            if (!finalized) {
                try {
                    finishFinalize();
                } catch (RuntimeException failure) {
                    LOGGER.warn("Rain-Prayer Village test clean-up: ON_FINISH_FINALIZE failed", failure);
                }
            }
            round.clear();
            round.setHealthModeForced(false);
            for (ServerPlayerEntity player : connected) {
                // What Wathe's finalize does for every player: ends whatever a role kept on them.
                // Wathe 收尾时对每名玩家所做的：结束身份留在他们身上的一切。
                try {
                    ResetPlayer.EVENT.invoker().onReset(player);
                } catch (RuntimeException failure) {
                    LOGGER.warn("Rain-Prayer Village test clean-up: ResetPlayer failed", failure);
                }
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(16.0),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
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
