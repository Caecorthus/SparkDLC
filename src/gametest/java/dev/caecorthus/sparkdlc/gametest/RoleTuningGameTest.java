package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveRules;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs;
import dev.caecorthus.sparkdlc.role.killer.bellringer.PlacedBell;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenMatch;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseComponent;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTasks;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaSecondSkill;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RoleTuningGameTest implements FabricGameTest {
    /**
     * Last death reason Wathe reported per player, so tests can tell which rule killed whom. Registered once per JVM;
     * entries are removed by the test that reads them.
     * 记录 Wathe 上报的每名玩家最近一次死亡原因，便于测试区分是哪条规则致死。每个 JVM 只注册一次；读取的测试负责移除条目。
     */
    private static final Map<UUID, Identifier> DEATH_REASONS = new ConcurrentHashMap<>();

    static {
        KillPlayer.AFTER.register((victim, killer, reason) -> DEATH_REASONS.put(victim.getUuid(), reason));
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void natsumeChargesDeadlineAndMania(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var natsume = round.add(WatheRoles.getRole(NatsumeRules.ROLE_ID), 0);
            var target = round.add(WatheRoles.CIVILIAN, 26);
            var immune = round.add(WatheRoles.KILLER, 27);
            var state = NatsumeComponent.KEY.get(natsume);
            test.assertEquals(0, state.activeTaskMask(), "no special tasks before the first scheduled refresh");
            for (int i = 0; i < 4; i++) {
                NatsumeTasks.generateSpecialTask(natsume);
                test.assertEquals(i + 1, Integer.bitCount(state.activeTaskMask()), "one special task per refresh");
            }
            for (int i = 0; i < 10; i++) invoke(NatsumeTasks.class, "knifeHit",
                    new Class<?>[]{ServerPlayerEntity.class}, null, natsume);
            NatsumeTasks.poisoned(natsume, net.minecraft.util.Identifier.of("wathe", "poison_vial"));
            test.assertEquals(1, state.charges(), "two different tasks grant one charge");
            int food = PlayerMoodComponent.Task.EAT.ordinal();
            NatsumeService.cast(natsume, immune.getUuid(), food);
            test.assertEquals(1, state.charges(), "fake sanity does not cost a charge");
            test.assertEquals(5, state.getCooldownSeconds(), "immune target sets five seconds");
            round.advance(100);

            PlayerMoodComponent targetMood = PlayerMoodComponent.KEY.get(target);
            targetMood.setMood(0.25F);
            targetMood.tasks.put(PlayerMoodComponent.Task.DRINK, new PlayerMoodComponent.DrinkTask());
            int balance = PlayerShopComponent.KEY.get(target).getBalance();
            NatsumeService.cast(natsume, target.getUuid(), food);
            var victimState = NatsumeComponent.KEY.get(target);
            test.assertEquals(0, state.charges(), "distant valid target costs one charge");
            test.assertEquals(30, state.getCooldownSeconds(), "valid target sets normal cooldown");
            test.assertEquals(0.75F, targetMood.getMood(), "unfinished task restores sanity");
            test.assertEquals(balance, PlayerShopComponent.KEY.get(target).getBalance(), "automatic completion does not pay");
            test.assertEquals(PlayerMoodComponent.Task.EAT, victimState.purpleType(), "selected purple task is present");
            round.advance(400);
            tickNatsume(target);
            test.assertTrue(victimState.isLocked(), "purple task times out into an item lock");
            target.setStackInHand(Hand.MAIN_HAND, Items.STICK.getDefaultStack());
            tickNatsume(target);
            test.assertTrue(target.getItemCooldownManager().isCoolingDown(Items.STICK), "newly held item is also cooled down");
            round.advance(300);
            tickNatsume(target);
            test.assertFalse(victimState.isLocked(), "item lock expires after fifteen seconds");

            PlayerMoodComponent.KEY.get(natsume).setMood(-0.01F);
            test.assertTrue(state.isManic(), "negative sanity starts mania immediately");
            test.assertTrue(WitchFactorWorldComponent.KEY.get(round.world).isRoleColored(natsume.getUuid()),
                    "factor view exposes the role color");
            natsume.getItemCooldownManager().set(dev.doctor4t.wathe.index.WatheItems.KNIFE, 300);
            test.assertFalse(natsume.getItemCooldownManager().isCoolingDown(dev.doctor4t.wathe.index.WatheItems.KNIFE),
                    "mania suppresses knife cooldown");
            round.advance(400);
            tickNatsume(natsume);
            test.assertTrue(round.dead(natsume), "mania expiry kills the player");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ninjaHoldAndRefresh(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var ninja = round.add(SparkDlcRoles.ninja(), 0);
            invoke(NinjaSecondSkill.class, "assign", new Class<?>[]{ServerPlayerEntity.class, boolean.class}, null, ninja, true);
            Class<?>[] args = {ServerPlayerEntity.class};
            invoke(NinjaSecondSkill.class, "use", args, null, ninja);
            test.assertFalse(ControlExpertStun.isStunned(ninja), "opening cooldown blocks focus");
            round.advance(1200);
            invoke(NinjaSecondSkill.class, "use", args, null, ninja);
            test.assertTrue(ControlExpertStun.isStunned(ninja), "focus uses the shared input lock");
            test.assertFalse(ControlExpertStatusComponent.KEY.get(ninja).blocksInstinct(), "focus does not apply the other role's instinct debuff");
            WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(ninja);
            witch.setCooldownTicks(600);
            ninja.getItemCooldownManager().set(SparkDlcItems.ninjaKnife(), 600);
            round.advance(199);
            invoke(NinjaSecondSkill.class, "tick", args, null, ninja);
            test.assertTrue(ControlExpertStun.isStunned(ninja), "focus still holds on the last tick");
            round.advance(1);
            invoke(NinjaSecondSkill.class, "tick", args, null, ninja);
            test.assertFalse(ControlExpertStun.isStunned(ninja), "focus releases at ten seconds");
            test.assertEquals(0, witch.getCooldownTicks(), "parry cooldown clears");
            test.assertFalse(ninja.getItemCooldownManager().isCoolingDown(SparkDlcItems.ninjaKnife()), "kunai cooldown clears");
            var speed = ninja.getStatusEffect(StatusEffects.SPEED);
            test.assertTrue(speed != null && speed.getAmplifier() == 4 && speed.getDuration() == 200, "speed V lasts ten seconds");
            invoke(NinjaSecondSkill.class, "use", args, null, ninja);
            test.assertFalse(ControlExpertStun.isStunned(ninja), "used skill is on cooldown");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bellBountyAndPlacedBell(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var ringer = round.add(SparkDlcRoles.bellRinger(), 0);
            var victim = round.add(WatheRoles.CIVILIAN, 1);
            var secondVictim = round.add(WatheRoles.CIVILIAN, 2);
            var civilian = round.add(WatheRoles.CIVILIAN, 3);
            var realSanKiller = round.add(WatheRoles.getRole(NatsumeRules.ROLE_ID), 4);
            PlayerMoodComponent.KEY.get(victim).setMood(0.49F);
            PlayerMoodComponent.KEY.get(secondVictim).setMood(0.48F);
            PlayerMoodComponent.KEY.get(civilian).setMood(0.50F);
            test.assertFalse(BellRingerBuffs.lowSanity(civilian), "exactly fifty is not low");
            int before = PlayerShopComponent.KEY.get(ringer).getBalance();
            round.kill(victim, ringer);
            round.kill(secondVictim, ringer);
            test.assertEquals(before + 2 * (GameConstants.MONEY_PER_KILL + 50), PlayerShopComponent.KEY.get(ringer).getBalance(),
                    "both real kills earn the bounty");
            round.kill(ringer, civilian);
            test.assertFalse(round.dead(ringer), "the second kill earns one shield");

            BlockPos first = round.anchor.up(2);
            BlockPos second = first.east(2);
            round.world.setBlockState(first.down(), Blocks.STONE.getDefaultState());
            round.world.setBlockState(second.down(), Blocks.STONE.getDefaultState());
            try {
                placeBell(test, round, ringer, first);
                placeBell(test, round, ringer, second);
                test.assertTrue(round.world.getBlockState(first).isAir(), "second placement replaces the first");
                round.kill(ringer, civilian);
                test.assertTrue(round.dead(ringer), "the earned shield does not regenerate");
                PlayerMoodComponent.KEY.get(civilian).setMood(0.75F);
                PlayerMoodComponent.KEY.get(realSanKiller).setMood(0.75F);
                round.advance(200);
                invoke(PlacedBell.class, "tick", new Class<?>[]{ServerWorld.class}, null, round.world);
                test.assertEquals(0.65F, PlayerMoodComponent.KEY.get(civilian).getMood(), "placed bell drains after owner's death");
                test.assertEquals(0.75F, PlayerMoodComponent.KEY.get(realSanKiller).getMood(), "real-sanity killer is exempt");
                PlayerShopComponent.KEY.get(civilian).setBalance(75);
                UseBlockCallback.EVENT.invoker().interact(civilian, round.world, Hand.MAIN_HAND,
                        new BlockHitResult(second.toCenterPos(), Direction.UP, second, false));
                test.assertEquals(0, PlayerShopComponent.KEY.get(civilian).getBalance(), "a non-owner can ring for 75");
                var slowness = civilian.getStatusEffect(StatusEffects.SLOWNESS);
                test.assertTrue(slowness != null && slowness.getAmplifier() == 1 && slowness.getDuration() == 200,
                        "ring applies slowness II for ten seconds");
                test.assertFalse(realSanKiller.hasStatusEffect(StatusEffects.SLOWNESS), "killer faction avoids the slow");
                PlacedBell.gunHit(round.world, second);
                test.assertTrue(round.world.getBlockState(second).isAir(), "bullet hit breaks the bell");
            } finally {
                PlacedBell.gunHit(round.world, first);
                PlacedBell.gunHit(round.world, second);
                round.world.removeBlock(first.down(), false);
                round.world.removeBlock(second.down(), false);
            }
        }
        test.complete();
    }

    /** Each Bell Ringer keeps their own bell; a saved bell left by a crash is removed only if it is still a bell.
     * 每位敲钟人各保有自己的钟；崩溃遗留的已保存钟只在仍是钟时被移除。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void placedBellsPerPlacerAndStaleCleanup(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var ringerA = round.add(SparkDlcRoles.bellRinger(), 0);
            var ringerB = round.add(SparkDlcRoles.bellRinger(), 1);
            BlockPos first = round.anchor.up(2);
            BlockPos second = first.east(2);
            BlockPos third = first.east(4);
            BlockPos stale = first.east(6);
            BlockPos replaced = first.east(8);
            List<BlockPos> all = List.of(first, second, third, stale, replaced);
            all.forEach(pos -> round.world.setBlockState(pos.down(), Blocks.STONE.getDefaultState()));
            var bells = dev.caecorthus.sparkdlc.role.killer.bellringer.PlacedBellWorldComponent.KEY.get(round.world);
            try {
                placeBell(test, round, ringerA, first);
                placeBell(test, round, ringerB, second);
                test.assertTrue(round.world.getBlockState(first).isOf(Blocks.BELL), "a second Bell Ringer does not remove the first bell");
                placeBell(test, round, ringerA, third);
                test.assertTrue(round.world.getBlockState(first).isAir(), "placing again replaces the placer's own bell");
                test.assertTrue(round.world.getBlockState(second).isOf(Blocks.BELL), "the other Bell Ringer's bell stays");
                PlayerShopComponent.KEY.get(ringerA).setBalance(75);
                UseBlockCallback.EVENT.invoker().interact(ringerA, round.world, Hand.MAIN_HAND,
                        new BlockHitResult(second.toCenterPos(), Direction.UP, second, false));
                test.assertEquals(0, PlayerShopComponent.KEY.get(ringerA).getBalance(), "either bell can be rung for 75");
                PlacedBell.gunHit(round.world, second);
                test.assertTrue(round.world.getBlockState(second).isAir(), "a hit breaks the bell it reached");
                test.assertTrue(round.world.getBlockState(third).isOf(Blocks.BELL), "a hit leaves the other bell standing");

                // Simulate a reload after a crash: two remembered bells, one of which is no longer a bell.
                // 模拟崩溃后重新载入：记录了两口钟，其中一处已不再是钟。
                round.world.setBlockState(stale, Blocks.BELL.getDefaultState());
                round.world.setBlockState(replaced, Blocks.STONE.getDefaultState());
                var saved = new NbtCompound();
                var list = new net.minecraft.nbt.NbtList();
                for (BlockPos pos : List.of(stale, replaced)) {
                    var entry = new NbtCompound();
                    entry.putUuid("owner", UUID.randomUUID());
                    entry.putLong("pos", pos.asLong());
                    list.add(entry);
                }
                saved.put("bells", list);
                bells.readFromNbt(saved, round.world.getRegistryManager());
                invoke(PlacedBell.class, "removeAll", new Class<?>[]{ServerWorld.class}, null, round.world);
                test.assertTrue(round.world.getBlockState(stale).isAir(), "a remembered bell is removed at start-up");
                test.assertTrue(round.world.getBlockState(replaced).isOf(Blocks.STONE), "a remembered position that is no longer a bell is untouched");
                var after = new NbtCompound();
                bells.writeToNbt(after, round.world.getRegistryManager());
                test.assertEquals(0, after.getList("bells", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).size(),
                        "nothing stays remembered after the cleanup");
            } finally {
                invoke(PlacedBell.class, "removeAll", new Class<?>[]{ServerWorld.class}, null, round.world);
                for (BlockPos pos : all) {
                    round.world.removeBlock(pos, false);
                    round.world.removeBlock(pos.down(), false);
                }
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void knightInterferenceAndImpostorDetective(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            duel(test, round, WatheRoles.CIVILIAN, true);
            duel(test, round, WatheRoles.KILLER, false);

            var detective = round.add(WatheRoles.getRole(DetectiveRules.DETECTIVE_ID), 12);
            var target = round.add(WatheRoles.CIVILIAN, 13);
            SparkTraitsApi.restoreActiveTraitsForRuntime(detective, List.of(TraitIds.IMPOSTOR), List.of());
            var wallet = PlayerShopComponent.KEY.get(detective);
            var control = round.add(WatheRoles.CIVILIAN, 14);
            wallet.setBalance(0);
            GameFunctions.killPlayer(control, false, detective, DetectiveCombat.ARROW);
            int ordinaryKillMoney = wallet.getBalance();
            test.assertTrue(round.dead(control), "reference kill pays the same normal and trait rewards");
            wallet.setBalance(49);
            DetectiveCombat.hit(detective, target, arrow(detective));
            test.assertFalse(round.dead(target), "unaffordable shot does not kill");
            test.assertFalse(round.dead(detective), "impostor never suffers shame");
            test.assertEquals(49, wallet.getBalance(), "unaffordable shot does not charge");
            wallet.setBalance(50);
            shield(target, 1);
            DetectiveCombat.hit(detective, target, arrow(detective));
            test.assertEquals(50, wallet.getBalance(), "shielded shot does not charge");
            test.assertFalse(detective.getItemCooldownManager().isCoolingDown(SparkDlcItems.detectiveBow()),
                    "shielded impostor shot does not cool down");
            DetectiveCombat.hit(detective, target, arrow(detective));
            test.assertTrue(round.dead(target), "paid shot can kill an unmarked civilian");
            test.assertEquals(ordinaryKillMoney, wallet.getBalance(), "successful shot deducts fifty from the starting balance");
            test.assertTrue(detective.getItemCooldownManager().isCoolingDown(SparkDlcItems.detectiveBow()),
                    "paid kill starts bow cooldown");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void dreamStrengthPiercesExactlyOneLayer(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var dream = round.add(WatheRoles.getRole(DreamRole.ID), 0);
            var oneLayer = round.add(WatheRoles.CIVILIAN, 1);
            var twoLayers = round.add(WatheRoles.CIVILIAN, 2);
            var potion = SparkDlcItems.dreamStrengthPotion();
            potion.finishUsing(potion.getDefaultStack(), round.world, dream);
            shield(oneLayer, 1);
            shield(twoLayers, 2);
            round.kill(oneLayer, dream);
            test.assertTrue(round.dead(oneLayer), "strength passes one layer");
            round.kill(twoLayers, dream);
            test.assertFalse(round.dead(twoLayers), "a second layer still stops the attack");
            test.assertEquals(0, PlayerPsychoComponent.KEY.get(twoLayers).getArmour(), "both layers were spent");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void dreamMaskShopActivationAndExpiry(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var dream = round.add(WatheRoles.getRole(DreamRole.ID), 0);
            var first = round.add(WatheRoles.CIVILIAN, 1);
            var second = round.add(WatheRoles.CIVILIAN, 2);
            var third = round.add(WatheRoles.CIVILIAN, 3);
            dream.equipStack(EquipmentSlot.HEAD, Items.IRON_HELMET.getDefaultStack());
            dream.getItemCooldownManager().set(SparkDlcItems.dreamAxe(), 1800);
            dream.getItemCooldownManager().set(SparkDlcItems.dreamBow(), 300);
            var wallet = PlayerShopComponent.KEY.get(dream);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(dream);
            String mask = "sparkdlc:dream_mask";
            int maskSlot = -1;
            for (int index = 0; index < entries.size(); index++) {
                if (entries.get(index).id().equals(mask)) maskSlot = index;
            }
            test.assertTrue(maskSlot >= 0, "the mask is in Dream's normal shop");
            wallet.initializeShop(entries);
            wallet.setBalance(350);
            wallet.tryBuy(maskSlot);
            test.assertEquals(0, wallet.getBalance(), "shopping charges 350");
            test.assertEquals(6000, wallet.getRemainingCooldown(mask), "shop cooldown starts at purchase");
            test.assertTrue(DreamRole.masked(dream), "shop purchase immediately activates the mask");
            test.assertTrue(DreamRole.isMask(dream.getEquippedStack(EquipmentSlot.HEAD)), "mask replaces the equipped helmet");
            test.assertFalse(dream.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamAxe()), "mask clears axe cooldown");
            test.assertFalse(dream.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamBow()), "mask clears bow cooldown");
            Class<?>[] axe = {ServerPlayerEntity.class, ServerPlayerEntity.class};
            for (var victim : List.of(first, second, third)) {
                invoke(DreamRole.class, "axeHit", axe, null, dream, victim);
                test.assertTrue(round.dead(victim), "masked axe kills with the first hit");
            }
            test.assertEquals(1, dream.getInventory().count(SparkDlcItems.poisonArrow()), "three kills grant one poison arrow");
            round.advance(899);
            test.assertTrue(DreamRole.masked(dream), "the mask is still active during the last tick");
            round.advance(1);
            var field = DreamRole.class.getDeclaredField("STATES");
            field.setAccessible(true);
            Object state = ((Map<?, ?>) field.get(null)).get(dream.getUuid());
            invoke(DreamRole.class, "endMask", new Class<?>[]{ServerPlayerEntity.class, state.getClass()}, null, dream, state);
            test.assertFalse(DreamRole.masked(dream), "the mask expires at forty-five seconds");
            test.assertTrue(dream.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.IRON_HELMET), "the original helmet is restored");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ravenOutlineSyncWithoutLeakingTheDisguise(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var raven = round.add(SparkDlcRoles.blackRaven(), 0);
            var observer = round.add(WatheRoles.CIVILIAN, 2);
            GameRecordManager.startMatch(round.world, round.game);
            try {
                var component = BlackRavenDisguiseComponent.KEY.get(raven);
                component.state().bind(BlackRavenMatch.currentId(), round.world.getTime());
                assertRavenOutlineSync(test, round, component, observer, false);
                component.state().setActing(WatheRoles.CIVILIAN.identifier());
                assertRavenOutlineSync(test, round, component, observer, true);
                component.state().setActing(WatheRoles.KILLER.identifier());
                assertRavenOutlineSync(test, round, component, observer, false);
            } finally {
                GameRecordManager.endMatch(round.world);
            }
        }
        test.complete();
    }

    private static void assertRavenOutlineSync(TestContext test, Round round, BlackRavenDisguiseComponent component,
                                                ServerPlayerEntity observer, boolean expected) {
        var buf = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
        try {
            component.writeSyncPacket(buf, observer);
            test.assertEquals(2, buf.readableBytes(), "observer sees only the outline and owner flags");
            var remote = new BlackRavenDisguiseComponent(component.player());
            remote.applySyncPacket(buf);
            test.assertEquals(expected, remote.hidesSkillOutline(), "only a civilian disguise requests an outline veto");
        } finally {
            buf.release();
        }
    }

    private static void placeBell(TestContext test, Round round, ServerPlayerEntity ringer, BlockPos pos) {
        ringer.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.placedBell().getDefaultStack());
        var hit = new BlockHitResult(pos.down().toCenterPos(), Direction.UP, pos.down(), false);
        test.assertEquals(ActionResult.SUCCESS, UseBlockCallback.EVENT.invoker().interact(ringer, round.world, Hand.MAIN_HAND, hit),
                "bell placement succeeds");
        test.assertTrue(round.world.getBlockState(pos).isOf(Blocks.BELL), "bell exists at the placed position");
    }

    private static void duel(TestContext test, Round round, Role attackerRole, boolean knightDies)
            throws ReflectiveOperationException {
        var knight = round.add(SparkDlcRoles.knight(), 0);
        var challenged = round.add(WatheRoles.CIVILIAN, 1);
        var attacker = round.add(attackerRole, 2);
        var duel = KnightDuelWorldComponent.KEY.get(round.world);
        invoke(KnightDuelWorldComponent.class, "begin", new Class<?>[]{UUID.class, UUID.class, long.class},
                duel, knight.getUuid(), challenged.getUuid(), round.world.getTime() + 100);
        try {
            round.kill(challenged, attacker);
            test.assertTrue(round.dead(challenged), "third party successfully kills the challenged player");
            test.assertTrue(round.dead(attacker), "third-party attacker is punished");
            test.assertEquals(knightDies, round.dead(knight), "only a civilian third party causes the knight to die");
            test.assertEquals(SparkDlcDeathReasons.DUEL_INTERFERENCE, DEATH_REASONS.get(attacker.getUuid()),
                    "the third-party attacker dies of duel interference");
            if (knightDies) {
                test.assertEquals(SparkDlcDeathReasons.DUEL_TARGET_STOLEN, DEATH_REASONS.get(knight.getUuid()),
                        "the knight dies because his target was stolen, not for interfering");
            }
        } finally {
            DEATH_REASONS.remove(knight.getUuid());
            DEATH_REASONS.remove(challenged.getUuid());
            DEATH_REASONS.remove(attacker.getUuid());
            if (duel.active()) invoke(KnightDuelWorldComponent.class, "clearState", new Class<?>[0], duel);
        }
    }

    private static void tickNatsume(ServerPlayerEntity player) throws ReflectiveOperationException {
        invoke(NatsumeService.class, "tick", new Class<?>[]{ServerPlayerEntity.class}, null, player);
    }

    private static void shield(ServerPlayerEntity player, int layers) {
        var psycho = PlayerPsychoComponent.KEY.get(player);
        psycho.setPsychoTicks(100);
        psycho.setArmour(layers);
    }

    private static void invoke(Class<?> type, String method, Class<?>[] parameters, Object receiver, Object... args)
            throws ReflectiveOperationException {
        var handle = type.getDeclaredMethod(method, parameters);
        handle.setAccessible(true);
        handle.invoke(receiver, args);
    }

    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final BlockPos anchor;
        final GameWorldComponent game;
        private final ServerWorldProperties clock;
        private final long originalTime;
        private final NbtCompound savedGame = new NbtCompound();
        private final NbtCompound savedFactors = new NbtCompound();
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Round(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            clock = world.getServer().getSaveProperties().getMainWorldProperties();
            originalTime = world.getTime();
            var field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(savedGame, world.getRegistryManager());
            WitchFactorWorldComponent.KEY.get(world).writeToNbt(savedFactors, world.getRegistryManager());
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(Role role, int x) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "tuning-" + participants.size()));
            participants.add(player);
            player.setPosition(anchor.east(x).toCenterPos());
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        void advance(long ticks) { clock.setTime(world.getTime() + ticks); }
        boolean dead(ServerPlayerEntity player) { return game.isPlayerDead(player.getUuid()); }

        void kill(ServerPlayerEntity victim, ServerPlayerEntity killer) {
            GameFunctions.killPlayer(victim, false, killer, GameConstants.DeathReasons.KNIFE);
        }

        @Override
        public void close() {
            for (var player : participants) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            clock.setTime(originalTime);
            WitchFactorWorldComponent.KEY.get(world).readFromNbt(savedFactors, world.getRegistryManager());
            game.readFromNbt(savedGame, world.getRegistryManager());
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
