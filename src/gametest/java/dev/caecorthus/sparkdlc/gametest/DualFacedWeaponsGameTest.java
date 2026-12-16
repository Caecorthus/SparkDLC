package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedPair;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRound;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.killer.combat.ForcedMeleeCooldownService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;

import java.util.List;
import java.util.UUID;

public final class DualFacedWeaponsGameTest implements FabricGameTest {
    private record WeaponContext(MinecraftServer server, ServerPlayerEntity player,
                               PacketSender responseSender) implements ServerPlayNetworking.Context {}

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void markedWeaponsKeepNormalStacksIndependent(TestContext test) {
        test.assertTrue(DualFacedWeapons.undecidedKnife().isOf(WatheItems.KNIFE), "undecided knife uses Wathe");
        test.assertTrue(DualFacedWeapons.isMarked(DualFacedWeapons.revengeKnife().copy()), "copy preserves restriction");
        test.assertFalse(DualFacedWeapons.isMarked(WatheItems.KNIFE.getDefaultStack()), "ordinary knife is unmarked");
        test.assertEquals(20.0, DualFacedWeapons.gunRange(DualFacedWeapons.oathGun(), 30), "oath range");
        test.assertEquals(20.0, DualFacedWeapons.gunRange(DualFacedWeapons.dancerGun(), 7), "dancer range");
        test.assertEquals(7.0, DualFacedWeapons.gunRange(WatheItems.DERRINGER.getDefaultStack(), 7), "ordinary range");
        test.complete();
    }

