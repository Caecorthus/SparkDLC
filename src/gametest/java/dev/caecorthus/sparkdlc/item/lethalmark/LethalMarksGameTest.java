package dev.caecorthus.sparkdlc.item.lethalmark;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Next-hit sight (owner 2026-12-14, "侠客/巨幕 能够透视下一击会被自己杀死的玩家"): the Blade of Justice and the Dream axe
 * mark the victim of a first hit for whoever struck it, a Civilian included (the iron rule), in both damage modes, until
 * the window closes, the victim dies, the attacker dies or the round ends.
 * 下一击透视（所有者 2026-12-14，「侠客/巨幕 能够透视下一击会被自己杀死的玩家」）：义之剑与巨幕铁斧为打出第一击的人（平民也一样，
 * 铁令）标记被打者，两种伤害模式下都如此，直到窗口结束、受害者死亡、出手者死亡或对局结束。
 */
public final class LethalMarksGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBladeMarksItsFirstVictimForAnyHolder(TestContext test) {
        inBothModes(test, (healthMode, in) -> {
            try (var game = new Round(test)) {
                FakePlayer holder = game.add(WatheRoles.CIVILIAN, 0, 0);
                FakePlayer victim = game.add(WatheRoles.KILLER, 1, 1);
                FakePlayer bystander = game.add(WatheRoles.KILLER, -1, 1);
                hold(holder, SparkDlcItems.bladeOfJustice());

                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "nobody is marked before a hit" + in);
                attack(holder, victim);
                test.assertEquals(List.of(victim.getUuid()), LethalMarks.victimsOf(holder),
                        "a Civilian's first blade hit marks its victim" + in);
                test.assertEquals(List.of(), LethalMarks.victimsOf(victim), "the victim sees no mark" + in);
                game.clock.setTime(game.start + 100);
                test.assertEquals(List.of(victim.getUuid()), LethalMarks.victimsOf(holder),
                        "the mark lasts the whole 5 s window" + in);
                game.clock.setTime(game.start + 101);
                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "the mark ends with the window" + in);

                attack(holder, bystander);
                test.assertEquals(List.of(bystander.getUuid()), LethalMarks.victimsOf(holder),
                        "a new first hit marks its victim" + in);
                attack(holder, victim);
                test.assertEquals(List.of(victim.getUuid()), LethalMarks.victimsOf(holder),
                        "a first hit on someone else moves the blade's one mark" + in);
                attack(holder, victim);
                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "the second hit ends the mark" + in);

