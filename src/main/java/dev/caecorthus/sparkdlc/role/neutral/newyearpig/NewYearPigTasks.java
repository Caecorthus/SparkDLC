package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapContentBlocks;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskGuidance;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPlayerComponent;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPoints;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskRewards;
import dev.caecorthus.sparkdlc.item.BlueBelladonnaItem;
import dev.doctor4t.wathe.Wathe;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent.Task;
import dev.doctor4t.wathe.item.CocktailItem;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Only chooses and uses fixtures. Wathe and map components deal subsequent tasks, tick them and pay them once.
 * 只选点并操作设施。后续发任务、计时和唯一一次结算由 Wathe 和地图组件负责。
 */
public final class NewYearPigTasks {
    /** Same local range as MapTaskPoints.available. / 与场景任务发放范围一致。 */
    private static final int RANGE_BLOCKS = 128;
    /** MapTaskService.tickStove measures from the feet, not the interaction ray. / 取暖距离从脚下算，不看交互射线。 */
    private static final double STOVE_RADIUS_BLOCKS = 4.0D;
    private static final int SEARCH_TICKS = 20;
    private static final int RETRY_TICKS = 10 * 20;

    private final ServerWorld world;
    private final PlayerMoodComponent mood;
    private final MapTaskPlayerComponent scene;
    private final Map<BlockPos, Long> deferred = new HashMap<>();
    private long searchAt;
    private @Nullable BlockPos target;

    /** Fake players cannot sleep, sit or operate a client screen. Filter before dealing, not after a slot is occupied.
     *  假玩家无法睡觉、入座或操作客户端界面，发放前就应筛掉，不能让做不了的任务占满名额。 */
    public static boolean canDo(ServerPlayerEntity player, Task task) {
        return !(player instanceof NewYearPigPlayer) || task == Task.EAT || task == Task.DRINK
                || task == Task.OUTSIDE && Wathe.isSkyVisibleAdjacent(player);
    }

    public static boolean canDo(ServerPlayerEntity player, String scene) {
        return !(player instanceof NewYearPigPlayer) || !scene.startsWith("minigame:");
    }

    NewYearPigTasks(ServerPlayerEntity pig) {
        world = pig.getServerWorld();
        mood = PlayerMoodComponent.KEY.get(pig);
        scene = MapTaskPlayerComponent.KEY.get(pig);
        // Start with a meal the map allows. Fabric's FakePlayer cannot sleep or mount seats.
        // 开局先做地图允许的吃喝任务。Fabric 假玩家不能睡觉或坐下。
        if (mood.tasks.isEmpty()) {
            mood.reset();
            if (MapTaskRewards.nativeEnabled(pig, Task.EAT)) {
                mood.tasks.put(Task.EAT, new PlayerMoodComponent.EatTask());
            }
            if (MapTaskRewards.nativeEnabled(pig, Task.DRINK)) {
                mood.tasks.put(Task.DRINK, new PlayerMoodComponent.DrinkTask());
            }
            mood.sync();
        }
    }

    @Nullable BlockPos nearest(ServerPlayerEntity pig) {
        if (pig.isUsingItem() || resumeMeal(pig) || breathing(pig)) {
            clearTarget();
            return pig.getBlockPos();
        }
        long now = world.getTime();
        if (now >= searchAt) {
            searchAt = now + SEARCH_TICKS;
            deferred.values().removeIf(until -> now >= until);
            target = nearestScene(pig);
            if (mood.tasks.containsKey(Task.EAT) || mood.tasks.containsKey(Task.DRINK)) {
                target = nearerPlate(pig, target);
            }
        }
        return target;
    }

    void unreachable(BlockPos goal) {
        deferred.put(goal.toImmutable(), world.getTime() + RETRY_TICKS);
        clearTarget();
    }

    private void clearTarget() {
        target = null;
        searchAt = 0L;
    }