    /** Hit benefits do not require a kill. The last stab runs the real Wathe receiver against psycho armour. /
     * 命中收益不依赖击杀。最后一刀通过 Wathe 原生接收器命中疯魔护盾。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hitBenefitsRequireValidatedHitsButNoDeath(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var previous = game.getGameStatus();
        DualFacedRound round = DualFacedRound.KEY.get(world);
        NbtCompound previousRound = new NbtCompound();
        round.writeToNbt(previousRound, world.getRegistryManager());
        FakePlayer actor = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "dual-face-test"));
        FakePlayer target = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "dance-target"));
        Vec3d at = Vec3d.ofCenter(test.getAbsolutePos(new BlockPos(1, 12, 1)));
        actor.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        target.refreshPositionAndAngles(at.x, at.y, at.z + 2, 0, 0);
        target.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(target);
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            game.addRole(actor.getUuid(), DualFacedRoles.resolve(DualFacedRoles.GUN));
            game.addRole(target.getUuid(), WatheRoles.CIVILIAN);
            var context = new WeaponContext(world.getServer(), actor, ServerPlayNetworking.getSender(actor));
            ItemStack oathGun = DualFacedWeapons.oathGun();
            ItemStack oathBlade = DualFacedWeapons.oathBlade();
            actor.setStackInHand(Hand.MAIN_HAND, oathGun);
            actor.getInventory().setStack(1, oathBlade);
            actor.getItemCooldownManager().set(WatheItems.REVOLVER, 80);
            actor.getItemCooldownManager().set(WatheItems.KNIFE, 90);
            ItemEntity droppedOathGun = new ItemEntity(world, at.x, at.y, at.z + 2, oathGun.copy());
            droppedOathGun.onPlayerCollision(target);
            test.assertFalse(target.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER)),
                    "civilian cannot pick up oath gun");
            ItemEntity droppedRevolver = new ItemEntity(world, at.x, at.y, at.z + 2, WatheItems.REVOLVER.getDefaultStack());
            droppedRevolver.onPlayerCollision(target);
            test.assertTrue(target.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER)),
                    "civilian can still pick up ordinary gun");
            target.getInventory().clear();
            PlayerPsychoComponent shield = PlayerPsychoComponent.KEY.get(target);
            shield.setPsychoTicks(100);
            shield.setArmour(2);
            new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), context);
            test.assertEquals(1, shield.getArmour(), "oath gun actually hits through an ordinary gun timer");
            test.assertEquals(200, DualFacedWeapons.oathCooldownRemaining(actor, oathGun), "oath gun cooldown");
            new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), context);
            test.assertEquals(1, shield.getArmour(), "oath gun cannot fire during its own timer");
            test.assertEquals(0, DualFacedWeapons.oathCooldownRemaining(actor, oathBlade), "gun hit clears blade");
            actor.getInventory().setStack(1, oathGun);
            actor.setStackInHand(Hand.MAIN_HAND, oathBlade);
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(target.getId()), context);
            test.assertEquals(0, shield.getArmour(), "oath blade actually hits through an ordinary knife timer");
            test.assertEquals(200, DualFacedWeapons.oathCooldownRemaining(actor, oathBlade), "oath blade cooldown");
            test.assertEquals(0, DualFacedWeapons.oathCooldownRemaining(actor, oathGun), "blade hit clears gun");
            test.assertEquals(90, ExactItemCooldowns.remainingTicks(actor, WatheItems.KNIFE), "ordinary knife timer stays");
            test.assertEquals(80, ExactItemCooldowns.remainingTicks(actor, WatheItems.REVOLVER), "ordinary gun timer stays");

            game.addRole(actor.getUuid(), DualFacedRoles.resolve(DualFacedRoles.DANCER));
            ItemStack gun = DualFacedWeapons.dancerGun();
            actor.setStackInHand(Hand.MAIN_HAND, gun);
            // Owner 2026-12-16: the Dancer gun reaches 20 blocks (was 15). / 所有者 2026-12-16：独舞手枪射程 20 格（原为 15）。
            target.refreshPositionAndAngles(at.x, at.y, at.z + 18, 0, 0);
            DualFacedWeapons.receive(actor, target.getId(), false, id -> {
                // Intermittent in the full suite (2026-12-12): say what the ray met, so the next miss explains itself.
                // 在完整测试中偶发失败（2026-12-12）：说明射线碰到了什么，下次未命中时即可自证原因。
                test.assertEquals(target.getId(), id, "dancer gun hits [" + describeLine(actor, target) + "]");
                gun.set(WatheDataComponentTypes.USED, true);
                DualFacedWeapons.accepted(actor);
            });
            test.assertFalse(gun.getOrDefault(WatheDataComponentTypes.USED, true), "dancer hit restores the round");
            target.refreshPositionAndAngles(at.x, at.y, at.z + 22, 0, 0);
            DualFacedWeapons.receive(actor, target.getId(), false, id -> {
                test.assertEquals(-1, id, "target beyond dancer range is a miss");
                gun.set(WatheDataComponentTypes.USED, true);
                DualFacedWeapons.accepted(actor);
            });
            test.assertTrue(gun.getOrDefault(WatheDataComponentTypes.USED, false), "dancer miss spends ammunition");
            target.refreshPositionAndAngles(at.x, at.y, at.z + 2, 0, 0);
            actor.getItemCooldownManager().remove(WatheItems.KNIFE);
            actor.setStackInHand(Hand.MAIN_HAND, DualFacedWeapons.dancerBlade());
            shield.setPsychoTicks(100);
            shield.setArmour(1);
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(target.getId()), context);
            test.assertEquals(0, shield.getArmour(), "dancer stab actually hit the shield");
            test.assertFalse(target.isSpectator(), "shield prevents dancer feign");
            test.assertFalse(game.isPlayerDead(target.getUuid()), "shield prevents real death");
            test.assertEquals(0, ExactItemCooldowns.remainingTicks(actor, WatheItems.KNIFE), "dancer blade cooldown");

            game.addRole(actor.getUuid(), DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            actor.setStackInHand(Hand.MAIN_HAND, DualFacedWeapons.undecidedKnife());
            NbtCompound pair = new NbtCompound();
            pair.putUuid("partner", target.getUuid());
            DualFacedPair.KEY.get(actor).readFromNbt(pair, world.getRegistryManager());
            test.assertFalse(knifeAccepted(actor, target), "even the former partner must still have the initial identity");
            game.addRole(target.getUuid(), DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            test.assertTrue(knifeAccepted(actor, target), "initial partner is a valid knife target");
            pair.putUuid("partner", UUID.randomUUID());
            DualFacedPair.KEY.get(actor).readFromNbt(pair, world.getRegistryManager());
            test.assertFalse(knifeAccepted(actor, target), "a different pair is not a valid target");

            game.addRole(actor.getUuid(), DualFacedRoles.resolve(DualFacedRoles.AVENGER));
            actor.setStackInHand(Hand.MAIN_HAND, DualFacedWeapons.revengeKnife());
            NbtCompound hunt = new NbtCompound();
            hunt.putUuid("Avenger", actor.getUuid());
            hunt.putUuid("Target", UUID.randomUUID());
            NbtList hunts = new NbtList();
            hunts.add(hunt);
            NbtCompound revenge = new NbtCompound();
            revenge.put("Avengers", hunts);
            round.readFromNbt(revenge, world.getRegistryManager());
            test.assertFalse(knifeAccepted(actor, target), "the avenger cannot stab an unmarked player");
            hunt.putUuid("Target", target.getUuid());
            round.readFromNbt(revenge, world.getRegistryManager());
            test.assertTrue(knifeAccepted(actor, target), "the avenger can stab the marked player");
        } finally {
            round.readFromNbt(previousRound, world.getRegistryManager());
            game.getRoles().remove(actor.getUuid());
            game.getRoles().remove(target.getUuid());
            game.setGameStatus(previous);
            world.removePlayer(target, Entity.RemovalReason.DISCARDED);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void dancerParryLocksBladeForExactlyThreeHundredTicks(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var previous = game.getGameStatus();
        var clock = (ServerWorldProperties) world.getServer().getOverworld().getLevelProperties();
        long start = clock.getTime();
        FakePlayer dancer = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "parried-dancer"));
        FakePlayer blocker = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "knife-blocker"));
        Vec3d at = Vec3d.ofCenter(test.getAbsolutePos(new BlockPos(1, 12, 1)));
        dancer.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        blocker.refreshPositionAndAngles(at.x, at.y, at.z + 2, 180, 0);
        dancer.changeGameMode(GameMode.SURVIVAL);
        blocker.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(blocker);
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            game.addRole(dancer.getUuid(), DualFacedRoles.resolve(DualFacedRoles.DANCER));
            game.addRole(blocker.getUuid(), WatheRoles.KILLER);
            TraitPlayerComponent.KEY.get(blocker).setActiveTraits(List.of(KillerTraits.CLOSE_QUARTERS), TraitAssignmentReason.COMMAND);
            blocker.setStackInHand(Hand.MAIN_HAND, WatheItems.KNIFE.getDefaultStack());
            WatheItems.KNIFE.use(world, blocker, Hand.MAIN_HAND);
            dancer.setStackInHand(Hand.MAIN_HAND, DualFacedWeapons.dancerBlade());
            var receiver = new KnifeStabPayload.Receiver();
            var stab = new KnifeStabPayload(blocker.getId());
            var context = new WeaponContext(world.getServer(), dancer, ServerPlayNetworking.getSender(dancer));
            receiver.receive(stab, context);
            test.assertEquals(300, ForcedMeleeCooldownService.remainingTicks(dancer, WatheItems.KNIFE),
                    "a real parry locks the dancer blade for 15 seconds");
            test.assertFalse(DancerFeignService.isFeigned(blocker), "a parried blade does not feign the blocker");

            PlayerPsychoComponent shield = PlayerPsychoComponent.KEY.get(blocker);
            shield.setPsychoTicks(100);
            shield.setArmour(1);
            clock.setTime(start + 299);
            receiver.receive(stab, context);
            test.assertEquals(1, shield.getArmour(), "the stab is still blocked at tick 299");
            clock.setTime(start + 300);
            receiver.receive(stab, context);
            test.assertEquals(0, shield.getArmour(), "the blade hits again at tick 300");
            test.assertEquals(0, ForcedMeleeCooldownService.remainingTicks(dancer, WatheItems.KNIFE),
                    "a normal dancer hit does not reapply the lock");
        } finally {
            clock.setTime(start);
            ForcedMeleeCooldownService.clearPlayer(dancer);
            ForcedMeleeCooldownService.clearPlayer(blocker);
            game.getRoles().remove(dancer.getUuid());
            game.getRoles().remove(blocker.getUuid());
            game.setGameStatus(previous);
            world.removePlayer(blocker, Entity.RemovalReason.DISCARDED);
        }
        test.complete();
    }

    private static boolean knifeAccepted(ServerPlayerEntity actor, ServerPlayerEntity target) {
        boolean[] accepted = {false};
        DualFacedWeapons.receive(actor, target.getId(), true, id -> accepted[0] = id == target.getId());
        return accepted[0];
    }

    /** What a Dancer gun's ray from {@code actor} meets, and the target's state. / 独舞手枪的射线碰到了什么，以及目标的状态。 */
    private static String describeLine(FakePlayer actor, FakePlayer target) {
        var ray = net.minecraft.entity.projectile.ProjectileUtil.getCollision(actor,
                entity -> entity instanceof net.minecraft.entity.player.PlayerEntity player
                        && dev.doctor4t.wathe.game.GameFunctions.isPlayerAliveAndSurvival(player),
                DualFacedWeapons.gunRange(DualFacedWeapons.dancerGun(), 0));
        String hit = ray instanceof net.minecraft.util.hit.EntityHitResult entityHit
                ? "entity " + entityHit.getEntity().getName().getString() + " at " + entityHit.getEntity().getPos()
                : ray.getType() + " at " + ray.getPos() + (ray instanceof net.minecraft.util.hit.BlockHitResult blockHit
                        ? " " + actor.getWorld().getBlockState(blockHit.getBlockPos()) : "");
        return "ray: " + hit + "; target at " + target.getPos() + ", playing "
                + dev.doctor4t.wathe.game.GameFunctions.isPlayerPlayingAndAlive(target) + ", health mode "
                + dev.caecorthus.sparkdlc.health.HealthModeComponent.KEY.get(actor.getServer().getScoreboard()).isEnabled();
    }
}
