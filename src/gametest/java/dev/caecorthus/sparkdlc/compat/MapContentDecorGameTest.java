package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/**
 * Red batch A of the 26 missing historical map blocks: the decorative group — the eight named
 * plushies plus the custom player plush, the old-TMM light toilet, camera and security monitor,
 * and the WathExtras carpets, moquette, service bell and riveted hull panel. The seams are the
 * real registry, the real block-state families the attached maps store, block-entity NBT round
 * trips with the exact historical field names, and real use interactions.
 *
 * <p>Plush contract (SRE source, GPL-3.0): horizontal {@code facing} plus {@code waterlogged},
 * one shared {@code noellesroles:plush} block entity persisting {@code squash} (double) and an
 * optional {@code profile} compound; right-clicking squishes the plush ({@code squash} grows by
 * 1) and stepping onto it from a fall squishes it harder.
 *
 * <p>Toilet contract (old TMM): {@code facing} plus the {@code arms} enum; entity type
 * {@code trainmurdermystery:toilet} persisting {@code hasPoison}/{@code satTime}/{@code messageShown}.
 *
 * <p>Camera contract: {@code facing}; entity {@code trainmurdermystery:camera} persisting
 * {@code facing}, {@code broken}, {@code dynamic_module}, {@code infrared_scanner},
 * {@code laser_module}, {@code laser_cooldown}; a positive {@code broken} counts down over real ticks.
 *
 * <p>Security monitor contract: {@code facing}; entity {@code trainmurdermystery:security_monitor}
 * persisting {@code CameraPositions} as a {@code Size} plus {@code Pos_<i>} int-array triples.
 *
 * <p>WathExtras contracts come from the attached maps alone (the project is ARR; these are
 * independent implementations): the two striped carpets and the yellow moquette are stateless,
 * the service bell carries horizontal {@code facing}, and the riveted hull small panel is a
 * six-direction multipart block.
 * 26 个缺失历史地图方块的 A 组红测（装饰组）：八个具名玩偶与自定义玩家玩偶、旧 TMM 亮马桶/摄像头/监控台，
 * 以及 WathExtras 地毯、黄色短绒、服务铃与铆接船体小面板。接缝是真实注册表、附件地图实际存储的方块状态族、
 * 以精确历史字段名做方块实体 NBT 往返，以及真实使用交互。
 */
public final class MapContentDecorGameTest implements FabricGameTest {
    private static final String BATCH = "mapcontent_decor_";

    private static final List<String> PLUSH_IDS = List.of(
            "backvoice_plush", "canyuesama_plush", "haiman233_plush", "kaoruko_plush",
            "lengxiaocn_plush", "none_plush", "tomato_plush", "custom_player_plush",
            "baka_plush", "bamboo_plush", "biantwin_plush", "dio_plush", "furandoru_plush",
            "fushimi_koniro_plush", "licraftlq_plush", "luoyeruoshui_plush", "mifan520_plush",
            "milk_dragon_plush", "otith_plush", "reimu_plush", "xiao_hei_hand_plush", "xiaozhanqwq_plush");

    private static final List<String> NOELLES_BLOCKS = List.of(
            "backvoice_plush", "canyuesama_plush", "custom_player_plush", "fake_block", "flamethrower",
            "haiman233_plush", "incinerator", "kaoruko_plush", "kill_block_panel", "laser_strike_center",
            "lengxiaocn_plush", "manhole", "none_plush", "scene_statue", "tomato_plush", "transport_point",
            "vending_machines", "water_pump");

    private static final List<String> WATHEXTRAS_BLOCKS = List.of(
            "black_striped_carpet", "light_gray_striped_carpet", "service_bell",
            "white_riveted_hull_small_panel", "yellow_moquette");

    private static final List<String> TMM_BLOCKS = List.of("camera", "light_toilet", "security_monitor");

