package dev.caecorthus.sparkdlc.item.crowbar;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;

import java.util.List;
import java.util.UUID;

/**
 * Wathe's crowbar on windows (owner 2026-12-05): in adventure mode, as in every round, a player holding the crowbar
 * may mine every vanilla glass block and pane and Wathe's window glass, as fast as an iron pickaxe digs vanilla glass;
 * the window breaks without drops and the crowbar cools down 30 s, during which windows are refused again. Any other
 * block, and a window without the crowbar, keep vanilla's adventure refusal.
 * Wathe 撬棍挖窗户（所有者 2026-12-05）：冒险模式下（与每一局相同），手持撬棍的玩家可以挖掉原版所有玻璃方块与玻璃板以及 Wathe
 * 车窗玻璃，速度与铁镐挖原版玻璃一致；窗户无掉落地破坏，撬棍冷却 30 秒，冷却期间再次拒绝挖窗户。其他方块，以及不拿撬棍时的窗户，
 * 保持原版冒险模式的拒绝。
 */
public final class CrowbarWindowGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCrowbarMinesWindowsAtIronPickaxeSpeed(TestContext context) {
        ServerWorld world = context.getWorld();
        check(ForcedCooldowns.itemNominalTicks(WatheItems.CROWBAR).orElse(-1) == CrowbarRules.COOLDOWN_TICKS,
                "the crowbar's nominal cooldown is the mod's 30 s");
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "crowbar-windows"));
        player.changeGameMode(GameMode.ADVENTURE);
        BlockPos relative = new BlockPos(2, 2, 2);
        BlockPos pos = context.getAbsolutePos(relative);

        // The reference: an iron pickaxe on vanilla glass, for this same player. / 参照：同一名玩家用铁镐挖原版玻璃。
        context.setBlockState(relative, Blocks.GLASS);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        float ironPickaxeOnGlass = world.getBlockState(pos).calcBlockBreakingDelta(player, world, pos);
        check(ironPickaxeOnGlass > 0.0F, "an iron pickaxe digs glass");

        List<Block> windows = List.of(Blocks.GLASS, Blocks.GLASS_PANE, Blocks.TINTED_GLASS,
                Blocks.RED_STAINED_GLASS, Blocks.RED_STAINED_GLASS_PANE,
                wathe("hull_glass"), wathe("rhombus_hull_glass"), wathe("rhombus_glass"),
                wathe("golden_glass_panel"), wathe("privacy_glass_panel"), wathe("culling_glass"));
        for (Block window : windows) {
            Identifier id = Registries.BLOCK.getId(window);
            player.getItemCooldownManager().remove(WatheItems.CROWBAR);
            context.setBlockState(relative, window);
            player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            check(player.isBlockBreakingRestricted(world, pos, GameMode.ADVENTURE),
                    id + " stays unbreakable by hand in adventure mode");
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.CROWBAR));
            check(!player.isBlockBreakingRestricted(world, pos, GameMode.ADVENTURE),
                    id + " may be mined with the crowbar in adventure mode");
            float delta = world.getBlockState(pos).calcBlockBreakingDelta(player, world, pos);
            check(delta == ironPickaxeOnGlass,
                    id + " breaks as fast as glass under an iron pickaxe: " + delta + " vs " + ironPickaxeOnGlass);
            int dropsBefore = drops(world, pos);
            check(player.interactionManager.tryBreakBlock(pos) && world.getBlockState(pos).isAir(),
                    id + " breaks under the crowbar");
            check(drops(world, pos) == dropsBefore, id + " drops nothing");
            check(ExactItemCooldowns.remainingTicks(player, WatheItems.CROWBAR) == CrowbarRules.COOLDOWN_TICKS,
                    id + " starts the 30 s crowbar cooldown");
            context.setBlockState(relative, window);
            check(player.isBlockBreakingRestricted(world, pos, GameMode.ADVENTURE),
                    id + " is refused again while the crowbar cools down");
        }

        player.getItemCooldownManager().remove(WatheItems.CROWBAR);
        context.setBlockState(relative, Blocks.STONE);
        check(player.isBlockBreakingRestricted(world, pos, GameMode.ADVENTURE),
                "a block that is no window stays unbreakable in adventure mode");
        context.complete();
    }

    private static int drops(ServerWorld world, BlockPos pos) {
        return world.getEntitiesByClass(ItemEntity.class, new Box(pos).expand(2.0), entity -> true).size();
    }

    private static Block wathe(String path) {
        Identifier id = Identifier.of("wathe", path);
        check(Registries.BLOCK.containsId(id), "Wathe registers " + id);
        return Registries.BLOCK.get(id);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
