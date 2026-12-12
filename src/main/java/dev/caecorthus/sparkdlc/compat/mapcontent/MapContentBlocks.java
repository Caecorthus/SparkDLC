/*
 * Registration hub of the 26 missing historical map blocks, in the spirit of
 * dev.caecorthus.sparkdlc.compat.SreMapBlocks: every block, item and block entity is registered
 * once under its exact historical id, and an id the original mod itself provides (when installed)
 * is left untouched. No canonical sparkdlc layer exists — registry resolution is the bridge.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The 26 missing blocks of the attached maps: eighteen NoellesRoles scene blocks, five
 * WathExtras decorations (independent implementations — the project is all-rights-reserved, so
 * nothing of it is copied) and the three old-TMM fixtures camera/light_toilet/security_monitor.
 * Each registers under its exact historical id; SRE-sourced behavior ports keep the GPL-3.0
 * provenance headers of their originals, and the WathExtras five are written from the observed
 * map data alone.
 * <p>
 * 附件地图缺失的 26 个方块：十八个 NoellesRoles 场景方块、五个 WathExtras 装饰（独立实现——该项目保留所有
 * 权利，未拷贝其任何内容）与三个旧 TMM 设施 camera/light_toilet/security_monitor。全部按精确历史 ID 注册；
 * SRE 来源的行为移植保留原作 GPL-3.0 出处头，WathExtras 五项仅依据观察到的地图数据撰写。
 */
public final class MapContentBlocks {
    private MapContentBlocks() {
    }

    // -----------------------------------------------------------------------------------------------------------
    // Death reasons of the lethal machines, under sparkdlc because Wathe's reason table is closed.
    // 致命机关的死因，因 Wathe 死因表封闭而置于 sparkdlc 命名空间。
    // -----------------------------------------------------------------------------------------------------------

    public static final Identifier DEATH_FLAMETHROWER = Identifier.of("sparkdlc", "flamethrower_burned");
    public static final Identifier DEATH_INCINERATOR = Identifier.of("sparkdlc", "incinerator_pushed");
    public static final Identifier DEATH_LASER = Identifier.of("sparkdlc", "laser_penetrate");
    public static final Identifier DEATH_MANHOLE = Identifier.of("sparkdlc", "manhole_suffocation");
    public static final Identifier DEATH_FELL = Identifier.of("sparkdlc", "fell_out_of_train");

    // -----------------------------------------------------------------------------------------------------------
    // The twenty-six blocks, grouped like the plan. / 26 个方块，按计划分组。
    // -----------------------------------------------------------------------------------------------------------

    private static final List<String> PLUSH_IDS = List.of(
            "backvoice_plush", "canyuesama_plush", "haiman233_plush", "kaoruko_plush",
            "lengxiaocn_plush", "none_plush", "tomato_plush", "custom_player_plush");

    public static final String FLAMETHROWER = "flamethrower";
    public static final String INCINERATOR = "incinerator";
    public static final String MANHOLE = "manhole";
    public static final String LASER_STRIKE_CENTER = "laser_strike_center";
    public static final String FAKE_BLOCK = "fake_block";
    public static final String KILL_BLOCK_PANEL = "kill_block_panel";
    public static final String WATER_PUMP = "water_pump";
    public static final String TRANSPORT_POINT = "transport_point";
    public static final String VENDING_MACHINES = "vending_machines";
    public static final String SCENE_STATUE = "scene_statue";

    private static final List<String> WATHEXTRAS_IDS = List.of(
            "black_striped_carpet", "light_gray_striped_carpet", "service_bell",
            "white_riveted_hull_small_panel", "yellow_moquette");

    private static boolean registered;
    private static final List<Block> CUTOUT = new ArrayList<>();

