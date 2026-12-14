package dev.caecorthus.sparkdlc.role.killer.natsume;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 夏目安安's task marks (owner 2026-12-14): a skill-1 cast on a player with real sanity and an unfinished task marks
 * that player; 45 s without a completed task pays her 50 coins once and ends the mark, a completed task ends it unpaid,
 * a new cast starts the 45 s again, and a player without tasks, a fake-mood killer or herself is never marked. The
 * cast goes through {@link NatsumeService#cast}; the mark tick ({@link NatsumeTaskMarks#tick}) is driven by hand on a
 * moved clock, so no real server tick of the faked ACTIVE round runs.
 * 夏目安安的任务标记（所有者 2026-12-14）：技能一施放在拥有真实理智且有未完成任务的玩家身上时标记该玩家；45 秒内没有完成任务
 * 则她获得一次 50 金币且标记结束，完成任务则标记结束且不奖励，再次施放重新计时 45 秒，没有任务的玩家、假理智的杀手或她自己
 * 永不被标记。施放经由 {@link NatsumeService#cast}；标记刻（{@link NatsumeTaskMarks#tick}）在推后的时钟上手动驱动，因此伪造的
 * ACTIVE 对局不会运行任何真实的服务端刻。
 */
public final class NatsumeTaskMarkGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anUnfinishedTaskPaysAfter45Seconds(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity target = round.add(WatheRoles.CIVILIAN, 2);
            round.giveTask(target);
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);
            PlayerShopComponent wallet = PlayerShopComponent.KEY.get(natsume);
            int before = wallet.getBalance();

            round.cast(natsume, target);
            test.assertTrue(NatsumeComponent.KEY.get(target).isHypnotised(), "the cast hypnotises");
            test.assertTrue(state.hasTaskMark(target.getUuid()), "a civilian with an unfinished task is marked");

            round.advance(NatsumeRules.TASK_MARK_TICKS - 1);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertTrue(state.hasTaskMark(target.getUuid()), "the mark holds until the 45 s are up");
            test.assertEquals(wallet.getBalance(), before, "nothing is paid early");

            round.advance(1);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertEquals(wallet.getBalance(), before + NatsumeRules.TASK_MARK_REWARD, "45 s without a task pay 50");
            test.assertFalse(state.hasTaskMark(target.getUuid()), "the paid mark ends, and the pink with it");

            round.advance(NatsumeRules.TASK_MARK_TICKS);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertEquals(wallet.getBalance(), before + NatsumeRules.TASK_MARK_REWARD, "one reward per mark");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCompletedTaskEndsTheMarkUnpaid(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity target = round.add(WatheRoles.CIVILIAN, 2);
            PlayerMoodComponent mood = round.giveTask(target);
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);
            PlayerShopComponent wallet = PlayerShopComponent.KEY.get(natsume);
            int before = wallet.getBalance();

            round.cast(natsume, target);
            test.assertTrue(state.hasTaskMark(target.getUuid()), "marked at the cast");

            mood.drinkCocktail();
            mood.serverTick();
            test.assertFalse(mood.tasks.containsKey(PlayerMoodComponent.Task.DRINK), "the task was completed");
            test.assertFalse(state.hasTaskMark(target.getUuid()), "a completed task removes the pink mark");

            round.advance(NatsumeRules.TASK_MARK_TICKS);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertEquals(wallet.getBalance(), before, "and no reward follows");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aNewCastStartsThe45SecondsAgain(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity target = round.add(WatheRoles.CIVILIAN, 2);
            round.giveTask(target);
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);
            PlayerShopComponent wallet = PlayerShopComponent.KEY.get(natsume);
            int before = wallet.getBalance();

            round.cast(natsume, target);
            round.advance(30 * 20);
            round.cast(natsume, target);
            test.assertEquals(state.taskMarks().size(), 1, "one mark per player, never two");
            round.advance(30 * 20);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertTrue(state.hasTaskMark(target.getUuid()), "the second cast restarted the 45 s");
            test.assertEquals(wallet.getBalance(), before, "so nothing is paid 60 s after the first cast");

            round.advance(15 * 20);
            NatsumeTaskMarks.tick(natsume, state, round.world.getTime());
            test.assertEquals(wallet.getBalance(), before + NatsumeRules.TASK_MARK_REWARD,
                    "paid 45 s after the latest cast, once");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noMarkWithoutRealTasks(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            ServerPlayerEntity natsume = round.natsume();
            ServerPlayerEntity idle = round.add(WatheRoles.CIVILIAN, 2);
            ServerPlayerEntity killer = round.add(WatheRoles.KILLER, 4);
            round.giveTask(killer);
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);

            round.cast(natsume, idle);
            test.assertTrue(NatsumeComponent.KEY.get(idle).isHypnotised(), "a player without tasks is still hypnotised");
            test.assertFalse(state.hasTaskMark(idle.getUuid()), "but not marked");

            round.cast(natsume, killer);
            test.assertTrue(NatsumeComponent.KEY.get(killer).isHypnotised(), "a killer is hypnotised");
            test.assertFalse(state.hasTaskMark(killer.getUuid()), "but its fake-mood tasks give no mark");

            round.giveTask(natsume);
            round.cast(natsume, natsume);
            test.assertFalse(state.hasTaskMark(natsume.getUuid()), "she never marks herself");
            test.assertTrue(state.taskMarks().isEmpty(), "no mark at all");
        }
        test.complete();
    }

    /**
     * A faked ACTIVE round in the test's own corner: a 夏目安安 at the anchor and participants beside her. Closing it
     * resets every participant and puts the round and the clock back.
     * 在测试自己角落伪造的 ACTIVE 对局：位于锚点的夏目安安及其旁边的参与者。关闭时重置每名参与者，并恢复对局与时钟。
     */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final BlockPos anchor;
        final GameWorldComponent game;
        private final ServerWorldProperties clock;
        private final long originalTime;
        private final NbtCompound savedGame = new NbtCompound();
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> participants = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Round(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            clock = world.getServer().getSaveProperties().getMainWorldProperties();
            originalTime = world.getTime();
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            online = (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
            game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(savedGame, world.getRegistryManager());
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity natsume() {
            return add(WatheRoles.getRole(NatsumeRules.ROLE_ID), 0);
        }

        ServerPlayerEntity add(Role role, int x) {
            FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "mark-" + participants.size()));
            participants.add(player);
            player.setPosition(Vec3d.ofBottomCenter(anchor.add(x, 0, 0)));
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        /** One unfinished drink task. / 一项未完成的喝饮料任务。 */
        PlayerMoodComponent giveTask(ServerPlayerEntity player) {
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
            mood.tasks.put(PlayerMoodComponent.Task.DRINK, new PlayerMoodComponent.DrinkTask());
            return mood;
        }

        /** Skill 1 with a fresh charge and a ready cooldown. / 补一次催眠次数并就绪冷却后施放技能一。 */
        void cast(ServerPlayerEntity natsume, ServerPlayerEntity target) throws ReflectiveOperationException {
            NatsumeComponent state = NatsumeComponent.KEY.get(natsume);
            Field charges = NatsumeComponent.class.getDeclaredField("charges");
            charges.setAccessible(true);
            charges.setInt(state, 1);
            state.setCooldownReadyTick(0L);
            NatsumeService.cast(natsume, target.getUuid());
        }

        void advance(long ticks) {
            clock.setTime(world.getTime() + ticks);
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : participants) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            clock.setTime(originalTime);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }
}
