package dev.caecorthus.sparkdlc.role.killer.phantom;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The invisible Phantom buff (owner, 2026-12-04): Speed III that ends with the invisibility, and the highlight rule
 * that lets only the Final Moment through.
 * 隐身幽灵加强（所有者，2026-12-04）：随隐身结束的速度 III，以及只放行终局时刻的高亮规则。
 */
public final class PhantomInvisibilityGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void invisiblePhantomGetsSpeedThree(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity phantom = round.add(Noellesroles.PHANTOM, 0);
            ServerPlayerEntity visiblePhantom = round.add(Noellesroles.PHANTOM, 2);
            ServerPlayerEntity civilian = round.add(WatheRoles.CIVILIAN, 4);
            phantom.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 600, 0, false, false, true));
            civilian.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 600, 0, false, false, true));
            round.tick();

            StatusEffectInstance speed = phantom.getStatusEffect(StatusEffects.SPEED);
            test.assertTrue(speed != null, "an invisible Phantom gets Speed");
            test.assertEquals(PhantomInvisibilityRules.SPEED_AMPLIFIER, speed.getAmplifier(), "Speed III");
            test.assertEquals(PhantomInvisibilityRules.SPEED_DURATION_TICKS, speed.getDuration(), "one short grant");
            test.assertFalse(speed.shouldShowParticles(), "no particles to give the Phantom away");
            test.assertTrue(visiblePhantom.getStatusEffect(StatusEffects.SPEED) == null, "a visible Phantom gets none");
            test.assertTrue(civilian.getStatusEffect(StatusEffects.SPEED) == null, "an invisible civilian gets none");

            // The last 30 ticks of invisibility: the grant is stretched to end with it, not past it.
            // 隐身最后 30 刻：速度补齐到与隐身同时结束，而不会更长。
            phantom.removeStatusEffect(StatusEffects.SPEED);
            phantom.removeStatusEffect(StatusEffects.INVISIBILITY);
            phantom.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 30, 0, false, false, true));
            round.tick();
            test.assertEquals(30, phantom.getStatusEffect(StatusEffects.SPEED).getDuration(), "speed ends with invisibility");

            // A stronger Speed from elsewhere is left alone.
            // 其他来源的更强速度保持不动。
            phantom.removeStatusEffect(StatusEffects.SPEED);
            phantom.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 15, 3, false, true, true));
            round.tick();
            test.assertEquals(3, phantom.getStatusEffect(StatusEffects.SPEED).getAmplifier(), "stronger speed kept");
            test.assertEquals(15, phantom.getStatusEffect(StatusEffects.SPEED).getDuration(), "stronger speed untouched");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void highlightSuppressedUntilFinalMoment(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity phantom = round.add(Noellesroles.PHANTOM, 0);
            ServerPlayerEntity civilian = round.add(WatheRoles.CIVILIAN, 2);
            test.assertFalse(PhantomInvisibilityRules.suppressesHighlight(phantom), "a visible Phantom can be highlighted");
            phantom.setInvisible(true);
            civilian.setInvisible(true);
            test.assertTrue(PhantomInvisibilityRules.suppressesHighlight(phantom), "an invisible Phantom cannot");
            test.assertFalse(PhantomInvisibilityRules.suppressesHighlight(civilian), "other invisible roles are unchanged");
            TraitWorldComponent.KEY.get(round.world).setFinalMomentActive(true);
            test.assertFalse(PhantomInvisibilityRules.suppressesHighlight(phantom), "the Final Moment reveals it");
        }
        test.complete();
    }

    // The Phantom a test's reveal answers for; null outside that test, so the reveal (never removed) stays silent.
    // 测试中的揭示条件所针对的幽灵；测试之外为 null，因此（从不移除的）揭示条件保持沉默。
    private static volatile Entity revealedForTest;
    private static boolean revealRegistered;

    /**
     * A registered reveal (the Decree Mage's 禁止隐身 on a client) lifts the suppression for the Phantom it names only.
     * 已注册的揭示条件（客户端上律令法师的“禁止隐身”）只对它点名的幽灵解除压制。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRegisteredRevealLiftsTheSuppression(TestContext test) throws ReflectiveOperationException {
        synchronized (PhantomInvisibilityGameTest.class) {
            if (!revealRegistered) {
                revealRegistered = true;
                PhantomInvisibilityRules.registerReveal(entity -> entity == revealedForTest);
            }
        }
        try (Round round = new Round(test)) {
            ServerPlayerEntity phantom = round.add(Noellesroles.PHANTOM, 0);
            ServerPlayerEntity other = round.add(Noellesroles.PHANTOM, 2);
            phantom.setInvisible(true);
            other.setInvisible(true);
            test.assertTrue(PhantomInvisibilityRules.suppressesHighlight(phantom), "no reveal: suppressed");
            revealedForTest = phantom;
            test.assertFalse(PhantomInvisibilityRules.suppressesHighlight(phantom), "the reveal shows this Phantom");
            test.assertTrue(PhantomInvisibilityRules.suppressesHighlight(other), "and no other");
            phantom.setInvisible(false);
            test.assertFalse(PhantomInvisibilityRules.suppressesHighlight(phantom), "a visible Phantom was never suppressed");
        } finally {
            revealedForTest = null;
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void speedRefreshRule(TestContext test) {
        int full = PhantomInvisibilityRules.SPEED_DURATION_TICKS;
        test.assertEquals(full, PhantomInvisibilityRules.speedDurationTicks(false, 600), "capped at one grant");
        test.assertEquals(12, PhantomInvisibilityRules.speedDurationTicks(false, 12), "never past the invisibility");
        test.assertEquals(full, PhantomInvisibilityRules.speedDurationTicks(true, -1), "endless invisibility");
        test.assertTrue(PhantomInvisibilityRules.refreshesSpeed(false, 0, false, 0, full), "absent: grant");
        test.assertTrue(PhantomInvisibilityRules.refreshesSpeed(true, 1, false, 900, full), "weaker: grant");
        test.assertFalse(PhantomInvisibilityRules.refreshesSpeed(true, 2, false, 21, full), "fresh enough");
        test.assertTrue(PhantomInvisibilityRules.refreshesSpeed(true, 2, false, 20, full), "renew at 20");
        test.assertTrue(PhantomInvisibilityRules.refreshesSpeed(true, 2, false, 25, 30), "stretch to the tail");
        test.assertFalse(PhantomInvisibilityRules.refreshesSpeed(true, 2, false, 30, 30), "tail already matched");
        test.assertFalse(PhantomInvisibilityRules.refreshesSpeed(true, 3, false, 1, full), "stronger kept");
        test.assertFalse(PhantomInvisibilityRules.refreshesSpeed(true, 2, true, -1, full), "endless kept");
        test.assertFalse(PhantomInvisibilityRules.refreshesSpeed(false, 0, false, 0, 0), "nothing left");
        test.complete();
    }

    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        private final BlockPos anchor;
        private final GameWorldComponent game;
        private final NbtCompound savedGame = new NbtCompound();
        private final boolean savedFinalMoment;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(savedGame, world.getRegistryManager());
            savedFinalMoment = TraitWorldComponent.KEY.get(world).isFinalMomentActive();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(Role role, int x) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "phantom-" + participants.size()));
            participants.add(player);
            player.setPosition(anchor.east(x).toCenterPos());
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            game.addRole(player, role);
            return player;
        }

        void tick() throws ReflectiveOperationException {
            var handle = PhantomInvisibilitySpeedService.class.getDeclaredMethod("tick", ServerWorld.class);
            handle.setAccessible(true);
            handle.invoke(null, world);
        }

        @Override
        public void close() {
            for (var player : participants) {
                ResetPlayer.EVENT.invoker().onReset(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            TraitWorldComponent.KEY.get(world).setFinalMomentActive(savedFinalMoment);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }
}
