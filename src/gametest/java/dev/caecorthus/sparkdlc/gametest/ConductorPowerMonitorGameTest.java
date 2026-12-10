package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.block.JunctionBoxBlock;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.sabotage.EnginePhase;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxCircuit;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxService;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxState;
import dev.caecorthus.sparkdlc.sabotage.LightsSabotageService;
import dev.caecorthus.sparkdlc.sabotage.OutageMode;
import dev.caecorthus.sparkdlc.sabotage.PowerMonitorTabletSnapshots;
import dev.caecorthus.sparkdlc.sabotage.SabotageType;
import dev.caecorthus.sparkdlc.sabotage.SabotageWorldComponent;
import dev.caecorthus.sparkdlc.tablet.TabletChannelResolver;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletShopRules;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot.PowerRow;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModItems;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Conductor's tablet power monitor (owner 2026-12-09): who gets the section, and that its rows follow the junction
 * boxes, the lights and the engine. The round is faked inside one server task, like {@code AnyHolderToolsGameTest}.
 * 列车长的平板配电监控（所有者 2026-12-09）：谁拥有该分区，以及其中各行随接线箱、灯光与动力变化。对局在同一个服务器任务内伪造，
 * 与 AnyHolderToolsGameTest 相同。
 */
public final class ConductorPowerMonitorGameTest implements FabricGameTest {
    /**
     * A living real Conductor gets the section and its grant line; a civilian does not, and nobody does outside a round.
     * 存活的真实列车长拥有该分区和它的发放提示；平民没有，对局之外谁都没有。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyALivingConductorGetsThePowerMonitor(TestContext context) {
        ServerWorld world = context.getWorld();
        Role conductorRole = conductorRole();
        TestPlayer conductor = TestPlayer.create(world, "power-conductor");
        TestPlayer civilian = TestPlayer.create(world, "power-civilian");

        check(!TabletChannelResolver.features(conductor).contains(TabletFeature.POWER_MONITOR),
                "nobody has the power monitor outside a round");
        check(PowerMonitorTabletSnapshots.hasPowerMonitor(conductorRole, false, true)
                        && PowerMonitorTabletSnapshots.hasPowerMonitor(WatheRoles.CIVILIAN, true, true),
                "a living Conductor, or a Coroner disguised as one, has the power monitor");
        check(!PowerMonitorTabletSnapshots.hasPowerMonitor(conductorRole, false, false)
                        && !PowerMonitorTabletSnapshots.hasPowerMonitor(WatheRoles.CIVILIAN, false, true)
                        && !PowerMonitorTabletSnapshots.hasPowerMonitor(null, false, true),
                "a dead Conductor and every other role have none");
        check(TabletShopRules.grantMessageKeys(Set.of(), false, false, false, true)
                        .equals(List.of(TabletShopRules.CONDUCTOR_GRANTED_KEY))
                        && !TabletShopRules.grantMessageKeys(Set.of(), false, true, true, false)
                        .contains(TabletShopRules.CONDUCTOR_GRANTED_KEY),
                "only a real Conductor is told about the power monitor");

        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(conductor, conductorRole);
        roles.put(civilian, WatheRoles.CIVILIAN);
        inRound(world, roles, () -> {
            check(TabletChannelResolver.features(conductor).contains(TabletFeature.POWER_MONITOR),
                    "a Conductor in a round gets the power monitor");
            check(!TabletChannelResolver.features(civilian).contains(TabletFeature.POWER_MONITOR),
                    "a civilian gets no power monitor");
        });
        context.complete();
    }

    /**
     * The rows follow a junction box going closed, pried open, hacked and repaired, a lights outage starting and
     * ending, and the engine; the engine card and engine boxes exist only on a map with engine units. A civilian's
     * snapshot carries no power row at all.
     * 各行随接线箱的完好、被撬开、被入侵与修好而变化，随灯光熄灯的开始与结束而变化，也随动力变化；只有带动力装置的地图才有动力卡片
     * 与动力接线箱。平民的快照里一行配电内容都没有。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePowerMonitorFollowsTheBoxesTheLightsAndTheEngine(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos lightsBox = placeBox(context, new BlockPos(2, 2, 4), JunctionBoxCircuit.LIGHTS);
        BlockPos engineBox = placeBox(context, new BlockPos(4, 2, 4), JunctionBoxCircuit.ENGINE);
        // Decoration: wired to nothing, never listed. / 装饰用：不接入任何系统，从不列出。
        BlockPos plainBox = placeBox(context, new BlockPos(6, 2, 4), JunctionBoxCircuit.NONE);
        TestPlayer conductor = TestPlayer.create(world, "power-conductor");
        TestPlayer civilian = TestPlayer.create(world, "power-civilian");
        for (TestPlayer player : List.of(conductor, civilian)) {
            player.getInventory().setStack(0, new ItemStack(SparkDlcItems.tablet()));
        }
        SabotageWorldComponent sabotage = SabotageWorldComponent.KEY.get(world);
        int lights = SabotageType.LIGHTS.wire();
        int engine = SabotageType.ENGINE.wire();

        Map<ServerPlayerEntity, Role> roles = new LinkedHashMap<>();
        roles.put(conductor, conductorRole());
        roles.put(civilian, WatheRoles.CIVILIAN);
        inRound(world, roles, () -> {
            try {
                check(PowerMonitorTabletSnapshots.rows(world).isEmpty(), "no reading before the map is scanned");

                // No engine unit: lights only. / 没有动力装置：只有灯光。
                sabotage.markMapReady(List.of(lightsBox, engineBox, plainBox), List.of(), List.of());
                expect(world, "a map without engine units",
                        PowerRow.system(lights, PowerRow.NORMAL),
                        PowerRow.box(lights, 1, PowerRow.NORMAL));

                sabotage.markMapReady(List.of(lightsBox, engineBox, plainBox), List.of(), List.of(plainBox.up()));
                expect(world, "everything intact",
                        PowerRow.system(lights, PowerRow.NORMAL),
                        PowerRow.system(engine, PowerRow.NORMAL),
                        PowerRow.box(lights, 1, PowerRow.NORMAL),
                        PowerRow.box(engine, 1, PowerRow.NORMAL));

                BlockState closed = world.getBlockState(lightsBox);
                BlockState pried = closed.with(JunctionBoxBlock.STATE, JunctionBoxState.BROKEN);
                world.setBlockState(lightsBox, pried);
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.box(lights, 1, PowerRow.BOX_BROKEN)),
                        "a pried box reads as pried open: " + PowerMonitorTabletSnapshots.rows(world));
                world.setBlockState(lightsBox, closed.with(JunctionBoxBlock.STATE, JunctionBoxState.HACKED));
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.box(lights, 1, PowerRow.BOX_HACKED)),
                        "a hacked box reads as hacked: " + PowerMonitorTabletSnapshots.rows(world));
                // The repair tool works for whoever holds it. / 维修工具谁拿着谁能用。
                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.REPAIR_TOOL));
                JunctionBoxService.onRepair(civilian, lightsBox, world.getBlockState(lightsBox));
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.box(lights, 1, PowerRow.NORMAL)),
                        "a repaired box reads as intact again: " + PowerMonitorTabletSnapshots.rows(world));

                sabotage.startOutage(SabotageType.LIGHTS, OutageMode.REPAIR, world.getTime(), null, "", false, false);
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.system(lights, PowerRow.LIGHTS_OUT)),
                        "a lights outage reads as power out: " + PowerMonitorTabletSnapshots.rows(world));
                LightsSabotageService.finish(world, sabotage, LightsSabotageService.EndReason.EXPIRED, null);
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.system(lights, PowerRow.NORMAL)),
                        "the lights read as normal once the outage ends: " + PowerMonitorTabletSnapshots.rows(world));

                sabotage.startOutage(SabotageType.ENGINE, OutageMode.REPAIR, world.getTime(), null, "", false, false);
                sabotage.setEngineTriggeredAt(world.getTime());
                check(PowerMonitorTabletSnapshots.rows(world)
                                .contains(PowerRow.system(engine, EnginePhase.CRITICAL.wire())),
                        "a damaged engine reads as damaged: " + PowerMonitorTabletSnapshots.rows(world));
                sabotage.endOutage();
                sabotage.clearEngine();
                check(PowerMonitorTabletSnapshots.rows(world).contains(PowerRow.system(engine, PowerRow.NORMAL)),
                        "the engine reads as normal once it is repaired");

                // What each viewer is sent. / 每个查看者实际收到的内容。
                Map<UUID, TabletChannelResolver.Access> roster =
                        TabletChannelResolver.roster(List.<ServerPlayerEntity>of(conductor, civilian));
                TabletSnapshot forConductor = TabletStateService.buildSnapshot(conductor, roster);
                TabletSnapshot forCivilian = TabletStateService.buildSnapshot(civilian, roster);
                check(forConductor.hasFeature(TabletFeature.POWER_MONITOR)
                                && forConductor.power().equals(PowerMonitorTabletSnapshots.rows(world)),
                        "the Conductor's snapshot carries the power rows: " + forConductor.power());
                check(!forCivilian.hasFeature(TabletFeature.POWER_MONITOR) && forCivilian.power().isEmpty(),
                        "a civilian's snapshot carries no power row: " + forCivilian.power());
            } finally {
                JunctionBoxService.clear(world);
                sabotage.clearRoundState();
            }
        });
        context.complete();
    }

    private static void expect(ServerWorld world, String when, PowerRow... rows) {
        List<PowerRow> actual = PowerMonitorTabletSnapshots.rows(world);
        check(actual.equals(List.of(rows)), when + ": expected " + List.of(rows) + ", got " + actual);
    }

    private static BlockPos placeBox(TestContext context, BlockPos relative, JunctionBoxCircuit circuit) {
        context.setBlockState(relative, SparkDlcBlocks.junctionBox().getDefaultState()
                .with(JunctionBoxBlock.FACING, Direction.NORTH)
                .with(JunctionBoxBlock.STATE, JunctionBoxState.CLOSED)
                .with(JunctionBoxBlock.SABOTAGE, circuit));
        return context.getAbsolutePos(relative);
    }

    private static Role conductorRole() {
        Role role = WatheRoles.getRole(NoellesRoleIds.CONDUCTOR);
        check(role != null, "NoellesRoles registers the Conductor");
        return role;
    }

    /** A fake survival player; never spawned, so no tick and no other test sees it. / 生存模式的假玩家；从不加入世界，因此没有任何 tick 或其他测试会看到它。 */
    private static final class TestPlayer extends FakePlayer {
        private TestPlayer(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }

