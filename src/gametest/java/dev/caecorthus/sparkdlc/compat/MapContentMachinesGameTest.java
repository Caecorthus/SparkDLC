package dev.caecorthus.sparkdlc.compat;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Red batch B of the 26 missing historical map blocks: the NoellesRoles scene machines. Every
 * expectation below is extracted from the attached sparkmaps' binary palettes and block-entity
 * payloads, not guessed: fake_block is the breaking-bridge render variant (slab type +
 * waterlogged + broken/lit/powered, entity type {@code noellesroles:breaking_bridge} with
 * now_time/breaking_time/restoring_time/breaking_stage/BlockState), the flamethrower carries
 * facing+powered, manhole/laser_strike_center/scene_statue are stateless, the water pump stores
 * only half with Clicks/CooldownTicks, the transport point stores only end, vending machines are
 * facing+half with the shop list, the laser center persists its six configuration keys, and the
 * kill panel is the six-direction waterloggable multipart.
 * 26 个缺失历史地图方块的 B 组红测：NoellesRoles 场景机关。以下每条预期均提取自附件 sparkmap 的二进制
 * palette 与方块实体载荷，而非猜测。
 */
public final class MapContentMachinesGameTest implements FabricGameTest {
    private static final String BATCH = "mapcontent_machines_";

    private static Block requireBlock(String namespace, String path) {
        Block block = Registries.BLOCK.getOrEmpty(Identifier.of(namespace, path)).orElse(null);
        if (block == null) {
            throw new GameTestException("missing block registration " + namespace + ":" + path);
        }
        return block;
    }

    private static BlockState placed(TestContext context, BlockPos relative, Block block) {
        BlockPos pos = context.getAbsolutePos(relative);
        context.getWorld().setBlockState(pos, block.getDefaultState());
        return context.getWorld().getBlockState(pos);
    }

    private static BlockEntity requireEntity(ServerWorld world, BlockPos pos, String what) {
        BlockEntity entity = world.getBlockEntity(pos);
        if (entity == null) {
            throw new GameTestException("no block entity for " + what + " at " + pos);
        }
        return entity;
    }

    private static NbtCompound roundTrip(BlockEntity entity, ServerWorld world) {
        NbtCompound written = entity.createNbt(world.getRegistryManager());
        written.remove("x");
        written.remove("y");
        written.remove("z");
        written.remove("id");
        NbtCompound empty = new NbtCompound();
        empty.putInt("x", entity.getPos().getX());
        empty.putInt("y", entity.getPos().getY());
        empty.putInt("z", entity.getPos().getZ());
        entity.read(empty, world.getRegistryManager());
        NbtCompound restore = written.copy();
        restore.putInt("x", entity.getPos().getX());
        restore.putInt("y", entity.getPos().getY());
        restore.putInt("z", entity.getPos().getZ());
        entity.read(restore, world.getRegistryManager());
        return entity.createNbt(world.getRegistryManager());
    }

