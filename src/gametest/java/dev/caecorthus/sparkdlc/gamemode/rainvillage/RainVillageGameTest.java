package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightLoadoutComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightShop;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityComponent;
import dev.caecorthus.sparkdlc.item.m67.M67RoundService;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandAliases;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostService;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaService;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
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
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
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
        require(RainVillageRules.soulCount(2, RainVillageRules.AUTO_SOULS) == 1
                && RainVillageRules.soulCount(40, RainVillageRules.AUTO_SOULS) == 1,
                "an unset map has one soul, the Sack Ghost");
        require(RainVillageRules.soulCount(8, 3) == 3 && RainVillageRules.soulCount(8, 1) == 1,
                "a configured count is taken as it is");
        require(RainVillageRules.soulCount(8, 7) == 7 && RainVillageRules.soulCount(8, 8) == 7
                        && RainVillageRules.soulCount(4, 100) == 3 && RainVillageRules.soulCount(2, 5) == 1,
                "a configured count always leaves one Operator");
        require(RainVillageRules.soulCount(8, -4) == 1, "a count below one is no setting");
        require(RainVillageRules.soulCount(1, 0) == 1 && RainVillageRules.soulCount(1, 3) == 1
                && RainVillageRules.soulCount(0, 3) == 0, "one player is the one soul; no players, no souls");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSoulsLifeGrowsFromEightToTwentyFourPlayers(TestContext test) {
        int[][] ghost = {{2, 3000}, {8, 3000}, {16, 4000}, {24, 5000}, {100, 5000}};
        for (int[] row : ghost) {
            require(RainVillageRules.soulHp(1000, true, row[0]) == row[1], row[0] + " players give the Sack Ghost "
                    + RainVillageRules.soulHp(1000, true, row[0]) + " HP against an Operator's 1000");
        }
        require(RainVillageRules.soulHp(1000, false, 8) == 1000 && RainVillageRules.soulHp(1000, false, 16) == 2000
                && RainVillageRules.soulHp(1000, false, 24) == 3000, "a Vengeful Spirit has one to three lives");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theResultAndTheClockOfTheUnderworld(TestContext test) {
        require(RainVillageRules.result(3, 1, false) == RainVillageRules.Result.UNDECIDED
                && RainVillageRules.Result.UNDECIDED.winner() == null, "both sides left with time left: undecided");
        require(RainVillageRules.result(3, 0, true).winner() == RainVillageSide.OPERATORS,
                "no soul left at all: the Operators win, whatever the clock says");
        require(RainVillageRules.result(0, 2, false).winner() == RainVillageSide.VENGEFUL_SOULS
                        && RainVillageRules.result(0, 0, false).winner() == RainVillageSide.VENGEFUL_SOULS,
                "no Operator alive: the souls win");
        require(RainVillageRules.result(5, 1, true).winner() == RainVillageSide.VENGEFUL_SOULS,
                "the time up with Operators still in the village: the souls win");

        require(RainVillageRules.ghostStage(900, 900) == 2 && RainVillageRules.ghostStage(601, 900) == 2
                        && RainVillageRules.ghostStage(600, 900) == 3 && RainVillageRules.ghostStage(301, 900) == 3
                        && RainVillageRules.ghostStage(300, 900) == 4 && RainVillageRules.ghostStage(0, 900) == 4,
                "the Sack Ghost's stage: 2 at once, 3 from one third, 4 from two thirds");
        require(RainVillageRules.votesNeeded(1) == 1 && RainVillageRules.votesNeeded(4) == 3
                && RainVillageRules.votesNeeded(5) == 3, "more than half of the living");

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
        SpawnPoint point = new SpawnPoint(1.5, 64.0, -2.5, 90.0F, 10.0F);
        require(map.addSpawnPoint(RainVillageSide.OPERATORS, point) == 1, "the first point");
        loadedMap = reload(map, new RainVillageMapComponent(world), lookup);
        require(loadedMap.spawnPoints(RainVillageSide.OPERATORS).equals(List.of(point))
                        && loadedMap.spawnPoints(RainVillageSide.VENGEFUL_SOULS).isEmpty(),
                "each list of spawn points is saved as its own");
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
        saved.putInt("Phase", RainVillagePhase.UNDERWORLD.ordinal());
        saved.putInt("StartPlayers", 12);
        saved.putInt("OperatorTotal", 900);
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
        require(again.active() && again.decided() && again.sides().equals(sides) && again.inUnderworld()
                        && again.startPlayers() == 12 && again.operatorTotal() == 900,
                "and is written as it was read");
        NbtCompound written = new NbtCompound();
        round.writeToNbt(written, lookup);
        require(written.getKeys().equals(Set.of("Decided", "Phase", "StartPlayers", "OperatorTotal", "Members")),
                "a round saves its sides and its result, nothing of the server-wide switch: " + written.getKeys());

        // The sync packet carries the sides, not the server's own "decided". / 同步数据包携带阵营，不含仅服务端的“已分胜负”。
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        round.writeSyncPacket(buf, null);
        RainVillageRoundComponent client = new RainVillageRoundComponent(world);
        client.applySyncPacket(buf);
        require(buf.readableBytes() == 0 && client.active() && client.sides().equals(sides) && client.inUnderworld()
                        && !client.decided(),
                "a client receives the sides and the phase: " + client.sides());
        buf.release();
        require(new RainVillageRoundComponent(world).sides().isEmpty(), "a round is its own component's");
        test.complete();
    }

    /**
     * The switch a round turned on is owed beside the switch itself ({@code HealthModeComponent}): the debt is saved
     * only when there is one, read back with the switch, never sent to a client, and forgotten by an explicit
     * setting. A component of its own, not the server's: no round and no other test is touched.
     * 由对局打开的开关，其欠账记在开关本身旁边（{@code HealthModeComponent}）：只有存在欠账时才存盘，随开关一同读回，从不发给
     * 客户端，并会被明确的设定忘掉。使用独立的组件而非服务器上的那个：不触及任何对局，也不影响其他测试。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBodyHealthDebtIsSavedBesideTheSwitch(TestContext test) {
        ServerWorld world = test.getWorld();
        MinecraftServer server = world.getServer();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();

        HealthModeComponent health = new HealthModeComponent(server.getScoreboard(), server);
        require(!health.isEnabled() && !health.isForcedByRound(), "a fresh server has the switch off and owes nothing");
        NbtCompound off = new NbtCompound();
        health.writeToNbt(off, lookup);
        require(off.getKeys().equals(Set.of("Enabled", "Version")) && !off.getBoolean("Enabled"),
                "without a debt the debt key is not written: " + off);
        health.releaseFromRound();
        require(!health.isEnabled() && !health.isForcedByRound(), "nothing owed, nothing released");

        // A round on a server that has the system off. / 在关闭该系统的服务器上进行的一局。
        health.requireForRound();
        require(health.isEnabled() && health.isForcedByRound(), "a round turns the switch on and owes it");
        health.requireForRound();
        require(health.isEnabled() && health.isForcedByRound(), "requiring it again changes nothing");
        NbtCompound owed = new NbtCompound();
        health.writeToNbt(owed, lookup);
        require(owed.getKeys().equals(Set.of("Enabled", "Version", "ForcedByRound")) && owed.getBoolean("Enabled")
                && owed.getBoolean("ForcedByRound"), "the debt is saved beside the switch: " + owed);
        HealthModeComponent loaded = reload(health, new HealthModeComponent(server.getScoreboard(), server), lookup);
        require(loaded.isEnabled() && loaded.isForcedByRound(), "and comes back with it, as after a crash");
        // Server only: a client is sent the switch and nothing else. / 仅服务端：发给客户端的只有开关本身。
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        health.writeSyncPacket(buf, null);
        require(buf.readableBytes() == 1 && buf.readBoolean(), "the sync packet is the one boolean it always was");
        buf.release();
        loaded.releaseFromRound();
        require(!loaded.isEnabled() && !loaded.isForcedByRound(), "paying the debt turns the switch off");

        // An explicit setting is the server's own. / 明确的设定属于服务器自己。
        health.setEnabled(true);
        require(health.isEnabled() && !health.isForcedByRound(), "an explicit on forgets the debt");
        NbtCompound own = new NbtCompound();
        health.writeToNbt(own, lookup);
        require(own.getKeys().equals(Set.of("Enabled", "Version")) && own.getBoolean("Enabled"),
                "and the key is gone from the save: " + own);
        health.requireForRound();
        health.releaseFromRound();
        require(health.isEnabled() && !health.isForcedByRound(),
                "a round on a server that has the system on owes nothing and leaves it on");
        health.setEnabled(false);
        health.requireForRound();
        health.setEnabled(false);
        require(!health.isEnabled() && !health.isForcedByRound(), "an explicit off forgets the debt too");
        health.requireForRound();
        health.forgetRoundDebt();
        require(health.isEnabled() && !health.isForcedByRound(), "a debt handed to another keeper leaves the switch on");

        // What is read: a save without the key owes nothing; a switch that is off cannot be owed; a save from before
        // the current format loads as the default, whatever it holds.
        // 读取规则：没有该键的存档不欠任何东西；关着的开关不可能被欠着；早于当前格式的存档无论内容如何都按默认值载入。
        NbtCompound plain = new NbtCompound();
        plain.putBoolean("Enabled", true);
        plain.putInt("Version", 2);
        loaded.readFromNbt(plain, lookup);
        require(loaded.isEnabled() && !loaded.isForcedByRound(), "a save without the key owes nothing");
        NbtCompound broken = new NbtCompound();
        broken.putBoolean("Enabled", false);
        broken.putInt("Version", 2);
        broken.putBoolean("ForcedByRound", true);
        loaded.readFromNbt(broken, lookup);
        require(!loaded.isEnabled() && !loaded.isForcedByRound(), "a switch that is off is not owed");
        NbtCompound old = new NbtCompound();
        old.putBoolean("Enabled", true);
        old.putInt("Version", 1);
        old.putBoolean("ForcedByRound", true);
        loaded.readFromNbt(old, lookup);
        require(!loaded.isEnabled() && !loaded.isForcedByRound(), "an older save loads as the default, owing nothing");
        test.complete();
    }

    // ---- the administrator command / 管理员命令 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAdministratorCommandSetsUpTheMap(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        RainVillageMapComponent map = RainVillageMapComponent.KEY.get(world);
        NbtCompound before = new NbtCompound();
        map.writeToNbt(before, lookup);
        MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(world);
        NbtCompound areasBefore = new NbtCompound();
        areas.writeToNbt(areasBefore, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            List<String> answers = new ArrayList<>();
            ServerCommandSource admin = source(world, 4, answers);
            ServerCommandSource plain = source(world, 0, new ArrayList<>());

            require(run(dispatcher, admin, "sparkdlc rainVillage") == 1 && answers.size() == 12,
                    "the command names the soul count, the spawn points, the altar, the seven keepsakes and that "
                            + "there are no objectives: " + answers);
            require(run(dispatcher, admin, "sparkdlc rainVillage souls 3") == 3 && map.souls() == 3,
                    "souls <count> sets the map's soul count");
            answers.clear();
            require(run(dispatcher, admin, "sparkdlc rainVillage") == 1 && answers.getFirst()
                    .contains("3"), "the command then names the count: " + answers);
            require(refused(dispatcher, admin, "sparkdlc rainVillage souls 0") && map.souls() == 3
                            && refused(dispatcher, admin, "sparkdlc rainVillage souls -1") && map.souls() == 3
                            && refused(dispatcher, admin, "sparkdlc rainVillage souls") && map.souls() == 3,
                    "a count below one, or none at all, is refused");
            require(run(dispatcher, admin, "sparkdlc rainVillage souls auto") == 1
                            && map.souls() == RainVillageRules.AUTO_SOULS,
                    "souls auto clears the setting");

            areas.setPlayArea(new Box(0, 0, 0, 20, 20, 20));
            String list = "sparkdlc rainVillage spawnPoint souls";
            require(run(dispatcher, admin, list + " 5 6 7") == 1 && run(dispatcher, admin, list + " 8 9 10") == 2,
                    "each point answers its number");
            require(refused(dispatcher, admin, list + " 500 6 7") && run(dispatcher, admin, list + " list") == 2,
                    "a point outside the play area is refused");
            require(run(dispatcher, admin, list + " remove 1") == 1
                            && map.spawnPoints(RainVillageSide.VENGEFUL_SOULS).getFirst().x() == 8.0
                            && refused(dispatcher, admin, list + " remove 2"),
                    "the point after a removed one moves up");
            require(run(dispatcher, admin, list + " clear") == 1 && run(dispatcher, admin, list + " list") == 0,
                    "clear empties the list");
            require(run(dispatcher, admin, "sparkdlc rainVillage altar 1 2 3") == 1
                            && run(dispatcher, admin, "sparkdlc rainVillage relic ledger 4 5 6") == 1
                            && new Vec3d(1, 2, 3).equals(map.altar())
                            && new Vec3d(4, 5, 6).equals(map.relicPlace(RainVillageRelic.LEDGER))
                            && RainVillageRiteService.mapHasObjectives(world),
                    "an altar and one keepsake's place give the map objectives");
            require(refused(dispatcher, admin, "sparkdlc rainVillage altar 500 2 3")
                            && run(dispatcher, admin, "sparkdlc rainVillage relic ledger clear") == 1
                            && map.relicPlace(RainVillageRelic.LEDGER) == null
                            && !RainVillageRiteService.mapHasObjectives(world),
                    "a place outside the play area is refused, and clear takes one away");
            require(refused(dispatcher, admin, "sparkdlc rainVillage escape"), "nobody escapes without a round");

            map.setSouls(2);
            require(refused(dispatcher, plain, "sparkdlc rainVillage")
                            && refused(dispatcher, plain, "sparkdlc rainVillage souls 5")
                            && refused(dispatcher, plain, "sparkdlc rainVillage souls auto") && map.souls() == 2,
                    "a player without the admin node can use none of it");
            // A new command: neither a colon root nor a former mod's root stands for it.
            // 这是一条新命令：既没有冒号根节点，也没有旧模组的根节点代表它。
            require(dispatcher.getRoot().getChild("sparkdlc:rainVillage") == null
                            && dispatcher.getRoot().getChild("rainVillage") == null,
                    "the command has no old root");
        } finally {
            map.readFromNbt(before, lookup);
            areas.readFromNbt(areasBefore, lookup);
        }
        test.complete();
    }

    /**
     * Until 2026-12-15 each side had a list for each of the two worlds. A map saved then keeps the Operators' surface
     * list and the souls' underworld list, and the other one only where that is missing; the old command spellings are
     * the new commands and are not offered by tab completion.
     * 2026-12-15 之前，每个阵营在两个世界中各有一份列表。当时保存的地图保留干员的表世界列表与怨魂的里世界列表，缺少时才采用另一份；
     * 旧的命令写法就是新命令，且不出现在 Tab 补全中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void spawnPointsSetPerWorldStillWork(TestContext test) {
        ServerWorld world = test.getWorld();
        RegistryWrapper.WrapperLookup lookup = world.getRegistryManager();
        SpawnPoint kept = new SpawnPoint(1.5, 64.0, -2.5, 90.0F, 10.0F);
        SpawnPoint dropped = new SpawnPoint(9.5, 64.0, 9.5, 0.0F, 0.0F);
        RainVillageMapComponent both = withLists(world, Map.of("surface.operators", kept, "underworld.operators", dropped,
                "underworld.vengeful_souls", kept, "surface.vengeful_souls", dropped));
        RainVillageMapComponent other = withLists(world,
                Map.of("underworld.operators", kept, "surface.vengeful_souls", kept));
        for (RainVillageSide side : RainVillageSide.values()) {
            require(both.spawnPoints(side).equals(List.of(kept)), side + " keeps the list that means the same now");
            require(other.spawnPoints(side).equals(List.of(kept)), side + " keeps the only list there is");
        }
        NbtCompound written = new NbtCompound();
        both.writeToNbt(written, lookup);
        require(written.getCompound("SpawnPoints").getKeys().equals(Set.of("operators", "vengeful_souls")),
                "only the new names are written: " + written);

        RainVillageMapComponent map = RainVillageMapComponent.KEY.get(world);
        NbtCompound before = new NbtCompound();
        map.writeToNbt(before, lookup);
        MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(world);
        NbtCompound areasBefore = new NbtCompound();
        areas.writeToNbt(areasBefore, lookup);
        try {
            map.readFromNbt(new NbtCompound(), lookup);
            areas.setPlayArea(new Box(0, 0, 0, 20, 20, 20));
            CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
            ServerCommandSource admin = source(world, 4, new ArrayList<>());
            String spawnPoint = "sparkdlc rainVillage spawnPoint ";
            require(run(dispatcher, admin, spawnPoint + "surface operators 5 6 7") == 1
                            && run(dispatcher, admin, spawnPoint + "underworld operators 8 9 10") == 2
                            && run(dispatcher, admin, spawnPoint + "underworld souls 5 6 7") == 1
                            && run(dispatcher, admin, spawnPoint + "operators list") == 2
                            && run(dispatcher, admin, spawnPoint + "surface souls clear") == 1
                            && map.spawnPoints(RainVillageSide.VENGEFUL_SOULS).isEmpty(),
                    "whichever world is named, it is the side's one list");
            require(LegacyCommandAliases.movedNamesUnder(dispatcher.getRoot(),
                            dispatcher.findNode(List.of("sparkdlc", "rainVillage", "spawnPoint")))
                            .equals(Set.of("surface", "underworld")), "the two worlds are hidden, the sides are not");
        } finally {
            map.readFromNbt(before, lookup);
            areas.readFromNbt(areasBefore, lookup);
        }
        test.complete();
    }

    // ---- rounds / 对局 ----

    /**
     * A configured soul count, the sides and roles it deals, the life each side has, friendly fire off in the
     * underworld, the instinct outline of the own side, and the end by escaping.
     * 设定的怨魂数、据此分配的阵营与身份、双方各自的生命、里世界关闭友伤、己方阵营的本能轮廓，以及以逃离结束的对局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aRoundDealsSidesAndRolesAndEndsWhenTheOperatorsEscape(TestContext test) {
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
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                    "the round turns the server-wide body-health switch on, and the switch is owed");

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
                VitalityComponent life = VitalityComponent.KEY.get(player);
                int hp = operator ? 0 : RainVillageRules.soulHp(BodyHealthRules.total(operatorMax),
                        ghosts.contains(player), 6);
                require(life.maxHp() == hp && life.hp() == hp && life.maxShield() == hp && life.shield() == hp,
                        name + "'s one-number life is " + life.hp() + "/" + life.maxHp() + " instead of " + hp);
            }
            require(!BodyPoolCoverage.extraCovered(outsider), "the mode's own rule covers nobody outside the round");

            // In the underworld only the own side is safe. / 在里世界，只有己方是安全的。
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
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
            require(!table.round.decided(), "a fallen soul decides nothing");

            CommandDispatcher<ServerCommandSource> dispatcher =
                    table.world.getServer().getCommandManager().getDispatcher();
            require(run(dispatcher, source(table.world, 4, new ArrayList<>()), "sparkdlc rainVillage escape") == 1
                            && table.round.decided()
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "the escape decides the round and Wathe is told to stop");
            require(table.results.getPlayers().size() == 6 && winners(table.results).equals(uuids(operators)),
                    "the round result names the Operators as the winners: " + winners(table.results));
            table.tick(3);
            require(table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING, "a decided round stays decided");

            // What Wathe fires once it has finalized the round. / Wathe 完成对局收尾后触发的事件。
            table.finishFinalize();
            require(!table.round.active() && table.round.sides().isEmpty() && !table.round.decided(),
                    "the round component is cleared");
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the round's end pays the debt in the same tick: off again, as the server had it");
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
     * The kits, coins and mana at {@code ON_FINISH_INITIALIZE} (fired for real, so every round-start listener
     * of the mod runs on a round of Operators, a Sack Ghost and Vengeful Spirits), and the win of the Vengeful Souls.
     * {@code ON_FINISH_INITIALIZE} 时的装备、金币与魔力（真实触发该事件，因此模组的每个开局监听器都会在由干员、布袋鬼与怨灵组成的
     * 对局上运行），以及怨魂的获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theKitsTheMoneyAndTheSoulsWin(TestContext test) {
        try (Round table = new Round(test)) {
            table.map.setSouls(2);
            List<ServerPlayerEntity> players = table.add(8);
            table.begin();

            List<ServerPlayerEntity> operators = table.side(RainVillageSide.OPERATORS);
            List<ServerPlayerEntity> souls = table.side(RainVillageSide.VENGEFUL_SOULS);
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
            // One Operator has a loadout of their own, as /sparkdlc loadOut stores it: a bat instead of the knife, and
            // a crowbar. Chosen once the sides are dealt, so that it is an Operator's; the kit is read at the event.
            // 一名干员有自己保存的配装，与 /sparkdlc loadOut 保存的形式相同：以球棒代替匕首，外加一根撬棍。在阵营分配之后才选定，
            // 以确保它属于干员；装备在该事件触发时才读取。
            ServerPlayerEntity kitted = operators.getFirst();
            TeamFightLoadoutComponent.KEY.get(kitted).setLoadout(
                    Loadout.EMPTY.withGear(GearItem.BAT, true).withGear(GearItem.CROWBAR, true));
            table.finishInitialize();

            for (ServerPlayerEntity player : operators) {
                String name = player.getName().getString();
                require(count(player, WatheItems.LETTER) == 0 && count(player, WatheItems.KEY) == 0,
                        name + " keeps neither the letter nor the room key");
                if (player == kitted) {
                    require(count(player, WatheItems.BAT) == 1 && count(player, WatheItems.CROWBAR) == 1
                                    && count(player, WatheItems.KNIFE) == 0,
                            name + " gets the saved loadout, a bat and a crowbar and no knife");
                } else {
                    require(count(player, WatheItems.KNIFE) == 1 && count(player, WatheItems.BAT) == 0
                                    && count(player, WatheItems.CROWBAR) == 0,
                            name + " gets the default team fight gear, a knife");
                }
                require(coins(player) == RainVillageRules.OPERATOR_COINS
                                && CanSeeMoney.EVENT.invoker().canSee(player) == CanSeeMoney.Result.ALLOW,
                        name + " starts with coins to see: " + coins(player));
            }
            for (ServerPlayerEntity player : souls) {
                String name = player.getName().getString();
                require(count(player, WatheItems.LETTER) == 1 && count(player, WatheItems.KEY) == 1,
                        name + " keeps the letter and the room key");
                require(count(player, WatheItems.KNIFE) == 0 && count(player, WatheItems.BAT) == 0,
                        name + " gets no Operator kit");
            }
            for (ServerPlayerEntity player : players) {
                WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(player);
                WitchManaService.tickRegeneration(player, mana);
                require(mana.hasManaSystem() && mana.getMana() == RainVillageRules.START_MANA,
                        player.getName().getString() + " keeps mana whatever the role: " + mana.getMana());
            }
            // The Sack Ghost's own round start is not tied to the murder mode. / 布袋鬼自身的开局并不依赖谋杀模式。
            require(SackGhostComponent.KEY.get(ghost).started(), "the Sack Ghost's round has begun");
            require(coins(ghost) == SackGhostRules.START_BALANCE,
                    "the Sack Ghost starts with its own " + SackGhostRules.START_BALANCE + " coins: " + coins(ghost));
            require(count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                            && count(ghost, SparkDlcItems.ghostArt(GhostArt.PUSH)) == 1,
                    "the Sack Ghost holds its two starting arts");
            require(!SackGhostComponent.KEY.get(spirit).started() && coins(spirit) == RainVillageRules.SPIRIT_COINS
                            && count(spirit, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 0,
                    "a Vengeful Spirit has no kit of its own");

            // The Operators fall: the Vengeful Souls win. / 干员全部倒下：怨魂获胜。
            table.tick(1);
            require(!table.round.decided(), "both sides are alive");
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            for (ServerPlayerEntity operator : operators) {
                GameFunctions.killPlayer(operator, false, spirit, KNIFE);
                require(table.game.isPlayerDead(operator.getUuid()),
                        operator.getName().getString() + " is killed by a soul");
            }
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "with no Operator alive the round is decided");
            // Who waits to come back is a soul already. / 等待归来的人已经是怨魂。
            require(table.results.getPlayers().size() == 8 && winners(table.results).equals(uuids(players)),
                    "the souls win, with everybody who became one: " + winners(table.results));
            for (GameRoundEndComponent.RoundEndData row : table.results.getPlayers()) {
                boolean soul = row.player().getId().equals(ghost.getUuid())
                        || VengefulSpiritRole.ROLE.identifier().equals(row.role());
                require(soul && row.wasDead() == uuids(operators).contains(row.player().getId()),
                        "a killed Operator is settled as a dead Vengeful Spirit: " + row);
            }
            requireEndText(table, "announcement.win.rain_village.vengeful_souls", "vengeful_spirit");
        }
        test.complete();
    }

    /**
     * The whole body-health system is on for as long as a round runs (owner: "必须开启血量系统"): a server that had
     * the switch on owes nothing and keeps it on afterwards, and a switch turned off under a running round is back on
     * with the next tick, owed from then on and turned off by the round's end.
     * 对局进行期间整套部位血量系统都开启（所有者：“必须开启血量系统”）：原本开着开关的服务器不欠任何东西，对局后保持开启；进行中
     * 的对局里被关掉的开关在下一 tick 重新打开，从此成为欠账，并在对局结束时关掉。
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
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "a switch that was on already is not the round's to give back");
            table.tick(2);
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "and the round's ticks do not make it so");
            table.finishFinalize();
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the server keeps the switch on after the round");
        }

        try (Round table = new Round(test)) {
            table.healthMode.setEnabled(true);
            List<ServerPlayerEntity> players = table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            // Whatever turns it off in the middle of the round. / 对局中途无论是谁把它关掉。
            table.healthMode.setEnabled(false);
            require(!table.healthMode.isEnabled() && BodyPoolCoverage.healthModeFor(players.getFirst()),
                    "until the next tick the mode's own rule keeps a member on the body-health pool");
            table.tick(1);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound() && !table.round.decided(),
                    "the next tick turns the switch back on, and it is owed now");
            table.finishFinalize();
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the round's end turns off the switch a round turned on");
        }
        test.complete();
    }

    /**
     * An administrator's setting during a round is the server's own: {@code on} keeps the system on after the round
     * that had turned it on, and {@code off} is undone by the round's next tick and given back as off.
     * 管理员在对局期间的设定属于服务器自己：{@code on} 会让该系统在原本由对局打开的那一局结束后保持开启；{@code off} 会被对局的
     * 下一 tick 撤销，对局结束后仍恢复为关闭。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void anExplicitSettingDuringARoundIsTheServersOwn(TestContext test) {
        try (Round table = new Round(test)) {
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(), "the round owes the switch");
            table.healthMode.setEnabled(true);
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "an explicit on takes the switch over from the round");
            table.tick(2);
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the round's ticks do not take it back");
            table.finishFinalize();
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the round's end leaves the switch on");
        }

        // The same through the real command. / 经由真实命令的同一情形。
        CommandDispatcher<ServerCommandSource> dispatcher =
                test.getWorld().getServer().getCommandManager().getDispatcher();
        try (Round table = new Round(test)) {
            ServerCommandSource admin = source(table.world, 4, new ArrayList<>());
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(), "the round owes the switch");
            require(run(dispatcher, admin, "sparkdlc healthMode on") == 1
                            && table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "/sparkdlc healthMode on during the round makes on the server's setting");
            table.tick(1);
            table.finishFinalize();
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "and the round's end does not undo the administrator's command");
        }

        try (Round table = new Round(test)) {
            ServerCommandSource admin = source(table.world, 4, new ArrayList<>());
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(run(dispatcher, admin, "sparkdlc healthMode off") == 1
                            && !table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "/sparkdlc healthMode off turns the switch off for the moment");
            table.tick(1);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                    "the round needs the system: its next tick turns the switch on again and owes it");
            table.finishFinalize();
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "and the round's end gives it back as the administrator set it, off");
        }
        test.complete();
    }

    /**
     * A debt no round's end pays is paid by the check that runs every server tick: a saved debt with no round left
     * (a crash), and a round that is gone without ending (an aborted start, a world thrown away) once the grace is
     * over. While a round runs anywhere the debt stays, and a switch the server itself has on is never touched.
     * 没有任何对局的结束来归还的欠账，由每个服务端 tick 运行的检查归还：已保存却没有对局的欠账（崩溃），以及没有结束就消失的对局
     * （被中止的开局、被丢弃的世界）在宽限期过后留下的欠账。只要任何地方还有对局在进行，欠账就保留；服务器自己开着的开关永远
     * 不会被动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aDebtWithoutARoundIsPaidByThePeriodicCheck(TestContext test) {
        MinecraftServer server = test.getWorld().getServer();
        int grace = RainVillageService.RELEASE_GRACE_TICKS;

        // After a crash: the scoreboard comes back with the switch on and owed, and no round is anywhere.
        // 崩溃之后：计分板带着开着且被欠着的开关回来，而任何地方都没有对局。
        try (Round table = new Round(test)) {
            NbtCompound crashed = new NbtCompound();
            crashed.putBoolean("Enabled", true);
            crashed.putInt("Version", 2);
            crashed.putBoolean("ForcedByRound", true);
            table.healthMode.readFromNbt(crashed, table.world.getRegistryManager());
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound() && !table.round.active(),
                    "the saved debt is loaded and no round runs");
            RainVillageService.reconcileBodyHealth(server, server.getTicks() + grace + 1);
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "the periodic check pays a debt no round is left to pay");
        }

        // A switch the server has on by itself is none of the check's business.
        // 服务器自己开着的开关与这项检查无关。
        try (Round table = new Round(test)) {
            table.healthMode.setEnabled(true);
            RainVillageService.reconcileBodyHealth(server, server.getTicks() + grace + 1);
            require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "a switch nobody owes stays on");
        }

        // A running round keeps the debt however long ago its last tick was; a round that is gone without its end
        // is paid for once the grace is over.
        // 进行中的对局无论上一次 tick 是多久以前都保留欠账；没有走到结束就消失的对局，宽限期一过即被归还。
        try (Round table = new Round(test)) {
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            int now = server.getTicks();
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(), "the round owes the switch");
            RainVillageService.reconcileBodyHealth(server, now + 100 * grace);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                    "the check leaves the debt of a running round alone");

            // The world is thrown away: the round is gone and ON_FINISH_FINALIZE never fires for it.
            // 世界被丢弃：对局消失，而 ON_FINISH_FINALIZE 从未为它触发。
            table.round.clear();
            RainVillageService.reconcileBodyHealth(server, now);
            RainVillageService.reconcileBodyHealth(server, now + grace);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                    "within the grace after a round's last tick the switch is still taken as needed");
            RainVillageService.reconcileBodyHealth(server, now + grace + 1);
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "after the grace the debt of the vanished round is paid");
        }

        // Another Rain-Prayer Village round in another world: the end of this one pays nothing, nor does the check,
        // until that round is over too.
        // 另一个世界里还有一局祈雨村：本局的结束不归还任何东西，检查也不归还，直到那一局也结束。
        try (Round table = new Round(test)) {
            RainVillageRoundComponent elsewhere = RainVillageRoundComponent.KEY.get(anotherWorld(table.world));
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            int now = server.getTicks();
            elsewhere.begin(Map.of(UUID.randomUUID(), RainVillageSide.OPERATORS), 0);
            try {
                table.finishFinalize();
                require(!table.round.active() && table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                        "the switch stays on and owed for the round still running elsewhere");
                RainVillageService.reconcileBodyHealth(server, now + grace + 1);
                require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound(),
                        "and the check sees that round too");
            } finally {
                elsewhere.clear();
            }
            RainVillageService.reconcileBodyHealth(server, now + grace + 1);
            require(!table.healthMode.isEnabled() && !table.healthMode.isForcedByRound(),
                    "once the last round is gone the debt is paid");
        }
        test.complete();
    }

    /**
     * A round that owes the switch ends while a team fight round still runs in another world: the team fight takes
     * the debt into its own saved flag, the switch stays on for it, and the team fight's own end turns it off.
     * 欠着开关的对局结束时，另一个世界里仍有团队战对局在进行：团队战把这笔账记进它自己已保存的标记，开关为它保持开启，并由团队战
     * 自己的结束流程关掉。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aTeamFightStillRunningInheritsTheDebt(TestContext test) {
        try (Round table = new Round(test)) {
            ServerWorld elsewhere = anotherWorld(table.world);
            TeamFightRoundComponent teamFight = TeamFightRoundComponent.KEY.get(elsewhere);
            table.add(2);
            table.begin();
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            require(table.healthMode.isEnabled() && table.healthMode.isForcedByRound()
                    && !table.settings.healthModeForced(), "the round owes the switch, the team fight owes nothing");

            teamFight.begin(Map.of(UUID.randomUUID(), 1), 1);
            try {
                table.finishFinalize();
                require(table.healthMode.isEnabled() && !table.healthMode.isForcedByRound()
                                && table.settings.healthModeForced(),
                        "the switch stays on for the team fight, which now owes it in its own flag");
                RainVillageService.reconcileBodyHealth(elsewhere.getServer(),
                        elsewhere.getServer().getTicks() + RainVillageService.RELEASE_GRACE_TICKS + 1);
                require(table.healthMode.isEnabled() && table.settings.healthModeForced(),
                        "the periodic check has nothing left to pay");

                // The team fight's own end, as Wathe fires it for that world. / 团队战自己的结束，由 Wathe 为那个世界触发。
                GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(elsewhere,
                        GameWorldComponent.KEY.get(elsewhere));
                require(!teamFight.active() && !table.healthMode.isEnabled() && !table.settings.healthModeForced()
                                && !table.healthMode.isForcedByRound(),
                        "the team fight's end turns the inherited switch off");
            } finally {
                teamFight.clear();
            }
        }
        test.complete();
    }

    /**
     * A round saved with a world and never ended (a map copy made in the middle of a round) is dropped when a game
     * of another mode starts in that world: its sides no longer decide friendly fire or the body-health pool there.
     * 随世界存盘却从未结束的对局（对局中途复制出的地图副本）会在该世界开始另一个模式的游戏时被丢弃：它的阵营不再决定那里的友伤与
     * 部位血量池。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aStaleRoundIsDroppedWhenAnotherModeStarts(TestContext test) {
        try (Round table = new Round(test)) {
            List<ServerPlayerEntity> players = table.add(2);
            ServerPlayerEntity first = players.get(0);
            ServerPlayerEntity second = players.get(1);
            // What a loaded world holds: the sides, and no game of this mode behind them.
            // 载入的世界里留着的东西：阵营，而它们背后并没有本模式的游戏。
            Map<UUID, RainVillageSide> stale = new LinkedHashMap<>();
            stale.put(first.getUuid(), RainVillageSide.OPERATORS);
            stale.put(second.getUuid(), RainVillageSide.OPERATORS);
            table.round.begin(stale, 0);
            require(table.round.active() && !SparkFactionApi.allowsPlayerAction(first, second, KNIFE)
                            && BodyPoolCoverage.extraCovered(first),
                    "left alone the stale sides decide friendly fire and the pool");

            // A game of this mode keeps its round. / 本模式的游戏保留自己的对局。
            GameEvents.ON_FINISH_INITIALIZE.invoker().onFinishInitialize(table.world, table.game);
            require(table.round.active() && table.round.sides().equals(stale),
                    "the start of a Rain-Prayer Village game leaves its own round alone");

            GameMode other = WatheGameModes.GAME_MODES.get(TeamFightService.MODE_ID);
            require(other != null && other != table.mode, "the team fight is another mode");
            table.game.setGameMode(other);
            require(!RainVillageService.isRainVillage(table.game), "the world now plays another mode");
            GameEvents.ON_FINISH_INITIALIZE.invoker().onFinishInitialize(table.world, table.game);
            require(!table.round.active() && table.round.sides().isEmpty(),
                    "the start of another mode's game drops the stale round");
            require(SparkFactionApi.allowsPlayerAction(first, second, KNIFE)
                            && !BodyPoolCoverage.extraCovered(first) && !BodyPoolCoverage.extraCovered(second),
                    "and its former members are no side and on no pool of this mode");
        }
        test.complete();
    }

    /**
     * The mode sells through merchants and has no Operator shop: an Operator of a running round is offered nothing, not
     * the team fight's shop that answers the role. The souls' shops are their roles' own, the same as without a
     * round, and outside a round an Operator has the team fight's four entries as ever.
     * 本模式通过商人出售物品，没有干员商店：进行中对局里的干员什么也买不到，不会得到按身份作答的团队战商店。怨魂的商店属于其身份自身，
     * 与没有对局时相同；对局之外的干员照旧拥有团队战的四个条目。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void anOperatorHasNoShopInARound(TestContext test) {
        try (Round table = new Round(test)) {
            table.map.setSouls(2);
            table.add(8);
            table.begin();
            table.finishInitialize();
            List<ServerPlayerEntity> operators = table.side(RainVillageSide.OPERATORS);
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            ServerPlayerEntity spirit = table.withRole(VengefulSpiritRole.ROLE).getFirst();
            require(operators.size() == 6, "six Operators");

            for (ServerPlayerEntity operator : operators) {
                require(shop(operator).isEmpty(), operator.getName().getString()
                        + " is offered nothing in a round: " + shop(operator));
            }
            List<String> ghostShop = shop(ghost);
            List<String> spiritShop = shop(spirit);
            require(!ghostShop.isEmpty(), "the Sack Ghost keeps its role's shop in a round: " + ghostShop);

            // The round is over; in this harness the roles are still dealt, which is what the shops answer.
            // 对局结束；在这套测试装置里身份仍然保留，而商店正是按身份作答的。
            table.finishFinalize();
            ServerPlayerEntity operator = operators.getFirst();
            require(!table.round.active() && table.game.isRole(operator, OperatorRole.ROLE)
                    && SackGhostRules.isSackGhost(table.game.getRole(ghost)), "no round, the same roles");
            require(shop(operator).equals(List.of(
                            TeamFightShop.AMMO_ENTRY_ID + "@" + TeamFightRules.REFILL_PRICE,
                            TeamFightShop.ARMOR_ENTRY_ID + "@" + TeamFightRules.REFILL_PRICE,
                            TeamFightShop.LAUNCHER_ENTRY_ID + "@" + TeamFightRules.LAUNCHER_PRICE,
                            TeamFightShop.SMOKE_ROUND_ENTRY_ID + "@" + TeamFightRules.SMOKE_ROUND_PRICE)),
                    "outside a round an Operator's shop is the team fight's, unchanged: " + shop(operator));
            require(shop(ghost).equals(ghostShop) && shop(spirit).equals(spiritShop),
                    "the souls' shops are the same with and without a round: " + shop(ghost) + " / " + shop(spirit));
        }
        test.complete();
    }

    /**
     * The surface world: nobody in the round can hurt anybody, whatever the side; more than half of the living
     * members' votes end it, and so does its clock. The underworld then has the start command's time, at night and
     * in the rain.
     * 表世界：对局中的任何人都伤不了任何人，无论阵营；超过半数存活成员的投票会结束它，它的时钟耗尽亦然。随后的里世界采用开局命令的
     * 时间，夜晚并下雨。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theSurfaceIsHarmlessAndEndsByVoteOrTime(TestContext test) {
        try (Round table = new Round(test)) {
            List<ServerPlayerEntity> players = table.add(4);
            table.begin();
            table.finishInitialize();
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            ServerPlayerEntity operator = table.side(RainVillageSide.OPERATORS).getFirst();
            ServerPlayerEntity outsider = table.add(1).getFirst();
            require(table.round.onSurface() && table.time.getTime() == RainVillageRules.SURFACE_TICKS
                    && !table.world.getLevelProperties().isRaining(), "the round begins in the surface world, on its own clock");
            require(M67RoundService.openingRemaining(table.world) == RainVillageRules.SURFACE_TICKS,
                    "the M67 is locked for the surface");
            table.time.setTime(RainVillageRules.SURFACE_TICKS + 1200);
            require(M67RoundService.openingRemaining(table.world) == RainVillageRules.SURFACE_TICKS + 1200,
                    "for as long as the surface lasts");
            operator.getItemCooldownManager().set(SparkDlcItems.bombDrone(), RainVillageRules.SURFACE_TICKS);
            require(!SparkFactionApi.allowsPlayerAction(ghost, operator, KNIFE)
                            && !SparkFactionApi.allowsPlayerAction(operator, ghost, KNIFE),
                    "the sides cannot touch each other");
            GameFunctions.killPlayer(operator, false, ghost, KNIFE);
            require(!table.game.isPlayerDead(operator.getUuid()), "a kill on the surface is voided");

            RainVillagePhaseService.vote(outsider);
            RainVillagePhaseService.vote(players.get(0));
            RainVillagePhaseService.vote(players.get(1));
            RainVillagePhaseService.vote(players.get(1));
            table.tick(1);
            require(table.round.onSurface(), "two of four votes are not more than half");
            RainVillagePhaseService.vote(players.get(2));
            table.tick(1);
            require(table.round.inUnderworld() && !table.round.decided()
                            && table.time.getTime() == RainVillageRules.DEFAULT_MINUTES * 60 * 20,
                    "the third vote opens the underworld, which has the start command's time");
            require(table.world.getLevelProperties().isRaining() && table.world.getTimeOfDay() == 18000
                    && table.game.getFade() == RainVillageRules.SWITCH_FADE, "night and rain behind the fade");
            require(SparkFactionApi.allowsPlayerAction(ghost, operator, KNIFE), "the hunt is on");
            require(M67RoundService.openingRemaining(table.world) == 0
                    && !operator.getItemCooldownManager().isCoolingDown(SparkDlcItems.m67())
                    && !operator.getItemCooldownManager().isCoolingDown(SparkDlcItems.bombDrone()),
                    "with the M67 and the drones too");
        }
        try (Round table = new Round(test)) {
            table.add(2);
            table.begin();
            table.finishInitialize();
            table.time.setTime(0);
            table.tick(1);
            require(table.round.inUnderworld() && !table.round.decided() && table.time.hasTime(),
                    "the surface's clock running out opens the underworld and ends nothing");
        }
        test.complete();
    }

    /**
     * Each side begins the round at its own points, dealt out in turn; a point outside the play area is passed over
     * and a side without a usable one stays where it is.
     * 每个阵营开局时都来到自己的出生点，依次分配；游玩区域之外的点会被跳过，没有可用出生点的阵营留在原地。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theSidesBeginAtTheirSpawnPoints(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d base = Vec3d.ofBottomCenter(table.anchor);
            for (double dx : new double[]{1.0, 2.0}) {
                table.map.addSpawnPoint(RainVillageSide.OPERATORS, at(base.add(dx, 2, 0)));
            }
            table.map.addSpawnPoint(RainVillageSide.VENGEFUL_SOULS, at(base.add(500.0, 0, 0)));
            table.add(4);
            table.begin();
            table.finishInitialize();
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            int atFirst = 0;
            for (ServerPlayerEntity operator : table.side(RainVillageSide.OPERATORS)) {
                boolean first = operator.getPos().equals(base.add(1, 2, 0));
                atFirst += first ? 1 : 0;
                require(first || operator.getPos().equals(base.add(2, 2, 0)), "an Operator begins at an initial point");
            }
            require(atFirst == 2, "three Operators take the two points in turn: " + atFirst);
            require(ghost.getPos().y == base.y, "the soul has no usable point and stays");
        }
        test.complete();
    }

    /**
     * When the underworld opens every Operator stays where they stand, whatever points the map has for them, and the
     * souls are put back in their lair (owner 2026-12-15).
     * 里世界开启时，无论地图为干员设了哪些点，每名干员都留在原本所站之处，怨魂则被送回巢穴（所有者 2026-12-15）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theUnderworldMovesOnlyTheSoulsBackToTheLair(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d base = Vec3d.ofBottomCenter(table.anchor);
            Vec3d lair = base.add(3, 3, 3);
            table.map.setSouls(2);
            table.map.addSpawnPoint(RainVillageSide.OPERATORS, at(base.add(1, 2, 0)));
            table.map.addSpawnPoint(RainVillageSide.VENGEFUL_SOULS, at(lair));
            List<ServerPlayerEntity> players = table.add(4);
            table.begin();
            table.finishInitialize();
            for (ServerPlayerEntity soul : table.side(RainVillageSide.VENGEFUL_SOULS)) {
                require(soul.getPos().equals(lair), "a soul begins in the lair: " + soul.getPos());
            }
            for (int i = 0; i < players.size(); i++) {
                players.get(i).refreshPositionAndAngles(base.x + i, base.y, base.z + 2, 0, 0);
            }
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            for (int i = 0; i < players.size(); i++) {
                boolean soul = table.round.sideOf(players.get(i)) == RainVillageSide.VENGEFUL_SOULS;
                require(players.get(i).getPos().equals(soul ? lair : base.add(i, 0, 2)),
                        (soul ? "a soul is back in the lair: " : "an Operator stays: ") + players.get(i).getPos());
            }
        }
        test.complete();
    }

    /** A soul who comes back to life stands up in the lair. / 归来的怨魂在巢穴中站起。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aSoulComesBackInTheLair(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d base = Vec3d.ofBottomCenter(table.anchor);
            Vec3d lair = base.add(3, 3, 3);
            table.map.addSpawnPoint(RainVillageSide.VENGEFUL_SOULS, at(lair));
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            ghost.refreshPositionAndAngles(base.x, base.y, base.z, 0, 0);
            GameFunctions.killPlayer(ghost, true, table.side(RainVillageSide.OPERATORS).getFirst(), KNIFE, true);
            table.tick(RainVillageRules.GHOST_RETURN_TICKS);
            require(GameFunctions.isPlayerPlayingAndAlive(ghost) && ghost.getPos().equals(lair),
                    "the Sack Ghost is back in the lair: " + ghost.getPos());
        }
        test.complete();
    }

    /**
     * A killed Operator waits 15 seconds and comes back as a Vengeful Spirit: the souls' side, a spirit's coins, mana
     * and life, nothing of the Operator left. While waiting it is no spectator of everybody's health.
     * 被杀的干员等待 15 秒后以怨灵归来：怨魂阵营，怨灵的金币、魔力与生命，干员的一切都不再保留。等待期间它不是能看到所有人血量的旁观者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aKilledOperatorComesBackAsAVengefulSpirit(TestContext test) {
        try (Round table = new Round(test)) {
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            ServerPlayerEntity fallen = table.side(RainVillageSide.OPERATORS).getFirst();
            int spiritHp = table.soulHp(false);
            GameFunctions.killPlayer(fallen, true, ghost, KNIFE);
            require(table.game.isPlayerDead(fallen.getUuid()) && FinalDeaths.isSealed(fallen.getUuid())
                            && table.round.sideOf(fallen) == RainVillageSide.VENGEFUL_SOULS,
                    "the Operator is dead, a soul at once, and no other revival may have them");
            // For the next round; this one keeps what it began with. / 供下一局使用；本局沿用开局时的数值。
            table.settings.setPartMax(BodyPart.CHEST, 2 * table.settings.partMax(BodyPart.CHEST));
            require(fallen.isSpectator() && !BodyHealthSpectators.watches(fallen), "a waiting player watches no one's health");

            table.tick(RainVillageRules.SPIRIT_RETURN_TICKS - 1);
            require(table.game.isPlayerDead(fallen.getUuid()), "not a tick early");
            table.tick(1);
            require(GameFunctions.isPlayerPlayingAndAlive(fallen) && !fallen.isSpectator()
                            && table.game.getRole(fallen) == VengefulSpiritRole.ROLE
                            && table.round.sideOf(fallen) == RainVillageSide.VENGEFUL_SOULS,
                    "back in the round as a Vengeful Spirit");
            require(coins(fallen) == RainVillageRules.SPIRIT_COINS && count(fallen, WatheItems.KNIFE) == 0
                            && WitchPlayerComponent.KEY.get(fallen).getMana() == RainVillageRules.START_MANA,
                    "with a spirit's coins and mana and no Operator's kit");
            BodyHealthComponent body = BodyHealthComponent.KEY.get(fallen);
            VitalityComponent life = VitalityComponent.KEY.get(fallen);
            require(body.baseMaxHealth(BodyPart.CHEST) == BodyPart.CHEST.maxHealth() && life.hp() == life.maxHp()
                            && life.maxHp() == spiritHp, "with a spirit's life: " + life.hp());
            require(table.world.getEntitiesByClass(PlayerBodyEntity.class, new Box(table.anchor).expand(16.0),
                    corpse -> fallen.getUuid().equals(corpse.getPlayerUuid())).isEmpty(), "and no corpse left");
            table.tick(1);
            require(!table.round.decided(), "Operators are left");
        }
        test.complete();
    }

    /**
     * The Sack Ghost's stage follows the underworld's clock. Killed, it comes back after 30 seconds as the Sack Ghost
     * with its coins, a full life, its start arts and the stage the clock has reached; its realm cooldown and the
     * Shroud it has drawn are not forgotten, and mana it lost on the way is given again.
     * 布袋鬼的阶段跟随里世界的时钟。被杀后 30 秒仍以布袋鬼归来，保留金币，生命全满，带着开局诡物，并处于时钟对应的阶段；里世界冷却与
     * 已抽到的隐身不会被忘记，途中失去的魔力会重新给予。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theSackGhostComesBackAsItself(TestContext test) {
        try (Round table = new Round(test)) {
            table.add(4);
            table.begin();
            table.finishInitialize();
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            table.tick(1);
            require(state.stage() == 1, "the surface raises no stage");
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            table.tick(1);
            require(state.stage() == 2, "stage 2 as soon as the underworld opens: " + state.stage());

            PlayerShopComponent.KEY.get(ghost).setBalance(77);
            state.setRealmCooldown(900);
            state.setShroudDrawn(true);
            GameFunctions.killPlayer(ghost, true, table.side(RainVillageSide.OPERATORS).getFirst(), KNIFE, true);
            // What the role's own ticker does to a dead ghost. / 职业自身的计时器对死去的布袋鬼所做的。
            SackGhostService.reset(ghost);
            WitchPlayerComponent.KEY.get(ghost).clearMana();
            table.time.setTime(table.time.resetTime / 2);
            table.tick(RainVillageRules.GHOST_RETURN_TICKS - 1);
            require(table.game.isPlayerDead(ghost.getUuid()) && !table.round.decided(),
                    "a soul on its way back keeps the round going");
            table.tick(1);
            VitalityComponent life = VitalityComponent.KEY.get(ghost);
            require(GameFunctions.isPlayerPlayingAndAlive(ghost) && SackGhostRules.isSackGhost(table.game.getRole(ghost))
                    && coins(ghost) == 77, "the same Sack Ghost with its coins: " + coins(ghost));
            require(life.hp() == life.maxHp() && life.shield() == life.maxShield()
                    && life.maxHp() == table.soulHp(true), "a full life: " + life.hp());
            require(state.stage() == 3 && state.announcedStage() == 3, "the clock's stage, not told as news: " + state.stage());
            // The test world's own clock stands still while the round's ticks are driven by hand.
            // 手动推进对局刻时，测试世界自身的时钟并不走动。
            require(state.realmCooldown() == 900 && state.shroudDrawn(),
                    "its death shortens no cooldown: " + state.realmCooldown());
            require(count(ghost, SparkDlcItems.ghostArt(GhostArt.VEIL)) == 1
                            && count(ghost, SparkDlcItems.ghostArt(GhostArt.PUSH)) == 1
                            && WitchPlayerComponent.KEY.get(ghost).getMana() == RainVillageRules.START_MANA,
                    "with its start arts and mana");
        }
        test.complete();
    }

    /**
     * Whoever joins in the middle of the round is a Vengeful Spirit five seconds later. A Sack Ghost who left, which
     * queues nothing by itself, comes back as the Sack Ghost when joining again.
     * 对局中途加入的人五秒后成为怨灵。离开的布袋鬼本身不会排队，重新加入后仍以布袋鬼归来。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void whoJoinsLaterBecomesAVengefulSpirit(TestContext test) {
        try (Round table = new Round(test)) {
            table.map.setSouls(2);
            table.add(4);
            table.begin();
            table.finishInitialize();
            ServerPlayerEntity joiner = table.add(1).getFirst();
            joiner.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            RainVillageRevivalService.afterJoin(joiner, table.world);
            require(!BodyHealthSpectators.watches(joiner) && !GameFunctions.isPlayerPlayingAndAlive(joiner),
                    "a joiner waits, and watches no one's health");
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            GameFunctions.killPlayer(ghost, false, null, GameConstants.DeathReasons.ESCAPED, true);
            require(!table.round.waiting().containsKey(ghost.getUuid()), "leaving queues nothing");
            RainVillageRevivalService.afterJoin(ghost, table.world);

            table.tick(RainVillageRules.JOIN_RETURN_TICKS);
            require(GameFunctions.isPlayerPlayingAndAlive(joiner) && table.game.getRole(joiner) == VengefulSpiritRole.ROLE
                            && VitalityComponent.KEY.get(joiner).maxHp() == table.soulHp(false),
                    "the joiner plays as a Vengeful Spirit, sized by the round's start");
            require(GameFunctions.isPlayerPlayingAndAlive(ghost) && SackGhostRules.isSackGhost(table.game.getRole(ghost)),
                    "the Sack Ghost is still the Sack Ghost");
        }
        test.complete();
    }

    /** Leaving stops the wait and joining again goes on with it. / 离开会让等待停住，重新加入后继续。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void leavingAndJoiningAgainShortensNoWait(TestContext test) {
        try (Round table = new Round(test)) {
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            ServerPlayerEntity fallen = table.side(RainVillageSide.OPERATORS).getFirst();
            GameFunctions.killPlayer(fallen, false, null, KNIFE);
            table.tick(20);
            online(table.world.getServer()).remove(fallen.getUuid());
            table.tick(RainVillageRules.SPIRIT_RETURN_TICKS);
            online(table.world.getServer()).put(fallen.getUuid(), fallen);
            RainVillageRevivalService.afterJoin(fallen, table.world);

            table.tick(RainVillageRules.SPIRIT_RETURN_TICKS - 20 - 1);
            require(table.game.isPlayerDead(fallen.getUuid()), "the rest of the wait was kept");
            table.tick(1);
            require(GameFunctions.isPlayerPlayingAndAlive(fallen), "and is all that was left of it");
        }
        test.complete();
    }

    /**
     * The underworld's time up is the souls' win, with whoever still waits to become one. No soul left at all is the
     * Operators', but only after the grace: a Sack Ghost back within it plays on.
     * 里世界时间耗尽为怨魂获胜，仍在等待成为怨魂的人也算在内。一名怨魂也不剩为干员获胜，但要等过宽限时间：在此之内回来的布袋鬼继续游戏。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theTimeOrTheLastSoulLeavingEndsTheRound(TestContext test) {
        try (Round table = new Round(test)) {
            // More souls than the players allow: one Operator is kept. / 设定的怨魂数超过玩家所能容纳的：保留一名干员。
            table.map.setSouls(9);
            table.add(3);
            table.begin();
            table.finishInitialize();
            require(table.side(RainVillageSide.OPERATORS).size() == 1, "three players keep one Operator");
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            table.tick(3);
            require(!table.round.decided(), "with time left the round goes on");
            ServerPlayerEntity joiner = table.add(1).getFirst();
            joiner.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            RainVillageRevivalService.afterJoin(joiner, table.world);
            table.time.setTime(0);
            table.tick(1);
            require(table.round.decided() && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                            && winners(table.results).equals(uuids(table.side(RainVillageSide.VENGEFUL_SOULS))),
                    "the time running out is the souls' win: " + winners(table.results));
            require(table.results.getPlayers().stream().anyMatch(row -> row.player().getId().equals(joiner.getUuid())
                    && row.wasDead()), "a joiner still waiting has a row, and not a living one");
            requireEndText(table, "announcement.win.rain_village.vengeful_souls", "rain_village.time_up");
        }
        try (Round table = new Round(test)) {
            table.add(3);
            table.begin();
            table.finishInitialize();
            ServerPlayerEntity ghost = table.withRole(SparkDlcRoles.sackGhost()).getFirst();
            GameFunctions.killPlayer(ghost, false, null, GameConstants.DeathReasons.ESCAPED, true);
            table.tick(RainVillageRules.AWAY_GRACE_TICKS);
            RainVillageRevivalService.afterJoin(ghost, table.world);
            table.tick(RainVillageRules.JOIN_RETURN_TICKS + 1);
            require(!table.round.decided() && GameFunctions.isPlayerPlayingAndAlive(ghost),
                    "back within the grace the Sack Ghost plays on");

            GameFunctions.killPlayer(ghost, false, null, GameConstants.DeathReasons.ESCAPED, true);
            table.tick(RainVillageRules.AWAY_GRACE_TICKS);
            require(!table.round.decided(), "the grace begins anew");
            table.tick(1);
            require(table.round.decided()
                            && winners(table.results).equals(uuids(table.side(RainVillageSide.OPERATORS))),
                    "the only soul left the server for good: the Operators win");
            requireEndText(table, "announcement.win.rain_village.operators", "rain_village.operators");
        }
        test.complete();
    }

    // ---- helpers / 辅助 ----

    // ---- the rite / 仪式 ----

    /**
     * An Operator who kneels at a dead one's place for ten seconds in all releases them and carries the keepsake. It
     * does not run on the surface, keeps its progress while nobody kneels and is no faster with two.
     * 干员在亡魂所在地累计蹲下十秒即可超度并携带其信物。表世界里不推进，无人蹲下时进度保留，两个人也不会更快。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void kneelingReleasesADeadOneAndKeepsItsProgress(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d place = table.setUpRite(RainVillageRelic.SHUTTLE);
            table.add(4);
            table.begin();
            table.finishInitialize();
            List<ServerPlayerEntity> operators = table.side(RainVillageSide.OPERATORS);
            ServerPlayerEntity first = operators.get(0);
            ServerPlayerEntity second = operators.get(1);
            require(table.rite.hasObjectives() && table.rite.relics().size() == 1, "the map's one keepsake is in play");
            stand(first, place.add(2.5, 0, 0), true);
            table.tick(50);
            require(table.rite.releaseTicks(RainVillageRelic.SHUTTLE) == 0, "nobody is released on the surface");

            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            stand(second, place, true);
            table.tick(RainVillageRules.RELEASE_TICKS - 1);
            first.setSneaking(false);
            stand(second, place.add(RainVillageRules.RITE_RADIUS + 0.5, 0, 0), true);
            table.tick(50);
            require(table.relic(RainVillageRelic.SHUTTLE).state() == RainVillageRiteComponent.State.BOUND
                            && table.rite.releaseTicks(RainVillageRelic.SHUTTLE) == RainVillageRules.RELEASE_TICKS - 1,
                    "one tick short, and it stays so while nobody kneels in reach: "
                            + table.rite.releaseTicks(RainVillageRelic.SHUTTLE));
            first.setSneaking(true);
            table.tick(1);
            require(first.getUuid().equals(table.relic(RainVillageRelic.SHUTTLE).carrier()),
                    "the last tick releases the dead one: " + table.relic(RainVillageRelic.SHUTTLE));
        }
        test.complete();
    }

    /** A soul neither releases a dead one nor picks a keepsake up. / 怨魂既不能超度亡魂，也不能捡起信物。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aSoulCannotTouchTheRite(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d place = table.setUpRite(RainVillageRelic.SHUTTLE);
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            stand(table.side(RainVillageSide.VENGEFUL_SOULS).getFirst(), place, true);
            table.tick(RainVillageRules.RELEASE_TICKS);
            require(table.rite.releaseTicks(RainVillageRelic.SHUTTLE) == 0, "a soul releases nobody");
            table.rite.carry(table.relic(RainVillageRelic.SHUTTLE), UUID.randomUUID());
            table.tick(2);
            require(table.relic(RainVillageRelic.SHUTTLE).state() == RainVillageRiteComponent.State.FALLEN,
                    "and leaves a fallen keepsake where it lies: " + table.relic(RainVillageRelic.SHUTTLE));
        }
        test.complete();
    }

    /**
     * A killed carrier's keepsake falls where they last stood on the ground inside the play area, and the next
     * Operator who comes close has it.
     * 被杀的携带者，其信物掉落在其最后站立的、位于游玩区域内的地面上；下一个走近的干员会得到它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aKilledCarriersKeepsakeFallsAndIsPickedUp(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d place = table.setUpRite(RainVillageRelic.SHUTTLE);
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            ServerPlayerEntity carrier = table.side(RainVillageSide.OPERATORS).get(0);
            ServerPlayerEntity other = table.side(RainVillageSide.OPERATORS).get(1);
            table.rite.carry(table.relic(RainVillageRelic.SHUTTLE), carrier.getUuid());
            Vec3d stood = place.add(4, 0, 4);
            stand(carrier, stood, false);
            table.tick(1);
            stand(carrier, stood.add(100, 0, 0), false);
            table.tick(1);
            stand(carrier, stood.add(0, 5, 2), false);
            carrier.setOnGround(false);
            table.tick(1);
            GameFunctions.killPlayer(carrier, true, table.withRole(SparkDlcRoles.sackGhost()).getFirst(), KNIFE);
            table.tick(1);
            RainVillageRiteComponent.RelicView fallen = table.relic(RainVillageRelic.SHUTTLE);
            require(fallen.state() == RainVillageRiteComponent.State.FALLEN && stood.equals(fallen.position())
                    && fallen.carrier() == null, "it lies where the carrier last stood in the village: " + fallen);
            stand(other, stood.add(1, 0, 0), false);
            table.tick(1);
            require(other.getUuid().equals(table.relic(RainVillageRelic.SHUTTLE).carrier()),
                    "the next Operator picks it up: " + table.relic(RainVillageRelic.SHUTTLE));
        }
        test.complete();
    }

    /**
     * Offering takes three seconds at the altar without a break. Once everything is offered, twenty seconds there in
     * all end the round as the Operators' win.
     * 供奉需要在祭坛不间断地停留三秒。全部供上之后，在那里累计停留二十秒，对局即以干员获胜结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theOfferingAndTheFinaleAtTheAltar(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d place = table.setUpRite(RainVillageRelic.SHUTTLE, RainVillageRelic.LEDGER);
            table.add(4);
            table.begin();
            table.finishInitialize();
            RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
            Set<UUID> operators = uuids(table.side(RainVillageSide.OPERATORS));
            ServerPlayerEntity carrier = table.side(RainVillageSide.OPERATORS).get(0);
            ServerPlayerEntity other = table.side(RainVillageSide.OPERATORS).get(1);
            table.rite.carry(table.relic(RainVillageRelic.SHUTTLE), carrier.getUuid());
            table.rite.carry(table.relic(RainVillageRelic.LEDGER), carrier.getUuid());
            stand(carrier, table.rite.altar(), true);
            table.tick(RainVillageRules.OFFER_TICKS - 1);
            carrier.setSneaking(false);
            table.tick(1);
            carrier.setSneaking(true);
            table.tick(RainVillageRules.OFFER_TICKS - 1);
            require(table.rite.count(RainVillageRiteComponent.State.OFFERED) == 0, "a break starts the offering anew");
            table.tick(1);
            require(table.rite.allOffered(), "three seconds offer everything carried: " + table.rite.relics());

            table.tick(RainVillageRules.FINALE_TICKS - 1);
            stand(carrier, place, false);
            table.tick(50);
            require(!table.round.decided(), "a tick is missing");
            stand(other, table.rite.altar(), true);
            table.tick(1);
            require(table.round.decided() && winners(table.results).equals(operators)
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "the finale is won by the Operators, its progress kept: " + winners(table.results));
            requireEndText(table, "announcement.win.rain_village.operators", "rain_village.operators");
            table.finishFinalize();
            require(!table.rite.hasObjectives() && table.rite.altar() == null, "the objectives end with the round");
        }
        test.complete();
    }

    /**
     * Without a usable altar, or without a usable place, a round has no objectives and runs on, even where the world
     * still holds those of an unfinished round.
     * 没有可用的祭坛或没有可用的位置时，对局没有目标，照常进行；即使世界里还留着一局未完成对局的目标也是如此。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aMapWithoutPlacesPlaysWithoutObjectives(TestContext test) {
        for (boolean altar : new boolean[]{false, true}) {
            try (Round table = new Round(test)) {
                table.setUpRite(RainVillageRelic.SHUTTLE);
                RainVillageRiteService.begin(table.world);
                require(table.rite.hasObjectives(), "an unfinished round left its objectives");
                Vec3d outside = table.map.altar().add(500, 0, 0);
                if (altar) {
                    table.map.setRelicPlace(RainVillageRelic.SHUTTLE, outside);
                } else {
                    table.map.setAltar(outside);
                }
                table.add(4);
                table.begin();
                table.finishInitialize();
                RainVillagePhaseService.enterUnderworld(table.world, table.game, table.round);
                table.side(RainVillageSide.OPERATORS).getFirst().setSneaking(true);
                table.tick(5);
                require(!table.rite.hasObjectives() && !table.rite.allOffered() && !table.round.decided(),
                        "no objectives, and the round goes on");
            }
        }
        test.complete();
    }

    /** The map's places and a running rite, progress included, survive a save and load. / 地图的位置与进行中的仪式（包括进度）经得起存档与读档。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void theRiteSurvivesASaveAndLoad(TestContext test) {
        try (Round table = new Round(test)) {
            Vec3d place = table.setUpRite(RainVillageRelic.values());
            RainVillageMapComponent map = reload(table.map, new RainVillageMapComponent(table.world), table.lookup);
            require(table.map.altar().equals(map.altar()) && place.equals(map.relicPlace(RainVillageRelic.MEDICINE_BOWL)),
                    "the map keeps its altar and its places");
            table.add(4);
            table.begin();
            UUID carrier = table.side(RainVillageSide.OPERATORS).getFirst().getUuid();
            table.rite.carry(table.relic(RainVillageRelic.SHUTTLE), carrier);
            table.rite.offerAll(carrier);
            table.rite.carry(table.relic(RainVillageRelic.TALISMAN), carrier);
            table.rite.fall(RainVillageRelic.TALISMAN);
            table.rite.carry(table.relic(RainVillageRelic.LEDGER), carrier);
            table.rite.setFallPosition(RainVillageRelic.LEDGER, place.add(1, 0, 0));
            table.rite.addRelease(RainVillageRelic.PAPER_BRIDE);
            table.rite.addFinale();
            RainVillageRiteComponent loaded = reload(table.rite, new RainVillageRiteComponent(table.world),
                    table.lookup);
            require(loaded.relics().equals(table.rite.relics()) && loaded.altar().equals(table.rite.altar()),
                    "every keepsake is where it was: " + loaded.relics());
            require(loaded.releaseTicks(RainVillageRelic.PAPER_BRIDE) == 1 && loaded.addFinale() == 2,
                    "with the progress made");
            loaded.fall(RainVillageRelic.LEDGER);
            require(loaded.relics().stream().anyMatch(view -> view.relic() == RainVillageRelic.LEDGER
                    && place.add(1, 0, 0).equals(view.position())), "and a carried one falls where it would have");
        }
        test.complete();
    }

    /** Only an Operator's client is sent the altar, the positions and the carriers. / 只有干员的客户端会收到祭坛、位置与携带者。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = ROUND_BATCH)
    public void aSoulIsSentNoPositions(TestContext test) {
        try (Round table = new Round(test)) {
            table.setUpRite(RainVillageRelic.SHUTTLE, RainVillageRelic.LEDGER);
            table.add(4);
            table.begin();
            ServerPlayerEntity operator = table.side(RainVillageSide.OPERATORS).getFirst();
            table.rite.carry(table.relic(RainVillageRelic.LEDGER), operator.getUuid());
            RainVillageRiteComponent told = table.clientOf(operator);
            require(told.relics().equals(table.rite.relics()) && table.rite.altar().equals(told.altar()),
                    "an Operator is sent everything: " + told.relics());
            RainVillageRiteComponent soul = table.clientOf(table.side(RainVillageSide.VENGEFUL_SOULS).getFirst());
            require(soul.hasObjectives() && soul.altar() == null && soul.relics().equals(List.of(
                    new RainVillageRiteComponent.RelicView(RainVillageRelic.SHUTTLE,
                            RainVillageRiteComponent.State.BOUND, null, null),
                    new RainVillageRiteComponent.RelicView(RainVillageRelic.LEDGER,
                            RainVillageRiteComponent.State.CARRIED, null, null))),
                    "a soul is sent the states alone: " + soul.altar() + ", " + soul.relics());
        }
        test.complete();
    }

    private static void stand(ServerPlayerEntity player, Vec3d pos, boolean kneeling) {
        player.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        player.setOnGround(true);
        player.setSneaking(kneeling);
    }

    private static void requireEndText(Round table, String titleKey, String linePath) {
        Text title = RainVillageEndText.title(table.results);
        require(title != null && title.getContent() instanceof TranslatableTextContent text
                        && text.getKey().equals(titleKey) && linePath.equals(RainVillageEndText.linePath(table.results)),
                "the end screen names the winning side and why: " + title + ", "
                        + RainVillageEndText.linePath(table.results));
    }

    private static int coins(ServerPlayerEntity player) {
        return PlayerShopComponent.KEY.get(player).getBalance();
    }

    /** A map saved with one spawn point in each of the named lists. / 在每个给定名字的列表中各存有一个出生点的地图。 */
    private static RainVillageMapComponent withLists(ServerWorld world, Map<String, SpawnPoint> points) {
        NbtCompound lists = new NbtCompound();
        points.forEach((name, point) -> lists.put(name, SpawnPoint.writeList(List.of(point))));
        NbtCompound saved = new NbtCompound();
        saved.put("SpawnPoints", lists);
        RainVillageMapComponent map = new RainVillageMapComponent(world);
        map.readFromNbt(saved, world.getRegistryManager());
        return map;
    }

    private static SpawnPoint at(Vec3d pos) {
        return new SpawnPoint(pos.x, pos.y, pos.z, 0.0F, 0.0F);
    }

    /** The player manager's own lists, for which it has no public way in. / 玩家管理器自身的列表，没有公开的写入途径。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(MinecraftServer server) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(server.getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", failure);
        }
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    /** The shop Wathe builds for the player, as {@code id@price} in order. / Wathe 为该玩家构建的商店，按顺序以 {@code id@价格} 表示。 */
    private static List<String> shop(ServerPlayerEntity player) {
        List<String> entries = new ArrayList<>();
        for (ShopEntry entry : ShopUtils.getShopEntriesForPlayer(player)) {
            entries.add(entry.id() + "@" + entry.price());
        }
        return entries;
    }

    /**
     * A second world of the server, with no round of either mode in it. The game-test server has the Nether and the
     * End, so a test that needs one fails rather than skips when there is none.
     * 服务器的第二个世界，其中没有这两种模式的对局。游戏测试服务器带有下界与末地，因此需要第二个世界的测试在找不到时会失败而
     * 不是跳过。
     */
    private static ServerWorld anotherWorld(ServerWorld world) {
        for (ServerWorld other : world.getServer().getWorlds()) {
            if (other != world) {
                require(!RainVillageRoundComponent.KEY.get(other).active()
                                && !TeamFightRoundComponent.KEY.get(other).active(),
                        "no round runs in " + other.getRegistryKey().getValue());
                return other;
            }
        }
        throw new GameTestException("the game-test server has a second world");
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
     * play area around the test, the mode's map at its defaults, the server-wide body-health switch off and owed by
     * nobody, and every global the round touches (the switch and its debt among them) remembered so that
     * {@link #close} puts it back.
     * 测试世界上的一张祈雨村牌桌：开启祈雨村模式、清空身份表、计时器留有时间、游玩区域围绕测试所在处、本模式的地图取默认值、
     * 全服部位血量开关关闭且无人欠账，并记住对局会触及的每个全局状态（包括开关及其欠账），由 {@link #close} 恢复。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameMode mode;
        final RainVillageRoundComponent round;
        final RainVillageMapComponent map;
        final RainVillageRiteComponent rite;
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
        private final NbtCompound previousHealth = new NbtCompound();
        private final NbtCompound previousTrain = new NbtCompound();
        private final long previousTimeOfDay;
        private final boolean previousRain;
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
            rite = RainVillageRiteComponent.KEY.get(world);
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
            healthMode.writeToNbt(previousHealth, lookup);
            TrainWorldComponent.KEY.get(world).writeToNbt(previousTrain, lookup);
            previousTimeOfDay = world.getTimeOfDay();
            previousRain = world.getLevelProperties().isRaining();
            previousHealthMode = healthMode.isEnabled();

            game.clearRoleMap();
            game.setGameMode(mode);
            require(RainVillageService.isRainVillage(game), "the table plays the Rain-Prayer Village mode");
            // Without time on Wathe's clock the first tick would end the round. / Wathe 计时器上没有时间的话，第一刻就会结束对局。
            time.setResetTime(RainVillageRules.DEFAULT_MINUTES * 60 * 20);
            time.reset();
            map.readFromNbt(new NbtCompound(), lookup);
            settings.readFromNbt(new NbtCompound(), lookup);
            // The round is played where the test stands. / 对局就在测试所在处进行。
            areas.setPlayArea(new Box(anchor).expand(32.0));
            areas.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(
                    Vec3d.ofBottomCenter(anchor), 0.0F, 0.0F));
            // The explicit setting: off, and nothing owed. / 明确的设定：关闭，且没有欠账。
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
                online(world.getServer()).put(player.getUuid(), player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        /**
         * Sets up the altar and the places of {@code relics}, ten blocks apart and away from where players are added;
         * returns the first place.
         * 设置祭坛与 {@code relics} 的位置，彼此相隔十格，且远离玩家加入的地方；返回第一个位置。
         */
        Vec3d setUpRite(RainVillageRelic... relics) {
            Vec3d base = Vec3d.ofBottomCenter(anchor);
            map.setAltar(base.add(-15, 0, -15));
            for (int i = 0; i < relics.length; i++) {
                map.setRelicPlace(relics[i], base.add(15, 0, 10 * (i % 3)).add(0, 10 * (i / 3), 0));
            }
            return map.relicPlace(relics[0]);
        }

        RainVillageRiteComponent.RelicView relic(RainVillageRelic relic) {
            for (RainVillageRiteComponent.RelicView view : rite.relics()) {
                if (view.relic() == relic) {
                    return view;
                }
            }
            throw new GameTestException(relic + " is not in play");
        }

        /** What the client of {@code player} knows of the rite. / {@code player} 的客户端所知道的仪式。 */
        RainVillageRiteComponent clientOf(ServerPlayerEntity player) {
            RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
            rite.writeSyncPacket(buf, player);
            RainVillageRiteComponent client = new RainVillageRiteComponent(world);
            client.applySyncPacket(buf);
            require(buf.readableBytes() == 0, "the packet is read to its end");
            buf.release();
            return client;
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

        /** A soul's HP in this round with the default Operator. / 本局中以默认干员计算的怨魂血量。 */
        int soulHp(boolean sackGhost) {
            return RainVillageRules.soulHp(BodyHealthRules.total(settings.partMax()), sackGhost, round.startPlayers());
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
            for (ServerPlayerEntity player : connected) {
                // What Wathe's finalize does for every player: ends whatever a role kept on them.
                // Wathe 收尾时对每名玩家所做的：结束身份留在他们身上的一切。
                try {
                    ResetPlayer.EVENT.invoker().onReset(player);
                } catch (RuntimeException failure) {
                    LOGGER.warn("Rain-Prayer Village test clean-up: ResetPlayer failed", failure);
                }
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
                online(world.getServer()).remove(player.getUuid());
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
            TrainWorldComponent.KEY.get(world).readFromNbt(previousTrain, lookup);
            world.setTimeOfDay(previousTimeOfDay);
            world.setWeather(0, 0, previousRain, false);
            // The switch first, which tells the clients; then the saved form, which puts the debt back as well.
            // 先恢复开关，这会通知客户端；再读回存档形式，把欠账也一并恢复。
            healthMode.setEnabled(previousHealthMode);
            healthMode.readFromNbt(previousHealth, lookup);
        }
    }
}