                holder.getItemCooldownManager().remove(SparkDlcItems.bladeOfJustice());
                attack(holder, bystander);
                game.state.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "no mark outside an active round" + in);
                game.state.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                test.assertEquals(List.of(bystander.getUuid()), LethalMarks.victimsOf(holder),
                        "the window itself outlives the check" + in);
                GameFunctions.killPlayer(holder, true, null, GameConstants.DeathReasons.GENERIC);
                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "a dead attacker sees no mark" + in);
            }
        });
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAxeMarksEveryFirstVictimForAnyHolder(TestContext test) {
        inBothModes(test, (healthMode, in) -> {
            try (var game = new Round(test)) {
                FakePlayer holder = game.add(WatheRoles.CIVILIAN, 0, 0);
                FakePlayer first = game.add(WatheRoles.KILLER, 1, 1);
                FakePlayer second = game.add(WatheRoles.KILLER, -1, 1);
                hold(holder, SparkDlcItems.dreamAxe());

                attack(holder, first);
                game.clock.setTime(game.start + 300);
                attack(holder, second);
                test.assertEquals(Set.of(first.getUuid(), second.getUuid()), Set.copyOf(LethalMarks.victimsOf(holder)),
                        "a Civilian's first axe hits mark each victim" + in);
                game.clock.setTime(game.start + 601);
                test.assertEquals(List.of(second.getUuid()), LethalMarks.victimsOf(holder),
                        "each mark ends with its own 30 s window" + in);

                GameFunctions.killPlayer(second, true, null, GameConstants.DeathReasons.GENERIC);
                test.assertEquals(List.of(), LethalMarks.victimsOf(holder), "a dead victim is no longer marked" + in);
            }
        });
        test.complete();
    }

    /**
     * The roles the owner named see the same marks, and the classic-mode killing hit ends them.
     * 所有者点名的两个职业看到同样的标记，原模式下致命一击结束标记。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theXiaKeAndTheDreamSeeTheirMarks(TestContext test) {
        HealthModeComponent mode = HealthModeComponent.KEY.get(test.getWorld().getServer().getScoreboard());
        boolean before = mode.isEnabled();
        mode.setEnabled(false);
        try (var game = new Round(test)) {
            FakePlayer xiaKe = game.add(WatheRoles.getRole(XiaKe.ID), 0, 0);
            FakePlayer dream = game.add(WatheRoles.getRole(DreamRole.ID), 0, 2);
            FakePlayer cut = game.add(WatheRoles.KILLER, 1, 1);
            FakePlayer chopped = game.add(WatheRoles.CIVILIAN, 1, 3);
            hold(xiaKe, SparkDlcItems.bladeOfJustice());
            hold(dream, SparkDlcItems.dreamAxe());

            attack(xiaKe, cut);
            attack(dream, chopped);
            test.assertEquals(List.of(cut.getUuid()), LethalMarks.victimsOf(xiaKe), "the Xia Ke sees his mark");
            test.assertEquals(List.of(chopped.getUuid()), LethalMarks.victimsOf(dream), "the Dream sees his mark");
            attack(dream, chopped);
            test.assertTrue(game.state.isPlayerDead(chopped.getUuid()), "the marked victim dies of the next hit");
            test.assertEquals(List.of(), LethalMarks.victimsOf(dream), "the kill ends the mark");
        } finally {
            mode.setEnabled(before);
        }
        test.complete();
    }

    private interface ModeCase {
        void run(boolean healthMode, String in);
    }

    private static void inBothModes(TestContext test, ModeCase body) {
        HealthModeComponent mode = HealthModeComponent.KEY.get(test.getWorld().getServer().getScoreboard());
        boolean before = mode.isEnabled();
        try {
            for (boolean healthMode : new boolean[]{false, true}) {
                mode.setEnabled(healthMode);
                body.run(healthMode, healthMode ? " (health mode)" : " (classic mode)");
            }
        } finally {
            mode.setEnabled(before);
        }
    }

    private static void hold(FakePlayer player, Item item) {
        player.setStackInHand(Hand.MAIN_HAND, item.getDefaultStack());
    }

    /** A fully charged swing through the attack callback. / 经攻击回调的一次蓄满挥击。 */
    private static void attack(FakePlayer actor, FakePlayer target) {
        try {
            var ticks = net.minecraft.entity.LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(actor, (int) Math.ceil(actor.getAttackCooldownProgressPerTick()));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("could not prepare a fully charged swing", exception);
        }
        AttackEntityCallback.EVENT.invoker().interact(actor, actor.getWorld(), Hand.MAIN_HAND, target, null);
    }

    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent state;
        final BlockPos anchor;
        final ServerWorldProperties clock;
        final long start;
        final NbtCompound previous = new NbtCompound();
        final List<FakePlayer> players = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            state = GameWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
            clock = (ServerWorldProperties) world.getLevelProperties();
            start = clock.getTime();
            state.writeToNbt(previous, world.getRegistryManager());
            state.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        FakePlayer add(Role role, int x, int z) {
            UUID id = UUID.randomUUID();
            FakePlayer player = FakePlayer.get(world, new GameProfile(id, "mark-" + id.toString().substring(0, 8)));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(x, 0, z));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            players.add(player);
            state.addRole(player, role);
            return player;
        }

        @Override
        public void close() {
            clock.setTime(start);
            world.getEntitiesByClass(Entity.class, new Box(anchor).expand(14),
                    entity -> entity instanceof ItemEntity || entity instanceof PlayerBodyEntity).forEach(Entity::discard);
            for (FakePlayer player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            state.readFromNbt(previous, world.getRegistryManager());
        }
    }
}
