/*
 * Registration hub of the sixteen original scene blocks the four linked maps keep in their
 * originalVisuals conversion, in the spirit of MapContentBlocks: every block, item and block
 * entity registers once under its exact historical id, and an id the original mod itself
 * provides (when installed) is left untouched. Behavior ports keep the GPL-3.0 provenance
 * headers of their originals (https://github.com/catmoon-train/StarRailExpress).
 *
 * 四张联接地图 originalVisuals 转换保留的十六种原始场景方块的注册中枢，风格与 MapContentBlocks
 * 一致：每个方块、物品与方块实体在其精确历史 ID 下注册一次，原模组自身提供的 ID（若安装）原样保留。
 * 行为移植保留原作 GPL-3.0 出处头（https://github.com/catmoon-train/StarRailExpress）。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * The sixteen original scene blocks: nine NoellesRoles fixtures (cellar, coffin, fog_zone,
 * hurricane_device, lottery_machine, poison_zone, scene_dust, scene_gate, water_valve) and
 * seven StarRailExpress devices (entity_interaction_block, entity_interaction_panel,
 * effect_generator, remote_redstone, ticket_gate, ticket_office, train_jack_o_lantern).
 * Every block entity type registers under the id the archived chunks actually store — the
 * noellesroles ids for the scene fixtures, the legacy trainmurdermystery ids for the
 * StarRailExpress devices, exactly like the source mod itself does.
 * <p>
 * 十六种原始场景方块：九个 NoellesRoles 设施（地窖、棺材、雾区、飓风装置、抽奖机、毒区、场景尘土、
 * 闸门、水阀）与七个 StarRailExpress 设备（实体交互方块/镶板、效果发生器、远程红石、检票门、
 * 售票处、列车南瓜灯）。每种方块实体类型按归档区块实际存储的 ID 注册——场景设施用 noellesroles
 * 命名空间，StarRailExpress 设备用旧 trainmurdermystery 命名空间，与源模组自身完全一致。
 */
public final class OriginalSceneBlocks {
    private OriginalSceneBlocks() {
    }

    public static final String CELLAR = "cellar";
    public static final String COFFIN = "coffin";
    public static final String FOG_ZONE = "fog_zone";
    public static final String HURRICANE_DEVICE = "hurricane_device";
    public static final String LOTTERY_MACHINE = "lottery_machine";
    public static final String POISON_ZONE = "poison_zone";
    public static final String SCENE_DUST = "scene_dust";
    public static final String SCENE_GATE = "scene_gate";
    public static final String WATER_VALVE = "water_valve";

    public static final String ENTITY_INTERACTION_BLOCK = "entity_interaction_block";
    public static final String ENTITY_INTERACTION_PANEL = "entity_interaction_panel";
    public static final String EFFECT_GENERATOR = "effect_generator";
    public static final String REMOTE_REDSTONE = "remote_redstone";
    public static final String TICKET_GATE = "ticket_gate";
    public static final String TICKET_OFFICE = "ticket_office";
    public static final String TRAIN_JACK_O_LANTERN = "train_jack_o_lantern";

    /** The legacy namespace the archived StarRailExpress block entities are stored under. / 归档 StarRailExpress 方块实体存储所用的旧命名空间。 */
    public static final String TMM = "trainmurdermystery";
    public static final String NR = "noellesroles";
    public static final String SRE = "starrailexpress";

    private static boolean registered;
    private static final java.util.Set<Block> OWNED = new java.util.HashSet<>();
    private static final List<Block> CUTOUT = new ArrayList<>();
    private static final List<Block> TRANSLUCENT = new ArrayList<>();
    private static final Map<Identifier, BlockEntityType<?>> types = new HashMap<>();

