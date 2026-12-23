package dev.caecorthus.sparkdlc.role.killer.specter;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.silencer.SilencedPlayerComponent;

/**
 * The Specter holding Conscience (owner 2026-12-15). Each test fakes an ACTIVE round inside one call and puts it back.
 * 持有善良的幽魂（所有者 2026-12-15）。每个测试在一次调用内伪造一局 ACTIVE 对局并还原。
 */
public final class KindSpecterGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShriekGivesSanityBack(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity specter = round.kindSpecter();
            ServerPlayerEntity marked = round.add(WatheRoles.CIVILIAN, 2);
            sanity(marked, 50);
            // A plain Specter's fear is replaced, not added to. / 普通幽魂的恐惧被取代，而不是叠加。
            SpecterFearComponent fear = SpecterFearComponent.KEY.get(marked);
            fear.addLevel(1, false);
            test.assertEquals(1, syncedLevel(fear, marked), "fear reaches the client");
            SpecterPlayerComponent.KEY.get(specter).mark(marked.getUuid());
            SpecterSkillService.use(specter);
            test.assertEquals(0, syncedLevel(fear, marked), "soothing shows no fear moodle");
            for (int tick = 0; tick < SpecterRules.fearDrainIntervalTicks(2); tick++) {
                fear.serverTick();
            }
            assertSanity(test, marked, 60, "two soothing levels give 10 sanity back after 10 s");
        }
        test.complete();
    }

    private static int syncedLevel(SpecterFearComponent fear, ServerPlayerEntity owner) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), owner.getRegistryManager());
        fear.writeSyncPacket(buf, owner);
        return buf.readVarInt();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShopSellsTheKindTriggerAndItHealsForAnyPlacer(TestContext test)
            throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity specter = round.kindSpecter();
            ItemStack sold = ShopUtils.getShopEntriesForPlayer(specter).stream()
                    .filter(entry -> SpecterShopService.ENTRY_ID.equals(entry.id()))
                    .map(ShopEntry::stack)
                    .findFirst()
                    .orElse(ItemStack.EMPTY);
            test.assertTrue(sold.isOf(SparkDlcItems.kindGhostTrigger()), "the kind Specter buys the kind trigger");

            ServerPlayerEntity placer = round.add(WatheRoles.CIVILIAN, 2);
            BlockPos floor = round.anchor.add(2, -1, 0);
            round.world.setBlockState(floor, Blocks.STONE.getDefaultState());
            placer.setPitch(90.0F);
            placer.setStackInHand(Hand.MAIN_HAND, sold.copy());
            SilencedPlayerComponent silence = SilencedPlayerComponent.KEY.get(placer);
            silence.applySilence(specter.getUuid());
            test.assertEquals(ActionResult.FAIL, sold.getItem().use(round.world, placer, Hand.MAIN_HAND).getResult(),
                    "silence prevents even a civilian from placing the trigger");
            silence.reset();
            sold.getItem().use(round.world, placer, Hand.MAIN_HAND);
            List<GhostTriggerEntity> placed = round.world.getEntitiesByClass(GhostTriggerEntity.class,
                    new Box(floor).expand(1.0D), trigger -> true);
            test.assertTrue(placed.size() == 1 && placed.getFirst().writeNbt(new NbtCompound()).getBoolean("Kind"),
                    "a civilian places the kind trigger");
            placed.getFirst().discard();
            round.world.removeBlock(floor, false);

            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 3);
            sanity(victim, 40);
            SpecterTriggerService.applyTrigger(victim, placer.getUuid(), true);
            assertSanity(test, victim, 70, "stepping on it gives 30 sanity back");
            test.assertTrue(victim.hasStatusEffect(StatusEffects.NIGHT_VISION)
                    && victim.hasStatusEffect(StatusEffects.SPEED)
                    && !victim.hasStatusEffect(StatusEffects.BLINDNESS), "it helps and never blinds");
            test.assertTrue(SpecterEffects.isBrave(victim), "whoever steps on it becomes Brave");

            SpecterTriggerService.applyTrigger(specter, specter.getUuid(), true);
            test.assertFalse(SpecterEffects.isBrave(specter), "the Specter never becomes Brave");

            GameFunctions.killPlayer(victim, false, null, GameConstants.DeathReasons.KNIFE);
            test.assertFalse(SpecterEffects.isBrave(victim), "Brave ends with the player's death");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKindOtherworldFavoursTheBrave(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity specter = round.kindSpecter();
            ServerPlayerEntity brave = round.add(WatheRoles.CIVILIAN, 40);
            ServerPlayerEntity near = round.add(WatheRoles.CIVILIAN, 9);
            ServerPlayerEntity far = round.add(WatheRoles.KILLER, 12);
            SpecterEffects.grantBrave(brave);
            sanity(brave, 30);
            sanity(near, 30);
            SpecterSecondSkillComponent skill = SpecterSecondSkillComponent.KEY.get(specter);
            for (int tick = 0; tick < SpecterRules.SECOND_SKILL_UNLOCK_TICKS && !skill.canActivate(); tick++) {
                skill.serverTick();
            }
            SpecterSecondSkillService.use(specter);
            SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(round.world);
            test.assertTrue(otherworld.isKindOpen(), "a Specter holding Conscience opens the kind window");
            test.assertEquals(2, skill.getShieldLayers(), "one Brave player is worth two layers, low sanity nothing");
            test.assertTrue(brave.getStatusEffect(StatusEffects.SPEED).getAmplifier() == 1
                    && !brave.hasStatusEffect(StatusEffects.SLOWNESS), "the Brave get Speed II and are not slowed");
            test.assertTrue(holdsSword(brave) && holdsSword(near) && holdsSword(far) && !holdsSword(specter),
                    "everyone but the Specter holds a Peachwood Sword, a killer included");
            test.assertTrue(SpecterFeatureService.seesKindSpecter(brave, specter), "the Brave see her map-wide");
            test.assertFalse(SpecterFeatureService.seesKindSpecter(far, specter), "others not beyond 10 blocks");
            test.assertTrue(SpecterFeatureService.seesKindSpecter(near, specter), "others see her within 10 blocks");
            SpecterEffects.grantBrave(near);
            SpecterOtherworldService.refresh(round.world);
            test.assertFalse(near.hasStatusEffect(StatusEffects.SLOWNESS), "turning Brave ends the window's slowness");
            SpecterEffects.clearBrave(near);

            for (int tick = 0; tick < SpecterRules.KIND_RESTORE_INTERVAL_TICKS; tick++) {
                otherworld.serverTick();
            }
            assertSanity(test, brave, 50, "the Brave regain 20 sanity after 5 s");
            assertSanity(test, near, 30, "nobody else does");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKindSpecterMayKillAnyoneInTheOtherworld(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity specter = round.kindSpecter();
            ServerPlayerEntity sane = round.add(WatheRoles.CIVILIAN, 2);
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 3);
            SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(round.world);
            otherworld.start(200, null);
            test.assertTrue(SpecterOtherworldService.blocksKill(sane, specter, GameConstants.DeathReasons.KNIFE, false),
                    "the plain window keeps its targeting rule");
            otherworld.start(200, specter.getUuid());
            ServerPlayerEntity plain = round.add(SparkDlcRoles.specter(), 4);
            test.assertTrue(SpecterOtherworldService.blocksKill(sane, plain, GameConstants.DeathReasons.KNIFE, false),
                    "a plain Specter beside her keeps the targeting rule");
            GameFunctions.killPlayer(killer, false, specter, GameConstants.DeathReasons.KNIFE);
            test.assertTrue(round.game.isPlayerDead(killer.getUuid()), "a killer dies to the kind Specter");
            GameFunctions.killPlayer(sane, false, specter, GameConstants.DeathReasons.KNIFE);
            test.assertTrue(round.game.isPlayerDead(sane.getUuid()), "so does a sane passenger");
        }
        test.complete();
    }

    private static void sanity(ServerPlayerEntity player, int percent) {
        PlayerMoodComponent.KEY.get(player).setMood(percent / 100.0F);
    }

    private static void assertSanity(TestContext test, ServerPlayerEntity player, int expected, String message) {
        test.assertEquals(expected, Math.round(PlayerMoodComponent.KEY.get(player).getMood() * 100.0F), message);
    }

    private static boolean holdsSword(ServerPlayerEntity player) {
        return player.getInventory().contains(SpecterPeachwoodService::isPeachwoodSword);
    }

    private static final class Round implements AutoCloseable {
        private final ServerWorld world;
        private final GameWorldComponent game;
        private final NbtCompound oldGame = new NbtCompound();
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();
        private final BlockPos anchor;

        @SuppressWarnings("unchecked")
        Round(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(oldGame, world.getRegistryManager());
            var field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity kindSpecter() {
            ServerPlayerEntity specter = add(SparkDlcRoles.specter(), 0);
            TraitPlayerComponent.KEY.get(specter).setActiveTraits(List.of(TraitIds.CONSCIENCE),
                    TraitAssignmentReason.COMMAND);
            SpecterSecondSkillComponent.KEY.get(specter).assignForRole(SparkDlcRoles.specter());
            return specter;
        }

        ServerPlayerEntity add(Role role, int east) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "kind-test-" + players.size()));
            players.add(player);
            player.setPosition(anchor.add(east, 0, 0).toCenterPos());
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        @Override
        public void close() {
            SpecterOtherworldComponent.KEY.get(world).clear();
            for (ServerPlayerEntity player : players) {
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
    }
}
