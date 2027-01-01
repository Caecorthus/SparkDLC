package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskRewards;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.swiftstep.SwiftStepAbility;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelRules;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelService;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumBlessingService;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumRules;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumSeanceComponent;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumSkillService;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumWindowKind;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigChaseMusicS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodChaseRuntime;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerComponent;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerRecommendService;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerRules;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoTargeting;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoService;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoTargeting;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerRules;
import dev.caecorthus.sparkdlc.role.killer.bellringer.PlacedBell;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenMatch;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseComponent;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorRules;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.music.PsychoMusicTrack;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeHypnosisGuards;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTasks;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaSecondSkill;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorWorldComponent;
import dev.caecorthus.sparkdlc.skill.WitchSkillUseService;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaRules;
import dev.caecorthus.sparkdlc.tablet.TabletShopRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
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
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ChunkFilter;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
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
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RoleTuningGameTest implements FabricGameTest {
    /**
     * Last death reason Wathe reported per player, so tests can tell which rule killed whom. Registered once per JVM;
     * entries are removed by the test that reads them.
     * 记录 Wathe 上报的每名玩家最近一次死亡原因，便于测试区分是哪条规则致死。每个 JVM 只注册一次；读取的测试负责移除条目。
     */
    private static final Map<UUID, Identifier> DEATH_REASONS = new ConcurrentHashMap<>();
    /** Last killer Wathe reported per victim, kept like {@link #DEATH_REASONS}. / 与上表相同方式记录的最近一次击杀者。 */
    private static final Map<UUID, UUID> KILLERS = new ConcurrentHashMap<>();
    /** Batch of the tests that give the test world map task settings. / 给测试世界写入地图任务设置的测试所在批次。 */
    private static final String NATIVE_TASK_SWITCHES = "role_native_task_switches";

    static {
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            DEATH_REASONS.put(victim.getUuid(), reason);
            if (killer != null) KILLERS.put(victim.getUuid(), killer.getUuid());
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void neutralSlotsDefaultToOnePerTwelveUnlessConfigured(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = new GameWorldComponent(world);
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        List<ServerPlayerEntity> players = Collections.nCopies(24, FakePlayer.get(world));
        test.assertEquals(0, selector.createSelectionContext(world, game, players.subList(0, 11)).getTargetNeutralCount(),
                "no neutral slot below twelve players");
        test.assertEquals(1, selector.createSelectionContext(world, game, players.subList(0, 12)).getTargetNeutralCount(),
                "one neutral slot at twelve players");

        NbtCompound settings = new NbtCompound();
        game.writeToNbt(settings, world.getRegistryManager());
        settings.putInt("NeutralDividend", 6);
        game.readFromNbt(settings, world.getRegistryManager());
        test.assertEquals(4, selector.createSelectionContext(world, game, players).getTargetNeutralCount(),
                "a saved six still overrides the default");
        settings.remove("NeutralDividend");
        game.readFromNbt(settings, world.getRegistryManager());
        test.assertEquals(2, selector.createSelectionContext(world, game, players).getTargetNeutralCount(),
                "missing dividend restores two slots at twenty-four players");
        test.complete();
    }

    /**
     * 夏目安安 (2026-12-04 rework): role assignment sets both opening cooldowns; special tasks earn a charge every two
     * completions; the hypnosis needs a charge and a ready cooldown, reaches a far target with no range limit, blinds and
     * locks it, drains its real sanity once per shown second and credits a breakdown to her; she is a mana role on the
     * Witch Maiden's numbers, her task refresh runs at half Wathe's interval, and mania still starts below 0 sanity.
     * 夏目安安（2026-12-04 重做）：分配职业设定两个开局冷却；特殊任务每完成两项获得一次催眠次数；催眠需要一次次数且冷却就绪，
     * 无距离限制地命中远处目标，使其失明并被封锁，按显示秒数每秒扣一次真实理智，崩溃死亡记在她名下；她是数值与巫女相同的魔力
     * 角色，任务刷新间隔为 Wathe 的一半，理智低于 0 时仍进入疯魔。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void natsumeHypnosisChargesAndMania(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            Role natsumeRole = WatheRoles.getRole(NatsumeRules.ROLE_ID);
            var natsume = round.add(natsumeRole, 0);
            var target = round.add(WatheRoles.CIVILIAN, 40);
            var other = round.add(WatheRoles.CIVILIAN, 2);
            var state = NatsumeComponent.KEY.get(natsume);
            var victimState = NatsumeComponent.KEY.get(target);
            try {
                test.assertTrue(WitchManaRules.isManaRole(natsumeRole), "she is a mana role");
                test.assertEquals(250, WitchManaRules.naturalCap(natsumeRole), "the Witch Maiden's natural cap");
                test.assertEquals(20, WitchManaRules.regenerationIntervalTicks(natsumeRole),
                        "the Witch Maiden's regeneration interval");
                test.assertEquals(GameConstants.MIN_TASK_COOLDOWN / 2, NatsumeRules.taskInterval(GameConstants.MIN_TASK_COOLDOWN),
                        "her task interval is half of Wathe's");

                // Her own role-assignment listener only, so no other feature's deal-time hook runs on the fake player.
                // 只调用她自己的身份分配监听，使其他功能的发牌钩子不在假玩家上运行。
                invoke(NatsumeService.class, "onRoleAssigned",
                        new Class<?>[]{net.minecraft.entity.player.PlayerEntity.class, Role.class}, null, natsume, natsumeRole);
                test.assertEquals(60, state.getCooldownSeconds(), "hypnosis opens with a 60 s cooldown");
                test.assertEquals(90, state.getFangsCooldownSeconds(), "Book Fangs opens with a 90 s cooldown");
                test.assertFalse(NatsumeService.mayUseFangs(natsume), "Book Fangs waits for its opening cooldown");

                test.assertEquals(0, state.activeTaskMask(), "no special tasks before the first scheduled refresh");
                for (int i = 0; i < 4; i++) {
                    NatsumeTasks.generateSpecialTask(natsume);
                    test.assertEquals(i + 1, Integer.bitCount(state.activeTaskMask()), "one special task per refresh");
                }
                for (int i = 0; i < 10; i++) invoke(NatsumeTasks.class, "knifeHit",
                        new Class<?>[]{ServerPlayerEntity.class}, null, natsume);
                NatsumeTasks.poisoned(natsume, Identifier.of("wathe", "poison_vial"));
                test.assertEquals(1, state.charges(), "two different tasks grant one charge");

                NatsumeService.cast(natsume, target.getUuid());
                test.assertFalse(victimState.isHypnotised(), "the opening cooldown refuses the cast");
                test.assertEquals(1, state.charges(), "a refused cast spends no charge");

                round.advance(NatsumeRules.INITIAL_COOLDOWN_TICKS);
                PlayerMoodComponent targetMood = PlayerMoodComponent.KEY.get(target);
                targetMood.setMood(0.5F);
                NatsumeService.cast(natsume, target.getUuid());
                test.assertTrue(victimState.isHypnotised(), "a target 40 blocks away is hypnotised (no range)");
                test.assertTrue(NatsumeHypnosisGuards.isLocked(target), "the hypnotised target is locked");
                test.assertEquals(12, victimState.getHypnosisSeconds(), "a non-police civilian is hypnotised for 12 s");
                test.assertTrue(target.hasStatusEffect(StatusEffects.BLINDNESS), "the hypnotised target is blinded");
                test.assertEquals(0, state.charges(), "the cast spends the charge");
                test.assertEquals(90, state.getCooldownSeconds(), "the cast sets the 90 s cooldown");

                round.advance(20);
                tickNatsume(target);
                test.assertTrue(Math.abs(targetMood.getMood() - (0.5F - NatsumeRules.SANITY_PER_SECOND)) < 1.0E-4F,
                        "one shown second drains 4% real sanity");
                test.assertTrue(victimState.isHypnotised(), "the window is still running");

                targetMood.setMood(-0.97F);
                round.advance(20);
                tickNatsume(target);
                test.assertTrue(round.dead(target), "a breakdown inside the window kills the victim");
                test.assertEquals(GameConstants.DeathReasons.MENTAL_BREAKDOWN, DEATH_REASONS.get(target.getUuid()),
                        "the victim dies of Wathe's mental breakdown");
                test.assertEquals(natsume.getUuid(), KILLERS.get(target.getUuid()), "the breakdown is credited to her");

                round.advance(NatsumeRules.COOLDOWN_TICKS);
                NatsumeService.cast(natsume, other.getUuid());
                test.assertFalse(NatsumeComponent.KEY.get(other).isHypnotised(), "no charge, no hypnosis");
                test.assertTrue(NatsumeService.mayUseFangs(natsume), "Book Fangs is ready once its cooldown ran out");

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
            } finally {
                DEATH_REASONS.remove(target.getUuid());
                KILLERS.remove(target.getUuid());
                DEATH_REASONS.remove(natsume.getUuid());
                KILLERS.remove(natsume.getUuid());
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void controlExpertKitAndShop(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity expert = round.add(SparkDlcRoles.controlExpert(), 0);
            ControlExpertFeatureService.grantLateLoadout(expert);
            test.assertEquals(1, expert.getInventory().count(SparkDlcItems.shockDevice()), "one starting Shock Device");
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(expert);
            ShopEntry device = entries.stream().filter(row -> row.stack().isOf(SparkDlcItems.shockDevice()))
                    .findFirst().orElseThrow();
            ShopEntry anchor = entries.stream().filter(row -> row.stack().isOf(SparkDlcItems.realityAnchor()))
                    .findFirst().orElseThrow();
            test.assertTrue(device.price() == 75 && !device.hasStockLimit(), "repeat purchases cost 75 each");
            test.assertTrue(anchor.price() == 150 && anchor.maxStock() == 1, "one anchor for 150 per round");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void taserHitFloorsCarriedItemCooldowns(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity shooter = round.add(WatheRoles.CIVILIAN, 0);
            ServerPlayerEntity target = round.add(WatheRoles.KILLER, 20);
            shooter.setHeadYaw(-90.0F);
            shooter.setPitch(0.0F);
            shooter.setStackInHand(Hand.MAIN_HAND, SparkDlcItems.taser().getDefaultStack());
            target.setStackInHand(Hand.MAIN_HAND, WatheItems.KNIFE.getDefaultStack());
            target.setStackInHand(Hand.OFF_HAND, Items.APPLE.getDefaultStack());
            target.getItemCooldownManager().set(Items.APPLE, 15 * 20);
            SparkDlcItems.taser().use(round.world, shooter, Hand.MAIN_HAND);
            test.assertTrue(ControlExpertStun.isStunned(target), "a civilian can hit a player at 20 blocks");
            test.assertEquals(10 * 20, ForcedCooldowns.itemRemainingTicks(target, WatheItems.KNIFE), "shock cooldown");
            test.assertEquals(15 * 20, ForcedCooldowns.itemRemainingTicks(target, Items.APPLE), "longer cooldown kept");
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
    public void onlyTheKnightDiesWhenTheDuelTimesOut(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var knight = round.add(SparkDlcRoles.knight(), 0);
            var target = round.add(WatheRoles.KILLER, 1);
            var duel = KnightDuelWorldComponent.KEY.get(round.world);
            var board = round.world.getScoreboard();
            Set<Team> savedTeams = Set.copyOf(board.getTeams());
            try {
                PlayerShopComponent.KEY.get(knight).setBalance(KnightDuelRules.COST);
                KnightDuelService.requestDuel(knight, target.getUuid());
                round.advance(KnightDuelRules.DUEL_TICKS);
                duel.serverTick();
                test.assertTrue(!duel.active() && round.dead(knight) && !round.dead(target), "only the Knight loses on timeout");
            } finally {
                if (duel.active()) {
                    KnightDuelService.endForTakenOverDeath(knight);
                }
                for (Team team : List.copyOf(board.getTeams())) {
                    if (!savedTeams.contains(team)) {
                        board.removeTeam(team);
                    }
                }
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void knightDuelRestoresEachSideOnceOnTakenOverDeath(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity knight = round.add(SparkDlcRoles.knight(), 0);
            ServerPlayerEntity target = round.add(WatheRoles.KILLER, 1);
            KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(round.world);
            Scoreboard board = round.world.getScoreboard();
            Set<Team> savedTeams = Set.copyOf(board.getTeams());
            try {
                Team original = board.addTeam("tuning_knight");
                board.addScoreHolderToTeam(knight.getNameForScoreboard(), original);
                PlayerShopComponent.KEY.get(knight).setBalance(KnightDuelRules.COST);
                knight.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 3 * 20));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 2 * 20));
                knight.setStackInHand(Hand.MAIN_HAND, WatheItems.REVOLVER.getDefaultStack());
                target.setStackInHand(Hand.MAIN_HAND, WatheItems.REVOLVER.getDefaultStack());
                knight.getItemCooldownManager().set(WatheItems.REVOLVER, 2 * 20);

                var stamina = PlayerStaminaComponent.KEY.get(knight);
                stamina.setMaxSprintTime(100);
                stamina.setSprintingTicks(0);
                stamina.setExhausted(true);
                PlayerStaminaComponent.KEY.get(target).setMaxSprintTime(100);
                KnightDuelService.requestDuel(knight, target.getUuid());
                test.assertTrue(duel.isKnight(knight.getUuid()) && duel.isTarget(target.getUuid()), "duel started");
                test.assertTrue(stamina.isInfiniteStamina() && !stamina.isExhausted() && stamina.getSprintingTicks() > 0
                        && !PlayerStaminaComponent.KEY.get(target).isInfiniteStamina(), "only the Knight can sprint freely");
                // Fabric's FakePlayer.getScoreboardTeam always returns null. / Fabric 假玩家的队伍查询总是返回 null。
                Team knightTeam = board.getScoreHolderTeam(knight.getNameForScoreboard());
                Team targetTeam = board.getScoreHolderTeam(target.getNameForScoreboard());
                test.assertTrue(knightTeam != null && knightTeam != original && targetTeam != null
                        && knightTeam != targetTeam, "separate glow teams");
                for (ServerPlayerEntity player : List.of(knight, target)) {
                    test.assertTrue(player.hasStatusEffect(StatusEffects.GLOWING), "both duelists glow");
                    test.assertEquals(KnightDuelRules.DUEL_TICKS,
                            ForcedCooldowns.itemRemainingTicks(player, WatheItems.REVOLVER), "both revolvers are sealed");
                    // Round.advance moves only the world clock. / Round.advance 只推进世界时钟。
                    player.getItemCooldownManager().update();
                }
                round.advance(1);
                KnightDuelService.endForTakenOverDeath(target);
                test.assertFalse(duel.active(), "a takeover ends the duel without a kill event");
                test.assertFalse(stamina.isInfiniteStamina(), "the Knight's normal stamina limit resumes");
                test.assertTrue(board.getScoreHolderTeam(knight.getNameForScoreboard()) == original
                        && board.getScoreHolderTeam(target.getNameForScoreboard()) == null,
                        "only the Knight had a team");
                StatusEffectInstance speed = knight.getStatusEffect(StatusEffects.SPEED);
                StatusEffectInstance glow = target.getStatusEffect(StatusEffects.GLOWING);
                test.assertTrue(speed != null && speed.getAmplifier() == 0 && speed.getDuration() == 3 * 20 - 1
                        && !target.hasStatusEffect(StatusEffects.SPEED), "only the Knight resumes Speed I");
                test.assertTrue(glow != null && glow.getDuration() == 2 * 20 - 1
                        && !knight.hasStatusEffect(StatusEffects.GLOWING), "only the target keeps its earlier glow");
                test.assertEquals(2 * 20 - 1, ForcedCooldowns.itemRemainingTicks(knight, WatheItems.REVOLVER),
                        "the Knight's original cooldown kept running");
                test.assertEquals(0, ForcedCooldowns.itemRemainingTicks(target, WatheItems.REVOLVER), "target ready again");

                knight.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20));
                KnightDuelService.endForTakenOverDeath(target);
                test.assertTrue(knight.hasStatusEffect(StatusEffects.GLOWING), "duplicate end leaves a new glow alone");
            } finally {
                if (duel.active()) {
                    KnightDuelService.endForTakenOverDeath(knight);
                }
                for (Team team : List.copyOf(board.getTeams())) {
                    if (!savedTeams.contains(team)) {
                        board.removeTeam(team);
                    }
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
    public void psychoThemesFollowTheRoleAndResumeInOrder(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var other = round.add(WatheRoles.KILLER, 0);
            var cat = round.add(SparkDlcRoles.catKiller(), 1);
            var remilia = round.add(SparkDlcRoles.remilia(), 2);
            var dream = round.add(WatheRoles.getRole(DreamRole.ID), 3);
            PlayerPsychoComponent.KEY.get(other).setPsychoTicks(150);
            test.assertEquals(PsychoMusicTrack.NONE, PsychoMusicTrack.select(round.world, false),
                    "ordinary psycho keeps the drone");
            PlayerPsychoComponent.KEY.get(cat).setPsychoTicks(150);
            test.assertEquals(PsychoMusicTrack.CAT_KILLER, PsychoMusicTrack.select(round.world, false),
                    "the cat has her own theme");
            PlayerPsychoComponent.KEY.get(remilia).setPsychoTicks(150);
            test.assertEquals(PsychoMusicTrack.REMILIA, PsychoMusicTrack.select(round.world, false),
                    "Remilia takes over without a second loop");
            PlayerPsychoComponent.KEY.get(dream).setPsychoTicks(240);
            test.assertTrue(!DreamRole.masked(dream) && DreamRole.shouldPlayMusic(round.world),
                    "Dream psycho alone starts the world music signal without giving mask powers");
            test.assertEquals(PsychoMusicTrack.DREAM, PsychoMusicTrack.select(round.world, DreamRole.shouldPlayMusic(round.world)),
                    "a playing Dream track suppresses the other loops");
            PlayerPsychoComponent.KEY.get(dream).setPsychoTicks(0);
            test.assertFalse(DreamRole.shouldPlayMusic(round.world), "Dream music ends with the last trigger");
            test.assertEquals(PsychoMusicTrack.REMILIA, PsychoMusicTrack.select(round.world, false),
                    "Remilia resumes");
            round.game.markPlayerDead(remilia.getUuid());
            test.assertEquals(PsychoMusicTrack.CAT_KILLER, PsychoMusicTrack.select(round.world, false),
                    "a dead Remilia with remaining ticks lets the cat theme resume");
            PlayerPsychoComponent.KEY.get(cat).setPsychoTicks(0);
            test.assertEquals(PsychoMusicTrack.NONE, PsychoMusicTrack.select(round.world, false),
                    "the ordinary drone is allowed again");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void serialKillerPsychoPriceKeepsTheConscienceDiscount(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var serial = round.add(Noellesroles.SERIAL_KILLER, 0);
            var kind = round.add(Noellesroles.SERIAL_KILLER, 1);
            var other = round.add(WatheRoles.KILLER, 2);
            SparkTraitsApi.restoreActiveTraitsForRuntime(kind, List.of(TraitIds.CONSCIENCE), List.of());
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(serial);
            ShopEntry psycho = psychoEntry(entries);
            test.assertEquals(500, psycho.price(), "the Serial Killer sees the dual-pistol price");
            test.assertEquals(250, psychoEntry(ShopUtils.getShopEntriesForPlayer(kind)).price(),
                    "Conscience keeps its own price");
            test.assertEquals(350, psychoEntry(ShopUtils.getShopEntriesForPlayer(other)).price(),
                    "a plain killer keeps the native price");

            var wallet = PlayerShopComponent.KEY.get(serial);
            wallet.initializeShop(entries);
            wallet.setBalance(500);
            wallet.tryBuy(entries.indexOf(psycho));
            test.assertEquals(0, wallet.getBalance(), "the server charges the listed 500 coins");
            test.assertTrue(PlayerPsychoComponent.KEY.get(serial).getPsychoTicks() > 0, "the purchase starts Psycho");
        }
        test.complete();
    }

    private static ShopEntry psychoEntry(List<ShopEntry> entries) {
        return entries.stream().filter(entry -> "psycho_mode".equals(entry.id())).findFirst().orElseThrow();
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
            test.assertTrue(DreamRole.shouldPlayMusic(round.world), "the mask alone starts the same theme");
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
            test.assertFalse(DreamRole.shouldPlayMusic(round.world), "the mask theme also expires");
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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pigGodTakesAPoliceSeatAndStartsWithOneRevolver(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            Role role = SparkDlcRoles.pigGod();
            test.assertTrue(PoliceSlotAssignmentService.isVariant(role), "drawn from Vigilante seats");
            test.assertTrue(TabletShopRules.isPoliceNetworkRole(role), "eligible for the police channel");
            round.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            var officer = round.add(role, 0);
            var civilian = round.add(WatheRoles.CIVILIAN, 2);
            PigGodFeatureService.grantStarterRevolvers(round.world, round.game);
            test.assertEquals(1, officer.getInventory().count(WatheItems.REVOLVER), "one starter revolver");
            test.assertEquals(0, civilian.getInventory().count(WatheItems.REVOLVER), "no civilian grant");
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            PigGodFeatureService.grantLateRevolver(officer, role);
            test.assertEquals(1, officer.getInventory().count(WatheItems.REVOLVER), "no duplicate on reassignment");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pigChaseStopsOneHit(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var officer = round.add(SparkDlcRoles.pigGod(), 0);
            var killer = round.add(WatheRoles.KILLER, 2);
            PigGodChaseRuntime.begin(officer, WitchPlayerComponent.KEY.get(officer), 0, PigGodRules.CHASE_TICKS);
            round.kill(officer, killer);
            test.assertFalse(round.dead(officer), "the chase shield stops the first knife hit");
            test.assertEquals(0, PlayerPsychoComponent.KEY.get(officer).getArmour(), "no second layer remains");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void tofanaRetaliatesAgainstTheChasingPigGod(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var officer = round.add(SparkDlcRoles.pigGod(), 0);
            var maiden = round.add(SparkDlcRoles.witchMaiden(), 2);
            maiden.getInventory().setStack(4, SparkDlcItems.tofanaElixir().getDefaultStack());
            var chase = WitchPlayerComponent.KEY.get(officer);
            PigGodChaseRuntime.begin(officer, chase, PigGodRules.FREEZE_TICKS, PigGodRules.CHASE_TICKS);
            var armour = PlayerPsychoComponent.KEY.get(officer);
            test.assertEquals(1, armour.getArmour(), "the chase grants a shield");
            officer.setStackInHand(Hand.MAIN_HAND, WatheItems.BAT.getDefaultStack());
            var charge = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            charge.setAccessible(true);
            charge.setInt(officer, 100);
            officer.attack(maiden);
            test.assertFalse(round.dead(maiden), "the elixir saves the Witch Maiden from the bat");
            test.assertEquals(0, maiden.getInventory().count(SparkDlcItems.tofanaElixir()), "the elixir was spent");
            test.assertTrue(round.dead(officer), "the elixir must kill the chasing Pig God; shields left: "
                    + armour.getArmour());
            test.assertEquals(TofanaRules.DEATH_REASON_ID, DEATH_REASONS.remove(officer.getUuid()), "retaliation");
            test.assertEquals(maiden.getUuid(), KILLERS.remove(officer.getUuid()), "the Witch Maiden gets the kill");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void selectionVetoCanSkipOrBlockTheFrontPlayer(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity caster = round.add(SparkDlcRoles.specter(), 0);
            ServerPlayerEntity front = round.add(SparkDlcRoles.sackGhost(), 1);
            ServerPlayerEntity back = round.add(WatheRoles.CIVILIAN, 2);
            // LivingEntity.getRotationVec(1) uses the head yaw. / 生物实体的视线读取头部朝向。
            caster.setHeadYaw(-90.0F);
            caster.setPitch(0.0F);
            test.assertTrue(SpecterRules.findMarkTarget(caster) == front, "nearest eligible player");
            SackGhostFormComponent form = SackGhostFormComponent.KEY.get(front);
            try {
                form.set(SackGhostFormComponent.SHADE);
                test.assertTrue(SpecterRules.findMarkTarget(caster) == back, "mark skips a shade");
                test.assertTrue(DominatorRules.findAimedPlayer(caster) == back, "domination skips a shade");
                test.assertTrue(SphinxHaoTargeting.findInfectTarget(caster) == front,
                        "infection checks the veto after aiming and cannot retarget behind the shade");
            } finally {
                form.clear();
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void mediumOnlyPaysWhenOpeningAVote(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity caster = round.add(SparkDlcRoles.medium(), 0);
            MediumPlayerComponent skills = MediumPlayerComponent.KEY.get(caster);
            MediumSeanceComponent window = MediumSeanceComponent.KEY.get(round.world);
            NbtCompound saved = new NbtCompound();
            window.writeToNbt(saved, round.world.getRegistryManager());
            try {
                skills.clear();
                PlayerShopComponent shop = PlayerShopComponent.KEY.get(caster);
                int tier = MediumRules.currentTier(round.game);
                int price = MediumRules.seancePrice(tier);
                int blessing = MediumRules.blessingPrice(tier);
                shop.setBalance(price + blessing);
                MediumSkillService.submit(caster, "  ");
                test.assertFalse(window.isActive(), "a blank question cannot start a vote");
                test.assertEquals(price + blessing, shop.getBalance(), "invalid input is free");
                MediumSkillService.submit(caster, "Safe?");
                test.assertTrue(window.isActive() && window.getKind() == MediumWindowKind.QUESTION, "question opened");
                test.assertEquals(MediumRules.seanceCooldownAfterUse(tier), skills.getSeanceCooldownTicks(), "seance");
                test.assertEquals(MediumRules.blessingCooldownAfterUse(tier), skills.getBlessingCooldownTicks(), "blessing");
                skills.clear();
                MediumBlessingService.use(caster);
                test.assertEquals(blessing, shop.getBalance(), "another skill cannot buy over an open vote");
                window.clear();
                MediumBlessingService.use(caster);
                test.assertTrue(window.isActive() && window.getKind() == MediumWindowKind.BLESSING, "blessing opened");
                test.assertEquals(0, shop.getBalance(), "each vote charged its own price once");
            } finally {
                window.clear();
                window.readFromNbt(saved, round.world.getRegistryManager());
            }
        }
        test.complete();
    }

    /**
     * A flat sparkdlc:player save on the last tick of Mighty Force. Reuse one client copy so omitted clears leak.
     * 巨力最后一刻的 sparkdlc:player 扁平存档。复用同一份客户端状态，避免漏清的私有数据被新实例掩盖。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void savedWitchWindowStaysPrivateAndTheNextLockSurvivesReset(TestContext test)
            throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity owner = round.add(SparkDlcRoles.apprenticeWitch(), 0);
            ServerPlayerEntity other = round.add(WatheRoles.CIVILIAN, 1);
            WitchPlayerComponent state = WitchPlayerComponent.KEY.get(owner);
            NbtCompound saved = new NbtCompound();
            saved.putString("ActiveSkill", "sparkdlc:mighty_force");
            saved.putString("ForcedSkill", "sparkdlc:swift_step");
            saved.putBoolean("ManaEnabled", true);
            saved.putInt("Mana", 73);
            saved.putInt("CooldownTicks", 37);
            saved.putInt("MightyForceTicks", 1);
            saved.putInt("DeferredCooldownTicks", 45 * 20);
            state.readFromNbt(saved, round.world.getRegistryManager());

            WitchPlayerComponent view = new WitchPlayerComponent(owner);
            test.assertTrue(state.shouldSyncWith(owner), "the owner receives the skill");
            syncWitchView(state, view, owner);
            test.assertEquals(MightyForceAbility.ID, view.getActiveSkillId(), "the current skill, not the next lock");
            test.assertTrue(view.getForcedSkillId() == null, "even the owner's packet omits the admin lock");
            test.assertEquals(1, view.getActiveSkillWindowTicks(), "last tick of Mighty Force");
            test.assertEquals(45 * 20, view.getDeferredCooldownTicks(), "the owner sees the pending cooldown");

            other.changeGameMode(GameMode.CREATIVE);
            test.assertTrue(state.shouldSyncWith(other), "creative observers receive shared information");
            syncWitchView(state, view, other);
            test.assertTrue(view.getMana() == 73 && view.getCooldownTicks() == 37, "mana and running cooldown");
            test.assertTrue(!view.hasActiveMightyForce() && !view.hasDeferredCooldown(), "owner-only timers vanish");

            other.changeGameMode(GameMode.SURVIVAL);
            test.assertFalse(state.shouldSyncWith(other), "another participant receives nothing");
            other.changeGameMode(GameMode.SPECTATOR);
            test.assertFalse(state.shouldSyncWith(other), "a living spectator is still a participant");
            syncWitchView(state, view, other);
            test.assertTrue(!view.hasSkill() && !view.hasManaSystem() && view.getMana() == 0
                    && view.getCooldownTicks() == 0, "even a direct write clears the observer's previous data");
            round.game.markPlayerDead(other.getUuid());
            test.assertTrue(state.shouldSyncWith(other), "an eliminated spectator can observe");
            syncWitchView(state, view, other);
            test.assertTrue(view.getMana() == 73 && !view.hasActiveMightyForce() && !view.hasDeferredCooldown(),
                    "death reveals mana but not the owner's timers");

            state.serverTick();
            test.assertTrue(!state.hasActiveMightyForce() && !state.hasDeferredCooldown(), "the window settled");
            test.assertEquals(45 * 20 - 1, state.getCooldownTicks(), "the deferred cooldown starts before countdown");
            state.clear();
            NbtCompound next = new NbtCompound();
            state.writeToNbt(next, round.world.getRegistryManager());
            test.assertEquals(SwiftStepAbility.ID, state.getForcedSkillId(), "reset keeps the next draw locked");
            NbtCompound lock = new NbtCompound();
            lock.putString("ForcedSkill", "sparkdlc:swift_step");
            test.assertEquals(lock, next, "only the next lock is saved after reset");
        }
        test.complete();
    }

    private static void syncWitchView(WitchPlayerComponent state, WitchPlayerComponent view, ServerPlayerEntity viewer) {
        var buf = new RegistryByteBuf(Unpooled.buffer(), viewer.getWorld().getRegistryManager());
        try {
            state.writeSyncPacket(buf, viewer);
            view.applySyncPacket(buf);
        } finally {
            buf.release();
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void swiftStepOnlyStartsTheSharedCooldownOnTheLastCharge(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity caster = round.add(SparkDlcRoles.apprenticeWitch(), 0);
            WitchPlayerComponent skill = WitchPlayerComponent.KEY.get(caster);
            skill.setActiveSkill(SwiftStepAbility.ID);
            skill.setCooldownTicks(0);
            skill.setMana(SwiftStepAbility.MANA_COST - 1);
            test.assertFalse(WitchSkillUseService.use(caster, Optional.empty()), "insufficient mana");
            test.assertEquals(SwiftStepAbility.MANA_COST - 1, skill.getMana(), "no partial debit");
            skill.setMana(3 * SwiftStepAbility.MANA_COST);
            test.assertTrue(WitchSkillUseService.use(caster, Optional.empty()), "first charge");
            test.assertEquals(0, skill.getCooldownTicks(), "second charge is immediately available");
            test.assertTrue(WitchSkillUseService.use(caster, Optional.empty()), "second charge");
            test.assertEquals(SwiftStepAbility.RECHARGE_TICKS, skill.getCooldownTicks(), "wait for the next charge");
            test.assertFalse(WitchSkillUseService.use(caster, Optional.empty()), "no third charge");
            test.assertEquals(SwiftStepAbility.MANA_COST, skill.getMana(), "only successful uses cost mana");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void prophecyUsesTheDedicatedCooldownOnlyOnCommit(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity caster = round.add(SparkDlcRoles.prophet(), 0);
            WitchPlayerComponent skill = WitchPlayerComponent.KEY.get(caster);
            skill.setActiveSkill(ProphetRules.PROPHECY_ID);
            skill.setCooldownTicks(0);
            test.assertFalse(WitchSkillUseService.checkDedicatedSkillReady(caster, SwiftStepAbility.ID), "wrong skill");
            test.assertFalse(WitchSkillUseService.use(caster, Optional.empty()), "generic use cannot cast Prophecy");
            test.assertTrue(WitchSkillUseService.checkDedicatedSkillReady(caster, ProphetRules.PROPHECY_ID), "ready");
            test.assertEquals(0, skill.getCooldownTicks(), "checking readiness is free");
            WitchSkillUseService.startDedicatedSkillCooldown(caster, ProphetRules.PROPHECY_ID);
            test.assertEquals(ProphetRules.PROPHECY_COOLDOWN_TICKS, skill.getCooldownTicks(), "registered duration");
            test.assertFalse(WitchSkillUseService.checkDedicatedSkillReady(caster, ProphetRules.PROPHECY_ID), "cooling");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pigChaseMusicReachesTheWholeMap(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var listener = round.add(WatheRoles.CIVILIAN, 512);
            var remote = new ChaseListener(listener);
            var caster = round.add(SparkDlcRoles.pigGod(), 0);
            var self = new ChaseListener(caster);
            var component = WitchPlayerComponent.KEY.get(caster);
            component.setActiveSkill(PigGodRules.PIG_CHASE_ID);
            component.setCooldownTicks(0);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(caster);
            shop.setBalance(PigGodRules.COIN_COST - 1);
            test.assertFalse(WitchSkillUseService.use(caster, Optional.empty()), "one coin short");
            test.assertEquals(PigGodRules.COIN_COST - 1, shop.getBalance(), "a refusal costs nothing");
            shop.setBalance(PigGodRules.COIN_COST);
            test.assertTrue(WitchSkillUseService.use(caster, Optional.empty()) && component.isPigChaseActive(),
                    "chase started");
            test.assertEquals(0, shop.getBalance(), "charged once");
            test.assertEquals(0, component.getCooldownTicks(), "the chase window runs first");
            test.assertEquals(PigGodRules.COOLDOWN_TICKS, component.getDeferredCooldownTicks(), "cooldown armed");
            var start = new PigChaseMusicS2CPacket(caster.getId(), PigGodRules.CHASE_TICKS);
            test.assertEquals(List.of(start), self.heard, "the caster hears the start exactly once");
            test.assertEquals(List.of(start), remote.heard, "a listener beyond tracking range hears the start");

            var newcomer = new ChaseListener(round.add(WatheRoles.CIVILIAN, 24));
            PigGodChaseRuntime.tick(caster, component);
            var late = new PigChaseMusicS2CPacket(caster.getId(), PigGodRules.CHASE_TICKS - 1);
            test.assertEquals(List.of(late), newcomer.heard, "late arrivals join the clip in progress");
            listener.setPosition(caster.getPos().add(1, 0, 0));
            PigGodChaseRuntime.tick(caster, component);
            test.assertEquals(List.of(start), remote.heard, "approaching the caster does not restart the music");

            component.clear();
            var stop = new PigChaseMusicS2CPacket(caster.getId(), 0);
            test.assertEquals(List.of(start, stop), self.heard, "stop on reset");
            test.assertEquals(List.of(late, stop), newcomer.heard, "stop reaches the late listener");

            PigGodChaseRuntime.begin(caster, component, 0, PigGodRules.CHASE_TICKS);
            listener.setPosition(caster.getPos().add(512, 0, 0));
            for (int tick = 0; tick < PigGodRules.CHASE_TICKS; tick++) {
                PigGodChaseRuntime.tick(caster, component);
            }
            test.assertEquals(List.of(start, stop, start, stop), remote.heard,
                    "moving away does not prevent the stop on expiry");
        }
        test.complete();
    }

    private static final class ChaseListener extends ServerPlayNetworkHandler {
        final List<PigChaseMusicS2CPacket> heard = new ArrayList<>();

        ChaseListener(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            player.setChunkFilter(ChunkFilter.cylindrical(player.getChunkPos(), 4));
        }

        @Override
        public void send(Packet<?> packet, PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom && custom.payload() instanceof PigChaseMusicS2CPacket music) {
                heard.add(music);
            }
        }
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

    /** One NatsumeService server tick (every world, every player); {@code player} only names the server. / 一次服务端刻。 */
    private static void tickNatsume(ServerPlayerEntity player) throws ReflectiveOperationException {
        invoke(NatsumeService.class, "tick", new Class<?>[]{MinecraftServer.class}, null, player.getServer());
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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void changingRolesKeepsTheDemonHunterPistolAndItsBullets(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity player = round.add(Noellesroles.DEMON_HUNTER, 0);
            RoleAssigned.EVENT.invoker().assignRole(player, Noellesroles.DEMON_HUNTER);
            var inventory = player.getInventory();
            var pistol = inventory.getStack(0);
            test.assertTrue(pistol.isOf(ModItems.DEMON_HUNTER_PISTOL) && pistol.getOrDefault(ModItems.BULLETS, -1) == 0,
                    "a Demon Hunter starts with an empty pistol");
            pistol.set(ModItems.BULLETS, 2);

            round.game.addRole(player, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(player, WatheRoles.CIVILIAN);
            test.assertTrue(inventory.getStack(0) == pistol && !pistol.isEmpty()
                    && pistol.getOrDefault(ModItems.BULLETS, -1) == 2,
                    "leaving the role keeps the loaded pistol in its slot");

            var handler = player.currentScreenHandler;
            handler.setCursorStack(inventory.removeStack(0));
            round.game.addRole(player, Noellesroles.DEMON_HUNTER);
            RoleAssigned.EVENT.invoker().assignRole(player, Noellesroles.DEMON_HUNTER);
            test.assertEquals(0, inventory.count(ModItems.DEMON_HUNTER_PISTOL),
                    "no duplicate while holding the pistol on the cursor");
            round.game.addRole(player, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(player, WatheRoles.CIVILIAN);
            test.assertTrue(handler.getCursorStack() == pistol && !pistol.isEmpty()
                    && pistol.getOrDefault(ModItems.BULLETS, -1) == 2,
                    "leaving the role also keeps the loaded pistol on the cursor");

            inventory.setStack(0, handler.getCursorStack());
            handler.setCursorStack(net.minecraft.item.ItemStack.EMPTY);
            ResetPlayer.EVENT.invoker().onReset(player);
            test.assertEquals(0, inventory.count(ModItems.DEMON_HUNTER_PISTOL), "round reset still removes the pistol");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyAnEmptyPistolAllowsGunPickupAfterReassignment(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity player = round.add(Noellesroles.DEMON_HUNTER, 0);
            RoleAssigned.EVENT.invoker().assignRole(player, Noellesroles.DEMON_HUNTER);
            var inventory = player.getInventory();
            var pistol = inventory.getStack(0);
            round.game.addRole(player, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(player, WatheRoles.CIVILIAN);

            ItemEntity revolver = new ItemEntity(round.world, player.getX(), player.getY(), player.getZ(),
                    WatheItems.REVOLVER.getDefaultStack());
            pistol.set(ModItems.BULLETS, 1);
            revolver.onPlayerCollision(player);
            test.assertFalse(revolver.isRemoved(), "a civilian's loaded pistol still counts as a gun");

            pistol.set(ModItems.BULLETS, 0);
            revolver.onPlayerCollision(player);
            test.assertTrue(revolver.isRemoved() && inventory.count(WatheItems.REVOLVER) == 1,
                    "an empty pistol must not block the revolver");
            test.assertTrue(inventory.getStack(0) == pistol && pistol.isOf(ModItems.DEMON_HUNTER_PISTOL),
                    "the empty pistol stays in its slot");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void plannerReassignmentEndsThePreviousUseBeforeRestartingTheTimer(TestContext test)
            throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity planner = round.add(SparkDlcRoles.plannerMaster(), 0);
            PlannerComponent state = PlannerComponent.KEY.get(planner);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(planner);
            PlayerMoodComponent.EatTask task = new PlayerMoodComponent.EatTask();
            mood.tasks.put(PlayerMoodComponent.Task.EAT, task);
            state.setRecommendation(task, round.world.getTime() + 100L);
            state.setSkillReadyTick(round.world.getTime() + 1L);

            RoleAssigned.EVENT.invoker().assignRole(planner, SparkDlcRoles.plannerMaster());
            test.assertTrue(!state.hasRecommendation() && !mood.tasks.containsKey(PlayerMoodComponent.Task.EAT),
                    "same-role assignment removes the previously recommended task");
            test.assertEquals(PlannerRules.INITIAL_COOLDOWN_TICKS, state.skillCooldownRemaining(round.world.getTime()),
                    "a fresh assignment starts the full opening cooldown");
            ResetPlayer.EVENT.invoker().onReset(planner);
            test.assertEquals(0L, state.skillReadyTick(), "reset alone never starts another cooldown");

            state.setSkillReadyTick(round.world.getTime() + 100L);
            round.game.addRole(planner, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(planner, WatheRoles.CIVILIAN);
            test.assertEquals(0L, state.skillReadyTick(), "leaving the role only clears the old timer");
        }
        test.complete();
    }

    /**
     * A map may switch a built-in mood task off in its editor (maps converted from StarRailExpress never hand out the
     * outside task), and Wathe's mood tick removes such a task at once. The Planner never recommends one: with no other
     * free type the request is refused before the charge and the cooldown. A world with no map settings still
     * recommends it. Own batch: the map settings belong to the whole test world.
     * 地图可以在编辑器里关闭某种内置理智任务（由残月转换的地图从不发放“去室外”），Wathe 的情绪刻会立刻移除这种任务。规划大师
     * 从不推荐它：没有其他空闲类型时，请求在扣费与冷却之前被拒绝。没有地图设置的世界仍会推荐它。
     * 单独的批次：地图设置属于整个测试世界。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = NATIVE_TASK_SWITCHES)
    public void plannerNeverRecommendsATaskTheMapSwitchedOff(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var planner = round.add(SparkDlcRoles.plannerMaster(), 0);
            var state = PlannerComponent.KEY.get(planner);
            var shop = PlayerShopComponent.KEY.get(planner);
            var mood = PlayerMoodComponent.KEY.get(planner);
            NbtCompound settings = new NbtCompound();
            MapTaskConfiguration.setTaskEnabled(settings, MapTaskConfiguration.TaskType.OUTSIDE, false);
            try {
                MapTaskService.configureWorld(round.world, settings);
                state.setSkillReadyTick(0L); // the opening cooldown is not under test / 开局冷却不在本测试范围内
                shop.setBalance(4 * PlannerRules.SKILL_COST);
                mood.tasks.clear();
                mood.tasks.put(PlayerMoodComponent.Task.SLEEP, new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION));
                mood.tasks.put(PlayerMoodComponent.Task.EAT, new PlayerMoodComponent.EatTask());
                mood.tasks.put(PlayerMoodComponent.Task.DRINK, new PlayerMoodComponent.DrinkTask());

                PlannerRecommendService.tryRecommend(planner, planner.getUuid());
                test.assertTrue(!state.hasRecommendation() && !mood.tasks.containsKey(PlayerMoodComponent.Task.OUTSIDE),
                        "a task the map switched off was recommended");
                test.assertTrue(shop.getBalance() == 4 * PlannerRules.SKILL_COST, "the refused recommendation was charged");
                test.assertTrue(state.skillCooldownRemaining(round.world.getTime()) == 0,
                        "the refused recommendation started the cooldown");

                mood.tasks.remove(PlayerMoodComponent.Task.SLEEP);
                PlannerRecommendService.tryRecommend(planner, planner.getUuid());
                test.assertTrue(state.recommendedType() == PlayerMoodComponent.Task.SLEEP
                        && mood.tasks.containsKey(PlayerMoodComponent.Task.SLEEP), "the one free type the map allows was not recommended");
                test.assertTrue(shop.getBalance() == 3 * PlannerRules.SKILL_COST, "a recommendation costs its 25 coins");

                // No map settings: the recommended task of before is held as a plain one, so OUTSIDE is the free type.
                // 没有地图设置：刚才推荐的任务作为普通任务保留，因此空闲类型是“去室外”。
                MapTaskService.forgetWorld(round.world);
                state.clearRecommendation();
                state.setSkillReadyTick(0L);
                PlannerRecommendService.tryRecommend(planner, planner.getUuid());
                test.assertTrue(state.recommendedType() == PlayerMoodComponent.Task.OUTSIDE
                        && mood.tasks.containsKey(PlayerMoodComponent.Task.OUTSIDE), "no map settings: OUTSIDE is no longer recommended");
                test.assertTrue(shop.getBalance() == 2 * PlannerRules.SKILL_COST, "no map settings: the recommendation was not charged");
            } finally {
                MapTaskService.forgetWorld(round.world);
                mood.tasks.clear();
            }
        }
        test.complete();
    }

    /**
     * The Bell Ringer's Echo never forces a task the map switched off (it would be removed on the next mood tick and end
     * the Echo with no penalty): with one built-in left every cast gives that one; with none left the cast still goes
     * through but the player keeps their tasks and holds no Echo.
     * 敲钟人的回响从不强制地图已关闭的任务（它会在下一次情绪刻被移除，回响无惩罚结束）：只剩一种内置任务时，每次施放都发那一种；
     * 一种都不剩时施放照常进行，但该玩家保留原有任务且不持有回响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = NATIVE_TASK_SWITCHES)
    public void bellEchoNeverForcesATaskTheMapSwitchedOff(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            var ringer = round.add(SparkDlcRoles.bellRinger(), 0);
            var victim = round.add(WatheRoles.CIVILIAN, 1);
            var echo = BellEchoPlayerComponent.KEY.get(victim);
            var mood = PlayerMoodComponent.KEY.get(victim);
            var time = GameTimeComponent.KEY.get(round.world);
            int savedTime = time.getTime();
            int enough = BellRingerRules.ECHO_MIN_REMAINING_TICKS + BellRingerRules.ECHO_TIME_COST_TICKS + 20;
            NbtCompound settings = new NbtCompound();
            for (PlayerMoodComponent.Task type : ExtraMoodTasks.builtIns()) {
                MapTaskConfiguration.setTaskEnabled(settings, MapTaskRewards.nativeType(type),
                        type == PlayerMoodComponent.Task.DRINK);
            }
            var use = new WitchSkillUseContext(round.world, round.game, ringer, SparkDlcRoles.bellRinger(),
                    WitchSkillRegistry.get(BellRingerRules.ECHO_SKILL_ID), null);
            try {
                MapTaskService.configureWorld(round.world, settings);
                test.assertTrue(BellRingerEchoTargeting.audience(ringer, victim, round.game) == BellRingerRules.Audience.AFFECTED,
                        "fixture: the civilian is not in the Echo's audience");
                // Twelve casts: an unfiltered roll would pick another type on three casts out of four.
                // 施放十二次：不过滤的话每四次有三次会抽到别的类型。
                for (int cast = 0; cast < 12; cast++) {
                    time.setTime(enough);
                    test.assertTrue(BellRingerEchoService.use(use).accepted(), "the Echo was refused");
                    test.assertTrue(echo.echoTask() == PlayerMoodComponent.Task.DRINK
                                    && mood.tasks.keySet().equals(Set.of(PlayerMoodComponent.Task.DRINK)),
                            "the Echo forced a task the map switched off");
                    BellRingerEchoRuntime.clearPlayer(victim);
                }

                MapTaskConfiguration.setTaskEnabled(settings, MapTaskConfiguration.TaskType.DRINK, false);
                MapTaskService.configureWorld(round.world, settings);
                PlayerMoodComponent.Task kept = ExtraMoodTasks.task(ExtraMoodTaskKind.READ_BOOK);
                mood.tasks.clear();
                mood.tasks.put(kept, ExtraMoodTasks.create(kept));
                time.setTime(enough);
                test.assertTrue(BellRingerEchoService.use(use).accepted(), "the Echo was refused on a map with none of the four");
                test.assertTrue(!echo.hasEchoTask() && mood.tasks.keySet().equals(Set.of(kept)),
                        "a map with none of the four still lost its tasks to the Echo");
            } finally {
                BellRingerEchoRuntime.clearPlayer(victim);
                mood.tasks.clear();
                time.setTime(savedTime);
                MapTaskService.forgetWorld(round.world);
            }
        }
        test.complete();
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