    /**
     * Registers everything once. Frozen wiring: the mod init calls this beside
     * {@code MapContentBlocks.register()} before the registries freeze. 一次性注册全部。
     * 冻结接线：模组初始化在注册表冻结前与 MapContentBlocks.register() 并列调用本方法。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        // NoellesRoles scene fixtures. / NoellesRoles 场景设施。
        register(NR, CELLAR, new OriginalCellarBlock(
                AbstractBlock.Settings.copy(Blocks.SPRUCE_PLANKS).dropsNothing()));
        register(NR, COFFIN, new OriginalCoffinBlock(
                AbstractBlock.Settings.copy(Blocks.DARK_OAK_PLANKS).nonOpaque().dropsNothing()));
        {
            OriginalFogZoneBlock fogZone = new OriginalFogZoneBlock(
                    AbstractBlock.Settings.copy(Blocks.WHITE_STAINED_GLASS).noCollision()
                            .strength(-1.0F, 3600000.0F).dropsNothing());
            translucentIfOwned(register(NR, FOG_ZONE, fogZone), fogZone);
        }
        register(NR, HURRICANE_DEVICE, new OriginalHurricaneDeviceBlock(
                AbstractBlock.Settings.copy(Blocks.COPPER_BLOCK).nonOpaque().dropsNothing()));
        {
            OriginalLotteryMachineBlock lotteryMachine = new OriginalLotteryMachineBlock(
                    AbstractBlock.Settings.copy(Blocks.COPPER_BLOCK).nonOpaque().dropsNothing());
            translucentIfOwned(register(NR, LOTTERY_MACHINE, lotteryMachine), lotteryMachine);
        }
        {
            OriginalPoisonZoneBlock poisonZone = new OriginalPoisonZoneBlock(
                    AbstractBlock.Settings.copy(Blocks.SLIME_BLOCK).nonOpaque().noCollision()
                            .strength(-1.0F, 3600000.0F).dropsNothing());
            translucentIfOwned(register(NR, POISON_ZONE, poisonZone), poisonZone);
        }
        register(NR, SCENE_DUST, new OriginalDustBlock(
                AbstractBlock.Settings.copy(Blocks.GRAVEL).nonOpaque().dropsNothing()));
        register(NR, SCENE_GATE, new OriginalSceneGateBlock(
                AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque()
                        .strength(-1.0F, 3600000.0F).dropsNothing()));
        {
            OriginalWaterValveBlock waterValve = new OriginalWaterValveBlock(
                    AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).nonOpaque().dropsNothing()
                            .luminance(state -> state.get(OriginalWaterValveBlock.ACTIVE) ? 8 : 0));
            cutoutIfOwned(register(NR, WATER_VALVE, waterValve), waterValve);
        }

        // StarRailExpress devices. / StarRailExpress 设备。
        register(SRE, ENTITY_INTERACTION_BLOCK, new OriginalEntityInteractionBlock(
                AbstractBlock.Settings.create().strength(-1.0F, 3600000.8F).nonOpaque().noCollision()
                        .sounds(net.minecraft.sound.BlockSoundGroup.STONE).dropsNothing()));
        register(SRE, ENTITY_INTERACTION_PANEL, new OriginalEntityInteractionPanelBlock(
                AbstractBlock.Settings.create().strength(-1.0F, 3600000.8F).nonOpaque().noCollision()
                        .sounds(net.minecraft.sound.BlockSoundGroup.STONE).dropsNothing()));
        register(SRE, EFFECT_GENERATOR, new OriginalEffectGeneratorBlock(
                AbstractBlock.Settings.create().strength(-1.0F, 3600000.8F).nonOpaque()
                        .sounds(net.minecraft.sound.BlockSoundGroup.GLASS).dropsNothing()));
        {
            // The original reuses the vanilla torch models, whose texture carries transparent
            // pixels: the cutout layer is what vanilla itself renders them with.
            // 原作复用原版火把模型，其贴图带透明像素：镂空层正是原版渲染它们所用的层。
            OriginalRemoteRedstoneBlock remoteRedstone = new OriginalRemoteRedstoneBlock(
                    AbstractBlock.Settings.create().strength(-1.0F, 3600000.8F).nonOpaque()
                            .dropsNothing());
            cutoutIfOwned(register(SRE, REMOTE_REDSTONE, remoteRedstone), remoteRedstone);
        }
        register(SRE, TICKET_GATE, new OriginalTicketGateBlock(
                AbstractBlock.Settings.copy(Blocks.COPPER_DOOR).dropsNothing()));
        register(SRE, TICKET_OFFICE, new OriginalTicketOfficeBlock(
                AbstractBlock.Settings.create().strength(-1.0F, 3600000.8F).nonOpaque()
                        .sounds(net.minecraft.sound.BlockSoundGroup.WOOD).dropsNothing()));
        register(SRE, TRAIN_JACK_O_LANTERN, new OriginalTrainJackOLanternBlock(
                AbstractBlock.Settings.create().mapColor(net.minecraft.block.MapColor.ORANGE).strength(1.0F)
                        .sounds(net.minecraft.sound.BlockSoundGroup.WOOD)
                        .luminance(state -> state.get(OriginalTrainJackOLanternBlock.LIT)
                                && state.get(OriginalTrainJackOLanternBlock.ACTIVE) ? 15 : 0)
                        .pistonBehavior(net.minecraft.block.piston.PistonBehavior.DESTROY)));

        ensureTypes();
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

    private static void cutoutIfOwned(Block registered, Block created) {
        if (registered == created && OWNED.contains(created)) {
            CUTOUT.add(created);
        }
    }

    private static void translucentIfOwned(Block registered, Block created) {
        if (registered == created && OWNED.contains(created)) {
            TRANSLUCENT.add(created);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> registerType(String namespace, String path,
            BlockEntityType.BlockEntityFactory<T> factory, Block... blocks) {
        Identifier id = Identifier.of(namespace, path);
        if (Registries.BLOCK_ENTITY_TYPE.containsId(id)) {
            BlockEntityType<T> existing = (BlockEntityType<T>) Registries.BLOCK_ENTITY_TYPE.get(id);
            types.put(id, existing);
            return existing;
        }
        List<Block> supported = new ArrayList<>();
        for (Block block : blocks) {
            if (block != null) {
                supported.add(block);
            }
        }
        BlockEntityType<T> type = Registry.register(Registries.BLOCK_ENTITY_TYPE, id,
                BlockEntityType.Builder.create(factory, supported.toArray(Block[]::new)).build(null));
        types.put(id, type);
        return type;
    }

    private static Block blockOrNull(String namespace, String path) {
        return Registries.BLOCK.getOrEmpty(Identifier.of(namespace, path)).orElse(null);
    }

    private static boolean typesEnsured;

    private static void ensureTypes() {
        if (typesEnsured) {
            return;
        }
        typesEnsured = true;

        // noellesroles scene fixtures, one entity type per block id. / noellesroles 场景设施，实体类型与方块同名。
        registerType(NR, FOG_ZONE, OriginalFogZoneBlock.Entity::new, blockOrNull(NR, FOG_ZONE));
        registerType(NR, POISON_ZONE, OriginalPoisonZoneBlock.Entity::new, blockOrNull(NR, POISON_ZONE));
        registerType(NR, SCENE_GATE, OriginalSceneGateBlock.Entity::new, blockOrNull(NR, SCENE_GATE));
        registerType(NR, COFFIN, OriginalCoffinBlock.Entity::new, blockOrNull(NR, COFFIN));
        registerType(NR, HURRICANE_DEVICE, OriginalHurricaneDeviceBlock.Entity::new, blockOrNull(NR, HURRICANE_DEVICE));
        registerType(NR, WATER_VALVE, OriginalWaterValveBlock.Entity::new, blockOrNull(NR, WATER_VALVE));
        registerType(NR, LOTTERY_MACHINE, OriginalLotteryMachineBlock.Entity::new, blockOrNull(NR, LOTTERY_MACHINE));

        // StarRailExpress devices under the legacy trainmurdermystery entity ids — exactly the
        // ids the archived chunks and the source mod itself store.
        // StarRailExpress 设备注册在旧 trainmurdermystery 实体 ID 下——归档区块与源模组自身存储的正是这些 ID。
        Block interaction = blockOrNull(SRE, ENTITY_INTERACTION_BLOCK);
        Block panel = blockOrNull(SRE, ENTITY_INTERACTION_PANEL);
        registerType(TMM, ENTITY_INTERACTION_BLOCK, OriginalEntityInteractionBlockEntity::new, interaction, panel);
        registerType(TMM, EFFECT_GENERATOR, OriginalEffectGeneratorBlock.Entity::new, blockOrNull(SRE, EFFECT_GENERATOR));
        registerType(TMM, REMOTE_REDSTONE, OriginalRemoteRedstoneBlock.Entity::new, blockOrNull(SRE, REMOTE_REDSTONE));
        registerType(TMM, TICKET_GATE, OriginalTicketGateBlock.Entity::new, blockOrNull(SRE, TICKET_GATE));
        registerType(TMM, TICKET_OFFICE, OriginalTicketOfficeBlock.Entity::new, blockOrNull(SRE, TICKET_OFFICE));
    }

    /**
     * Resolves the block entity type registered under the exact historical id, whoever owns it.
     * Block factories go through this so a foreign same-id registration is honored too.
     * 按精确历史 ID 解析方块实体类型，无论归属谁。方块工厂经此访问，外来的同 ID 注册同样生效。
     */
    @SuppressWarnings("unchecked")
    public static <T extends BlockEntity> BlockEntityType<T> entityType(String namespace, String path) {
        ensureTypes();
        return (BlockEntityType<T>) types.get(Identifier.of(namespace, path));
    }

