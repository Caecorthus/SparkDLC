package dev.caecorthus.sparkdlc.economy;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenActingRole;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseEconomy;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.adapter.AttendantDisguiseAdapter;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRound;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.caecorthus.sparkdlc.role.special.wraith.progression.WraithProgression;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.global.WellSuppliedTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The shared good-role money of the roles that had no coins before the owner's 2026-12-16 ruling: who is paid, who
 * sees the counter, and what a role change leaves in the wallet.
 * 所有者 2026-12-16 裁定前没有金币的职业所使用的通用好人职业金币：谁获得金币、谁能看到计数，
 * 以及换身份后钱包里还剩什么。
 */
public final class RoleEconomyGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aVigilanteEarnsFiftyATaskAndSeesItsCoinsWhileAlive(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer vigilante = round.add(WatheRoles.VIGILANTE);
            completeTask(vigilante);
            test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(vigilante).getBalance(),
                    "one task pays 50 once");
            test.assertTrue(canSee(vigilante) == CanSeeMoney.Result.ALLOW, "a living Vigilante sees the counter");
            round.state.markPlayerDead(vigilante.getUuid());
            test.assertFalse(canSee(vigilante) == CanSeeMoney.Result.ALLOW, "a dead one does not");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sphinxHaoCountsCoinsBesideItsHao(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer sphinx = round.add(SparkDlcRoles.sphinxHao());
            SphinxHaoPlayerComponent state = SphinxHaoPlayerComponent.KEY.get(sphinx);
            int hao = state.hao();
            completeTask(sphinx);
            test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(sphinx).getBalance(),
                    "a fake task pays 50 coins");
            test.assertEquals(hao, state.hao(), "a task pays no hao");
            test.assertTrue(canSee(sphinx) == CanSeeMoney.Result.ALLOW, "a living Sphinx Hao sees the counter");
            round.state.markPlayerDead(sphinx.getUuid());
            test.assertTrue(canSee(sphinx) == CanSeeMoney.Result.DENY,
                    "a dead one is refused: its shop would otherwise keep the counter on screen");
        }
        test.complete();
    }

    /**
     * Wathe records an active Wraith as dead; its task loop and the role economy both hear {@code TaskComplete}.
     * Wathe 把激活的冤魂记为死亡；它的任务循环与职业经济都会收到 {@code TaskComplete}。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anActiveWraithIsPaidOnceATaskAndSeesItsCoins(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer wraith = round.add(SparkDlcRoles.wraith());
            round.state.markPlayerDead(wraith.getUuid());
            WraithPlayerComponent component = WraithPlayerComponent.KEY.get(wraith);
            component.activate(WraithState.Alignment.GOOD);
            try {
                completeTask(wraith);
                test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(wraith).getBalance(),
                        "one Wraith task pays 50, not 100");
                test.assertTrue(canSee(wraith) == CanSeeMoney.Result.ALLOW, "an active Wraith sees the counter");
            } finally {
                component.clear();
            }
            test.assertFalse(canSee(wraith) == CanSeeMoney.Result.ALLOW, "an ordinary dead player does not");
        }
        test.complete();
    }

    /**
     * Owner 2026-12-16: a Wraith starts at 0, so the coins of the dead life are not shown.
     * 所有者 2026-12-16：冤魂从 0 开始，不显示死去那条命的金币。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConvertedWraithStartsWithoutTheDeadLifesCoins(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer civilian = round.add(WatheRoles.CIVILIAN);
            PlayerShopComponent.KEY.get(civilian).setBalance(150);
            round.state.markPlayerDead(civilian.getUuid());
            try {
                WraithLifecycle.activateConvertedPlayer(civilian, WraithProgression.capture(civilian));
                test.assertEquals(0, PlayerShopComponent.KEY.get(civilian).getBalance(), "the Wraith starts at 0");
            } finally {
                WraithLifecycle.clearPlayer(civilian);
            }
        }
        test.complete();
    }

    /**
     * Well Supplied kept across a role change already paid this life; only a freshly drawn one pays.
     * 换身份时保留的物资充沛已在这条命生效过；只有刚补抽到的才生效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void wellSuppliedKeptAcrossARoleChangeDoesNotPayAgain(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer civilian = round.add(WatheRoles.CIVILIAN);
            SparkTraitsApi.grantActiveTraitForRuntime(civilian, WellSuppliedTrait.ID);
            PlayerShopComponent.KEY.get(civilian).setBalance(RoleEconomyRules.TASK_MONEY_REWARD);
            round.state.addRole(civilian, SparkDlcRoles.priest());
            SparkTraitsApi.replaceTraitsIneligibleForCurrentRole(civilian, (lost, gained) -> {
            });
            test.assertTrue(SparkTraitsApi.hasActiveTrait(civilian, WellSuppliedTrait.ID), "the Priest keeps the trait");
            test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(civilian).getBalance(),
                    "the kept coins are not paid on twice");
        }
        test.complete();
    }

    /**
     * A role taken in the middle of a round keeps the coins of that life (the Priest's conversion fires
     * {@code RoleAssigned}); the roles that always started an assignment at 0 still do.
     * 局中获得的身份保留这条命的金币（神父的转变会触发 {@code RoleAssigned}）；
     * 原本每次分配都从 0 开始的职业仍然如此。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAssignmentKeepsThePriestsCoinsAndStillEmptiesTheDetectives(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer priest = round.add(SparkDlcRoles.priest());
            FakePlayer detective = round.add(WatheRoles.getRole(DetectiveRules.DETECTIVE_ID));
            completeTask(priest);
            PlayerShopComponent.KEY.get(detective).setBalance(150);
            RoleEconomyService.assignForRole(priest, round.state.getRole(priest));
            RoleEconomyService.assignForRole(detective, round.state.getRole(detective));
            test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(priest).getBalance(),
                    "the new Priest keeps the coins of his task");
            test.assertEquals(0, PlayerShopComponent.KEY.get(detective).getBalance(), "the Detective starts at 0");
        }
        test.complete();
    }

    /**
     * The sworn forms are reached by {@code addRole} alone, so the coins earned as the Dual-Faced stay, and stay
     * visible.
     * 影誓形态只通过 {@code addRole} 获得，因此作为双面人赚到的金币保留，并继续可见。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOathLeavesTheDualFacedTheirCoins(TestContext test) {
        try (var round = new Round(test)) {
            var registries = round.world.getRegistryManager();
            DualFacedRound oath = DualFacedRound.KEY.get(round.world);
            NbtCompound before = new NbtCompound();
            oath.writeToNbt(before, registries);
            oath.readFromNbt(new NbtCompound(), registries);
            try {
                FakePlayer gunner = round.add(DualFacedRoles.resolve(DualFacedRoles.INITIAL));
                FakePlayer blade = round.add(DualFacedRoles.resolve(DualFacedRoles.INITIAL));
                completeTask(gunner);
                DualFacedService.onOath(gunner, blade);
                test.assertTrue(DualFacedRoles.is(round.state.getRole(gunner), DualFacedRoles.GUN), "the oath holds");
                test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(gunner).getBalance(),
                        "the Shadow Gunner keeps the Dual-Faced's coins");
                test.assertTrue(canSee(gunner) == CanSeeMoney.Result.ALLOW, "and still sees the counter");
            } finally {
                oath.readFromNbt(before, registries);
            }
        }
        test.complete();
    }

    /** Left as it was: +25 per task, counter hidden. / 保持原样：每个任务 +25，计数隐藏。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void schrodingersCatKeepsItsOwnHiddenTaskPay(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer cat = round.add(SparkDlcRoles.schrodingersCat());
            completeTask(cat);
            test.assertEquals(25, PlayerShopComponent.KEY.get(cat).getBalance(), "the cat's own 25, nothing on top");
            test.assertFalse(canSee(cat) == CanSeeMoney.Result.ALLOW, "its counter stays hidden");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRavenDisguisedAsTheAttendantHasTheAttendantsMoney(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer raven = round.add(SparkDlcRoles.blackRaven());
            BlackRavenActingRole.putServer(raven.getUuid(), WatheRoles.getRole(AttendantDisguiseAdapter.ROLE_ID));
            try {
                test.assertTrue(Boolean.TRUE.equals(BlackRavenDisguiseEconomy.moneyVisibleFor(raven)),
                        "the disguise shows the counter, as the Attendant does");
                completeTask(raven);
                test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, PlayerShopComponent.KEY.get(raven).getBalance(),
                        "the disguise wallet earns the Attendant's 50");
            } finally {
                BlackRavenActingRole.removeServer(raven.getUuid());
            }
        }
        test.complete();
    }

    private static void completeTask(FakePlayer player) {
        TaskComplete.EVENT.invoker().onTaskComplete(player, PlayerMoodComponent.Task.EAT);
    }

    private static CanSeeMoney.Result canSee(FakePlayer player) {
        return CanSeeMoney.EVENT.invoker().canSee(player);
    }

    /**
     * An ACTIVE round of fake players; closing it puts Wathe's round state back.
     * 由假玩家组成的 ACTIVE 对局；关闭时恢复 Wathe 的对局状态。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent state;
        final BlockPos anchor;
        final NbtCompound previous = new NbtCompound();
        final List<FakePlayer> players = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            state = GameWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            state.writeToNbt(previous, world.getRegistryManager());
            state.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        FakePlayer add(Role role) {
            UUID id = UUID.randomUUID();
            FakePlayer player = FakePlayer.get(world, new GameProfile(id, "coins-" + id.toString().substring(0, 8)));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(players.size(), 0, 0));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            players.add(player);
            state.addRole(player, role);
            return player;
        }

        @Override
        public void close() {
            for (FakePlayer player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            state.readFromNbt(previous, world.getRegistryManager());
        }
    }
}