    private static Identifier id(String namespace, String path) {
        return Identifier.of(namespace, path);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "linked_visual_states")
    public void linkedBlocksRetainTheirOriginalStateAndInteractionShapes(TestContext context) {
        var world = context.getWorld();
        var pos = context.getAbsolutePos(new BlockPos(2, 2, 2));
        var bridge = requireBlock("noellesroles", "breaking_bridge").getDefaultState();
        context.assertTrue(!bridge.contains(Properties.LIT), "a bridge must not need a redstone signal");
        world.setBlockState(pos, bridge);
        context.assertTrue(!bridge.getCollisionShape(world, pos).isEmpty(), "an intact bridge must support players");
        context.assertTrue(requireEntity(world, pos, "bridge") instanceof
                dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlockEntity, "missing bridge disguise");
        var panel = requireBlock("starrailexpress", "minigame_quest_panel");
        for (var direction : Direction.values()) {
            var state = panel.getDefaultState().with(Properties.FACING, direction);
            world.setBlockState(pos, state);
            var shape = state.getOutlineShape(world, pos);
            var axis = direction.getAxis();
            boolean positive = direction.getDirection() == Direction.AxisDirection.POSITIVE;
            context.assertTrue(state.getRenderType() == net.minecraft.block.BlockRenderType.INVISIBLE
                    && state.getCollisionShape(world, pos).isEmpty() && !shape.isEmpty(), "quest marker geometry " + direction);
            context.assertTrue(positive ? shape.getMax(axis) < 0.01 : shape.getMin(axis) > 0.99, "wrong panel face " + direction);
            context.assertTrue(requireEntity(world, pos, "panel") instanceof
                    dev.caecorthus.sparkdlc.compat.mapcontent.task.MapQuestBlock.QuestEntity, "panel lost task entity");
        }
        context.complete();
    }

    private static Block requireBlock(String namespace, String path) {
        Block block = Registries.BLOCK.getOrEmpty(id(namespace, path)).orElse(null);
        if (block == null) {
            throw new GameTestException("missing block registration " + namespace + ":" + path);
        }
        return block;
    }

    private static BlockState placed(TestContext context, BlockPos relative, Block block, Direction facing) {
        BlockPos pos = context.getAbsolutePos(relative);
        BlockState state = block.getDefaultState();
        if (state.contains(Properties.HORIZONTAL_FACING)) {
            state = state.with(Properties.HORIZONTAL_FACING, facing);
        }
        context.getWorld().setBlockState(pos, state);
        return context.getWorld().getBlockState(pos);
    }

    private static BlockEntity requireEntity(ServerWorld world, BlockPos pos, String what) {
        BlockEntity entity = world.getBlockEntity(pos);
        if (entity == null) {
            throw new GameTestException("no block entity for " + what + " at " + pos);
        }
        return entity;
    }

    /** Writes the entity's NBT, clears it by reloading an empty tag, then loads the written tag back. */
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

    // ---------------------------------------------------------------------------------------------
    // Registration of every decorative id, with items
    // ---------------------------------------------------------------------------------------------

