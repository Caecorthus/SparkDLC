package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.UUID;

/** A full inventory does not spend a player's serving. / 背包已满时不消耗玩家的领取机会。 */
public final class NewYearPigGrillGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void oneServingPerPlayerAfterDelivery(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound previous = new NbtCompound();
        game.writeToNbt(previous, world.getRegistryManager());
        Vec3d origin = Vec3d.ofBottomCenter(test.getAbsolutePos(new BlockPos(1, 12, 1)));
        FakePlayer first = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "grill-first"));
        FakePlayer second = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "grill-second"));
        first.setPosition(origin);
        first.changeGameMode(GameMode.ADVENTURE);
        second.changeGameMode(GameMode.ADVENTURE);
        NewYearPigGrillEntity grill = NewYearPigGrillEntity.spawn(first);
        test.assertTrue(grill != null, "grill spawned");
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            game.addRole(first.getUuid(), WatheRoles.CIVILIAN);
            game.addRole(second.getUuid(), WatheRoles.KILLER);
            first.setPosition(origin.add(2, 0, 0));
            for (int slot : LimitedInventoryDelivery.shownSlots(first)) {
                first.getInventory().setStack(slot, new ItemStack(Items.STONE));
            }
            grill.interact(first, Hand.MAIN_HAND);
            test.assertEquals(0, first.getInventory().count(Items.COOKED_PORKCHOP), "no hidden slot delivery");
            first.getInventory().setStack(0, ItemStack.EMPTY);
            grill.interact(first, Hand.MAIN_HAND);
            test.assertTrue(NewYearPigGrillEntity.spawn(first) == grill, "a second spawn keeps the same grill");
            grill.interact(first, Hand.OFF_HAND);
            test.assertEquals(1, first.getInventory().count(Items.COOKED_PORKCHOP), "one serving after making room");

            second.setPosition(origin.add(10, 0, 0));
            grill.interact(second, Hand.MAIN_HAND);
            test.assertEquals(0, second.getInventory().count(Items.COOKED_PORKCHOP), "out of reach");
            second.setPosition(origin.add(-2, 0, 0));
            grill.interact(second, Hand.MAIN_HAND);
            test.assertEquals(1, second.getInventory().count(Items.COOKED_PORKCHOP), "independent serving");
        } finally {
            grill.discard();
            game.readFromNbt(previous, world.getRegistryManager());
        }
        test.complete();
    }
}