    // Block entity types, created lazily inside register(). / 方块实体类型，在 register() 内惰性创建。
    private static BlockEntityType<MapPlushBlockEntity> plushType;
    private static BlockEntityType<MapCameraBlockEntity> cameraType;
    private static BlockEntityType<MapSecurityMonitorBlockEntity> securityMonitorType;
    private static BlockEntityType<MapToiletBlockEntity> toiletType;
    private static BlockEntityType<MapLaserStrikeCenterBlockEntity> laserStrikeCenterType;
    private static BlockEntityType<MapVendingMachinesBlockEntity> vendingMachinesType;
    private static BlockEntityType<MapWaterPumpBlockEntity> waterPumpType;
    private static BlockEntityType<MapFakeBlockEntity> fakeBlockType;
    private static final Map<String, BlockEntityType<EmptyPayloadEntity>> payloadTypes = new HashMap<>();

    private static Item transportPackage;

    /**
     * Registers everything once. Frozen wiring: SparkDLC mod init calls this right after the
     * existing content registrations. 一次性注册全部。冻结接线：SparkDLC 模组初始化在既有内容注册之后调用本方法。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        registerWathExtras();
        registerTmm();
        registerNoellesRoles();
        // Entity types must exist before the registries freeze: chunk loading resolves them by
        // id, never through these accessors. 实体类型必须在注册表冻结前存在：区块加载按 ID 解析它们，
        // 从不经过这些访问器。
        ensureTypes();
        MapSeatEntity.register();
        MapCameraViewEntity.register();
        MapSecurityMonitorViewing.register();
    }

    // -----------------------------------------------------------------------------------------------------------
    // WathExtras — independent implementations from observed map data.
    // WathExtras——依据观察到的地图数据独立实现。
    // -----------------------------------------------------------------------------------------------------------

    private static void registerWathExtras() {
        register("wathextras", "black_striped_carpet", new WathExtrasBlocks.DecorCube(
                AbstractBlock.Settings.copy(Blocks.BLACK_WOOL)));
        register("wathextras", "light_gray_striped_carpet", new WathExtrasBlocks.DecorCube(
                AbstractBlock.Settings.copy(Blocks.LIGHT_GRAY_WOOL)));
        register("wathextras", "yellow_moquette", new WathExtrasBlocks.DecorCube(
                AbstractBlock.Settings.copy(Blocks.YELLOW_WOOL)));
        register("wathextras", "service_bell", new WathExtrasBlocks.ServiceBell(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().strength(0.5F, 2.0F)));
        {
            WathExtrasBlocks.RivetedHullSmallPanel panel = new WathExtrasBlocks.RivetedHullSmallPanel(
                    AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().noCollision().strength(1.5F, 6.0F));
            cutoutIfOwned(register("wathextras", "white_riveted_hull_small_panel", panel), panel);
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // Old TMM — camera, light toilet, security monitor. / 旧 TMM——摄像头、亮马桶、监控台。
    // -----------------------------------------------------------------------------------------------------------

    private static void registerTmm() {
        register("trainmurdermystery", "camera", new MapCameraBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().strength(1.5F, 6.0F)));
        register("trainmurdermystery", "light_toilet", new MapToiletBlock(
                AbstractBlock.Settings.copy(Blocks.QUARTZ_BLOCK).nonOpaque().strength(1.5F, 6.0F)));
        register("trainmurdermystery", "security_monitor", new MapSecurityMonitorBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().strength(1.5F, 6.0F)));
    }

    // -----------------------------------------------------------------------------------------------------------
    // NoellesRoles — plush family, scene fixtures and the lethal machines.
    // NoellesRoles——玩偶家族、场景设施与致命机关。
    // -----------------------------------------------------------------------------------------------------------

    private static void registerNoellesRoles() {
        for (String plush : PLUSH_IDS) {
            MapPlushBlock plushBlock = new MapPlushBlock(
                    AbstractBlock.Settings.copy(Blocks.LIGHT_BLUE_WOOL).nonOpaque());
            cutoutIfOwned(register("noellesroles", plush, plushBlock), plushBlock);
        }
        register("noellesroles", SCENE_STATUE, new Block(
                AbstractBlock.Settings.copy(Blocks.CHISELED_QUARTZ_BLOCK)));
        register("noellesroles", TRANSPORT_POINT, new MapTransportPointBlock(
                AbstractBlock.Settings.copy(Blocks.BARREL)));
        register("noellesroles", WATER_PUMP, new MapWaterPumpBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().strength(1.5F, 6.0F)));
        register("noellesroles", VENDING_MACHINES, new MapVendingMachinesBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(1.5F, 6.0F)));
        register("noellesroles", FAKE_BLOCK, new MapFakeBlock(
                AbstractBlock.Settings.copy(Blocks.OAK_PLANKS).nonOpaque()));
        {
            MapKillBlockPanel killPanel = new MapKillBlockPanel(
                    AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().noCollision().strength(1.5F, 6.0F));
            cutoutIfOwned(register("noellesroles", KILL_BLOCK_PANEL, killPanel), killPanel);
        }
        register("noellesroles", MANHOLE, new MapManholeBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().strength(1.5F, 6.0F)));
        register("noellesroles", FLAMETHROWER, new MapFlamethrowerBlock(
                // The furnace template's luminance reads LIT, a property the attachments never
                // store; the powered nozzle glows instead. 熔炉模板的光照读取附件从不存储的 LIT；
                // 改为通电喷嘴发光。
                AbstractBlock.Settings.copy(Blocks.FURNACE).strength(1.5F, 6.0F)
                        .luminance(state -> state.get(net.minecraft.state.property.Properties.POWERED) ? 13 : 0)));
        register("noellesroles", INCINERATOR, new MapIncineratorBlock(
                // Same template trap, and this one has no lit state at all: constant dark.
                // 同样的模板陷阱，而它根本没有发光状态：恒定不发光。
                AbstractBlock.Settings.copy(Blocks.FURNACE).strength(1.5F, 6.0F).luminance(state -> 0)));
        register("noellesroles", LASER_STRIKE_CENTER, new MapLaserStrikeCenterBlock(
                AbstractBlock.Settings.copy(Blocks.BEACON).strength(1.5F, 6.0F)));

        transportPackage = registerItem("noellesroles", "transport_package", new Item(new Item.Settings().maxCount(16)));
    }

    // -----------------------------------------------------------------------------------------------------------
    // Registration plumbing — exact historical ids, original mod always wins.
    // 注册管线——精确历史 ID，原模组始终优先。
    // -----------------------------------------------------------------------------------------------------------

    private static Block register(String namespace, String path, Block block) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.BLOCK.containsId(id)) {
            return Registries.BLOCK.get(id);
        }
        Block registeredBlock = Registry.register(Registries.BLOCK, id, block);
        if (!Registries.ITEM.containsId(id)) {
            Registry.register(Registries.ITEM, id, new BlockItem(registeredBlock, new Item.Settings()));
        }
        OWNED.add(registeredBlock);
        return registeredBlock;
    }

    /** Blocks this module itself registered; foreign-owned same-id blocks never join. / 本模块自己注册的方块；原模组同 ID 方块绝不加入。 */
    private static final java.util.Set<Block> OWNED = new java.util.HashSet<>();