    /**
     * The stored state families of the scene machines, exactly as the attachments palettize
     * them. 场景机关的存储状态族，与附件 palette 精确一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "states")
    public void machineStateFamiliesMatchTheStoredStates(TestContext context) {
        Block fake = requireBlock("noellesroles", "fake_block");
        BlockState fakeState = fake.getDefaultState();
        for (String property : List.of("broken", "lit", "powered", "type", "waterlogged")) {
            boolean found = false;
            for (net.minecraft.state.property.Property<?> candidate : fakeState.getProperties()) {
                if (candidate.getName().equals(property)) {
                    found = true;
                }
            }
            if (!found) {
                throw new GameTestException("fake_block lacks the stored property " + property
                        + " (has " + fakeState.getProperties() + ")");
            }
        }
        BlockState slabbed = fakeState.with(Properties.SLAB_TYPE, SlabType.DOUBLE)
                .with(Properties.WATERLOGGED, true);
        if (slabbed.get(Properties.SLAB_TYPE) != SlabType.DOUBLE || !slabbed.get(Properties.WATERLOGGED)) {
            throw new GameTestException("fake_block drops the stored slab/waterlogged values");
        }

        Block flamethrower = requireBlock("noellesroles", "flamethrower");
        BlockState flameState = flamethrower.getDefaultState();
        if (!flameState.contains(Properties.HORIZONTAL_FACING) || !flameState.contains(Properties.POWERED)) {
            throw new GameTestException("flamethrower lacks facing+powered: " + flameState.getProperties());
        }

        for (String stateless : List.of("manhole", "laser_strike_center", "scene_statue")) {
            Block block = requireBlock("noellesroles", stateless);
            if (!block.getDefaultState().getProperties().isEmpty()) {
                throw new GameTestException(stateless + " should be stateless but carries "
                        + block.getDefaultState().getProperties());
            }
        }

        Block transport = requireBlock("noellesroles", "transport_point");
        if (transport.getDefaultState().getProperties().size() != 1) {
            throw new GameTestException("transport_point should carry exactly end: "
                    + transport.getDefaultState().getProperties());
        }

        Block pump = requireBlock("noellesroles", "water_pump");
        BlockState pumpState = pump.getDefaultState();
        if (!pumpState.contains(Properties.DOUBLE_BLOCK_HALF) || pumpState.getProperties().size() != 1) {
            throw new GameTestException("water_pump should carry exactly half: " + pumpState.getProperties());
        }

        Block vending = requireBlock("noellesroles", "vending_machines");
        BlockState vendingState = vending.getDefaultState();
        if (!vendingState.contains(Properties.HORIZONTAL_FACING)
                || !vendingState.contains(Properties.DOUBLE_BLOCK_HALF)) {
            throw new GameTestException("vending_machines lacks facing+half: " + vendingState.getProperties());
        }

        Block panel = requireBlock("noellesroles", "kill_block_panel");
        for (net.minecraft.state.property.BooleanProperty face : List.of(Properties.NORTH, Properties.EAST,
                Properties.SOUTH, Properties.WEST, Properties.UP, Properties.DOWN)) {
            if (!panel.getDefaultState().contains(face)) {
                throw new GameTestException("kill_block_panel lacks multipart face " + face.getName());
            }
        }
        if (!panel.getDefaultState().contains(Properties.WATERLOGGED)) {
            throw new GameTestException("kill_block_panel lacks waterlogged");
        }
        context.complete();
    }

    /**
     * The fake block's entity rides the historical {@code noellesroles:breaking_bridge} type and
     * keeps its five timing fields plus the disguise BlockState compound across a round trip.
     * 假方块实体使用历史 noellesroles:breaking_bridge 类型，五个计时字段与伪装 BlockState 复合经往返保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "fake_block")
    public void fakeBlockEntityRoundTrip(TestContext context) {
        ServerWorld world = context.getWorld();
        Block fake = requireBlock("noellesroles", "fake_block");
        placed(context, new BlockPos(1, 1, 1), fake);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "fake_block");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!Identifier.of("noellesroles", "breaking_bridge").equals(typeId)) {
            throw new GameTestException("fake block entity type is " + typeId
                    + ", expected noellesroles:breaking_bridge");
        }
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putInt("now_time", 3);
        tag.putInt("breaking_time", 12);
        tag.putInt("restoring_time", 90);
        tag.putInt("breaking_stage", 4);
        NbtCompound disguise = new NbtCompound();
        disguise.putString("Name", "minecraft:oak_planks");
        tag.put("BlockState", disguise);
        entity.read(tag, world.getRegistryManager());
        NbtCompound after = roundTrip(entity, world);
        if (after.getInt("now_time") != 3 || after.getInt("breaking_time") != 12
                || after.getInt("restoring_time") != 90 || after.getInt("breaking_stage") != 4
                || !"minecraft:oak_planks".equals(after.getCompound("BlockState").getString("Name"))) {
            throw new GameTestException("fake block fields lost in round trip: " + after);
        }
        context.complete();
    }

    /**
     * A stepped-on lit fake block breaks open and later comes back: the broken flag must flip on
     * within the breaking time and clear again within the restoring time.
     * 被踩踏的点亮假方块会断裂并稍后恢复：broken 标记须在断裂时间内置位，并在恢复时间内复位。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "fake_breaking", tickLimit = 300)
    public void fakeBlockBreaksAndRestores(TestContext context) {
        ServerWorld world = context.getWorld();
        Block fake = requireBlock("noellesroles", "fake_block");
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        world.setBlockState(pos, fake.getDefaultState()
                .with(Properties.SLAB_TYPE, SlabType.DOUBLE)
                .with(Properties.LIT, true));
        // Jump-start the countdown exactly like a footstep does through the entity.
        // 像脚步一样经实体启动倒计时。
        BlockEntity entity = requireEntity(world, pos, "fake_block");
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putInt("now_time", 0);
        tag.putInt("breaking_time", 10);
        tag.putInt("restoring_time", 40);
        entity.read(tag, world.getRegistryManager());

        context.runAtTick(15, () -> {
            if (!world.getBlockState(pos).getOrEmpty(net.minecraft.state.property.BooleanProperty.of("broken")).orElse(false)) {
                // fall through to the stateless check below / 走下方状态检查
            }
            boolean broken = false;
            for (net.minecraft.state.property.Property<?> property : world.getBlockState(pos).getProperties()) {
                if (property.getName().equals("broken")) {
                    Object value = world.getBlockState(pos).get((net.minecraft.state.property.Property) property);
                    broken = Boolean.TRUE.equals(value);
                }
            }
            if (!broken) {
                throw new GameTestException("the fake block never broke after the countdown");
            }
        });
        context.runAtTick(70, () -> {
            boolean broken = false;
            for (net.minecraft.state.property.Property<?> property : world.getBlockState(pos).getProperties()) {
                if (property.getName().equals("broken")) {
                    Object value = world.getBlockState(pos).get((net.minecraft.state.property.Property) property);
                    broken = Boolean.TRUE.equals(value);
                }
            }
            if (broken) {
                throw new GameTestException("the fake block never restored itself");
            }
            context.complete();
        });
    }

    /**
     * The laser center persists its six configuration keys verbatim, list of linked positions
     * included. 激光轰击中心逐字段持久化其六个配置键，含链接坐标列表。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "laser")
    public void laserStrikeCenterRoundTrip(TestContext context) {
        ServerWorld world = context.getWorld();
        Block laser = requireBlock("noellesroles", "laser_strike_center");
        placed(context, new BlockPos(1, 1, 1), laser);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "laser_strike_center");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!Identifier.of("noellesroles", "laser_strike_center").equals(typeId)) {
            throw new GameTestException("laser entity type is " + typeId);
        }
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putInt("IntervalSeconds", 80);
        tag.putInt("Radius", 6);
        tag.putInt("StrikeCount", 5);
        tag.putBoolean("BreakBlocks", true);
        tag.putInt("Sequence", 2);
        NbtList linked = new NbtList();
        NbtCompound entry = new NbtCompound();
        entry.putInt("X", 10);
        entry.putInt("Y", 20);
        entry.putInt("Z", 30);
        linked.add(entry);
        tag.put("Linked", linked);
        entity.read(tag, world.getRegistryManager());
        NbtCompound after = roundTrip(entity, world);
        if (after.getInt("IntervalSeconds") != 80 || after.getInt("Radius") != 6
                || after.getInt("StrikeCount") != 5 || !after.getBoolean("BreakBlocks")
                || after.getInt("Sequence") != 2
                || after.getList("Linked", NbtElement.COMPOUND_TYPE).size() != 1) {
            throw new GameTestException("laser config lost in round trip: " + after);
        }
        context.complete();
    }

    /**
     * The water pump persists Clicks/CooldownTicks, and the vending machine's shop list with its
     * price/currency/weight/item entries round-trips verbatim. 压水井持久化 Clicks/CooldownTicks，
     * 售货机的 shop 列表（price/currency/weight/item）逐字段往返。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "pump_vending")
    public void pumpAndVendingRoundTrips(TestContext context) {
        ServerWorld world = context.getWorld();
        Block pump = requireBlock("noellesroles", "water_pump");
        world.setBlockState(context.getAbsolutePos(new BlockPos(1, 1, 1)), pump.getDefaultState());
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity pumpEntity = requireEntity(world, pos, "water_pump");
        Identifier pumpType = Registries.BLOCK_ENTITY_TYPE.getId(pumpEntity.getType());
        if (!Identifier.of("noellesroles", "water_pump").equals(pumpType)) {
            throw new GameTestException("pump entity type is " + pumpType);
        }
        NbtCompound pumpTag = pumpEntity.createNbt(world.getRegistryManager());
        pumpTag.putInt("Clicks", 3);
        pumpTag.putInt("CooldownTicks", 77);
        pumpEntity.read(pumpTag, world.getRegistryManager());
        NbtCompound pumpAfter = roundTrip(pumpEntity, world);
        if (pumpAfter.getInt("Clicks") != 3 || pumpAfter.getInt("CooldownTicks") != 77) {
            throw new GameTestException("pump fields lost: " + pumpAfter);
        }

        Block vending = requireBlock("noellesroles", "vending_machines");
        world.setBlockState(context.getAbsolutePos(new BlockPos(3, 1, 1)), vending.getDefaultState());
        BlockPos vendingPos = context.getAbsolutePos(new BlockPos(3, 1, 1));
        BlockEntity vendingEntity = requireEntity(world, vendingPos, "vending_machines");
        Identifier vendingType = Registries.BLOCK_ENTITY_TYPE.getId(vendingEntity.getType());
        if (!Identifier.of("noellesroles", "vending_machines").equals(vendingType)) {
            throw new GameTestException("vending entity type is " + vendingType);
        }
        NbtCompound vendingTag = vendingEntity.createNbt(world.getRegistryManager());
        NbtList shop = new NbtList();
        NbtCompound entry = new NbtCompound();
        entry.putInt("price", 125);
        entry.putString("currency", "money");
        entry.putInt("weight", 1);
        NbtCompound item = new NbtCompound();
        item.putString("id", "minecraft:apple");
        item.putInt("count", 1);
        entry.put("item", item);
        shop.add(entry);
        vendingTag.put("shop", shop);
        vendingEntity.read(vendingTag, world.getRegistryManager());
        NbtCompound vendingAfter = roundTrip(vendingEntity, world);
        NbtList loadedShop = vendingAfter.getList("shop", NbtElement.COMPOUND_TYPE);
        if (loadedShop.size() != 1) {
            throw new GameTestException("shop list lost: " + vendingAfter);
        }
        NbtCompound loadedEntry = loadedShop.getCompound(0);
        if (loadedEntry.getInt("price") != 125 || !"money".equals(loadedEntry.getString("currency"))
                || loadedEntry.getInt("weight") != 1
                || !"minecraft:apple".equals(loadedEntry.getCompound("item").getString("id"))) {
            throw new GameTestException("shop entry corrupted: " + loadedEntry);
        }
        context.complete();
    }

    /**
     * The simple scene machines own a block entity of their own historical id even though it
     * stores nothing but the envelope — the attachments carry those entities, so they must load.
     * 简单场景机关拥有以自身历史 ID 命名的方块实体，即便它只存信封——附件携带这些实体，必须能加载。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "payload_entities")
    public void simpleSceneEntitiesExist(TestContext context) {
        ServerWorld world = context.getWorld();
        int x = 1;
        for (String path : List.of("flamethrower", "incinerator", "manhole")) {
            Block block = requireBlock("noellesroles", path);
            world.setBlockState(context.getAbsolutePos(new BlockPos(x, 1, 1)), block.getDefaultState());
            BlockPos pos = context.getAbsolutePos(new BlockPos(x, 1, 1));
            BlockEntity entity = requireEntity(world, pos, path);
            Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
            if (!Identifier.of("noellesroles", path).equals(typeId)) {
                throw new GameTestException(path + " entity type is " + typeId);
            }
            x += 2;
        }
        context.complete();
    }
}
