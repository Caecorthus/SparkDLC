package dev.caecorthus.sparkdlc.role.civilian.detective;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.economy.RoleEconomyRules;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.round.start.RoundStartHandGuard;
import dev.caecorthus.sparkdlc.round.start.RoundStartHandRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DetectiveGameTest implements FabricGameTest {
    /** Targets a test-only affect policy protects from the detective arrow. / 测试专用影响策略保护其免受侦探箭的目标。 */
    private static final Set<UUID> PROTECTED = ConcurrentHashMap.newKeySet();
    private static boolean policyRegistered;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void impostorStartsEmptyHandedWithFullHotbar(TestContext test) throws ReflectiveOperationException {
        try (var round = new Round(test)) {
            FakePlayer detective = round.add(detective(), 0, 0);
            RoleAssigned.EVENT.invoker().assignRole(detective, detective());
            SparkTraitsApi.grantActiveTraitForRuntime(detective, TraitIds.IMPOSTOR);
            PlayerInventory inventory = detective.getInventory();
            inventory.selectedSlot = RoundStartHandRules.HIDDEN_SLOT;
            for (int slot = 0; slot < inventory.selectedSlot; slot++) {
                if (inventory.getStack(slot).isEmpty()) {
                    inventory.setStack(slot, new ItemStack(Items.PAPER));
                }
            }
            StaticRopeService.grantStarterAscender(detective, round.state);
            test.assertTrue(detective.getMainHandStack().isOf(SparkDlcItems.powerAscender()), "last grant fills slot 8");
            var guard = RoundStartHandGuard.class.getDeclaredMethod("clearHiddenSlot", ServerPlayerEntity.class);
            guard.setAccessible(true);
            guard.invoke(null, detective);
            test.assertTrue(detective.getMainHandStack().isEmpty(), "the starter gear is not exposed in hand");
            test.assertTrue(inventory.getStack(LimitedInventoryRows.SECOND_ROW_START).isOf(SparkDlcItems.powerAscender()),
                    "the ascender is still available in the visible inventory");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void impostorFiresTheStarterBowAtACivilian(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer detective = round.add(detective(), 0, 0);
            FakePlayer target = round.add(WatheRoles.CIVILIAN, 0, 2);
            RoleAssigned.EVENT.invoker().assignRole(detective, detective());
            SparkTraitsApi.grantActiveTraitForRuntime(detective, TraitIds.IMPOSTOR);
            PlayerShopComponent.KEY.get(detective).setBalance(50);
            PlayerInventory inventory = detective.getInventory();
            inventory.selectedSlot = inventory.getSlotWithStack(new ItemStack(SparkDlcItems.detectiveBow()));
            ItemStack bow = detective.getMainHandStack();
            test.assertTrue(bow.isOf(SparkDlcItems.detectiveBow()), "the starter bow is in hand");
            bow.onStoppedUsing(round.world, detective, bow.getMaxUseTime(detective) - 20);
            ArrowEntity arrow = round.world.getEntitiesByClass(ArrowEntity.class, detective.getBoundingBox().expand(2),
                    shot -> detective.equals(shot.getOwner())).getFirst();
            boolean pvp = round.world.getServer().isPvpEnabled();
            try {
                round.world.getServer().setPvpEnabled(false);
                arrow.setVelocity(0, 0, 3);
                arrow.tick();
                test.assertTrue(round.state.isPlayerDead(target.getUuid()), "a paid arrow kills the civilian it hits");
            } finally {
                round.world.getServer().setPvpEnabled(pvp);
                arrow.discard();
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void protectedTargetNeverShamesTheDetective(TestContext test) {
        protectionPolicy();
        try (var round = new Round(test)) {
            FakePlayer detective = round.add(detective(), 0, 0);
            FakePlayer target = round.add(WatheRoles.CIVILIAN, 0, 2);
            PROTECTED.add(target.getUuid());
            DetectiveCombat.hit(detective, target, arrow(detective));
            test.assertFalse(round.state.isPlayerDead(detective.getUuid()),
                    "an arrow the target is protected from is a no-op, not a shame death");
            test.assertFalse(round.state.isPlayerDead(target.getUuid()), "the protected target lives");
            PROTECTED.remove(target.getUuid());
            DetectiveCombat.hit(detective, target, arrow(detective));
            test.assertTrue(round.state.isPlayerDead(detective.getUuid()), "the same unprotected shot is still shame");
        } finally {
            PROTECTED.clear();
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAlreadyMarkedSuspectIsNeverChargedAgain(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer detective = round.add(detective(), 0, 0);
            FakePlayer killer = round.add(WatheRoles.KILLER, 0, 3);
            FakePlayer first = round.add(WatheRoles.CIVILIAN, 1, 1);
            FakePlayer second = round.add(WatheRoles.CIVILIAN, -1, 1);
            GameRecordManager.startMatch(round.world, round.state);
            try {
                var wallet = PlayerShopComponent.KEY.get(detective);
                wallet.setBalance(100);
                GameFunctions.killPlayer(first, true, killer, GameConstants.DeathReasons.KNIFE);
                UUID token = DetectiveCombat.open(detective, round.body(first));
                test.assertTrue(token != null, "a real corpse opens a deduction");
                DetectiveCombat.submit(detective, token, killer.getUuid());
                test.assertEquals(50, wallet.getBalance(), "a correct deduction costs 50");

                GameFunctions.killPlayer(second, true, killer, GameConstants.DeathReasons.KNIFE);
                UUID again = DetectiveCombat.open(detective, round.body(second));
                DetectiveCombat.submit(detective, again, killer.getUuid());
                test.assertEquals(50, wallet.getBalance(), "naming an already-marked suspect costs nothing");
                DetectiveCombat.submit(detective, again, detective.getUuid());
                test.assertEquals(0, wallet.getBalance(), "the session stays open and the next guess is charged");
            } finally {
                GameRecordManager.endMatch(round.world);
            }
        }
        test.complete();
    }

    /**
     * A completed task pays the detective the shared role economy's 50 once; the detective adds nothing of his own.
     * 完成一个任务时，侦探只从通用职业经济获得一次 50；侦探自身不再额外发放。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCompletedTaskPaysFiftyOnce(TestContext test) {
        try (var round = new Round(test)) {
            FakePlayer detective = round.add(detective(), 0, 0);
            var wallet = PlayerShopComponent.KEY.get(detective);
            wallet.setBalance(0);
            TaskComplete.EVENT.invoker().onTaskComplete(detective, PlayerMoodComponent.Task.EAT);
            test.assertEquals(RoleEconomyRules.TASK_MONEY_REWARD, wallet.getBalance(), "one task pays 50 once");
        }
        test.complete();
    }

    /**
     * Registered once for the server's life: denies only the detective arrow and only on targets in
     * {@link #PROTECTED}, which each test empties again. / 在服务器生命周期内只注册一次：只拒绝侦探箭，且只针对
     * {@link #PROTECTED} 中的目标，每个测试结束时都会清空该集合。
     */
    private static synchronized void protectionPolicy() {
        if (policyRegistered) return;
        policyRegistered = true;
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, actionId, game) ->
                !DetectiveCombat.ARROW.equals(actionId) || target == null || !PROTECTED.contains(target.getUuid()));
    }

    private static Role detective() {
        return WatheRoles.getRole(DetectiveRules.DETECTIVE_ID);
    }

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

        FakePlayer add(Role role, int x, int z) {
            UUID id = UUID.randomUUID();
            FakePlayer player = FakePlayer.get(world, new GameProfile(id, "detective-" + id.toString().substring(0, 8)));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(x, 0, z));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            players.add(player);
            state.addRole(player, role);
            return player;
        }

        PlayerBodyEntity body(FakePlayer player) {
            return world.getEntitiesByClass(PlayerBodyEntity.class, player.getBoundingBox().expand(4),
                    body -> body.getPlayerUuid().equals(player.getUuid())).getFirst();
        }

        @Override public void close() {
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(14),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
            for (FakePlayer player : players) world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            state.readFromNbt(previous, world.getRegistryManager());
        }
    }

    /** A poison arrow of the detective bow, as {@code shooter} looses it. / {@code shooter} 射出的一支侦探之弓毒箭。 */
    private static net.minecraft.entity.projectile.PersistentProjectileEntity arrow(
            net.minecraft.server.network.ServerPlayerEntity shooter) {
        return new net.minecraft.entity.projectile.ArrowEntity(shooter.getWorld(), shooter,
                new net.minecraft.item.ItemStack(dev.caecorthus.sparkdlc.SparkDlcItems.poisonArrow()),
                new net.minecraft.item.ItemStack(dev.caecorthus.sparkdlc.SparkDlcItems.detectiveBow()));
    }
}
