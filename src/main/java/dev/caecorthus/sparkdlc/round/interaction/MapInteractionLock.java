package dev.caecorthus.sparkdlc.round.interaction;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.block.OrnamentBlock;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CaveVines;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.FacingBlock;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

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
 * Blocks of the game's own namespaces (this mod, Wathe and its legacy id, NoellesRoles, StarRailExpress, Wathe Extras,
 * Wathe Extended) are gameplay and stay usable: vending machines, beverage plates, task and scene blocks. Lecterns stay
 * readable; vanilla never lets an adventure-mode player take the book. Creative-mode players, spectators, the editing
 * copy and every world without a running round are left alone. An entity a feature registers as gameplay
 * ({@link #registerGameplayEntity}) stays usable.
 * <p>
 * A locked block only loses its own use: {@code MapInteractionLockMixin} answers for the block state on both sides, so
 * the click goes on to the held item exactly as it does on a plain wall (a gun still fires, a book still opens) and
 * client and server agree. A {@code UseBlockCallback} FAIL would end the whole right-click instead. A click on a Wathe
 * ornament is judged by the block behind it, because {@code OrnamentBlock} forwards the use there, through further
 * ornaments too. The entity callbacks run on both sides as well; a refused entity use still lets the held item run.
 * <p>
 * 对局中，地图里的储物与可取物道具只是布景。容器会在两行受限物品栏旁显示自身的格子，花盆、沙漏、展示框或盔甲架之类的道具会
 * 交出物品，因此参与对局的玩家完全不能使用它们：
 * <ul>
 *     <li>保存物品或会打开界面的方块（箱子、木桶、熔炉、工作台与铁砧、雕纹书架、唱片机、饰纹陶罐、末影箱、堆肥桶，以及方块实体
 *     带有物品格的所有装饰模组方块：沙漏、罐子、置物架、展示台、保险箱、储物家具……）、花盆与浆果植物；</li>
 *     <li>展示框、盔甲架、商人、悦灵以及带物品栏的载具，以及对展示框、画和盔甲架的攻击；马匹物品栏由
 *     {@code HorseInventoryLockMixin} 关闭。</li>
 * </ul>
 * 游戏自身命名空间（本模组、Wathe 及其旧 id、NoellesRoles、StarRailExpress、Wathe Extras、Wathe Extended）的方块属于玩法，
 * 保持可用：售货机、饮品餐盘、任务与场景方块。讲台保持可读；原版从不允许冒险模式玩家取走书。创造模式玩家、旁观者、编辑副本
 * 以及没有进行中对局的世界不受影响。由功能登记为玩法的实体（{@link #registerGameplayEntity}）保持可用。
 * <p>
 * 被锁的方块只失去它自身的使用：{@code MapInteractionLockMixin} 在两端替方块状态作答，于是这次点击像点在普通墙面上一样继续
 * 交给手持物品（枪照常开火，书照常打开），客户端与服务端结论一致。{@code UseBlockCallback} 的 FAIL 则会终止整次右键。点击
 * Wathe 装饰物时按其背后的方块判断，因为 {@code OrnamentBlock} 会把使用转发过去，并可经过多层装饰物。实体回调同样在两端运行；
 * 被拒绝的实体使用之后，手持物品仍会照常使用。
 */
public final class MapInteractionLock {
    /** Namespaces whose blocks are part of the game. / 方块属于游戏玩法的命名空间。 */
    private static final Set<String> GAMEPLAY_NAMESPACES = Set.of(SparkDLC.MOD_ID, "wathe", "trainmurdermystery",
            "noellesroles", "starrailexpress", "wathextras", "watheextraitems", "watheextended");
    private static final List<Predicate<Entity>> GAMEPLAY_ENTITIES = new ArrayList<>();
    /** Longest ornament-on-ornament chain followed to the block behind it. / 追到背后方块时跟随的装饰物叠挂层数上限。 */
    private static final int MAX_ORNAMENT_HOPS = 8;

    private MapInteractionLock() {
    }

    public static void register() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                applies(player) && isLockedUse(entity) && !isGameplay(entity) ? ActionResult.FAIL
                        : ActionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                applies(player) && isLockedAttack(entity) ? ActionResult.FAIL : ActionResult.PASS);
    }

    /**
     * Start-up, both sides: entities {@code rule} accepts are part of the game, not of the scenery, and may be used.
     * 启动时，两端：{@code rule} 接受的实体属于玩法而不是布景，可以使用。
     */
    public static void registerGameplayEntity(Predicate<Entity> rule) {
        GAMEPLAY_ENTITIES.add(rule);
    }

    private static boolean isGameplay(Entity entity) {
        for (Predicate<Entity> rule : GAMEPLAY_ENTITIES) {
            if (rule.test(entity)) {
                return true;
            }
        }
        return false;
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
        return locksBlock(player, world, pos, world.getBlockState(pos));
    }

    /** As above for a use already resolved to {@code state} at {@code pos}. / 同上，用于已解析到 {@code pos} 处 {@code state} 的使用。 */
    public static boolean locksBlock(PlayerEntity player, World world, BlockPos pos, BlockState state) {
        return applies(player) && isLockedBlock(world, pos, state);
    }

    /** A storage or loot block, regardless of who asks. / 储物或可取物方块，与询问者无关。 */
    public static boolean isLockedBlock(World world, BlockPos pos, BlockState state) {
        // An ornament hands its use to the block it hangs on; a chain too long to follow is treated as locked.
        // 装饰物把使用交给它所挂的方块；长得无法追完的叠挂按锁住处理。
        for (int hops = 0; state.getBlock() instanceof OrnamentBlock; hops++) {
            if (hops == MAX_ORNAMENT_HOPS) {
                return true;
            }
            pos = pos.offset(state.get(FacingBlock.FACING).getOpposite());
            state = world.getBlockState(pos);
        }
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