        static TestPlayer create(ServerWorld world, String name) {
            TestPlayer player = new TestPlayer(world, new GameProfile(UUID.randomUUID(), name));
            player.changeGameMode(GameMode.SURVIVAL);
            return player;
        }
    }

    /**
     * Runs {@code body} with the given players holding the given roles in an ACTIVE round, then puts the world's round
     * back as it was; everything happens inside one server task (see {@code AnyHolderToolsGameTest.inRound}).
     * 在给定玩家以给定身份参与 ACTIVE 对局的状态下执行 body，然后把世界的对局状态恢复原样；全部发生在同一个服务器任务里
     * （见 AnyHolderToolsGameTest.inRound）。
     */
    private static void inRound(ServerWorld world, Map<? extends ServerPlayerEntity, Role> roles, Runnable body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameWorldComponent.GameStatus before = game.getGameStatus();
        check(before != GameWorldComponent.GameStatus.ACTIVE && before != GameWorldComponent.GameStatus.STARTING
                        && game.getRoles().isEmpty(),
                "the game test server must not be running a round: " + before + ", roles " + game.getRoles());
        roles.forEach((player, role) -> game.addRole(player.getUuid(), role));
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        try {
            for (ServerPlayerEntity player : roles.keySet()) {
                check(GameFunctions.isPlayerPlayingAndAlive(player), "the fake round is not running");
            }
            body.run();
        } finally {
            for (ServerPlayerEntity player : roles.keySet()) {
                game.getRoles().remove(player.getUuid());
            }
            game.setGameStatus(before);
        }
    }

    private static void check(boolean condition, String rule) {
        if (!condition) {
            throw new GameTestException(rule);
        }
    }
}
