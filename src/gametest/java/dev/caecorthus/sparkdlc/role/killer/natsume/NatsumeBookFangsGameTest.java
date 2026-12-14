package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 夏目安安's Book Fangs and purple tasks, driven synchronously inside one test tick: the cast and its gates (mana,
 * opening and post-cast cooldowns), the line it bites (a victim in it, of any faction, gets Slowness III, Blindness and
 * the hypnosis; nobody beside, behind or past it does), the purple tasks handed over when that hypnosis expires (all
 * four, generation held, a quarter sanity per completion, no money), the Bell Ringer's Echo winning both ways, and the
 * health-mode bite (20 points on each leg and foot). Waves and the hypnosis tick are advanced by hand
 * ({@link NatsumeFangsService#tick}, the private {@code NatsumeService.tickHypnosis}), so no real server tick of a faked
 * ACTIVE round runs.
 * 夏目安安的书页尖牙与紫色任务，全部在一个测试刻内同步驱动：施放及其门槛（魔力、开局与施放后冷却）、它咬中的直线（线上任何
 * 阵营的受害者获得缓慢 III、失明与催眠；旁边、身后或线外的人都不会）、该催眠到期时转交的紫色任务（四项、暂停任务生成、每完成
 * 一项回复四分之一理智、不发金币）、敲钟人回响在两个方向上的优先，以及血量模式的撕咬（双腿与双脚各 20 点）。尖牙波与催眠刻
 * 由测试手动推进（{@link NatsumeFangsService#tick}、私有的 {@code NatsumeService.tickHypnosis}），因此伪造的 ACTIVE 对局不会
 * 运行任何真实的服务端刻。
 */
public final class NatsumeBookFangsGameTest implements FabricGameTest {
    private static final int ALL_PURPLE = (1 << ExtraMoodTasks.builtIns().length) - 1;
    /** The floor the Round lays under the line, relative to the anchor. / Round 在直线下方铺设的地面（相对锚点）。 */
    private static final int FLOOR_MIN_X = -4;
    private static final int FLOOR_MAX_X = 4;
    private static final int FLOOR_MIN_Z = -4;
    private static final int FLOOR_MAX_Z = NatsumeRules.FANGS_LENGTH + 4;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void manaAndCooldownsGateTheCast(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            Role natsumeRole = WatheRoles.getRole(NatsumeRules.ROLE_ID);
            ServerPlayerEntity natsume = round.add(natsumeRole, 0, 0);
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 5);
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);
            WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(natsume);

            RoleAssigned.EVENT.invoker().assignRole(natsume, natsumeRole);
            long now = round.world.getTime();
            test.assertEquals(state.fangsCooldownRemainingTicks(now), NatsumeRules.FANGS_INITIAL_COOLDOWN_TICKS,
                    "role assignment starts the 90 s opening cooldown");
            mana.setMana(100);
            NatsumeFangsService.cast(natsume);
            test.assertEquals(mana.getMana(), 100, "a cast on cooldown spends no mana");

            state.setFangsCooldownReadyTick(0L);
            mana.setMana(NatsumeRules.FANGS_MANA_COST - 1);
            NatsumeFangsService.cast(natsume);
            round.finishWaves();
            now = round.world.getTime();
            test.assertEquals(mana.getMana(), NatsumeRules.FANGS_MANA_COST - 1, "short mana spends nothing");
            test.assertEquals(state.fangsCooldownRemainingTicks(now), 0, "a refused cast starts no cooldown");
            test.assertFalse(victim.hasStatusEffect(StatusEffects.SLOWNESS), "a refused cast bites nobody");

            mana.setMana(100);
            NatsumeFangsService.cast(natsume);
            test.assertEquals(mana.getMana(), 100 - NatsumeRules.FANGS_MANA_COST, "a cast spends 60 mana");
            test.assertEquals(state.fangsCooldownRemainingTicks(now), NatsumeRules.FANGS_COOLDOWN_TICKS,
                    "a cast starts the 30 s cooldown");
            NatsumeFangsService.cast(natsume);
            test.assertEquals(mana.getMana(), 100 - NatsumeRules.FANGS_MANA_COST, "a second cast waits for the cooldown");
            round.finishWaves();
            test.assertTrue(victim.hasStatusEffect(StatusEffects.SLOWNESS), "the cast bit the victim in the line");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWaveBitesOnlyItsLine(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 5);
            ServerPlayerEntity teammate = round.add(WatheRoles.KILLER, 1, 12);
            ServerPlayerEntity beside = round.add(WatheRoles.CIVILIAN, 3, 5);
            ServerPlayerEntity behind = round.add(WatheRoles.CIVILIAN, 0, -3);
            ServerPlayerEntity past = round.add(WatheRoles.CIVILIAN, 0, NatsumeRules.FANGS_LENGTH + 3);
            ServerPlayerEntity above = round.add(WatheRoles.CIVILIAN, 0, 8, 4);

            NatsumeFangsService.cast(natsume);
            round.finishWaves();

            for (ServerPlayerEntity bitten : List.of(victim, teammate)) {
                StatusEffectInstance slowness = bitten.getStatusEffect(StatusEffects.SLOWNESS);
                test.assertTrue(slowness != null && slowness.getAmplifier() == NatsumeRules.FANGS_SLOWNESS_AMPLIFIER,
                        "a player in the line gets Slowness III, any faction");
                test.assertTrue(bitten.hasStatusEffect(StatusEffects.BLINDNESS), "and Blindness");
                NatsumeComponent bittenState = NatsumeComponent.KEY.get(bitten);
                test.assertTrue(bittenState.isHypnotised(), "and the hypnosis");
                test.assertTrue(bittenState.purpleOnEnd(), "whose expiry hands over the purple tasks");
            }
            for (ServerPlayerEntity spared : List.of(beside, behind, past, above)) {
                test.assertFalse(spared.hasStatusEffect(StatusEffects.SLOWNESS), "nobody outside the line is bitten");
                test.assertFalse(NatsumeComponent.KEY.get(spared).isHypnotised(), "nor hypnotised");
            }
            test.assertFalse(natsume.hasStatusEffect(StatusEffects.SLOWNESS), "she never bites herself");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void purpleTasksFollowTheHypnosis(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 5);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(victim);
            mood.tasks.put(PlayerMoodComponent.Task.DRINK, new PlayerMoodComponent.DrinkTask());
            NatsumeComponent state = NatsumeComponent.KEY.get(victim);

            NatsumeFangsService.cast(natsume);
            round.finishWaves();
            test.assertTrue(state.isHypnotised(), "the bite hypnotises");
            test.assertEquals(state.purpleMask(), 0, "no purple task during the hypnosis");
            round.expireHypnosis(victim);
            test.assertFalse(state.isHypnotised(), "the window ran out");
            test.assertEquals(state.purpleMask(), ALL_PURPLE, "all four purple tasks on natural expiry");
            test.assertEquals(mood.tasks.size(), 4, "they replace every task the victim held");
            test.assertTrue(NatsumePurpleTasks.hasPurple(victim), "a purple holder");

            int balance = PlayerShopComponent.KEY.get(victim).getBalance();
            mood.setMood(0.5F);
            ((PlayerMoodComponent.EatTask) mood.tasks.get(PlayerMoodComponent.Task.EAT)).fulfilled = true;
            mood.serverTick();
            float expected = 0.5F - 4 * GameConstants.MOOD_DRAIN * NatsumeRules.PURPLE_DRAIN_MULTIPLIER
                    + NatsumeRules.PURPLE_SANITY_REWARD;
            test.assertTrue(Math.abs(mood.getMood() - expected) < 1.0E-4F,
                    "1.25x drain per purple task and a quarter sanity per completion: " + mood.getMood());
            test.assertEquals(PlayerShopComponent.KEY.get(victim).getBalance(), balance, "a purple task pays no money");
            test.assertFalse(state.hasPurple(PlayerMoodComponent.Task.EAT), "the completed purple task is consumed");
            test.assertEquals(mood.tasks.size(), 3, "three purple tasks left");

            setNextTaskTimer(mood, 1);
            mood.serverTick();
            test.assertEquals(mood.tasks.size(), 3, "Wathe hands out no task while a purple task is pending");

            NatsumePurpleTasks.clear(victim);
            test.assertEquals(state.purpleMask(), 0, "clear drops the mask");
            test.assertTrue(mood.tasks.isEmpty(), "and the purple tasks");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBellRingerEchoWins(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity holder = round.add(WatheRoles.CIVILIAN, 0, 4);
            ServerPlayerEntity echoed = round.add(WatheRoles.CIVILIAN, 1, 7);
            ServerPlayerEntity pending = round.add(WatheRoles.CIVILIAN, -1, 10);
            long now = round.world.getTime();

            // An Echo landing on a purple holder: BellRingerEchoService drops the purple tasks before assigning it.
            // 回响落在紫色任务持有者身上：敲钟人回响服务在发放回响之前清除紫色任务。
            NatsumePurpleTasks.assign(holder);
            test.assertEquals(NatsumeComponent.KEY.get(holder).purpleMask(), ALL_PURPLE, "purple tasks assigned");
            NatsumePurpleTasks.dropForEcho(holder);
            test.assertEquals(NatsumeComponent.KEY.get(holder).purpleMask(), 0, "an Echo drops the purple tasks");
            test.assertTrue(PlayerMoodComponent.KEY.get(holder).tasks.isEmpty(), "silently, with their tasks");

            // A player holding an Echo gets no purple tasks when the hypnosis expires.
            // 持有回响的玩家在催眠到期时不获得紫色任务。
            startEcho(echoed, now);
            NatsumeFangsService.cast(natsume);
            round.finishWaves();
            test.assertTrue(NatsumeComponent.KEY.get(echoed).purpleOnEnd(), "bitten while holding an Echo");
            // An Echo landing during a Book Fangs hypnosis cancels the purple tasks still to come.
            // 书页尖牙催眠期间落下的回响取消之后的紫色任务。
            test.assertTrue(NatsumeComponent.KEY.get(pending).purpleOnEnd(), "bitten before any Echo");
            NatsumePurpleTasks.dropForEcho(pending);
            test.assertFalse(NatsumeComponent.KEY.get(pending).purpleOnEnd(), "an Echo clears the pending flag");
            round.expireHypnosis(echoed);
            round.expireHypnosis(pending);
            test.assertEquals(NatsumeComponent.KEY.get(echoed).purpleMask(), 0, "an Echo holder gets no purple task");
            test.assertTrue(BellRingerEchoRuntime.holdsNormalTasks(echoed), "and keeps the Echo");
            test.assertEquals(PlayerMoodComponent.KEY.get(echoed).tasks.size(), 1, "and its one task");
            test.assertEquals(NatsumeComponent.KEY.get(pending).purpleMask(), 0, "no purple task after the Echo");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void healthModeBitesEachLegAndFoot(TestContext test) throws ReflectiveOperationException {
        test.assertEquals(BodyWoundKinds.kindOf(NatsumeRules.FANGS_SKILL_ID), BodyWoundKind.SHARP,
                "a book bite is a sharp wound");
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity victim = round.add(WatheRoles.CIVILIAN, 0, 6);
            round.healthMode(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            body.restoreAll();
            Map<BodyPart, Integer> before = new java.util.EnumMap<>(BodyPart.class);
            for (BodyPart part : BodyPart.values()) {
                before.put(part, body.health(part));
            }

            NatsumeFangsService.cast(natsume);
            round.finishWaves();

            for (BodyPart part : List.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT,
                    BodyPart.RIGHT_FOOT)) {
                test.assertEquals(body.health(part), Math.max(0, before.get(part) - NatsumeRules.FANGS_PART_DAMAGE),
                        "20 points on " + part + ", no armour");
            }
            for (BodyPart part : List.of(BodyPart.HEAD, BodyPart.CHEST, BodyPart.ABDOMEN)) {
                test.assertEquals(body.health(part), before.get(part), "nothing on " + part);
            }
            test.assertFalse(round.dead(victim), "the bite alone kills nobody whole");
            test.assertTrue(NatsumeComponent.KEY.get(victim).isHypnotised(), "the survivor is hypnotised too");
        }
        test.complete();
    }

    private static void startEcho(ServerPlayerEntity player, long now) {
        BellEchoPlayerComponent.KEY.get(player).startEcho(PlayerMoodComponent.Task.EAT, now + 1200L, null);
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.tasks.clear();
        mood.tasks.put(PlayerMoodComponent.Task.EAT, new PlayerMoodComponent.EatTask());
    }

    private static void setNextTaskTimer(PlayerMoodComponent mood, int ticks) throws ReflectiveOperationException {
        Field field = PlayerMoodComponent.class.getDeclaredField("nextTaskTimer");
        field.setAccessible(true);
        field.setInt(mood, ticks);
    }

    /**
     * A faked ACTIVE round in the test's own corner of the world: a stone floor under the whole line (so every row finds
     * the same floor, as on a train, and the players stand on it), a 夏目安安 at the anchor facing +Z, ready to cast,
     * and participants placed relative to her. Closing it resets every participant and puts the floor, the round, the
     * clock and the health-mode switch back.
     * 在测试自己的世界角落伪造的 ACTIVE 对局：整条直线下方铺一层石头地面（使每一排找到同一地面，如同在列车上，玩家也站在其上），
     * 一名位于锚点、面朝 +Z、可立即施放的夏目安安，其余参与者相对她摆放。关闭时重置每名参与者，并恢复地面、对局、时钟与血量
     * 模式开关。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final BlockPos anchor;
        final GameWorldComponent game;
        private final ServerWorldProperties clock;
        private final long originalTime;
        private final NbtCompound savedGame = new NbtCompound();
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();
        private final Map<BlockPos, BlockState> replacedFloor = new java.util.HashMap<>();

        @SuppressWarnings("unchecked")
        Round(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            clock = world.getServer().getSaveProperties().getMainWorldProperties();
            originalTime = world.getTime();
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(savedGame, world.getRegistryManager());
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (int x = FLOOR_MIN_X; x <= FLOOR_MAX_X; x++) {
                for (int z = FLOOR_MIN_Z; z <= FLOOR_MAX_Z; z++) {
                    BlockPos pos = anchor.add(x, -1, z).toImmutable();
                    replacedFloor.put(pos, world.getBlockState(pos));
                    world.setBlockState(pos, Blocks.STONE.getDefaultState());
                }
            }
        }

        /** 夏目安安 at the anchor, facing +Z, cooldown ready, mana for one cast. / 位于锚点、面朝 +Z、冷却就绪且有一次施放魔力的夏目安安。 */
        ServerPlayerEntity natsume() {
            ServerPlayerEntity natsume = add(WatheRoles.getRole(NatsumeRules.ROLE_ID), 0, 0);
            NatsumeComponent.KEY.get(natsume).setFangsCooldownReadyTick(0L);
            WitchPlayerComponent.KEY.get(natsume).setMana(NatsumeRules.FANGS_MANA_COST);
            return natsume;
        }

        ServerPlayerEntity add(Role role, int x, int z) {
            return add(role, x, z, 0);
        }

        ServerPlayerEntity add(Role role, int x, int z, int y) {
            FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "fangs-" + participants.size()));
            participants.add(player);
            player.setPosition(Vec3d.ofBottomCenter(anchor.add(x, y, z)));
            player.setYaw(0.0F);
            player.setHeadYaw(0.0F);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        void healthMode(boolean enabled) {
            mode.setEnabled(enabled);
        }

        boolean dead(ServerPlayerEntity player) {
            return game.isPlayerDead(player.getUuid());
        }

        void advance(long ticks) {
            clock.setTime(world.getTime() + ticks);
        }

        /** Moves the clock past the last row and resolves every row. / 把时钟推过最后一排并结算所有排。 */
        void finishWaves() {
            advance(NatsumeFangsService.FIRST_HIT_DELAY + NatsumeRules.FANGS_LENGTH);
            NatsumeFangsService.tick(world);
        }

        /** Moves the clock past the victim's window and runs one hypnosis tick. / 把时钟推过受害者的窗口并运行一刻催眠。 */
        void expireHypnosis(ServerPlayerEntity victim) throws ReflectiveOperationException {
            NatsumeComponent state = NatsumeComponent.KEY.get(victim);
            if (!state.hasHypnosis()) {
                return;
            }
            long now = world.getTime();
            if (state.hypnosisEndTick() > now) {
                advance(state.hypnosisEndTick() - now);
            }
            Method tick = NatsumeService.class.getDeclaredMethod("tickHypnosis", ServerWorld.class,
                    GameWorldComponent.class, boolean.class, ServerPlayerEntity.class, NatsumeComponent.class,
                    long.class);
            tick.setAccessible(true);
            tick.invoke(null, world, game, true, victim, state, world.getTime());
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : participants) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            NatsumeFangsService.tick(world);
            world.getEntitiesByClass(NatsumeBookFangEntity.class, new Box(anchor).expand(32.0), fang -> true)
                    .forEach(Entity::discard);
            replacedFloor.forEach(world::setBlockState);
            clock.setTime(originalTime);
            mode.setEnabled(modeBefore);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }
}
