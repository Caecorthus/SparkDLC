package dev.caecorthus.sparkdlc.round.interaction;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CaveVines;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.InventoryProvider;
import net.minecraft.block.LecternBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.AbstractDecorationEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.VehicleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Set;

/**
 * During a round, the map's storage and loot props are scenery. Containers would otherwise show their own rows beside
 * the two-row limited inventory, and props such as flower pots, hourglasses, item frames or armor stands hand out
 * items, so a playing player cannot use them at all:
 * <ul>
 *     <li>blocks that hold items or open a screen (chests, barrels, furnaces, crafting tables and anvils, chiseled
 *     bookshelves, jukeboxes, decorated pots, ender chests, composters, and every decoration-mod block whose block entity
 *     holds item slots: hourglasses, jars, shelves, pedestals, safes, storage furniture...), flower pots and berry plants;</li>
 *     <li>item frames, armor stands, merchants, allays and vehicles with an inventory, and attacks on item frames,
 *     paintings and armor stands; horse inventories are closed by {@code HorseInventoryLockMixin}.</li>
 * </ul>
 * Blocks of the game's own namespaces (this mod, Wathe and its legacy id, NoellesRoles, StarRailExpress, Wathe Extras)
 * are gameplay and stay usable: vending machines, beverage plates, task and scene blocks. Lecterns stay readable;
 * vanilla never lets an adventure-mode player take the book. Creative-mode players, spectators, the editing copy and
 * every world without a running round are left alone. The callbacks run on both sides, so the client neither predicts
 * the interaction nor sends it.
 * <p>
 * 对局中，地图里的储物与可取物道具只是布景。容器会在两行受限物品栏旁显示自身的格子，花盆、沙漏、展示框或盔甲架之类的道具会
 * 交出物品，因此参与对局的玩家完全不能使用它们：
 * <ul>
 *     <li>保存物品或会打开界面的方块（箱子、木桶、熔炉、工作台与铁砧、雕纹书架、唱片机、饰纹陶罐、末影箱、堆肥桶，以及方块实体
 *     带有物品格的所有装饰模组方块：沙漏、罐子、置物架、展示台、保险箱、储物家具……）、花盆与浆果植物；</li>
 *     <li>展示框、盔甲架、商人、悦灵以及带物品栏的载具，以及对展示框、画和盔甲架的攻击；马匹物品栏由
 *     {@code HorseInventoryLockMixin} 关闭。</li>
 * </ul>
 * 游戏自身命名空间（本模组、Wathe 及其旧 id、NoellesRoles、StarRailExpress、Wathe Extras）的方块属于玩法，保持可用：售货机、
 * 饮品餐盘、任务与场景方块。讲台保持可读；原版从不允许冒险模式玩家取走书。创造模式玩家、旁观者、编辑副本以及没有进行中对局的
 * 世界不受影响。回调在两端都会运行，因此客户端既不预测这次交互，也不发送它。
 */
public final class MapInteractionLock {
    /** Namespaces whose blocks are part of the game. / 方块属于游戏玩法的命名空间。 */
    private static final Set<String> GAMEPLAY_NAMESPACES = Set.of(SparkDLC.MOD_ID, "wathe", "trainmurdermystery",
            "noellesroles", "starrailexpress", "wathextras", "watheextraitems");

    private MapInteractionLock() {
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                locksBlock(player, world, hit.getBlockPos()) ? ActionResult.FAIL : ActionResult.PASS);
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                applies(player) && isLockedUse(entity) ? ActionResult.FAIL : ActionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                applies(player) && isLockedAttack(entity) ? ActionResult.FAIL : ActionResult.PASS);
    }

    /** Whether {@code player} plays a round that keeps the map's props locked. / 玩家所在对局是否锁住地图道具。 */
    public static boolean applies(PlayerEntity player) {
        if (player.isCreative() || player.isSpectator()) {
            return false;
        }
        World world = player.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.getNullable(world);
        if (game == null || !game.isRunning()) {
            return false;
        }
        NativeSlimeWorld copy = world instanceof ServerWorld serverWorld ? NativeSlimeWorld.find(serverWorld) : null;
        return copy == null || !copy.editor();
    }

    public static boolean locksBlock(PlayerEntity player, World world, BlockPos pos) {
        return applies(player) && isLockedBlock(world, pos, world.getBlockState(pos));
    }

    /** A storage or loot block, regardless of who asks. / 储物或可取物方块，与询问者无关。 */
    public static boolean isLockedBlock(World world, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof LecternBlock || GAMEPLAY_NAMESPACES.contains(Registries.BLOCK.getId(block).getNamespace())) {
            return false;
        }
        if (block instanceof FlowerPotBlock || block instanceof EnderChestBlock || block instanceof InventoryProvider
                || block instanceof SweetBerryBushBlock || block instanceof CaveVines) {
            return true;
        }
        // An inventory decides by itself: furniture that only seats someone reports no slots. Otherwise a block that
        // opens a screen (crafting table, anvil, enchanting table, beacon...) is locked.
        // 物品栏由自身决定：只供人坐的家具没有格子。其余会打开界面的方块（工作台、铁砧、附魔台、信标……）一律锁住。
        if (world.getBlockEntity(pos) instanceof Inventory inventory) {
            return inventory.size() > 0;
        }
        return state.createScreenHandlerFactory(world, pos) != null;
    }

    public static boolean isLockedUse(Entity entity) {
        return entity instanceof ItemFrameEntity || entity instanceof ArmorStandEntity || entity instanceof MerchantEntity
                || entity instanceof AllayEntity || entity instanceof VehicleInventory;
    }

    public static boolean isLockedAttack(Entity entity) {
        return entity instanceof AbstractDecorationEntity || entity instanceof ArmorStandEntity;
    }
}