    // -----------------------------------------------------------------------------------------------------------
    // Lookup helpers for the scene logic. / 场景逻辑的查询助手。
    // -----------------------------------------------------------------------------------------------------------

    /** The registered block of one of the sixteen ids, or null when absent entirely. / 十六种 ID 之一的已注册方块；完全缺失时为 null。 */
    public static Block block(String namespace, String path) {
        return blockOrNull(namespace, path);
    }

    /** Whether the state is the original block of the given historical id. / 该状态是否为给定历史 ID 的原始方块。 */
    public static boolean isOriginal(net.minecraft.block.BlockState state, String namespace, String path) {
        Block block = blockOrNull(namespace, path);
        return block != null && state.isOf(block);
    }

    // -----------------------------------------------------------------------------------------------------------
    // Frozen wiring introspection. / 冻结接线的内省接口。
    // -----------------------------------------------------------------------------------------------------------

    /** Every historical block id this module answers for. / 本模块负责的全部历史方块 ID。 */
    public static List<Identifier> supportedBlockIds() {
        List<Identifier> ids = new ArrayList<>();
        for (String path : List.of(CELLAR, COFFIN, FOG_ZONE, HURRICANE_DEVICE, LOTTERY_MACHINE, POISON_ZONE,
                SCENE_DUST, SCENE_GATE, WATER_VALVE)) {
            ids.add(Identifier.of(NR, path));
        }
        for (String path : List.of(ENTITY_INTERACTION_BLOCK, ENTITY_INTERACTION_PANEL, EFFECT_GENERATOR,
                REMOTE_REDSTONE, TICKET_GATE, TICKET_OFFICE, TRAIN_JACK_O_LANTERN)) {
            ids.add(Identifier.of(SRE, path));
        }
        return ids;
    }

    /** Every historical block entity id this module answers for. / 本模块负责的全部历史方块实体 ID。 */
    public static List<Identifier> supportedBlockEntityIds() {
        List<Identifier> ids = new ArrayList<>();
        for (String path : List.of(FOG_ZONE, POISON_ZONE, SCENE_GATE, COFFIN, HURRICANE_DEVICE, WATER_VALVE,
                LOTTERY_MACHINE)) {
            ids.add(Identifier.of(NR, path));
        }
        for (String path : List.of(ENTITY_INTERACTION_BLOCK, EFFECT_GENERATOR, REMOTE_REDSTONE, TICKET_GATE,
                TICKET_OFFICE)) {
            ids.add(Identifier.of(TMM, path));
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

    /** Blocks this module itself registered which need the cutout render layer. / 本模块自己注册且需要镂空渲染层的方块。 */
    public static Block[] cutoutBlocks() {
        return CUTOUT.toArray(Block[]::new);
    }

    /** Blocks this module itself registered which need the translucent render layer. / 本模块自己注册且需要半透明渲染层的方块。 */
    public static Block[] translucentBlocks() {
        return TRANSLUCENT.toArray(Block[]::new);
    }
}
