package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.util.UUID;

/** Only one nearby player with room gets the gift; a civilian opens it once. / 只发给附近有空位的一人，平民拆封一次。 */
public final class NewYearPigGiftsGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void civilianReceivesAndOpensOneGift(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameWorldComponent.GameStatus before = game.getGameStatus();
        FakePlayer pig = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "gift-sender"));
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "gift-opener"));
        pig.setPosition(test.getAbsolutePos(new BlockPos(1, 2, 1)).toBottomCenterPos());
        player.setPosition(pig.getPos().add(2.0D, 0.0D, 0.0D));
        player.changeGameMode(GameMode.ADVENTURE);
        world.onPlayerConnected(player);
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            NewYearPigGifts gifts = new NewYearPigGifts(pig);
            for (int tick = 1; tick < 30 * 20; tick++) {
                gifts.tick(pig);
            }
            test.assertEquals(0, player.getInventory().count(SparkDlcItems.redEnvelope()), "first gift waits 30 seconds");
            for (int tick = 30 * 20; tick <= 60 * 20 && player.getMainHandStack().isEmpty(); tick++) {
                gifts.tick(pig);
            }
            test.assertTrue(player.getMainHandStack().isOf(SparkDlcItems.redEnvelope()), "received a gift by 60 seconds");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
            int balance = shop.getBalance();
            player.getMainHandStack().use(world, player, Hand.MAIN_HAND);
            int earned = shop.getBalance() - balance;
            test.assertTrue(earned >= 15 && earned <= 100, "gift pays 15–100 coins");
            test.assertTrue(player.getMainHandStack().isEmpty(), "opening consumes the gift");
            for (int slot : LimitedInventoryDelivery.shownSlots(player)) {
                player.getInventory().setStack(slot, new ItemStack(Items.STONE));
            }
            for (int tick = 0; tick < 60 * 20; tick++) {
                gifts.tick(pig);
            }
            test.assertEquals(0, player.getInventory().count(SparkDlcItems.redEnvelope()), "no hidden-slot gift");
        } finally {
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(before);
        }
        test.complete();
    }
}
