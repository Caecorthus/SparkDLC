package dev.caecorthus.sparkdlc.role.jiahao.corruptcop;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.PlayerStatsBeforeRefugee;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.corruptcop.CorruptCopPlayerComponent;

import java.util.UUID;

/** Task-earned instinct outside the cop's own Moment. / 黑警时刻之外，靠任务解锁的本能透视。 */
public final class CorruptCopGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void loneWalkerRewindKeepsTaskUnlockedSight(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound previous = new NbtCompound();
        game.writeToNbt(previous, world.getRegistryManager());
        FakePlayer cop = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "TaskCop"));
        cop.setPosition(Vec3d.ofBottomCenter(test.getAbsolutePos(new BlockPos(1, 2, 1))));
        cop.changeGameMode(GameMode.ADVENTURE);
        world.onPlayerConnected(cop);
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            game.addRole(cop, Noellesroles.CORRUPT_COP);
            CorruptCopAbilityComponent ability = CorruptCopAbilityComponent.KEY.get(cop);
            for (int i = 0; i < ability.requiredTasks(); i++) {
                TaskComplete.EVENT.invoker().onTaskComplete(cop, PlayerMoodComponent.Task.EAT);
            }
            test.assertTrue(ability.isUnlocked(), "tasks unlocked sight before the Lone Walker returned");
            PlayerStatsBeforeRefugee opening = PlayerStatsBeforeRefugee.capture(cop);
            opening.restore(cop);

            GetInstinctHighlight.HighlightResult sight = CorruptCopRules.instinctHighlight(game.getRole(cop),
                    true, false, false, true, false, false,
                    CorruptCopPlayerComponent.KEY.get(cop).canSeePlayersThroughWalls(), ability.isUnlocked());
            test.assertTrue(sight != null && sight.requiresKeybind(), "the rewind kept task-earned keyed sight");
        } finally {
            world.removePlayer(cop, Entity.RemovalReason.DISCARDED);
            game.readFromNbt(previous, world.getRegistryManager());
        }
        test.complete();
    }
}