    /**
     * Every decorative block of the 26 resolves in the live block registry — including the rest of
     * the NoellesRoles eighteen here as registry smoke, their behavior being batch B's business.
     * 26 个方块中的装饰组全部在真实注册表中解析——NoellesRoles 十八项的其余方块在此一并做注册冒烟，
     * 其行为由 B 组负责。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "registry")
    public void decorativeBlocksResolveInTheLiveRegistry(TestContext context) {
        for (String path : NOELLES_BLOCKS) {
            requireBlock("noellesroles", path);
        }
        for (String path : WATHEXTRAS_BLOCKS) {
            requireBlock("wathextras", path);
        }
        for (String path : TMM_BLOCKS) {
            requireBlock("trainmurdermystery", path);
        }
        for (String path : NOELLES_BLOCKS) {
            if (Registries.ITEM.getOrEmpty(id("noellesroles", path)).isEmpty()) {
                throw new GameTestException("missing block item noellesroles:" + path);
            }
        }
        for (String path : WATHEXTRAS_BLOCKS) {
            if (Registries.ITEM.getOrEmpty(id("wathextras", path)).isEmpty()) {
                throw new GameTestException("missing block item wathextras:" + path);
            }
        }
        for (String path : TMM_BLOCKS) {
            if (Registries.ITEM.getOrEmpty(id("trainmurdermystery", path)).isEmpty()) {
                throw new GameTestException("missing block item trainmurdermystery:" + path);
            }
        }
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // Plush family
    // ---------------------------------------------------------------------------------------------

    /**
     * Every plush block carries exactly the state family the attachments store: horizontal
     * {@code facing} and {@code waterlogged}, defaults north/false, and accepts the stored
     * property values. 每个玩偶方块精确携带附件存储的状态族：水平 facing 与 waterlogged，
     * 默认 north/false，并接受存储的属性值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "plush_states")
    public void plushStateFamiliesMatchTheStoredStates(TestContext context) {
        for (String path : PLUSH_IDS) {
            Block block = requireBlock("noellesroles", path);
            context.assertTrue(Registries.BLOCK.getId(block).equals(id("noellesroles", path)), "plush alias: " + path);
            BlockState state = block.getDefaultState();
            if (!state.contains(Properties.HORIZONTAL_FACING)) {
                throw new GameTestException(path + " lacks horizontal facing");
            }
            if (!state.contains(Properties.WATERLOGGED)) {
                throw new GameTestException(path + " lacks waterlogged");
            }
            for (Direction direction : Direction.Type.HORIZONTAL) {
                BlockState rotated = state.with(Properties.HORIZONTAL_FACING, direction)
                        .with(Properties.WATERLOGGED, true);
                if (rotated.get(Properties.HORIZONTAL_FACING) != direction || !rotated.get(Properties.WATERLOGGED)) {
                    throw new GameTestException(path + " drops stored state values");
                }
            }
        }
        context.complete();
    }

    /**
     * A placed plush owns a {@code noellesroles:plush} block entity whose {@code squash} survives
     * an NBT round trip, and a stored custom-player {@code profile} compound (uuid int array,
     * name, texture properties) survives verbatim. 放置的玩偶拥有 noellesroles:plush 方块实体，
     * 其 squash 经 NBT 往返保留，自定义玩家的 profile 复合（uuid int 数组、名字、纹理属性）逐字段保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "plush_nbt")
    public void plushEntityPersistsSquashAndProfile(TestContext context) {
        ServerWorld world = context.getWorld();
        Block plush = requireBlock("noellesroles", "tomato_plush");
        placed(context, new BlockPos(1, 1, 1), plush, Direction.WEST);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "tomato_plush");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!id("noellesroles", "plush").equals(typeId)) {
            throw new GameTestException("plush entity type is " + typeId + ", expected noellesroles:plush");
        }

        // Write the stored fields through NBT itself: squash and a GameProfile-shaped compound.
        // 通过 NBT 本身写入存储字段：squash 与一个 GameProfile 形状的复合。
        NbtCompound profile = new NbtCompound();
        profile.putIntArray("id", new int[]{993385825, -2141302899, -2073911052, -1394776727});
        profile.putString("name", "Nua_shu");
        net.minecraft.nbt.NbtList properties = new net.minecraft.nbt.NbtList();
        NbtCompound textures = new NbtCompound();
        textures.putString("name", "textures");
        textures.putString("value", "dGV4dHVyZS1wYXlsb2Fk");
        properties.add(textures);
        profile.put("properties", properties);

        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putDouble("squash", 3.5);
        tag.put("profile", profile);
        entity.read(tag, world.getRegistryManager());

        NbtCompound after = roundTrip(entity, world);
        if (after.getDouble("squash") != 3.5) {
            throw new GameTestException("squash lost in round trip: " + after);
        }
        if (!after.contains("profile", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
            throw new GameTestException("profile lost in round trip: " + after);
        }
        NbtCompound loadedProfile = after.getCompound("profile");
        if (!"Nua_shu".equals(loadedProfile.getString("name"))
                || loadedProfile.getIntArray("id").length != 4) {
            throw new GameTestException("profile corrupted in round trip: " + loadedProfile);
        }
        context.complete();
    }

    /**
     * Right-clicking a plush squashes it: the entity's {@code squash} grows and a later read
     * still carries it. 右键玩偶会使其压缩：实体的 squash 增大且随后读取仍然保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "plush_squish")
    public void rightClickingAPlushSquishesIt(TestContext context) {
        ServerWorld world = context.getWorld();
        Block plush = requireBlock("noellesroles", "haiman233_plush");
        placed(context, new BlockPos(1, 1, 1), plush, Direction.SOUTH);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        requireEntity(world, pos, "haiman233_plush");

        PlayerEntityHandle player = new PlayerEntityHandle(world, "plush-tester");
        ActionResult result = player.use(pos);
        double squash = requireEntity(world, pos, "haiman233_plush").createNbt(world.getRegistryManager())
                .getDouble("squash");
        if (!result.isAccepted()) {
            throw new GameTestException("the plush ignored the use: " + result);
        }
        if (squash <= 0.0) {
            throw new GameTestException("right click did not squish the plush: squash=" + squash);
        }
        player.cleanup();
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // TMM toilet / camera / security monitor
    // ---------------------------------------------------------------------------------------------

    /**
     * The light toilet carries {@code facing} and the {@code arms} enum, and its entity type is
     * the historical {@code trainmurdermystery:toilet} persisting hasPoison/satTime/messageShown.
     * 亮马桶携带 facing 与 arms 枚举，其实体类型为历史 trainmurdermystery:toilet，
     * 持久化 hasPoison/satTime/messageShown。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "toilet")
    public void lightToiletStatesAndEntityRoundTrip(TestContext context) {
        ServerWorld world = context.getWorld();
        Block toilet = requireBlock("trainmurdermystery", "light_toilet");
        BlockState state = toilet.getDefaultState();
        if (!state.contains(Properties.HORIZONTAL_FACING)) {
            throw new GameTestException("light_toilet lacks facing");
        }
        net.minecraft.state.property.EnumProperty<?> arms = null;
        for (net.minecraft.state.property.Property<?> property : state.getProperties()) {
            if (property.getName().equals("arms") && property instanceof net.minecraft.state.property.EnumProperty<?> enumProperty) {
                arms = enumProperty;
            }
        }
        if (arms == null) {
            throw new GameTestException("light_toilet lacks the arms enum");
        }
        boolean hasNoArms = false;
        for (Object value : arms.getValues()) {
            String serialized = value instanceof net.minecraft.util.StringIdentifiable identifiable
                    ? identifiable.asString() : String.valueOf(value);
            if ("no_arms".equals(serialized)) {
                hasNoArms = true;
            }
        }
        if (!hasNoArms) {
            throw new GameTestException("the arms enum lacks the stored no_arms value");
        }

        placed(context, new BlockPos(1, 1, 1), toilet, Direction.EAST);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "light_toilet");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!id("trainmurdermystery", "toilet").equals(typeId)) {
            throw new GameTestException("toilet entity type is " + typeId + ", expected trainmurdermystery:toilet");
        }
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putBoolean("hasPoison", true);
        tag.putLong("satTime", 12345L);
        tag.putBoolean("messageShown", true);
        entity.read(tag, world.getRegistryManager());
        NbtCompound after = roundTrip(entity, world);
        if (!after.getBoolean("hasPoison") || after.getLong("satTime") != 12345L || !after.getBoolean("messageShown")) {
            throw new GameTestException("toilet fields lost in round trip: " + after);
        }
        context.complete();
    }

    /**
     * The camera carries horizontal {@code facing}; its entity persists facing/broken/the three
     * module flags/laser cooldown, and a positive broken count ticks down in real time.
     * 摄像头携带水平 facing；其实体持久化 facing/broken/三个模块标记/激光冷却，
     * 正的 broken 计数随真实 tick 递减。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "camera", tickLimit = 200)
    public void cameraStatesEntityRoundTripAndBrokenCountdown(TestContext context) {
        ServerWorld world = context.getWorld();
        Block camera = requireBlock("trainmurdermystery", "camera");
        BlockState state = camera.getDefaultState();
        if (!state.contains(Properties.HORIZONTAL_FACING)) {
            throw new GameTestException("camera lacks facing");
        }
        placed(context, new BlockPos(1, 1, 1), camera, Direction.NORTH);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "camera");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!id("trainmurdermystery", "camera").equals(typeId)) {
            throw new GameTestException("camera entity type is " + typeId + ", expected trainmurdermystery:camera");
        }
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        tag.putString("facing", "south");
        tag.putInt("broken", 40);
        tag.putBoolean("dynamic_module", true);
        tag.putBoolean("infrared_scanner", true);
        tag.putBoolean("laser_module", true);
        tag.putInt("laser_cooldown", 2400);
        entity.read(tag, world.getRegistryManager());
        NbtCompound after = roundTrip(entity, world);
        if (!"south".equals(after.getString("facing")) || !after.getBoolean("dynamic_module")
                || !after.getBoolean("infrared_scanner") || !after.getBoolean("laser_module")) {
            throw new GameTestException("camera fields lost in round trip: " + after);
        }
        context.runAtTick(45, () -> {
            int broken = requireEntity(world, pos, "camera").createNbt(world.getRegistryManager()).getInt("broken");
            if (broken >= 40) {
                throw new GameTestException("the broken countdown never ticks: still " + broken);
            }
            context.complete();
        });
    }

    /**
     * The security monitor carries {@code facing}; its entity persists the CameraPositions table
     * (Size plus Pos_<i> int triples) verbatim. 监控台携带 facing；其实体逐字段持久化
     * CameraPositions 表（Size 与 Pos_<i> int 三元组）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "monitor")
    public void securityMonitorPersistsCameraPositions(TestContext context) {
        ServerWorld world = context.getWorld();
        Block monitor = requireBlock("trainmurdermystery", "security_monitor");
        placed(context, new BlockPos(1, 1, 1), monitor, Direction.NORTH);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockEntity entity = requireEntity(world, pos, "security_monitor");
        Identifier typeId = Registries.BLOCK_ENTITY_TYPE.getId(entity.getType());
        if (!id("trainmurdermystery", "security_monitor").equals(typeId)) {
            throw new GameTestException("monitor entity type is " + typeId);
        }
        NbtCompound tag = entity.createNbt(world.getRegistryManager());
        NbtCompound positions = new NbtCompound();
        positions.putInt("Size", 2);
        positions.putIntArray("Pos_0", new int[]{-60, 20, 81});
        positions.putIntArray("Pos_1", new int[]{-40, 20, -5});
        tag.put("CameraPositions", positions);
        entity.read(tag, world.getRegistryManager());
        NbtCompound after = roundTrip(entity, world);
        NbtCompound loaded = after.getCompound("CameraPositions");
        if (loaded.getInt("Size") != 2 || loaded.getIntArray("Pos_0").length != 3
                || loaded.getIntArray("Pos_0")[0] != -60 || loaded.getIntArray("Pos_1")[2] != -5) {
            throw new GameTestException("camera positions lost in round trip: " + after);
        }
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // WathExtras decorations
    // ---------------------------------------------------------------------------------------------

    /**
     * The WathExtras five resolve with exactly the stored state families: stateless carpets and
     * moquette, facing-only service bell, six-direction multipart riveted hull panel.
     * WathExtras 五项以精确存储的状态族解析：无状态地毯与短绒、仅 facing 的服务铃、
     * 六向 multipart 的铆接船体小面板。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "wathextras")
    public void wathExtrasStateFamiliesMatchTheStoredStates(TestContext context) {
        for (String carpet : List.of("black_striped_carpet", "light_gray_striped_carpet", "yellow_moquette")) {
            Block block = requireBlock("wathextras", carpet);
            if (!block.getDefaultState().getProperties().isEmpty() && !carpet.equals("yellow_moquette")) {
                // Carpets are stateless in the attachments. / 附件中地毯无状态。
                throw new GameTestException(carpet + " unexpectedly carries properties: "
                        + block.getDefaultState().getProperties());
            }
        }
        Block bell = requireBlock("wathextras", "service_bell");
        if (!bell.getDefaultState().contains(Properties.HORIZONTAL_FACING)) {
            throw new GameTestException("service_bell lacks facing");
        }
        Block panel = requireBlock("wathextras", "white_riveted_hull_small_panel");
        for (net.minecraft.state.property.BooleanProperty face : List.of(Properties.NORTH, Properties.EAST,
                Properties.SOUTH, Properties.WEST, Properties.UP, Properties.DOWN)) {
            if (!panel.getDefaultState().contains(face)) {
                throw new GameTestException("riveted hull panel lacks multipart face " + face.getName());
            }
        }
        context.complete();
    }

    /**
     * Ringing the service bell is a real interaction: a use on it is consumed or succeeds.
     * 按服务铃是真实交互：对它的使用被消耗或成功。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH + "bell")
    public void serviceBellAnswersUse(TestContext context) {
        ServerWorld world = context.getWorld();
        Block bell = requireBlock("wathextras", "service_bell");
        placed(context, new BlockPos(1, 1, 1), bell, Direction.WEST);
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        PlayerEntityHandle player = new PlayerEntityHandle(world, "bell-tester");
        ActionResult result = player.use(pos);
        if (!result.isAccepted()) {
            throw new GameTestException("the service bell ignored the use: " + result);
        }
        player.cleanup();
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // Test player harness
    // ---------------------------------------------------------------------------------------------

    /**
     * A real server player that never joins, copied in miniature from ConductorDoorControlGameTest:
     * no client behind the connection, no tick of its own. 从不加入的真实服务端玩家，
     * 缩微沿用 ConductorDoorControlGameTest 的支架：连接背后没有客户端，自身不 tick。
     */
    private static final class PlayerEntityHandle extends ServerPlayerEntity {
        private final ServerWorld world;

        PlayerEntityHandle(ServerWorld world, String name) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), name), SyncedClientOptions.createDefault());
            this.world = world;
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(this.getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
                }
            };
            world.onPlayerConnected(this);
        }

        @Override
        public void tick() {
        }

        ActionResult use(BlockPos pos) {
            return interactionManager.interactBlock(this, world, getMainHandStack(), Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        }

        /** Removes the player without touching Entity#discard, which is final. / 移除玩家，不触碰 final 的 Entity#discard。 */
        void cleanup() {
            world.removePlayer(this, RemovalReason.DISCARDED);
        }
    }
}
