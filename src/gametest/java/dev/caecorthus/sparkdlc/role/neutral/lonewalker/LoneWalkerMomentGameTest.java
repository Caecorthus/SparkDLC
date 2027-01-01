package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.command.trait.TraitLockValidationService;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyWorldComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.sabotage.BlackoutDetailsAccessor;
import dev.caecorthus.sparkdlc.mixin.sabotage.WorldBlackoutComponentAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.net.FirePotionLauncherC2SPacket;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFakeBodies;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFeignService;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelVictory;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionLauncherFireService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionLauncherLoad;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionShellEntity;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.selection.TraitRules;
import dev.caecorthus.sparkdlc.trait.selection.TraitSelector;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.BlackoutEffect;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheProperties;
import dev.doctor4t.wathe.record.GameRecordManager;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SentMessage;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.level.ServerWorldProperties;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.corruptcop.CorruptCopPlayerComponent;
import org.agmas.noellesroles.music.MusicMomentType;
import org.agmas.noellesroles.music.WorldMusicComponent;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.agmas.noellesroles.survivalmaster.SurvivalMasterPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * The Refugee trait and the Lone Walker Moment (PR #53, StarRailExpress' Refugee / Loose End): the trait gate, the
 * revival queue, the Moment's clock and skill block, the rewind and the timeout. Every test runs inside one game-test
 * call, drives the world component's tick with explicit ticks and puts the world's round state back afterwards.
 * 难民词条与孤行者时刻（PR #53，StarRailExpress 的难民 / 亡命徒）：词条门槛、复活队列、时刻的时钟与技能封锁、回溯与超时。每个测试
 * 都在一次游戏测试调用内完成，用显式的 tick 驱动世界组件，结束后还原世界的对局状态。
 */
public final class LoneWalkerMomentGameTest implements FabricGameTest {

    /**
     * Only Refugee crosses factions. The threat count, role exclusions and Lone Walker toggle still apply.
     * 只有难民改为不限阵营，威胁人数、身份排除和孤行者开关仍然生效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refugeeGate(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity civilian = round.add("Civ", WatheRoles.CIVILIAN);
            round.add("K1", WatheRoles.KILLER);
            round.add("K2", WatheRoles.KILLER);
            GameWorldComponent game = round.game;
            Trait refugee = TraitRegistry.get(TraitIds.REFUGEE);
            test.assertEquals(refugee.audience(), TraitAudience.UNIVERSAL, "global draw pool");
            test.assertTrue(refugee.uniquePerGame() && refugee.hiddenFromOwnerAtStart(), "hidden and unique");
            test.assertFalse(refugee.occupiesTraitSlot(), "no missing slot gives it away");
            var ids = List.of(TraitIds.REFUGEE);
            test.assertFalse(TraitRules.canApplyAll(round.world, game, civilian, WatheRoles.CIVILIAN, ids),
                    "two threats are not enough");
            round.add("K3", WatheRoles.KILLER);
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER, SparkDlcRoleRegistry.fiend(),
                    SparkDlcRoleRegistry.grandWitch(), SparkDlcRoleRegistry.insider())) {
                test.assertTrue(TraitRules.canApplyAll(round.world, game, null, role, ids), "roll " + role.identifier());
                test.assertTrue(TraitLockValidationService.findAudienceConflict(refugee, role) == null,
                        "lock " + role.identifier());
            }
            Role raven = SparkDlcRoleRegistry.blackRaven();
            test.assertFalse(TraitRules.canApplyAll(round.world, game, null, raven, ids), "settlement exclusion");
            test.assertTrue(TraitLockValidationService.findAudienceConflict(refugee, raven) != null,
                    "cannot lock an excluded role");
            for (var id : List.of(LastStandTrait.ID, JesterTrait.ID)) {
                test.assertFalse(TraitRules.canApplyAll(round.world, game, null, WatheRoles.KILLER, List.of(id)),
                        id + " remains civilian only");
            }
            test.assertFalse(TraitRules.canApplyAll(round.world, game, civilian, WatheRoles.CIVILIAN,
                    List.of(TraitIds.REFUGEE, LastStandTrait.ID)), "never next to Last Stand");
            game.setRoleEnabled(SparkDlcRoleRegistry.loneWalker(), false);
            test.assertFalse(TraitRules.canApplyAll(round.world, game, civilian, WatheRoles.CIVILIAN, ids),
                    "the Lone Walker switched off in the role list switches the trait off");
        }
        test.complete();
    }

    /** A killer's draw uses up the civilian's chance too. / 杀手抽到难民后，平民也不能再抽到。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refugeeIsUniqueAcrossFactions(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity civilian = round.add("Civ", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("K1", WatheRoles.KILLER);
            round.add("K2", WatheRoles.KILLER);
            round.add("K3", WatheRoles.KILLER);
            // Leave just Refugee in an isolated pool so every eligible draw must pick it.
            // 在独立的候选池中只保留难民，确保符合条件时必定抽中。
            TraitWorldComponent pool = new TraitWorldComponent(round.world);
            pool.setTraitSlotRollChance(1.0f);
            var others = TraitRegistry.values().stream().map(Trait::id).filter(id -> !id.equals(TraitIds.REFUGEE)).toList();
            Random random = new Random(1);
            var draw = TraitSelector.selectRandomTraits(round.world, round.game, pool, killer, random, 4, List.of(), others);
            test.assertEquals(draw, List.of(TraitIds.REFUGEE), "killer draws Refugee");
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(killer);
            traits.setActiveTraits(draw, TraitAssignmentReason.RANDOM);
            test.assertFalse(traits.isVisibleToOwner(TraitIds.REFUGEE), "hidden from its holder");
            test.assertTrue(TraitSelector.selectRandomTraits(round.world, round.game, pool, civilian, random, 4,
                    draw, others).isEmpty(), "reserved during the deal");
            pool.markUniqueTraitUsed(TraitIds.REFUGEE);
            test.assertTrue(TraitSelector.selectReplacementTraits(round.world, round.game, pool, civilian, random, 4,
                    List.of(), 1, others).isEmpty(), "still unique on a mid-round redraw");
        }
        test.complete();
    }

    /**
     * A Refugee's death queues the comeback for 2400 ticks; at the due tick the player is alive again as the Lone Walker
     * with the loadout, the trait spent and the body gone; the Moment opens, sets the clock to the old time + 120 s and
     * blocks role skills for everyone.
     * 难民死亡后归来排队 2400 tick；到期时玩家以孤行者身份复活，带着装备、词条已消耗、尸体已移除；时刻开启，时钟设为原时间 + 120
     * 秒，所有人的职业技能被封锁。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void deathQueuesTheRefugeeAndTheMomentOpens(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity bystander = round.add("Bystander", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            SparkTraitsApi.restoreActiveTraitsForRuntime(refugee, List.of(TraitIds.REFUGEE), List.of());
            long now = round.world.getTime();

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            // Set after the kill: Wathe may add time on a death. 在击杀之后设置：Wathe 可能在死亡时加时。
            round.clock.setTime(1000);
            RefugeeComponent component = round.component;
            test.assertEquals(component.countdownTicksFor(refugee.getUuid(), now),
                    LoneWalkerMomentRules.REVIVE_DELAY_TICKS, "queued for two minutes");
            test.assertFalse(round.bodiesOf(refugee).isEmpty(), "the Refugee left a body");
            test.assertFalse(SparkTraitsApi.isRoleSkillBlocked(bystander), "no Moment, no block");

            component.tickAt(round.world, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS - 1);
            test.assertFalse(GameFunctions.isPlayerPlayingAndAlive(refugee), "not before the due tick");

            component.tickAt(round.world, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "back in the round");
            test.assertTrue(refugee.interactionManager.getGameMode() == GameMode.ADVENTURE, "in adventure mode");
            test.assertTrue(LoneWalkerRules.isLoneWalker(round.game.getRole(refugee)), "as the Lone Walker");
            test.assertTrue(refugee.getInventory().contains(new ItemStack(SparkDlcItems.outlawKnife())),
                    "with the Lone Walker's loadout");
            test.assertFalse(SparkTraitsApi.hasActiveTrait(refugee, TraitIds.REFUGEE), "the trait is spent");
            test.assertTrue(round.bodiesOf(refugee).isEmpty(), "the Refugee's own body is gone");
            test.assertTrue(component.isMomentActive(), "the Moment runs");
            test.assertEquals(round.clock.getTime(), 1000 + LoneWalkerMomentRules.CLOCK_BONUS_TICKS,
                    "the clock is the old time plus 120 s");
            test.assertTrue(SparkTraitsApi.isRoleSkillBlocked(bystander), "role skills are blocked for everyone");
            test.assertTrue(SparkTraitsApi.isRoleSkillBlocked(refugee), "the Lone Walker's too");
        }
        test.complete();
    }

    /**
     * The Lone Walker belongs to no side: a Conscience killer who returns as one is no longer settled by Conscience, and
     * a living Conscience killer who is made one loses it and keeps the other traits.
     * 孤行者不属于任何阵营：带善良的杀手以孤行者归来后，结算不再按善良判定；仍存活的善良杀手变成孤行者时失去善良，保留其他词条。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void becomingTheLoneWalkerDropsConscience(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.KILLER);
            ServerPlayerEntity living = round.add("Living", WatheRoles.KILLER);
            round.add("Bystander", WatheRoles.CIVILIAN);
            SparkTraitsApi.restoreActiveTraitsForRuntime(refugee, List.of(TraitIds.REFUGEE, TraitIds.CONSCIENCE), List.of());
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, round.world.getTime() + LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            test.assertTrue(LoneWalkerRules.isLoneWalker(round.game.getRole(refugee)), "back as the Lone Walker");
            test.assertEquals(SparkTraitsApi.getRoundEndTraitIds(round.world, refugee.getUuid()), List.of(),
                    "settled without the old life's traits");

            SparkTraitsApi.restoreActiveTraitsForRuntime(living, List.of(TraitIds.CONSCIENCE, TraitIds.STANDS_FIRM), List.of());
            LoneWalkerService.promote(round.world, round.game, living);
            test.assertEquals(SparkTraitsApi.getActiveTraitIds(living), List.of(TraitIds.STANDS_FIRM),
                    "Conscience goes, the rest stays");
        }
        test.complete();
    }

    /**
     * The last Lone Walker dies: a player killed during the Moment comes back with the inventory and money of the
     * snapshot and without the body; the clock goes back; the Lone Walker stays dead; an older body stays.
     * 最后一名孤行者死亡：时刻中被杀的玩家按快照的物品与金币归来，尸体消失；时钟拨回；孤行者保持死亡；更早的尸体保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRewindBringsBackTheMomentsDead(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity victim = round.add("Victim", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            PlayerBodyEntity olderBody = round.spawnBody(UUID.randomUUID(), now - 200);
            victim.getInventory().setStack(0, new ItemStack(Items.APPLE, 3));
            PlayerShopComponent.KEY.get(victim).setBalance(123);

            RefugeeComponent component = round.component;
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.clock.setTime(1500);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            test.assertTrue(component.isMomentActive(), "the Moment opened");
            test.assertTrue(olderBody.isAlive(), "an earlier body survives the revival");

            PlayerShopComponent.KEY.get(victim).setBalance(5);
            GameFunctions.killPlayer(victim, true, null, GameConstants.DeathReasons.KNIFE, true);
            victim.getInventory().clear();
            test.assertFalse(round.bodiesOf(victim).isEmpty(), "the victim left a body");

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.tickAt(round.world, now + 1);

            test.assertFalse(component.isMomentActive(), "the Moment is over");
            test.assertEquals(round.clock.getTime(), 1500, "the clock went back");
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(victim), "the victim is back");
            test.assertTrue(victim.interactionManager.getGameMode() == GameMode.ADVENTURE, "out of spectator");
            test.assertEquals(PlayerShopComponent.KEY.get(victim).getBalance(), 123, "the money of the snapshot");
            test.assertEquals(victim.getInventory().getStack(0).getCount(), 3, "the inventory of the snapshot");
            test.assertTrue(victim.getInventory().getStack(0).isOf(Items.APPLE), "the very items");
            test.assertTrue(round.bodiesOf(victim).isEmpty(), "the victim's Moment body is gone");
            test.assertTrue(round.game.isPlayerDead(refugee.getUuid()), "the Lone Walker stays dead");
            test.assertTrue(olderBody.isAlive(), "an earlier body survives the rewind");
            test.assertFalse(SparkTraitsApi.isRoleSkillBlocked(victim), "skills are free again");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noSettlementBetweenWalkerDeathAndRewind(TestContext test) {
        ServerWorld world = test.getWorld();
        var sisterMoment = FurandoruWorldComponent.KEY.get(world);
        GameRoundEndComponent result = GameRoundEndComponent.KEY.get(world.getScoreboard());
        NbtCompound saved = new NbtCompound();
        result.writeToNbt(saved, world.getRegistryManager());
        try (Round round = new Round(test)) {
            round.game.setGameMode(WatheGameModes.MURDER);
            round.clock.setTime(1200);
            var sister = round.add("Sister", SparkDlcRoleRegistry.furandoru());
            var killer = round.add("Killer", WatheRoles.KILLER);
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            sisterMoment.startLastStand();
            LoneWalkerMomentDriver.open(world, walker, world.getTime());
            GameFunctions.killPlayer(sister, true, walker, knife, true);
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            round.game.getGameMode().tickServerGameLoop(world, round.game);
            test.assertTrue(round.game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "the surviving side must not win before rewind");
            round.component.serverTick();
            round.game.getGameMode().tickServerGameLoop(world, round.game);
            test.assertTrue(round.game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(sister)
                    && sisterMoment.lastStand(), "the Sister resumes her Moment");
        } finally {
            sisterMoment.clear();
            result.readFromNbt(saved, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void survivalAtZeroWinsWithoutKillingTheWalker(TestContext test) {
        ServerWorld world = test.getWorld();
        GameRoundEndComponent result = GameRoundEndComponent.KEY.get(world.getScoreboard());
        NbtCompound saved = new NbtCompound();
        result.writeToNbt(saved, world.getRegistryManager());
        try (Round round = new Round(test)) {
            round.game.setGameMode(WatheGameModes.MURDER);
            round.clock.setTime(7500);
            var survivor = round.add("Survivor", Noellesroles.SURVIVAL_MASTER);
            var killer = round.add("Killer", WatheRoles.KILLER);
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(walker, true, killer, GameConstants.DeathReasons.KNIFE, true);
            var survival = SurvivalMasterPlayerComponent.KEY.get(survivor);
            survival.initializeForGame(1);
            survival.checkAndTriggerMoment(world, 2);
            LoneWalkerMomentDriver.open(world, walker, world.getTime());
            for (int i = 1; i < SurvivalMasterPlayerComponent.SURVIVAL_MOMENT_DURATION; i++) {
                survival.serverTick();
            }
            round.game.getGameMode().tickServerGameLoop(world, round.game);
            test.assertTrue(survival.getSurvivalMomentTicks() == 1 && round.game.isRunning(), "one tick left");
            survival.serverTick();
            round.component.serverTick();
            round.game.getGameMode().tickServerGameLoop(world, round.game);
            test.assertTrue(round.game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                            && result.getWinStatus() == GameFunctions.WinStatus.PASSENGERS
                            && !round.game.isPlayerDead(walker.getUuid()), "survival wins without a timeout death");
        } finally {
            result.readFromNbt(saved, world.getRegistryManager());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindEndsDepressionTriggeredInsideTheMoment(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        ServerWorldProperties time = (ServerWorldProperties) world.getLevelProperties();
        long start = world.getTime();
        try (Round round = new Round(test)) {
            var target = round.add("Target", WatheRoles.CIVILIAN);
            var pending = round.add("Pending", WatheRoles.CIVILIAN);
            var killer = round.add("Killer", WatheRoles.KILLER);
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            for (var player : List.of(target, pending)) {
                TraitPlayerComponent.KEY.get(player).setActiveTraits(List.of(CivilianTraits.DEPRESSION),
                        TraitAssignmentReason.INTERNAL);
            }
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            LoneWalkerMomentDriver.open(world, walker, start);
            GameFunctions.killPlayer(target, false, killer, knife);
            var tick = DepressionTraitService.class.getDeclaredMethod("tickWorld", ServerWorld.class);
            tick.setAccessible(true);
            time.setTime(start + DepressionTraitService.FAKE_DEATH_TICKS);
            tick.invoke(null, world);
            test.assertTrue(DepressionTraitService.isPsychoActive(target), "a surviving killer triggered rage");
            GameFunctions.killPlayer(pending, false, killer, knife);
            test.assertTrue(DepressionTraitService.isPending(pending), "second player is still feigning");
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            round.component.serverTick();
            time.setTime(start + 2 * DepressionTraitService.FAKE_DEATH_TICKS);
            tick.invoke(null, world);
            test.assertFalse(DepressionTraitService.isPsychoActive(target) || DepressionTraitService.isPending(target)
                    || PlayerPsychoComponent.KEY.get(target).getPsychoTicks() > 0, "no rage after rewind");
            test.assertFalse(pending.isSpectator() || pending.isInvulnerable() || DepressionTraitService.isPsychoActive(pending)
                    || !round.bodiesOf(pending).isEmpty(), "no fake body or delayed rage after rewind");
        } finally {
            time.setTime(start);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindRestoresTheCorruptCopMomentTrack(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            ServerPlayerEntity cop = round.add("Cop", Noellesroles.CORRUPT_COP);
            round.add("Killer", WatheRoles.KILLER);
            CorruptCopPlayerComponent moment = CorruptCopPlayerComponent.KEY.get(cop);
            WorldMusicComponent music = WorldMusicComponent.KEY.get(round.world);
            MusicMomentType previous = music.getCurrentMoment();
            int previousIndex = music.getMusicIndex();
            try {
                long now = round.world.getTime();
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                moment.initializeForGame(10);
                moment.checkAndTriggerMoment(2);
                int track = music.getMusicIndex();
                test.assertEquals(music.getCurrentMoment(), MusicMomentType.CORRUPT_COP_MOMENT, "cop moment opened");
                LoneWalkerMomentDriver.open(round.world, walker, now);
                GameFunctions.killPlayer(cop, true, walker, GameConstants.DeathReasons.KNIFE, true);
                test.assertEquals(music.getCurrentMoment(), MusicMomentType.NONE, "death stops the track");
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.tickAt(round.world, now + 1);
                test.assertTrue(moment.isCorruptCopMomentActive(), "cop moment restored");
                test.assertEquals(music.getCurrentMoment(), MusicMomentType.CORRUPT_COP_MOMENT, "world music restored");
                test.assertEquals(music.getMusicIndex(), track, "same track as before the rewind");
            } finally {
                music.startMusic(previous, previousIndex);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindStopsThePsychoSoundButKeepsQuietPsycho(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            PlayerPsychoComponent loud = PlayerPsychoComponent.KEY.get(round.add("Loud", WatheRoles.KILLER));
            PlayerPsychoComponent quiet = PlayerPsychoComponent.KEY.get(round.add("Quiet", WatheRoles.CIVILIAN));
            int before = round.game.getPsychosActive();
            try {
                long now = round.world.getTime();
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                test.assertTrue(quiet.startPsycho(PsychoType.VISIBLE_QUIET), "quiet Psycho starts before the Moment");
                LoneWalkerMomentDriver.open(round.world, walker, now);
                test.assertTrue(loud.startPsycho(PsychoType.PUBLIC) && round.game.isPsychoActive(),
                        "public Psycho starts the sound during the Moment");
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.tickAt(round.world, now + 1);
                test.assertTrue(loud.getPsychoTicks() == 0 && quiet.getPsychoTicks() > 0, "player timers rewound");
                test.assertFalse(round.game.isPsychoActive(), "the public Psycho sound must stop on rewind");
            } finally {
                round.game.setPsychosActive(before);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindingASelfKillDoesNotReloadTheSameTr(TestContext test) {
        try (Round round = new Round(test)) {
            var gunner = round.add("Gunner", SparkDlcRoleRegistry.potionGunner());
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            round.map.setPlayArea(new Box(round.anchor).expand(5));
            ItemStack launcher = new ItemStack(SparkDlcItems.potionLauncher());
            PotionLauncherLoad.setLoaded(launcher, PotionShellType.TR);
            gunner.setStackInHand(Hand.MAIN_HAND, launcher);
            gunner.getInventory().setStack(1, new ItemStack(SparkDlcItems.trShell()));
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            LoneWalkerMomentDriver.open(round.world, walker, round.world.getTime());
            walker.clearStatusEffects();
            walker.teleport(round.world, gunner.getX() + 1, gunner.getY(), gunner.getZ(), Set.of(), 0, 0);
            PotionLauncherFireService.fire(gunner, new FirePotionLauncherC2SPacket(0, 0));
            var shell = round.world.getEntitiesByClass(PotionShellEntity.class, gunner.getBoundingBox().expand(2),
                    shot -> gunner.getUuid().equals(shot.gunnerUuid())).getFirst();
            PotionBlastService.detonate(shell, gunner.getPos().add(0.5, 1.0, 0.0));
            shell.discard();
            test.assertTrue(round.game.isPlayerDead(walker.getUuid()) && round.game.isPlayerDead(gunner.getUuid()),
                    "the TR killed both players");
            round.component.serverTick();
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(gunner)
                    && gunner.getMainHandStack().isOf(SparkDlcItems.potionLauncher())
                    && !PotionLauncherLoad.isLoaded(gunner.getMainHandStack())
                    && gunner.getInventory().getStack(1).isOf(SparkDlcItems.trShell()), "only the spare TR returns");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindKeepsTheDuelAndTheWinnersKillerPick(TestContext test) {
        try (Round round = new Round(test)) {
            var winner = round.add("Winner", SparkDlcRoleRegistry.rivalBlades());
            var loser = round.add("Loser", SparkDlcRoleRegistry.rivalBlades());
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            RivalDuelService.pairRound(round.world, round.game);
            GameFunctions.killPlayer(walker, true, null, knife, true);
            LoneWalkerMomentDriver.open(round.world, walker, round.world.getTime());
            GameFunctions.killPlayer(loser, true, winner, knife, true);
            RivalDuelVictory.chooseFaction(winner, RivalDuelWorldComponent.Choice.KILLER);
            test.assertTrue(round.game.getRole(winner) == WatheRoles.KILLER, "killer choice accepted");
            GameFunctions.killPlayer(walker, true, winner, knife, true);
            round.component.serverTick();
            test.assertTrue(round.game.getRole(winner) == WatheRoles.KILLER && round.game.canUseKillerFeatures(winner)
                    && PlayerShopComponent.KEY.get(winner).getBalance() == RivalBladesRules.KILLER_CHOICE_COINS,
                    "the winner keeps killer sight and shop");
            test.assertTrue(RivalBladesPlayerComponent.KEY.get(winner).shields() == RivalBladesRules.WINNER_SHIELDS
                    && !winner.hasStatusEffect(StatusEffects.GLOWING), "winner shields and no duel glow");
        } finally {
            RivalDuelService.clearRound(test.getWorld());
        }
        test.complete();
    }

    /** A dead Rival Blade stays dead; a living one still rewinds. / 死去的对立双刃不复活，活着的仍按快照回溯。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindDoesNotReviveAFallenRivalBlade(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            ServerPlayerEntity fallen = round.add("Fallen", SparkDlcRoleRegistry.rivalBlades());
            ServerPlayerEntity survivor = round.add("Survivor", SparkDlcRoleRegistry.rivalBlades());
            long now = round.world.getTime();
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            RivalBladesPlayerComponent.KEY.get(survivor).startDuel(3, false);
            survivor.getInventory().setStack(0, new ItemStack(Items.APPLE));
            LoneWalkerMomentDriver.open(round.world, walker, now);
            survivor.getInventory().clear();
            GameFunctions.killPlayer(fallen, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, now + 1);
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, now + 2);

            test.assertTrue(round.game.isPlayerDead(fallen.getUuid()) && !round.bodiesOf(fallen).isEmpty(),
                    "the fallen Rival Blade stays dead with their body");
            test.assertTrue(fallen.getCameraEntity() == fallen, "the dead spectator's camera is released");
            test.assertTrue(survivor.getInventory().getStack(0).isOf(Items.APPLE), "the living Rival Blade rewinds");
            test.assertTrue(RivalBladesPlayerComponent.KEY.get(survivor).shields() == 3, "duel shields survive rewind");
        }
        test.complete();
    }

    /** The returning player must be able to attack as a living Lone Walker. / 归来的孤行者必须能以活人身份出手。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void returningRefugeeCannotCarryWraithState(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("Killer", WatheRoles.KILLER);
            SparkTraitsApi.restoreActiveTraitsForRuntime(refugee, List.of(TraitIds.REFUGEE), List.of());
            long now = round.world.getTime();
            WraithRoundComponent quota = WraithRoundComponent.KEY.get(round.world);
            NbtCompound previous = new NbtCompound();
            quota.writeToNbt(previous, round.world.getRegistryManager());
            try {
                quota.beginRound(20, new WraithSettings(100, 1, 2));
                GameFunctions.killPlayer(refugee, true, killer, GameConstants.DeathReasons.KNIFE);
                finishConversions(round.world);
                test.assertEquals(quota.getConsumedCount(), 0, "the queued Refugee takes no Wraith slot");
                round.component.tickAt(round.world, now + LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
                test.assertTrue(LoneWalkerRules.isLoneWalker(round.game.getRole(refugee)), "the Refugee returned");
                test.assertFalse(WraithPlayerComponent.KEY.get(refugee).isActive(), "the Lone Walker is no Wraith");
                refugee.setYaw(-90.0F);
                test.assertTrue(OutlawKnifeItem.dash(refugee) == killer, "the returning Lone Walker hits the living");
            } finally {
                WraithLifecycle.clearPlayer(refugee);
                quota.readFromNbt(previous, round.world.getRegistryManager());
            }
        }
        test.complete();
    }

    /** A guaranteed conversion must wait for an ordinary death outside the Moment. / 必定转化也要等到时刻外的普通死亡。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void watchersNeverBecomeWraiths(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            ServerPlayerEntity victim = round.add("Victim", WatheRoles.CIVILIAN);
            ServerPlayerEntity other = round.add("Other", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(walker.getUuid());
            LoneWalkerMomentDriver.open(round.world, walker, now);
            ServerPlayerEntity late = round.add("Late", WatheRoles.CIVILIAN);
            WraithRoundComponent quota = WraithRoundComponent.KEY.get(round.world);
            NbtCompound previous = new NbtCompound();
            quota.writeToNbt(previous, round.world.getRegistryManager());
            try {
                quota.beginRound(20, new WraithSettings(100, 1, 2));
                GameFunctions.killPlayer(victim, true, walker, GameConstants.DeathReasons.KNIFE);
                GameFunctions.killPlayer(other, true, killer, GameConstants.DeathReasons.KNIFE);
                GameFunctions.killPlayer(late, true, walker, GameConstants.DeathReasons.KNIFE);
                // Conversion can run before the next watcher update. / 转化可能先于下一次观看者更新。
                finishConversions(round.world);
                for (ServerPlayerEntity dead : List.of(victim, other, late)) {
                    test.assertFalse(WraithPlayerComponent.KEY.get(dead).isActive(), "no conversion for " + dead.getName());
                    test.assertTrue(dead.isSpectator(), "the dead player stays in spectator mode");
                }
                test.assertEquals(quota.getConsumedCount(), 0, "no Wraith slots spent");
                round.component.tickAt(round.world, now + 1);
                test.assertTrue(victim.getCameraEntity() == walker && other.getCameraEntity() == walker,
                        "both victims watch the Lone Walker");
                test.assertFalse(RefugeeComponent.isWatcher(late), "the late arrival had no snapshot");

                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.tickAt(round.world, now + 2);
                test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(victim) && victim.getCameraEntity() == victim,
                        "the victim returns with their own view");
                GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
                finishConversions(round.world);
                test.assertTrue(WraithPlayerComponent.KEY.get(victim).isActive(), "a later death can convert");
                test.assertEquals(quota.getConsumedCount(), 1, "only that death spent a slot");
            } finally {
                WraithLifecycle.clearPlayer(victim);
                WraithLifecycle.clearPlayer(other);
                WraithLifecycle.clearPlayer(late);
                quota.readFromNbt(previous, round.world.getRegistryManager());
            }
        }
        test.complete();
    }

    /**
     * Nobody becomes a Wraith while the Moment runs (owner 2026-12-12: "孤行者期间应该不会有人变冤魂"): not a player
     * without a snapshot whom a killer stabs, not the Lone Walker itself, even with a guaranteed conversion.
     * 时刻进行中没有人会变成冤魂（所有者 2026-12-12：“孤行者期间应该不会有人变冤魂”）：被杀手刺死的无快照玩家不会，孤行者自己也不会，
     * 即使转化必定发生。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void nobodyBecomesAWraithWhileTheMomentRuns(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            round.add("Bystander", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(walker.getUuid());
            LoneWalkerMomentDriver.open(round.world, walker, now);
            test.assertTrue(round.component.isMomentActive(), "the Moment opened");
            ServerPlayerEntity late = round.add("Late", WatheRoles.CIVILIAN);
            WraithRoundComponent quota = WraithRoundComponent.KEY.get(round.world);
            NbtCompound previous = new NbtCompound();
            quota.writeToNbt(previous, round.world.getRegistryManager());
            try {
                quota.beginRound(20, new WraithSettings(100, 1, 2));
                GameFunctions.killPlayer(late, true, killer, GameConstants.DeathReasons.KNIFE);
                GameFunctions.killPlayer(walker, true, killer, GameConstants.DeathReasons.KNIFE, true);
                finishConversions(round.world);
                test.assertTrue(round.game.isPlayerDead(late.getUuid()) && round.game.isPlayerDead(walker.getUuid()),
                        "both died");
                test.assertFalse(WraithPlayerComponent.KEY.get(late).isActive(),
                        "a killer's victim without a snapshot is no Wraith");
                test.assertFalse(WraithPlayerComponent.KEY.get(walker).isActive(), "the Lone Walker is no Wraith");
                test.assertEquals(quota.getConsumedCount(), 0, "no Wraith slots spent");
            } finally {
                WraithLifecycle.clearPlayer(late);
                WraithLifecycle.clearPlayer(walker);
                quota.readFromNbt(previous, round.world.getRegistryManager());
            }
        }
        test.complete();
    }

    /**
     * The rewind puts the killer team's shared purse back to its balance at the opening (owner 2026-12-12: "孤行者时刻
     * 回溯不会回溯团队经济"): what was earned and spent from it during the Moment is undone.
     * 回溯把杀手团队的共享钱包放回开启时的余额（所有者 2026-12-12：“孤行者时刻回溯不会回溯团队经济”）：时刻中存入与花掉的都被撤销。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRewindPutsTheKillerTeamPurseBack(TestContext test) {
        ServerWorld world = test.getWorld();
        KillerTeamEconomyWorldComponent purse = KillerTeamEconomyWorldComponent.KEY.get(world);
        NbtCompound previous = new NbtCompound();
        purse.writeToNbt(previous, world.getRegistryManager());
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            round.add("Bystander", WatheRoles.CIVILIAN);
            round.add("KillerOne", WatheRoles.KILLER);
            round.add("KillerTwo", WatheRoles.KILLER);
            long now = round.world.getTime();
            purse.initializeRound(2);
            purse.recordIncome(400);
            test.assertEquals(purse.getBalance(), 100, "income 400 shared by two members pays 100 into the purse");

            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(walker.getUuid());
            LoneWalkerMomentDriver.open(round.world, walker, now);
            test.assertTrue(round.component.isMomentActive(), "the Moment opened");
            purse.recordIncome(800);
            test.assertTrue(purse.spend(50), "the purse pays during the Moment");
            test.assertEquals(purse.getBalance(), 250, "earned and spent during the Moment");

            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, now + 1);
            test.assertFalse(round.component.isMomentActive(), "the Moment rewound");
            test.assertEquals(purse.getBalance(), 100, "the purse is back at its balance at the opening");
        } finally {
            purse.readFromNbt(previous, world.getRegistryManager());
        }
        test.complete();
    }

    private static void finishConversions(ServerWorld world) throws ReflectiveOperationException {
        var activate = WraithConversion.class.getDeclaredMethod("finishActivations", MinecraftServer.class);
        activate.setAccessible(true);
        activate.invoke(null, world.getServer());
    }

    /** The world clock does not rewind with the players. / 里世界的计时不会随玩家一起回溯。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindCannotBringBackAnExpiredOtherworldShield(TestContext test) {
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(test.getWorld());
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            ServerPlayerEntity specter = round.add("Specter", SparkDlcRoleRegistry.specter());
            ServerPlayerEntity attacker = round.add("Attacker", WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            PlayerMoodComponent.KEY.get(attacker).setMood(0.2F);
            SpecterSecondSkillComponent skill = SpecterSecondSkillComponent.KEY.get(specter);
            for (int tick = 0; tick < SpecterRules.SECOND_SKILL_UNLOCK_TICKS && !skill.canActivate(); tick++) {
                skill.serverTick();
            }
            SpecterSecondSkillService.use(specter);
            test.assertTrue(otherworld.isActive() && skill.getShieldLayers() > 0, "the Specter opened with shields");

            long now = round.world.getTime();
            LoneWalkerMomentDriver.open(round.world, walker, now);
            test.assertTrue(round.component.isMomentActive(), "the Lone Walker returned during Otherworld");
            for (int tick = 0; tick < SpecterRules.SECOND_SKILL_DURATION_TICKS; tick++) {
                skill.serverTick();
                otherworld.serverTick();
            }
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, now + SpecterRules.SECOND_SKILL_DURATION_TICKS + 1);
            test.assertFalse(round.component.isMomentActive() || otherworld.isActive(), "both windows ended");
            test.assertTrue(!skill.isActive() && skill.getShieldLayers() == 0 && skill.getCooldownTicks() > 0,
                    "the expired window stays on cooldown without shields");
            test.assertFalse(specter.hasStatusEffect(StatusEffects.INVISIBILITY), "no expired cast invisibility");

            GameFunctions.killPlayer(specter, true, attacker, GameConstants.DeathReasons.KNIFE);
            test.assertTrue(round.game.isPlayerDead(specter.getUuid()), "no expired shield can stop the knife");
        } finally {
            otherworld.clear();
        }
        test.complete();
    }

    /** A feigning Fiend is still alive in Wathe. / 假死中的魔人仍算存活。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindGetsAFeigningFiendOutOfSpectator(TestContext test) throws ReflectiveOperationException {
        HealthModeComponent mode = HealthModeComponent.KEY.get(test.getWorld().getScoreboard());
        boolean previousMode = mode.isEnabled();
        Field match = GameRecordManager.class.getDeclaredField("currentMatch");
        match.setAccessible(true);
        Object previousMatch = match.get(null);
        for (boolean health : new boolean[]{false, true}) {
            try (Round round = new Round(test)) {
                mode.setEnabled(health);
                ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
                ServerPlayerEntity fiend = round.add("Fiend", SparkDlcRoleRegistry.fiend());
                round.add("Killer", WatheRoles.KILLER);
                GameRecordManager.startMatch(round.world, round.game);
                Vec3d start = fiend.getPos();
                boolean invulnerable = fiend.isInvulnerable();
                long now = round.world.getTime();
                ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(walker.getUuid());
                LoneWalkerMomentDriver.open(round.world, walker, now);
                walker.setYaw(-90.0F);
                walker.setPitch(0.0F);
                test.assertTrue(OutlawKnifeItem.dash(walker) == fiend, "the dash hits the dormant Fiend");
                test.assertTrue(FiendFeignService.isFeigning(fiend) && fiend.isSpectator()
                        && GameFunctions.isPlayerPlayingAndAlive(fiend), "the hit starts a feign, not a real death");
                test.assertTrue(round.bodiesOf(fiend).stream().anyMatch(FiendFakeBodies::isFake),
                        "the Fiend left a fake body");
                round.component.tickAt(round.world, now + 1);
                test.assertFalse(RefugeeComponent.isWatcher(fiend), "the Fiend has its own camera lock");

                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.tickAt(round.world, now + 2);
                test.assertFalse(FiendFeignService.isFeigning(fiend), "the rewind ends the feign");
                test.assertTrue(fiend.interactionManager.getGameMode() == GameMode.ADVENTURE
                        && GameFunctions.isPlayerPlayingAndAlive(fiend), "the Fiend can play again");
                test.assertTrue(fiend.getCameraEntity() == fiend && fiend.isInvulnerable() == invulnerable,
                        "camera and invulnerability restored");
                test.assertTrue(round.bodiesOf(fiend).isEmpty(), "the fake body is gone");
                test.assertEquals(fiend.getPos(), start, "the Fiend is back at its original position");
            } finally {
                match.set(null, previousMatch);
                mode.setEnabled(previousMode);
            }
        }
        test.complete();
    }

    /**
     * 3000 ticks after the revival the Lone Walker dies of the timeout, and the round rewinds.
     * 复活 3000 tick 后孤行者因超时死亡，对局回溯。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeoutKillsTheLoneWalkerAndRewinds(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity survivor = round.add("Survivor", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            Vec3d spot = survivor.getPos();

            RefugeeComponent component = round.component;
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.clock.setTime(800);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "the Lone Walker is up");
            survivor.teleport(round.world, spot.x + 3, spot.y, spot.z, Set.of(), 0, 0);

            component.tickAt(round.world, now + LoneWalkerMomentRules.MOMENT_TICKS - 1);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(refugee), "alive until the timeout");
            component.tickAt(round.world, now + LoneWalkerMomentRules.MOMENT_TICKS);
            test.assertTrue(round.game.isPlayerDead(refugee.getUuid()), "the timeout kills the Lone Walker");
            test.assertFalse(component.isMomentActive(), "and ends the Moment");
            test.assertEquals(round.clock.getTime(), 800, "the clock went back");
            test.assertTrue(survivor.getPos().squaredDistanceTo(spot) < 0.01, "the survivor is back where they stood");
        }
        test.complete();
    }

    /**
     * The entrance blackout (owner 2026-12-11): Wathe's blackout cut to five seconds on the lamp and on the world timer,
     * after which Wathe's own tick relights the lamp and takes the Blindness away. The Lone Walker is immune to it as to
     * every blackout: no Blindness, Night Vision instead; a civilian is blinded and gets no answer from the rule.
     * 登场停电（所有者 2026-12-11）：Wathe 的停电在灯与世界计时上都被截短为五秒，之后由 Wathe 自己的 tick 让灯亮回并移除失明。孤行者
     * 免疫这次停电，也免疫所有停电：没有失明，改为夜视；好人会失明，且该规则不为其应答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theEntranceBlackoutLastsFiveSecondsAndSparesTheLoneWalker(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity bystander = round.add("Bystander", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            WorldBlackoutComponent blackout = WorldBlackoutComponent.KEY.get(round.world);
            test.assertFalse(blackout.isBlackoutActive(), "no blackout is on when the test starts");
            BlockPos lampPos = round.anchor.up(3);
            BlockState before = round.world.getBlockState(lampPos);
            try {
                // One lit Wathe lamp inside the play area: without a lamp nothing goes dark. / 游戏区内放一盏点亮的 Wathe 灯：没有灯就不会变暗。
                round.world.setBlockState(lampPos, WatheBlocks.NEON_PILLAR.getDefaultState()
                        .with(Properties.LIT, true).with(WatheProperties.ACTIVE, true));
                round.map.setPlayArea(new Box(round.anchor).stretch(0, 3, 0));
                long now = round.world.getTime();
                GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
                round.component.tickAt(round.world, now);
                test.assertTrue(round.component.isMomentActive(), "the Moment opened");

                WorldBlackoutComponentAccessor accessor = (WorldBlackoutComponentAccessor) blackout;
                test.assertTrue(blackout.isBlackoutActive(), "the lights went out");
                test.assertEquals(accessor.sparkdlc$getTicks(), LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS,
                        "for five seconds on the world timer");
                test.assertFalse(accessor.sparkdlc$getBlackouts().isEmpty(), "the lamp is part of the blackout");
                for (WorldBlackoutComponent.BlackoutDetails lamp : accessor.sparkdlc$getBlackouts()) {
                    test.assertEquals(((BlackoutDetailsAccessor) lamp).sparkdlc$getTime(),
                            LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS, "and five seconds on the lamp");
                }
                test.assertFalse(round.world.getBlockState(lampPos).get(Properties.LIT), "the lamp is dark");
                test.assertTrue(bystander.hasStatusEffect(StatusEffects.BLINDNESS), "a civilian is blinded");
                test.assertFalse(refugee.hasStatusEffect(StatusEffects.BLINDNESS), "the Lone Walker is not blinded");
                test.assertTrue(refugee.hasStatusEffect(StatusEffects.NIGHT_VISION), "and sees in the dark");

                for (int tick = 0; tick < LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS - 1; tick++) {
                    blackout.serverTick();
                }
                test.assertTrue(blackout.isBlackoutActive(), "still dark one tick before the five seconds are over");
                test.assertFalse(refugee.hasStatusEffect(StatusEffects.BLINDNESS),
                        "the Lone Walker stays unblinded through the blackout");
                blackout.serverTick();
                // The tick after the timer ran out is the one that takes the effects away. / 计时归零后的那一 tick 才移除效果。
                blackout.serverTick();
                test.assertFalse(blackout.isBlackoutActive(), "the lights are back by themselves");
                test.assertTrue(round.world.getBlockState(lampPos).get(Properties.LIT), "the lamp is lit again");
                test.assertFalse(bystander.hasStatusEffect(StatusEffects.BLINDNESS), "the Blindness is gone");
                test.assertTrue(round.component.isMomentActive(), "the Moment goes on in the light");

                // Any later blackout: the same rule, asked by Wathe for everyone outside its killer branch.
                // 之后的任何停电：同一条规则，Wathe 会为杀手分支之外的每个人询问。
                refugee.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 600));
                BlackoutEffect.BlackoutResult answer = LoneWalkerService.beforeBlackoutEffect(refugee, 600);
                test.assertTrue(answer != null && answer.cancelled(), "the Lone Walker's rule cancels the Blindness");
                test.assertFalse(refugee.hasStatusEffect(StatusEffects.BLINDNESS), "and takes it away");
                StatusEffectInstance vision = refugee.getStatusEffect(StatusEffects.NIGHT_VISION);
                test.assertTrue(vision != null && vision.getDuration() == 600, "Night Vision for the blackout");
                test.assertTrue(LoneWalkerService.beforeBlackoutEffect(bystander, 600) == null,
                        "the rule does not answer for a civilian");
            } finally {
                blackout.reset();
                round.world.setBlockState(lampPos, before);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMomentsDeadCannotTalkToOtherDeadPlayers(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity walker = round.add("Walker", WatheRoles.CIVILIAN);
            ServerPlayerEntity earlier = round.add("Earlier", WatheRoles.CIVILIAN);
            ServerPlayerEntity other = round.add("Other", WatheRoles.CIVILIAN);
            ServerPlayerEntity victim = round.add("Victim", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            GameFunctions.killPlayer(earlier, true, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(other, true, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            LoneWalkerMomentDriver.open(round.world, walker, now);
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE, true);
            test.assertFalse(deliversChat(earlier, victim), "no dead chat even before the first watcher tick");
            test.assertTrue(RefugeeComponent.blocksDeadVoice(victim, earlier, true)
                            && RefugeeComponent.blocksDeadVoice(earlier, victim, true),
                    "the dead group cannot carry voice in either direction");
            round.component.tickAt(round.world, now + 1);
            test.assertFalse(deliversChat(victim, earlier), "the watcher cannot talk back");
            test.assertTrue(deliversChat(earlier, other) && !RefugeeComponent.blocksDeadVoice(other, earlier, true),
                    "earlier deaths can still talk to each other");
            test.assertTrue(deliversChat(killer, victim) && !RefugeeComponent.blocksDeadVoice(victim, killer, false),
                    "living speakers are unaffected");
            ServerPlayerEntity late = round.add("Late", WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(late, true, killer, GameConstants.DeathReasons.KNIFE, true);
            test.assertTrue(RefugeeComponent.blocksDeadVoice(late, earlier, false) && !deliversChat(late, victim),
                    "even a death without a snapshot is isolated from other dead players");
            test.assertTrue(chatLocked(victim) && chatLocked(late) && !chatLocked(earlier) && !chatLocked(killer),
                    "only players killed in this Moment lose the chat screen");
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.component.tickAt(round.world, now + 2);
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE, true);
            test.assertTrue(deliversChat(earlier, victim) && !RefugeeComponent.blocksDeadVoice(victim, earlier, true),
                    "a new death after rewind has normal dead chat");
            test.assertFalse(chatLocked(late), "the chat screen returns even for a player who stays dead");
        }
        test.complete();
    }

    private static boolean chatLocked(ServerPlayerEntity recipient) {
        ServerWorld world = recipient.getServerWorld();
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        try {
            RefugeeComponent.get(world).writeSyncPacket(buf, recipient);
            RefugeeComponent client = new RefugeeComponent(world);
            client.readFromNbt(buf.readNbt(), world.getRegistryManager());
            return client.blocksLocalChat();
        } finally {
            buf.release();
        }
    }

    private static boolean deliversChat(ServerPlayerEntity speaker, ServerPlayerEntity recipient) {
        ServerPlayNetworkHandler original = recipient.networkHandler;
        try {
            ChatListener listener = new ChatListener(recipient);
            recipient.sendChatMessage(SentMessage.of(SignedMessage.ofUnsigned(speaker.getUuid(), "hello")), false,
                    MessageType.params(MessageType.CHAT, speaker));
            return listener.received;
        } finally {
            recipient.networkHandler = original;
        }
    }

    private static final class ChatListener extends ServerPlayNetworkHandler {
        boolean received;

        ChatListener(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            received |= packet instanceof ChatMessageS2CPacket;
        }
    }

    /**
     * The Moment's watchers (owner 2026-12-11): a player killed during the Moment is held on the Lone Walker's view,
     * whatever asks for another one, and is synced as a watcher; a player who was dead before the Moment spectates as
     * ever; the rewind gives the view back.
     * 时刻的观看者（所有者 2026-12-11）：在时刻中被杀的玩家被固定在孤行者的视角上，无论是什么要求换视角，并作为观看者同步；时刻之前就已
     * 死亡的玩家照常旁观；回溯把视角还回去。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMomentsDeadWatchThroughTheLoneWalker(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity victim = round.add("Victim", WatheRoles.CIVILIAN);
            ServerPlayerEntity earlier = round.add("Earlier", WatheRoles.CIVILIAN);
            ServerPlayerEntity killer = round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            RefugeeComponent component = round.component;

            GameFunctions.killPlayer(earlier, true, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            test.assertTrue(component.isMomentActive(), "the Moment opened");
            test.assertFalse(component.isWatcher(victim.getUuid()), "a living player is no watcher");
            test.assertFalse(RefugeeComponent.isWatcher(earlier), "nor is a player who died before the Moment");

            GameFunctions.killPlayer(victim, true, null, GameConstants.DeathReasons.KNIFE, true);
            test.assertFalse(BodyHealthSpectators.watches(victim), "no living roster for a returning watcher");
            test.assertTrue(BodyHealthSpectators.watches(earlier), "ordinary spectators keep the roster");
            test.assertTrue(RefugeeComponent.isWatcher(victim), "hide Tab at death, before the next tick");
            component.tickAt(round.world, now + 1);
            test.assertTrue(RefugeeComponent.isWatcher(victim), "killed during the Moment: a watcher");
            test.assertTrue(victim.getCameraEntity() == refugee, "who looks through the Lone Walker's eyes");
            test.assertTrue(RefugeeComponent.hidesSkinAndBody(victim, refugee.getUuid()),
                    "the camera target's skin is hidden too");
            test.assertTrue(RefugeeComponent.hidesSkinAndBody(victim, killer.getUuid())
                            && RefugeeComponent.hidesSkinAndBody(victim, earlier.getUuid()),
                    "the watcher sees neither a living player's skin nor an earlier corpse");
            test.assertFalse(RefugeeComponent.hidesSkinAndBody(victim, victim.getUuid()),
                    "the watcher's own skin and corpse are unchanged");
            test.assertFalse(RefugeeComponent.hidesSkinAndBody(earlier, victim.getUuid())
                            || RefugeeComponent.hidesSkinAndBody(killer, victim.getUuid())
                            || RefugeeComponent.hidesSkinAndBody(refugee, victim.getUuid()),
                    "earlier spectators, living players and the Lone Walker keep their view");
            test.assertFalse(component.isWatcher(earlier.getUuid()), "the earlier dead are left alone");
            test.assertTrue(earlier.getCameraEntity() == earlier, "with their own view");
            test.assertFalse(component.isWatcher(killer.getUuid()), "the living too");

            // What vanilla does on the sneak key, on a click on another entity, on its own reset.
            // 原版在潜行键、点击别的实体、自身重置时所做的事。
            victim.setCameraEntity(victim);
            test.assertTrue(victim.getCameraEntity() == refugee, "the watcher cannot leave the view");
            victim.setCameraEntity(killer);
            test.assertTrue(victim.getCameraEntity() == refugee, "nor take somebody else's");
            victim.setCameraEntity(null);
            test.assertTrue(victim.getCameraEntity() == refugee, "nor be reset to their own");
            earlier.setCameraEntity(killer);
            test.assertTrue(earlier.getCameraEntity() == killer, "everybody else's camera is untouched");
            earlier.setCameraEntity(earlier);

            // What the clients get. / 客户端收到的内容。
            NbtCompound synced = new NbtCompound();
            component.writeToNbt(synced, round.world.getRegistryManager());
            RefugeeComponent client = new RefugeeComponent(round.world);
            client.readFromNbt(synced, round.world.getRegistryManager());
            test.assertTrue(client.isWatcher(victim.getUuid()), "the watcher is synced");
            test.assertFalse(client.isWatcher(earlier.getUuid()) || client.isWatcher(refugee.getUuid()),
                    "and nobody else");

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.tickAt(round.world, now + 2);
            test.assertFalse(component.isMomentActive(), "the Moment is over");
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(victim), "the victim is back");
            test.assertFalse(RefugeeComponent.isWatcher(victim), "and no watcher any more");
            test.assertFalse(RefugeeComponent.hidesSkinAndBody(victim, earlier.getUuid()),
                    "the earlier corpse is visible again");
            test.assertTrue(victim.getCameraEntity() == victim, "with their own view back");
            victim.setCameraEntity(killer);
            test.assertTrue(victim.getCameraEntity() == killer, "nothing holds the camera after the Moment");
            victim.setCameraEntity(victim);
        }
        test.complete();
    }

    /**
     * A watcher is let go without a rewind too: one who is alive again by any other revival (off Wathe's dead list, the
     * house way) gets their own view on the next tick, and so does everyone when the round stops.
     * 没有回溯时观看者同样会被放开：经其他任何复活重新存活的观看者（按统一方式移出 Wathe 死亡名单）在下一 tick 拿回自己的视角；对局
     * 停止时所有人也一样。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWatcherIsLetGoWhenRevivedOrWhenTheRoundStops(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity refugee = round.add("Refugee", WatheRoles.CIVILIAN);
            ServerPlayerEntity revived = round.add("Revived", WatheRoles.CIVILIAN);
            ServerPlayerEntity dead = round.add("Dead", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            long now = round.world.getTime();
            RefugeeComponent component = round.component;

            GameFunctions.killPlayer(refugee, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
            component.tickAt(round.world, now);
            GameFunctions.killPlayer(revived, true, null, GameConstants.DeathReasons.KNIFE, true);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.KNIFE, true);
            component.tickAt(round.world, now + 1);
            test.assertTrue(revived.getCameraEntity() == refugee && dead.getCameraEntity() == refugee,
                    "both watch through the Lone Walker");

            // A revival's first two steps: off the dead list, then the own camera. / 复活的头两步：移出死亡名单，再把视角设回自身。
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().remove(revived.getUuid());
            revived.setCameraEntity(revived);
            test.assertTrue(revived.getCameraEntity() == revived, "a revival gets the camera back at once");
            revived.setCameraEntity(refugee);
            component.tickAt(round.world, now + 2);
            test.assertFalse(component.isWatcher(revived.getUuid()), "the revived player is no watcher");
            test.assertTrue(revived.getCameraEntity() == revived, "and is taken off the Lone Walker's view");
            test.assertTrue(component.isWatcher(dead.getUuid()) && dead.getCameraEntity() == refugee,
                    "the one still dead keeps watching");
            test.assertTrue(RefugeeComponent.hidesSkinAndBody(dead, revived.getUuid())
                            && !RefugeeComponent.hidesSkinAndBody(revived, dead.getUuid()),
                    "only the revived watcher gets normal visibility back");

            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            component.tickAt(round.world, now + 3);
            test.assertFalse(component.isMomentActive(), "the round stopped: no Moment");
            test.assertFalse(component.isWatcher(dead.getUuid()), "no watcher");
            test.assertFalse(RefugeeComponent.hidesSkinAndBody(dead, revived.getUuid()),
                    "the restriction ends with the round");
            test.assertTrue(dead.getCameraEntity() == dead, "and the own view back");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void finalLooseEndDefeatsTheLastWalkerForPassengers(TestContext test) throws ReflectiveOperationException {
        for (boolean health : new boolean[]{false, true}) {
            overlappingMoments(test, health, false, true);
            overlappingMoments(test, health, true, true);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void otherKillsRewindOnlyTheLastStandSpentInsideTheMoment(TestContext test) throws ReflectiveOperationException {
        for (boolean health : new boolean[]{false, true}) {
            overlappingMoments(test, health, false, false);
            overlappingMoments(test, health, true, false);
        }
        test.complete();
    }

    /** Exercise both orders of the two deaths with the real kill, revival, conversion and Murder win checks.
     * 用真实死亡、复活、终局转换与胜负检查覆盖两个触发顺序。 */
    private void overlappingMoments(TestContext test, boolean health, boolean pendingFirst, boolean heroWins)
            throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        ServerWorldProperties time = (ServerWorldProperties) world.getLevelProperties();
        long start = world.getTime();
        HealthModeComponent mode = HealthModeComponent.KEY.get(world.getScoreboard());
        boolean previousMode = mode.isEnabled();
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        GameRoundEndComponent result = GameRoundEndComponent.KEY.get(world.getScoreboard());
        NbtCompound saved = new NbtCompound();
        result.writeToNbt(saved, world.getRegistryManager());
        try (Round round = new Round(test)) {
            GameWorldComponent game = round.game;
            mode.setEnabled(health);
            traits.clearRoundState();
            LastStandService.clearRoundState(world);
            game.setGameMode(WatheGameModes.MURDER);
            round.clock.setTime(7500);
            round.map.setPlayArea(new Box(round.anchor).expand(24));
            var hero = round.add("Stand", WatheRoles.CIVILIAN);
            var innocent = round.add("Other", WatheRoles.CIVILIAN);
            var killer = round.add("KillerOne", WatheRoles.KILLER);
            round.add("KillerTwo", WatheRoles.KILLER);
            round.add("KillerThree", WatheRoles.KILLER);
            var dead = round.add("Fallen", WatheRoles.CIVILIAN);
            var walker = round.add("Refugee", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            GameFunctions.killPlayer(dead, true, killer, knife, true);
            var loadout = List.of(LastStandTrait.ID);
            var heroTraits = TraitPlayerComponent.KEY.get(hero);
            heroTraits.setActiveTraits(loadout, TraitAssignmentReason.INTERNAL);
            traits.snapshotRoundTraits(hero.getUuid(), loadout);
            SparkTraitsApi.restoreActiveTraitsForRuntime(walker, List.of(TraitIds.REFUGEE), List.of());
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            long opening = start + LoneWalkerMomentRules.REVIVE_DELAY_TICKS;
            long hit = opening + (pendingFirst ? -30 : 30);
            if (!pendingFirst) {
                time.setTime(opening);
                round.component.serverTick();
            }
            time.setTime(hit);
            PlayerMoodComponent.KEY.get(hero).setMood(1F);
            GameFunctions.killPlayer(hero, true, killer, knife);
            test.assertTrue(LastStandService.isPending(hero), "the first death triggers Last Stand");
            if (pendingFirst) {
                time.setTime(opening);
                round.component.serverTick();
            }
            test.assertTrue(round.component.isMomentActive(), "the Refugee returned");
            time.setTime(hit + 100);
            var revive = LastStandService.class.getDeclaredMethod("tickPendingPlayers", ServerWorld.class);
            revive.setAccessible(true);
            revive.invoke(null, world);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(hero), "the fake death ends");
            GameFunctions.killPlayer(innocent, true, walker, knife, true);
            game.getGameMode().tickServerGameLoop(world, game);
            test.assertTrue(SparkTraitsApi.isFinalMomentLooseEnd(hero) && hero.hasStatusEffect(StatusEffects.SPEED)
                    && IronManPlayerComponent.KEY.get(hero).hasBuff(), "the Last Stand survivor receives the final kit");
            var finisher = heroWins ? hero : killer;
            for (int i = 0; i < 5 && GameFunctions.isPlayerPlayingAndAlive(walker); i++) {
                GameFunctions.killPlayer(walker, true, finisher, knife);
            }
            test.assertTrue(game.isPlayerDead(walker.getUuid()), "the last Lone Walker died");
            round.component.serverTick();
            game.getGameMode().tickServerGameLoop(world, game);
            if (heroWins) {
                test.assertTrue(game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                                && result.getWinStatus() == GameFunctions.WinStatus.PASSENGERS,
                        "passengers win through Wathe even with three surviving killers");
                test.assertTrue(game.isPlayerDead(innocent.getUuid()) && !round.component.isMomentActive(),
                        "no rewind before settlement");
                test.assertTrue(result.didWin(hero.getUuid()) && result.didWin(innocent.getUuid())
                                && !result.didWin(killer.getUuid()),
                        "the victorious Last Stand player is credited with the passengers");
            } else {
                test.assertTrue(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                                && GameFunctions.isPlayerPlayingAndAlive(innocent),
                        "a different killer rewinds the other passenger's death");
                test.assertFalse(traits.isFinalMomentActive() || traits.isFinalMomentLooseEnd(hero.getUuid()),
                        "no team outlines or conversion marker");
                test.assertTrue(game.getRole(hero) == WatheRoles.CIVILIAN && !hero.hasStatusEffect(StatusEffects.SPEED)
                                && !IronManPlayerComponent.KEY.get(hero).hasBuff(),
                        "no final role, speed or shield");
                test.assertTrue(List.copyOf(heroTraits.getActiveTraitIds()).equals(loadout)
                                && traits.getRoundTraitSnapshot(hero.getUuid()).equals(loadout),
                        "neither the active nor the round loadout contains final traits");
                test.assertTrue(LastStandService.hasTriggeredThisRound(world, hero.getUuid()) == pendingFirst
                                && LastStandService.isProtectedFromNoellesRoleUtility(hero) == pendingFirst
                                && heroTraits.isKillerInstinctHidden() == pendingFirst,
                        "only a Last Stand already spent at the opening stays spent");
                PlayerMoodComponent.KEY.get(hero).setMood(1F);
                GameFunctions.killPlayer(hero, true, killer, knife);
                test.assertTrue(LastStandService.isPending(hero) != pendingFirst, "the next real hit respects that history");
            }
        } finally {
            time.setTime(start);
            mode.setEnabled(previousMode);
            LastStandService.clearRoundState(world);
            traits.clearRoundState();
            result.readFromNbt(saved, world.getRegistryManager());
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindReturnsTheGunPickedUpDuringTheMomentOnce(TestContext test) {
        try (Round round = new Round(test)) {
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            var picker = round.add("Picker", WatheRoles.CIVILIAN);
            var officer = round.add("Officer", WatheRoles.VIGILANTE);
            officer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            long now = round.world.getTime();
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            Vec3d at = picker.getPos();
            Box area = new Box(round.anchor).expand(4);
            round.map.setPlayArea(area);
            ItemEntity gun = new ItemEntity(round.world, at.x, at.y, at.z, new ItemStack(WatheItems.REVOLVER));
            round.world.spawnEntity(gun);
            try {
                LoneWalkerMomentDriver.open(round.world, walker, now);
                gun.onPlayerCollision(picker);
                test.assertTrue(gun.isRemoved() && picker.getInventory().count(WatheItems.REVOLVER) == 1,
                        "the opening gun can still be picked up");
                officer.setPosition(at.add(0, 0, 2));
                GameFunctions.killPlayer(officer, true, walker, GameConstants.DeathReasons.KNIFE, true);
                test.assertTrue(round.world.getEntitiesByClass(ItemEntity.class, area,
                        item -> item.getStack().isOf(WatheItems.REVOLVER)).size() == 1, "a new death drop");
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                round.component.tickAt(round.world, now + 1);
                test.assertEquals(officer.getInventory().count(WatheItems.REVOLVER), 1, "the officer gets their gun back");
                var guns = round.world.getEntitiesByClass(ItemEntity.class, area,
                        item -> item.getStack().isOf(WatheItems.REVOLVER));
                test.assertTrue(picker.getInventory().count(WatheItems.REVOLVER) == 0 && guns.size() == 1
                        && guns.getFirst().getPos().equals(at), "one revolver at the opening position after rewind");
            } finally {
                round.world.getEntitiesByClass(ItemEntity.class, area, item -> item.getStack().isOf(WatheItems.REVOLVER))
                        .forEach(Entity::discard);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindRepairsTheDoorPriedDuringTheMoment(TestContext test) {
        try (Round round = new Round(test)) {
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            round.add("Other", WatheRoles.CIVILIAN);
            long now = round.world.getTime();
            GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
            BlockPos pos = round.anchor;
            BlockState state = WatheBlocks.SMALL_WOOD_DOOR.getDefaultState();
            int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
            round.world.setBlockState(pos, state.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), flags);
            round.world.setBlockState(pos.up(), state.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), flags);
            try {
                var door = (SmallDoorBlockEntity) round.world.getBlockEntity(pos);
                door.setKeyName("Moment");
                LoneWalkerMomentDriver.open(round.world, walker, now);
                walker.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.destructionCrowbar()));
                var hit = new BlockHitResult(pos.up().toCenterPos(), Direction.NORTH, pos.up(), false);
                SparkDlcItems.destructionCrowbar().useOnBlock(new ItemUsageContext(walker, Hand.MAIN_HAND, hit));
                test.assertTrue(door.isBlasted() && door.isOpen(), "the crowbar pries the room door");
                GameFunctions.killPlayer(walker, true, null, GameConstants.DeathReasons.KNIFE, true);
                // Wathe ignores a second toggle within one world tick. / Wathe 忽略同一世界刻的第二次开关门。
                ((ServerWorldProperties) round.world.getLevelProperties()).setTime(now + 1);
                round.component.tickAt(round.world, now + 1);
                test.assertTrue(!door.isBlasted() && !door.isOpen() && "Moment".equals(door.getKeyName())
                                && !round.world.getBlockState(pos.up()).get(SmallDoorBlock.OPEN),
                        "both halves close and the room key survives the rewind");
            } finally {
                ((ServerWorldProperties) round.world.getLevelProperties()).setTime(now);
                round.world.setBlockState(pos.up(), Blocks.AIR.getDefaultState(), flags);
                round.world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindReturnsTheLastStandBarbarianAndRewindsTheBlade(TestContext test) throws ReflectiveOperationException {
        rewindBarbarian(test, false);
        rewindBarbarian(test, true);
        test.complete();
    }

    private void rewindBarbarian(TestContext test, boolean berserkAtOpening) throws ReflectiveOperationException {
        var world = test.getWorld();
        var traits = TraitWorldComponent.KEY.get(world);
        try (Round round = new Round(test)) {
            traits.clearRoundState();
            LastStandService.clearRoundState(world);
            var hero = round.add("Wild", SparkDlcRoleRegistry.barbarian());
            round.add("Alive", WatheRoles.CIVILIAN);
            var killer = round.add("Killer", WatheRoles.KILLER);
            var dead = round.add("Earlier", WatheRoles.CIVILIAN);
            var walker = round.add("Walker", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            GameFunctions.killPlayer(dead, true, killer, knife, true);
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            TraitPlayerComponent.KEY.get(hero).setActiveTraits(List.of(LastStandTrait.ID), TraitAssignmentReason.INTERNAL);
            PlayerShopComponent.KEY.get(hero).setBalance(BarbarianRules.BERSERK_COINS);
            long now = world.getTime();
            Vec3d start = hero.getPos();
            if (berserkAtOpening) {
                GameFunctions.killPlayer(hero, true, killer, knife);
            }
            LoneWalkerMomentDriver.open(world, walker, now);
            hero.setPosition(start.add(3, 0, 0));
            PlayerMoodComponent.KEY.get(hero).setMood(1F);
            if (!berserkAtOpening) {
                GameFunctions.killPlayer(hero, true, killer, knife);
            }
            test.assertTrue(BarbarianBerserkService.inForm(hero)
                    && hero.getInventory().count(SparkDlcItems.barbarianKnife()) == 1, "the first hit grants the blade");
            GameFunctions.killPlayer(hero, true, killer, knife);
            test.assertTrue(LastStandService.isPending(hero), "the second hit triggers Last Stand");
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            round.component.tickAt(world, now + 1);
            test.assertTrue(hero.getPos().equals(start) && BarbarianBerserkService.inForm(hero) == berserkAtOpening,
                    "the opening position and form return");
            if (berserkAtOpening) {
                var psycho = PlayerPsychoComponent.KEY.get(hero);
                psycho.setPsychoTicks(1);
                psycho.serverTick();
                var tick = BarbarianBerserkService.class.getDeclaredMethod("tick", MinecraftServer.class);
                tick.setAccessible(true);
                tick.invoke(null, world.getServer());
                test.assertTrue(round.game.isPlayerDead(hero.getUuid()), "the restored form still expires");
            }
            test.assertTrue(hero.getInventory().count(SparkDlcItems.barbarianKnife()) == 0,
                    "the temporary blade never outlives its form");
        } finally {
            LastStandService.clearRoundState(world);
            traits.clearRoundState();
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindingDuringFakeDeathReleasesTheCameraAndProtection(TestContext test) {
        var world = test.getWorld();
        var traits = TraitWorldComponent.KEY.get(world);
        try (Round round = new Round(test)) {
            traits.clearRoundState();
            LastStandService.clearRoundState(world);
            var hero = round.add("Waiting", WatheRoles.CIVILIAN);
            round.add("Alive", WatheRoles.CIVILIAN);
            var killer = round.add("Killer", WatheRoles.KILLER);
            var dead = round.add("Earlier", WatheRoles.CIVILIAN);
            var walker = round.add("Refugee", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            GameFunctions.killPlayer(dead, true, killer, knife, true);
            SparkTraitsApi.restoreActiveTraitsForRuntime(walker, List.of(TraitIds.REFUGEE), List.of());
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            TraitPlayerComponent.KEY.get(hero).setActiveTraits(List.of(LastStandTrait.ID), TraitAssignmentReason.INTERNAL);
            long opening = world.getTime() + LoneWalkerMomentRules.REVIVE_DELAY_TICKS;
            round.component.tickAt(world, opening);
            PlayerMoodComponent.KEY.get(hero).setMood(1F);
            GameFunctions.killPlayer(hero, true, killer, knife);
            test.assertTrue(LastStandService.isPending(hero) && hero.isInvulnerable(), "pending inside the Moment");
            round.component.tickAt(world, opening + 1);
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            round.component.tickAt(world, opening + 2);
            test.assertTrue(GameFunctions.isPlayerPlayingAndAlive(hero) && hero.getCameraEntity() == hero
                            && !hero.isSpectator() && !hero.isInvulnerable(),
                    "the rewind restores control and clears the pending protection");
            test.assertFalse(LastStandService.isPending(hero) || LastStandService.hasTriggeredThisRound(world, hero.getUuid())
                    || !round.bodiesOf(hero).isEmpty(), "no fake body or delayed revival remains");
        } finally {
            LastStandService.clearRoundState(world);
            traits.clearRoundState();
        }
        test.complete();
    }

    /** The Last Stand roll uses a minute-by-minute history, not just the current mood bar.
     * 背水一战的概率看每分钟采样的历史理智，不能只回溯当前的理智条。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rewindRestoresLastStandMoodHistoryAndSampleTiming(TestContext test) throws ReflectiveOperationException {
        var world = test.getWorld();
        var time = (ServerWorldProperties) world.getLevelProperties();
        long start = world.getTime();
        var sample = LastStandService.class.getDeclaredMethod("sampleMood", ServerWorld.class, GameWorldComponent.class);
        sample.setAccessible(true);
        var average = LastStandService.class.getDeclaredMethod("roundedMoodAverage", ServerPlayerEntity.class);
        average.setAccessible(true);
        try (Round round = new Round(test)) {
            LastStandService.clearRoundState(world);
            var hero = round.add("Mood", WatheRoles.CIVILIAN);
            var killer = round.add("Killer", WatheRoles.KILLER);
            var walker = round.add("Refugee", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            SparkTraitsApi.restoreActiveTraitsForRuntime(walker, List.of(TraitIds.REFUGEE), List.of());
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            TraitPlayerComponent.KEY.get(hero).setActiveTraits(List.of(LastStandTrait.ID), TraitAssignmentReason.INTERNAL);
            var mood = PlayerMoodComponent.KEY.get(hero);
            mood.setMood(1F);
            time.setTime(start + 600);
            sample.invoke(null, world, round.game);
            time.setTime(start + 1800);
            sample.invoke(null, world, round.game);
            long opening = start + LoneWalkerMomentRules.REVIVE_DELAY_TICKS;
            time.setTime(opening);
            round.component.serverTick();
            test.assertTrue(round.component.isMomentActive(), "halfway through the next sample interval");
            mood.setMood(0F);
            time.setTime(opening + 600);
            sample.invoke(null, world, round.game);
            test.assertTrue((double) average.invoke(null, hero) == 50, "the low sample counts inside the Moment");
            GameFunctions.killPlayer(walker, true, killer, knife, true);
            round.component.serverTick();
            test.assertFalse(round.component.isMomentActive(), "the kill rewinds the Moment");
            mood.setMood(0F);
            time.setTime(opening + 1199);
            sample.invoke(null, world, round.game);
            test.assertTrue((double) average.invoke(null, hero) == 100, "only the pre-Moment sample counts");
            time.setTime(opening + 1200);
            sample.invoke(null, world, round.game);
            test.assertTrue((double) average.invoke(null, hero) == 50, "the next sample was still half a minute away");
        } finally {
            time.setTime(start);
            LastStandService.clearRoundState(world);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void earlierFinalMomentAndASecondWalkerSurviveTheFirstKill(TestContext test) {
        var traits = TraitWorldComponent.KEY.get(test.getWorld());
        try (Round round = new Round(test)) {
            traits.clearRoundState();
            var hero = round.add("AlreadyFinal", WatheRoles.LOOSE_END);
            var killer = round.add("Rival", WatheRoles.KILLER);
            var first = round.add("First", WatheRoles.CIVILIAN);
            var second = round.add("Second", WatheRoles.CIVILIAN);
            var knife = GameConstants.DeathReasons.KNIFE;
            for (var refugee : List.of(first, second)) {
                SparkTraitsApi.restoreActiveTraitsForRuntime(refugee, List.of(TraitIds.REFUGEE), List.of());
                GameFunctions.killPlayer(refugee, true, killer, knife, true);
            }
            traits.setFinalMomentActive(true);
            traits.markLastStandTriggered(hero.getUuid());
            traits.markFinalMomentLooseEnd(hero.getUuid());
            long opening = round.world.getTime() + LoneWalkerMomentRules.REVIVE_DELAY_TICKS;
            round.component.tickAt(round.world, opening);
            test.assertTrue(round.component.loneWalkers().size() == 2, "two Moment participants returned");
            GameFunctions.killPlayer(first, true, hero, knife, true);
            round.component.tickAt(round.world, opening + 1);
            test.assertTrue(round.component.isMomentActive() && round.component.livingLoneWalker(round.world) == second,
                    "killing the first walker does not settle or rewind");
            GameFunctions.killPlayer(second, true, killer, knife, true);
            round.component.tickAt(round.world, opening + 2);
            test.assertTrue(!round.component.isMomentActive() && SparkTraitsApi.isFinalMomentLooseEnd(hero),
                    "a regular rewind preserves a Final Moment that predates the opening");
        } finally {
            LastStandService.clearRoundState(test.getWorld());
            traits.clearRoundState();
        }
        test.complete();
    }

    /** Round state of one test, put back on close. / 单个测试的对局状态，关闭时还原。 */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameTimeComponent clock;
        final MapVariablesWorldComponent map;
        final RefugeeComponent component;
        final BlockPos anchor;
        final NbtCompound previousGame = new NbtCompound();
        final int previousTime;
        final Box previousPlayArea;
        final List<FakePlayer> players = new ArrayList<>();
        final List<Entity> bodies = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            clock = GameTimeComponent.KEY.get(world);
            map = MapVariablesWorldComponent.KEY.get(world);
            component = RefugeeComponent.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            game.writeToNbt(previousGame, world.getRegistryManager());
            previousTime = clock.getTime();
            previousPlayArea = map.getPlayArea();
            // A lamp-less play area of one block, so Wathe's blackout scan is instant. / 一格无灯的游戏区，Wathe 的停电扫描瞬间完成。
            map.setPlayArea(new Box(anchor));
            component.resetRound();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(String name, Role role) {
            FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(players.size() * 2, 0, 0));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.ADVENTURE);
            world.onPlayerConnected(player);
            online(world).put(player.getUuid(), player);
            playerList(world).add(player);
            players.add(player);
            game.addRole(player, role);
            return player;
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> found = new ArrayList<>();
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof PlayerBodyEntity body && body.isAlive()
                        && player.getUuid().equals(body.getPlayerUuid())) {
                    found.add(body);
                }
            }
            return found;
        }

        PlayerBodyEntity spawnBody(UUID owner, long deathTick) {
            PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
            body.setPlayerUuid(owner);
            body.setDeathGameTime(deathTick);
            body.setDeathReason(GameConstants.DeathReasons.KNIFE);
            Vec3d at = Vec3d.ofBottomCenter(anchor);
            body.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            world.spawnEntity(body);
            bodies.add(body);
            return body;
        }

        @Override
        public void close() {
            component.resetRound();
            for (FakePlayer player : players) {
                for (PlayerBodyEntity body : bodiesOf(player)) {
                    body.discard();
                }
            }
            for (Entity body : bodies) {
                if (!body.isRemoved()) {
                    body.discard();
                }
            }
            Map<UUID, ServerPlayerEntity> online = online(world);
            List<ServerPlayerEntity> list = playerList(world);
            for (FakePlayer player : players) {
                online.remove(player.getUuid(), player);
                list.remove(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            map.setPlayArea(previousPlayArea);
            clock.setTime(previousTime);
            game.readFromNbt(previousGame, world.getRegistryManager());
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#players is not reachable", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", e);
        }
    }
}
