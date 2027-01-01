package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;

import java.util.UUID;

/** A native task must finish through item use, not arrival. / 仅到达不能完成原生任务，必须真正使用物品。 */
public final class NewYearPigTasksGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void drinksFromTheTray(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(world);
        Box previous = map.getPlayArea();
        NbtCompound saved = new NbtCompound();
        game.writeToNbt(saved, world.getRegistryManager());
        NewYearPigPlayer pig = new NewYearPigPlayer(world, new GameProfile(UUID.randomUUID(), "PigMeal"));
        BlockPos tray = test.getAbsolutePos(new BlockPos(2, 1, 2));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            map.setPlayArea(new Box(tray).expand(3.0D));
            world.setBlockState(tray.down(), Blocks.STONE.getDefaultState());
            world.setBlockState(tray.west(2).down(), Blocks.STONE.getDefaultState());
            world.setBlockState(tray, WatheBlocks.DRINK_TRAY.getDefaultState());
            ((BeveragePlateBlockEntity) world.getBlockEntity(tray)).addItem(WatheItems.MOJITO.getDefaultStack());
            pig.refreshPositionAndAngles(tray.west(2).toBottomCenterPos(), 0.0F, 0.0F);
            pig.changeGameMode(GameMode.ADVENTURE);
            world.onPlayerConnected(pig);
            game.addRole(pig, SparkDlcRoles.newYearPig());
            NewYearPigTasks tasks = new NewYearPigTasks(pig);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(pig);
            test.assertTrue(tray.equals(tasks.nearest(pig)), "pig finds the stocked tray");
            world.setBlockState(tray.west(), Blocks.STONE.getDefaultState());
            world.setBlockState(tray.west().up(), Blocks.STONE.getDefaultState());
            test.assertFalse(tasks.work(pig, tray), "a wall blocks the pickup even in reach");
            world.setBlockState(tray.west(), Blocks.AIR.getDefaultState());
            world.setBlockState(tray.west().up(), Blocks.AIR.getDefaultState());
            test.assertTrue(tasks.work(pig, tray) && pig.isUsingItem(), "pig takes and drinks the cocktail");
            int duration = pig.getActiveItem().getMaxUseTime(pig);
            for (int tick = 0; tick < duration; tick++) {
                pig.playerTick();
            }
            test.assertTrue(mood.tasks.get(PlayerMoodComponent.Task.DRINK).isFulfilled(pig),
                    "the cocktail fulfilled Wathe's drink task");
            mood.serverTick();
            test.assertFalse(mood.tasks.containsKey(PlayerMoodComponent.Task.DRINK), "Wathe settles the drink task");
        } finally {
            ResetPlayer.EVENT.invoker().onReset(pig);
            world.removePlayer(pig, Entity.RemovalReason.DISCARDED);
            game.clearRoleMap();
            game.readFromNbt(saved, world.getRegistryManager());
            map.setPlayArea(previous);
        }
        test.complete();
    }
}