    /** Adds the block to the cutout set only when this module owns it. / 仅当本模块拥有该方块时才加入镂空集合。 */
    private static void cutoutIfOwned(Block registered, Block created) {
        if (registered == created && OWNED.contains(created)) {
            CUTOUT.add(created);
        }
    }

    private static Item registerItem(String namespace, String path, Item item) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.ITEM.containsId(id)) {
            return Registries.ITEM.get(id);
        }
        return Registry.register(Registries.ITEM, id, item);
    }

    /**
     * Registers one entity type under its historical id, supporting the given blocks. Same-object
     * late support through Fabric's {@code addSupportedBlock}, like SreMapBlocks does.
     * 在历史 ID 下注册一个实体类型并支持给定方块。与 SreMapBlocks 相同，经 Fabric 的 addSupportedBlock 做同对象延迟支持。
     */
    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> registerType(String namespace, String path,
            net.minecraft.block.entity.BlockEntityType.BlockEntityFactory<T> factory, Block... blocks) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.BLOCK_ENTITY_TYPE.containsId(id)) {
            return (BlockEntityType<T>) Registries.BLOCK_ENTITY_TYPE.get(id);
        }
        return Registry.register(Registries.BLOCK_ENTITY_TYPE, id,
                BlockEntityType.Builder.create(factory, blocks).build(null));
    }

    private static Block blockOrNull(String namespace, String path) {
        return Registries.BLOCK.getOrEmpty(Identifier.of(namespace, path)).orElse(null);
    }

    private static void ensureTypes() {
        if (plushType != null) {
            return;
        }
        List<Block> plushBlocks = new ArrayList<>();
        for (String plush : PLUSH_IDS) {
            Block block = blockOrNull("noellesroles", plush);
            if (block != null) {
                plushBlocks.add(block);
            }
        }
        if (!plushBlocks.isEmpty()) {
            plushType = registerType("noellesroles", "plush", MapPlushBlockEntity::new,
                    plushBlocks.toArray(Block[]::new));
        }
        Block camera = blockOrNull("trainmurdermystery", "camera");
        if (camera != null) {
            cameraType = registerType("trainmurdermystery", "camera", MapCameraBlockEntity::new, camera);
        }
        Block monitor = blockOrNull("trainmurdermystery", "security_monitor");
        if (monitor != null) {
            securityMonitorType = registerType("trainmurdermystery", "security_monitor",
                    MapSecurityMonitorBlockEntity::new, monitor);
        }
        Block toilet = blockOrNull("trainmurdermystery", "light_toilet");
        if (toilet != null) {
            toiletType = registerType("trainmurdermystery", "toilet", MapToiletBlockEntity::new, toilet);
        }
        Block laser = blockOrNull("noellesroles", LASER_STRIKE_CENTER);
        if (laser != null) {
            laserStrikeCenterType = registerType("noellesroles", LASER_STRIKE_CENTER,
                    MapLaserStrikeCenterBlockEntity::new, laser);
        }
        Block vending = blockOrNull("noellesroles", VENDING_MACHINES);
        if (vending != null) {
            vendingMachinesType = registerType("noellesroles", VENDING_MACHINES,
                    MapVendingMachinesBlockEntity::new, vending);
        }
        Block pump = blockOrNull("noellesroles", WATER_PUMP);
        if (pump != null) {
            waterPumpType = registerType("noellesroles", WATER_PUMP, MapWaterPumpBlockEntity::new, pump);
        }
        Block fake = blockOrNull("noellesroles", FAKE_BLOCK);
        if (fake != null) {
            // The fake block stores its payload under the breaking-bridge entity id, exactly as
            // the attachments do. 假方块的数据存于 breaking-bridge 实体 ID 下，与附件完全一致。
            fakeBlockType = registerType("noellesroles", "breaking_bridge", MapFakeBlockEntity::new, fake);
        }
        for (String path : List.of(FLAMETHROWER, INCINERATOR, MANHOLE)) {
            Block block = blockOrNull("noellesroles", path);
            if (block == null) {
                continue;
            }
            AtomicReference<BlockEntityType<EmptyPayloadEntity>> reference = new AtomicReference<>();
            BlockEntityType<EmptyPayloadEntity> type = registerType("noellesroles", path,
                    (pos, state) -> new EmptyPayloadEntity(reference.get(), pos, state), block);
            reference.set(type);
            payloadTypes.put(path, type);
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // Accessors — the types exist once the blocks do. / 访问器——方块一旦注册类型即存在。
    // -----------------------------------------------------------------------------------------------------------

    public static BlockEntityType<MapPlushBlockEntity> plushEntityType() {
        ensureTypes();
        return plushType;
    }

    public static BlockEntityType<MapCameraBlockEntity> cameraEntityType() {
        ensureTypes();
        return cameraType;
    }

    public static BlockEntityType<MapSecurityMonitorBlockEntity> securityMonitorEntityType() {
        ensureTypes();
        return securityMonitorType;
    }

    public static BlockEntityType<MapToiletBlockEntity> toiletEntityType() {
        ensureTypes();
        return toiletType;
    }

    public static BlockEntityType<MapLaserStrikeCenterBlockEntity> laserStrikeCenterEntityType() {
        ensureTypes();
        return laserStrikeCenterType;
    }

    public static BlockEntityType<MapVendingMachinesBlockEntity> vendingMachinesEntityType() {
        ensureTypes();
        return vendingMachinesType;
    }

    public static BlockEntityType<MapWaterPumpBlockEntity> waterPumpEntityType() {
        ensureTypes();
        return waterPumpType;
    }

    public static BlockEntityType<MapFakeBlockEntity> fakeBlockEntityType() {
        ensureTypes();
        return fakeBlockType;
    }

    /** The empty-payload type of the simple scene entities (flamethrower/incinerator/manhole). / 简单场景实体（喷火/焚化炉/井盖）的空载体类型。 */
    public static BlockEntityType<EmptyPayloadEntity> entityType(String path) {
        ensureTypes();
        return payloadTypes.get(path);
    }

    /** Creates the empty payload entity of one scene block. / 创建一个场景方块的空载体实体。 */
    public static BlockEntity emptyPayloadEntity(String path, net.minecraft.util.math.BlockPos pos,
            net.minecraft.block.BlockState state) {
        BlockEntityType<EmptyPayloadEntity> type = entityType(path);
        return type == null ? null : type.instantiate(pos, state);
    }

    public static Item transportPackageItem() {
        return transportPackage;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Frozen wiring introspection. / 冻结接线的内省接口。
    // -----------------------------------------------------------------------------------------------------------

    /** Every historical block id this module answers for. / 本模块负责的全部历史方块 ID。 */
    public static List<Identifier> supportedBlockIds() {
        List<Identifier> ids = new ArrayList<>();
        for (String plush : PLUSH_IDS) {
            ids.add(Identifier.of("noellesroles", plush));
        }
        for (String path : List.of(SCENE_STATUE, TRANSPORT_POINT, WATER_PUMP, VENDING_MACHINES, FAKE_BLOCK,
                KILL_BLOCK_PANEL, MANHOLE, FLAMETHROWER, INCINERATOR, LASER_STRIKE_CENTER)) {
            ids.add(Identifier.of("noellesroles", path));
        }
        for (String path : WATHEXTRAS_IDS) {
            ids.add(Identifier.of("wathextras", path));
        }
        for (String path : List.of("camera", "light_toilet", "security_monitor")) {
            ids.add(Identifier.of("trainmurdermystery", path));
        }
        return ids;
    }

    /** Every historical block entity id this module answers for. / 本模块负责的全部历史方块实体 ID。 */
    public static List<Identifier> supportedBlockEntityIds() {
        List<Identifier> ids = new ArrayList<>();
        for (String path : List.of("plush", "breaking_bridge", FLAMETHROWER, INCINERATOR, MANHOLE,
                LASER_STRIKE_CENTER, VENDING_MACHINES, WATER_PUMP)) {
            ids.add(Identifier.of("noellesroles", path));
        }
        for (String path : List.of("camera", "security_monitor", "toilet")) {
            ids.add(Identifier.of("trainmurdermystery", path));
        }
        return ids;
    }

    /**
     * No canonical layer exists: every id is already its own final registration, so the map is
     * empty on purpose. 不存在 canonical 层：每个 ID 本身即最终注册，因此该表刻意为空。
     */
    public static Map<Identifier, Identifier> sourceToCanonicalIds() {
        return Map.of();
    }

    /** Blocks needing the cutout render layer. / 需要镂空渲染层的方块。 */
    public static Block[] cutoutBlocks() {
        return CUTOUT.toArray(Block[]::new);
    }

    /**
     * Empty payload carrier for the scene entities that store nothing beyond id/x/y/z
     * (flamethrower, incinerator, manhole) — behavior lives on the block's server ticker, the
     * entity exists because the historical format says so, which the module report notes.
     * <p>
     * 除 id/x/y/z 外不存储任何内容的场景实体空载体（喷火器、焚化炉、井盖）——行为在方块的服务端 ticker 上，
     * 实体存在是因为历史格式如此，模块报告已注明。
     */
    public static class EmptyPayloadEntity extends BlockEntity {
        public EmptyPayloadEntity(BlockEntityType<?> type, net.minecraft.util.math.BlockPos pos,
                net.minecraft.block.BlockState state) {
            super(type, pos, state);
        }
    }
}