    private boolean resumeMeal(ServerPlayerEntity pig) {
        PlayerInventory inventory = pig.getInventory();
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (needed(stack)) {
                inventory.selectedSlot = slot;
                pig.interactionManager.interactItem(pig, world, stack, Hand.MAIN_HAND);
                return pig.isUsingItem();
            }
        }
        return false;
    }

    private boolean breathing(ServerPlayerEntity pig) {
        return mood.tasks.containsKey(Task.OUTSIDE) && Wathe.isSkyVisibleAdjacent(pig);
    }

    private String sceneKind() {
        return MapTaskGuidance.targetKind(scene.scene(), scene.progress());
    }

    private @Nullable BlockPos nearestScene(ServerPlayerEntity pig) {
        String kind = sceneKind();
        if (kind.isEmpty()) {
            return null;
        }
        MapTaskPoints.scanLoaded(world, pig.getBlockPos(), 1);
        var points = new ArrayList<>(MapTaskPoints.snapshot(world));
        points.removeIf(point -> deferred.containsKey(point.pos()));
        return MapTaskGuidance.selectTarget(points, pig.getBlockPos(), kind);
    }

    private @Nullable BlockPos nearerPlate(ServerPlayerEntity pig, @Nullable BlockPos best) {
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        if (area == null) {
            return best;
        }
        double nearest = best == null ? RANGE_BLOCKS * RANGE_BLOCKS : pig.squaredDistanceTo(best.toCenterPos());
        int minX = ChunkSectionPos.getSectionCoord(Math.max(area.minX, pig.getX() - RANGE_BLOCKS));
        int maxX = ChunkSectionPos.getSectionCoord(Math.min(area.maxX, pig.getX() + RANGE_BLOCKS));
        int minZ = ChunkSectionPos.getSectionCoord(Math.max(area.minZ, pig.getZ() - RANGE_BLOCKS));
        int maxZ = ChunkSectionPos.getSectionCoord(Math.min(area.maxZ, pig.getZ() + RANGE_BLOCKS));
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(x, z);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity block : chunk.getBlockEntities().values()) {
                    if (!(block instanceof BeveragePlateBlockEntity plate) || deferred.containsKey(plate.getPos())) {
                        continue;
                    }
                    Vec3d center = plate.getPos().toCenterPos();
                    double distance = pig.squaredDistanceTo(center);
                    if (distance < nearest && area.contains(center) && serves(plate)) {
                        nearest = distance;
                        best = plate.getPos();
                    }
                }
            }
        }
        return best;
    }

    private boolean serves(BeveragePlateBlockEntity plate) {
        for (ItemStack stack : plate.getStoredItems()) {
            if (needed(stack)) {
                return true;
            }
        }
        return false;
    }

    private boolean needed(ItemStack stack) {
        if (stack.getItem() instanceof CocktailItem) {
            return mood.tasks.containsKey(Task.DRINK);
        }
        return mood.tasks.containsKey(Task.EAT) && stack.contains(DataComponentTypes.FOOD)
                && !(stack.getItem() instanceof BlueBelladonnaItem);
    }

    boolean work(ServerPlayerEntity pig, BlockPos goal) {
        if (pig.isUsingItem() || breathing(pig)) {
            return true;
        }
        if (!pig.canInteractWithBlockAt(goal, 0.0D) || !world.isChunkLoaded(goal)) {
            return false;
        }
        // The brain keeps the last goal for several ticks after the task has ended.
        // 任务结束后，大脑仍会保留旧目标几刻。
        if (!goal.equals(target)) {
            return true;
        }
        if (scene.scene().equals("harvest_crop") && !(world.getBlockEntity(goal) instanceof BeveragePlateBlockEntity)) {
            if (!pig.getSteppingPos().equals(goal)) {
                return false;
            }
            if (pig.isOnGround()) {
                pig.jump();
            }
            return true;
        }
        VoxelShape shape = world.getBlockState(goal).getOutlineShape(world, goal);
        if (shape.isEmpty()) {
            unreachable(goal);
            return false;
        }
        pig.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES, shape.getBoundingBox().getCenter().add(Vec3d.of(goal)));
        if (!(pig.raycast(pig.getBlockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(goal)) {
            return false;
        }
        if (world.getBlockEntity(goal) instanceof BeveragePlateBlockEntity plate) {
            if (!serves(plate)) {
                clearTarget();
            } else if (!eatOrDrink(pig, hit)) {
                unreachable(goal);
            }
        } else if (scene.scene().equals("light_stove")
                && pig.squaredDistanceTo(goal.toCenterPos()) > STOVE_RADIUS_BLOCKS * STOVE_RADIUS_BLOCKS) {
            return false;
        } else if (!useScene(pig, hit)) {
            unreachable(goal);
        }
        return true;
    }

    private boolean eatOrDrink(ServerPlayerEntity pig, BlockHitResult hit) {
        // Use the real platter: it rolls the stack and transfers any poison. Its onUse returns PASS even on pickup.
        // 走真实餐盘交互，由餐盘抽取物品并传递毒药。即使取到物品，餐盘 onUse 也返回 PASS。
        if (!needed(pig.getMainHandStack()) && selectHand(pig, false)) {
            pig.interactionManager.interactBlock(pig, world, pig.getMainHandStack(), Hand.MAIN_HAND, hit);
        }
        ItemStack held = pig.getMainHandStack();
        if (!needed(held)) {
            return false;
        }
        pig.interactionManager.interactItem(pig, world, held, Hand.MAIN_HAND);
        return pig.isUsingItem();
    }

    private boolean useScene(ServerPlayerEntity pig, BlockHitResult hit) {
        String kind = sceneKind();
        if (kind.equals("pray") || kind.equals("light_stove") && scene.progress() > 0) {
            return true;
        }
        if (kind.isEmpty() || !MapTaskPoints.snapshot(world).contains(new MapTaskPoints.Point(kind, hit.getBlockPos()))
                || !selectHand(pig, kind.equals("transport_end"))) {
            return false;
        }
        pig.interactionManager.interactBlock(pig, world, pig.getMainHandStack(), Hand.MAIN_HAND, hit);
        if (!kind.equals(sceneKind())) {
            clearTarget();
            return true;
        }
        return kind.equals("light_stove");
    }

    private static boolean selectHand(ServerPlayerEntity pig, boolean parcel) {
        PlayerInventory inventory = pig.getInventory();
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (parcel ? stack.isOf(MapContentBlocks.transportPackageItem()) : stack.isEmpty()) {
                inventory.selectedSlot = slot;
                return true;
            }
        }
        return false;
    }
}
