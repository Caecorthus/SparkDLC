package dev.caecorthus.sparkdlc;

import dev.caecorthus.sparkdlc.block.CircuitBreakerBlock;
import dev.caecorthus.sparkdlc.block.EngineUnitBlock;
import dev.caecorthus.sparkdlc.block.IncenseBurnerBlock;
import dev.caecorthus.sparkdlc.block.JunctionBoxBlock;
import dev.caecorthus.sparkdlc.block.ShiningNeonPillarBlock;
import dev.caecorthus.sparkdlc.block.ScheduleBlock;
import dev.caecorthus.sparkdlc.block.SparkBedBlock;
import dev.caecorthus.sparkdlc.block.SparkBedService;
import dev.caecorthus.sparkdlc.block.teleport.TeleportLandingBlock;
import dev.caecorthus.sparkdlc.block.teleport.TeleportPadBlock;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import dev.caecorthus.sparkdlc.item.ScheduleWatchItem;
import dev.caecorthus.sparkdlc.item.TeleportLinkerItem;
import dev.doctor4t.wathe.index.WatheBlockEntities;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.CarpetBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The blocks of the mod and their block items: the sabotage fixtures, the map-maker beds and the map-maker props
 * (yellowed wallpaper, shining neon pillar, damp carpets, station timetable and its pocket watch, vending machine,
 * teleport pads and their linker, incense burner). Each part registers through its own method, at the moment it
 * always did.
 * 本模组的方块及其方块物品：破坏系统的地图设施、供地图作者使用的床，以及地图道具（泛黄墙纸、闪烁霓虹灯柱、潮湿地毯、
 * 车站时刻表及其怀表、售货机、传送方块及其绑定器、香炉）。每个部分通过自己的方法、在一贯的时刻注册。
 */
public final class SparkDlcBlocks {
    private SparkDlcBlocks() {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sabotage fixtures / 破坏系统的地图设施
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The sabotage blocks and their block items. Both are map fixtures: unbreakable outside creative, no drops.
     * 破坏系统的方块及其方块物品。两者都是地图设施：创造模式以外无法破坏，不掉落。
     */

    public static final Identifier JUNCTION_BOX_ID = SparkDLC.id("junction_box");
    public static final Identifier CIRCUIT_BREAKER_ID = SparkDLC.id("circuit_breaker");
    public static final Identifier ENGINE_UNIT_ID = SparkDLC.id("engine_unit");

    private static boolean sabotageFixturesRegistered;
    private static Block junctionBox;
    private static Block circuitBreaker;
    private static Block engineUnit;

    public static synchronized void registerSabotageFixtures() {
        if (sabotageFixturesRegistered) {
            return;
        }
        junctionBox = registerWithItem(JUNCTION_BOX_ID, new JunctionBoxBlock(fixtureSettings()));
        circuitBreaker = registerWithItem(CIRCUIT_BREAKER_ID, new CircuitBreakerBlock(fixtureSettings()));
        engineUnit = registerWithItem(ENGINE_UNIT_ID, new EngineUnitBlock(fixtureSettings()));
        sabotageFixturesRegistered = true;
    }

    public static Block junctionBox() {
        if (junctionBox == null) {
            throw new IllegalStateException("SparkDLC sabotage fixture blocks are not registered yet");
        }
        return junctionBox;
    }

    public static Block circuitBreaker() {
        if (circuitBreaker == null) {
            throw new IllegalStateException("SparkDLC sabotage fixture blocks are not registered yet");
        }
        return circuitBreaker;
    }

    public static Block engineUnit() {
        if (engineUnit == null) {
            throw new IllegalStateException("SparkDLC sabotage fixture blocks are not registered yet");
        }
        return engineUnit;
    }

    /** Any block the sabotage system scans for. / 破坏系统会扫描的任意方块。 */
    public static boolean isSabotageFixture(net.minecraft.block.BlockState state) {
        return state.isOf(junctionBox()) || state.isOf(circuitBreaker()) || state.isOf(engineUnit());
    }

    private static AbstractBlock.Settings fixtureSettings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.IRON_GRAY)
                .strength(-1.0F, 3_600_000.0F)
                .sounds(BlockSoundGroup.METAL)
                .nonOpaque()
                .dropsNothing()
                .pistonBehavior(PistonBehavior.BLOCK);
    }

    private static Block registerWithItem(Identifier id, Block block) {
        Block registeredBlock = Registry.register(Registries.BLOCK, id, block);
        Registry.register(Registries.ITEM, id, new BlockItem(registeredBlock, new Item.Settings()));
        return registeredBlock;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Map-maker beds / 供地图作者使用的床
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The two map-maker beds (PR #239). They copy Wathe's trimmed bed settings and are added to
     * Wathe's own {@code wathe:trimmed_bed} block entity type through Fabric's {@code addSupportedBlock}, so the block
     * entity they create is Wathe's {@code TrimmedBedBlockEntity} with Wathe's type: scorpion poison, its client
     * particles and every add-on hook that checks that type or class see them as ordinary trimmed beds. Registered from
     * {@code SparkDlcItems.registerRoleItems()}, after every existing item, so earlier raw ids keep their order.
     * <p>
     * 两张供地图作者使用的床（PR #239）。沿用 Wathe 裁剪床的方块设置，并通过 Fabric 的
     * {@code addSupportedBlock} 加入 Wathe 自己的 {@code wathe:trimmed_bed} 方块实体类型，因此它们创建的方块实体就是
     * 带 Wathe 类型的 {@code TrimmedBedBlockEntity}：蝎子毒、其客户端粒子以及所有按该类型或类判断的附属钩子都把它们视为
     * 普通裁剪床。由 {@code SparkDlcItems.registerRoleItems()} 在所有既有物品之后注册，保持既有注册顺序。
     */

    public static final Identifier GREY_DIRTY_BED_ID = SparkDLC.id("grey_dirty_bed");
    public static final Identifier GREEN_STRANGE_BED_ID = SparkDLC.id("green_strange_bed");

    private static Block greyDirtyBed;
    private static Block greenStrangeBed;

    public static synchronized void registerBeds() {
        if (greyDirtyBed != null) {
            return;
        }
        greyDirtyBed = registerBed(GREY_DIRTY_BED_ID, SparkBedBlock.Variant.GREY_DIRTY);
        greenStrangeBed = registerBed(GREEN_STRANGE_BED_ID, SparkBedBlock.Variant.GREEN_STRANGE);
        // The beds own their one listener, so RoleEvents' pinned registration order stays untouched.
        // 床自带唯一的监听器，因此 RoleEvents 中被固定的注册顺序保持不变。
        SparkBedService.register();
    }

    private static Block registerBed(Identifier id, SparkBedBlock.Variant variant) {
        Block bed = Registry.register(
                Registries.BLOCK,
                id,
                new SparkBedBlock(variant, AbstractBlock.Settings.copy(WatheBlocks.WHITE_TRIMMED_BED))
        );
        WatheBlockEntities.TRIMMED_BED.addSupportedBlock(bed);
        Registry.register(Registries.ITEM, id, new BlockItem(bed, new Item.Settings()));
        return bed;
    }

    public static Block greyDirtyBed() {
        return greyDirtyBed;
    }

    public static Block greenStrangeBed() {
        return greenStrangeBed;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Map-maker wallpaper / 供地图作者使用的墙纸
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The yellowed wallpaper family (PR #1): plain full cubes for train interiors, one texture on every face. One
     * sheet with a dark skirting board along its bottom edge, one plain sheet, and eight sheets with a painted arrow
     * that points the way through the carriages. Wool settings (soft, wool sounds, no tool needed) with a pale
     * yellow map colour; each block drops itself ({@code data/sparkdlc/loot_table/blocks}), like Wathe's decorative
     * blocks. Registered from {@code SparkDlcItems.registerRoleItems()} after every existing item, so earlier raw ids
     * keep their order; the block items join the creative tab through its namespace sweep, in this order.
     * <p>
     * 泛黄墙纸系列（PR #1）：用于车厢内饰的普通完整方块，六个面使用同一张贴图。一款底边带深色踢脚线，一款素面，另有八款
     * 画有指引车厢方向的箭头。方块设置沿用羊毛（质软、羊毛音效、无需工具），地图颜色为淡黄色；每个方块掉落自身
     * （{@code data/sparkdlc/loot_table/blocks}），与 Wathe 的装饰方块一致。
     * 由 {@code SparkDlcItems.registerRoleItems()} 在所有既有物品之后注册，保持既有注册顺序；方块物品按此顺序经命名空间
     * 扫描加入创造模式物品栏。
     */

    public static final Identifier YELLOWED_WALLPAPER_SKIRTING_ID = SparkDLC.id("yellowed_wallpaper_skirting");
    public static final Identifier YELLOWED_WALLPAPER_PLAIN_ID = SparkDLC.id("yellowed_wallpaper_plain");

    /**
     * Arrow directions, in registration order; the arrow block of direction {@code d} is
     * {@code sparkdlc:yellowed_wallpaper_arrow_<d>}. The direction is the one the arrow points on the block's top face
     * (north is the texture's up); on the side faces the arrow keeps its picture direction (north up, east right).
     * 箭头方向，按注册顺序；方向 {@code d} 的箭头方块为 {@code sparkdlc:yellowed_wallpaper_arrow_<d>}。方向指箭头在方块
     * 顶面上所指的方向（北即贴图的上方）；在侧面上箭头保持图上的方向（北朝上，东朝右）。
     */
    public static final List<String> WALLPAPER_ARROW_DIRECTIONS = List.of("n", "ne", "e", "se", "s", "sw", "w", "nw");

    private static boolean wallpaperRegistered;

    public static synchronized void registerWallpaper() {
        if (wallpaperRegistered) {
            return;
        }
        registerWithItem(YELLOWED_WALLPAPER_SKIRTING_ID, new Block(wallpaperSettings()));
        registerWithItem(YELLOWED_WALLPAPER_PLAIN_ID, new Block(wallpaperSettings()));
        for (String direction : WALLPAPER_ARROW_DIRECTIONS) {
            registerWithItem(SparkDLC.id("yellowed_wallpaper_arrow_" + direction), new Block(wallpaperSettings()));
        }
        wallpaperRegistered = true;
    }

    private static AbstractBlock.Settings wallpaperSettings() {
        return AbstractBlock.Settings.copy(Blocks.WHITE_WOOL).mapColor(MapColor.PALE_YELLOW);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Shining neon pillar / 闪烁霓虹灯柱
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * A map-maker neon pillar that blinks (PR #2). It copies Wathe's neon pillar settings, so its light follows
     * {@code lit} and {@code active} exactly like Wathe's pillar, and has its own block entity type for the blink
     * settings. Registered from {@code SparkDlcItems.registerRoleItems()}, after every existing item, so earlier raw
     * ids keep their order.
     * 供地图作者使用、会闪烁的霓虹灯柱（PR #2）。沿用 Wathe 霓虹灯柱的方块设置，因此亮度与 Wathe 灯柱完全一样跟随
     * {@code lit} 与 {@code active}；闪烁设置存放在它自己的方块实体类型中。由 {@code SparkDlcItems.registerRoleItems()}
     * 在所有既有物品之后注册，保持既有原始 id 的顺序。
     */

    public static final Identifier SHINING_NEON_PILLAR_ID = SparkDLC.id("shining_neon_pillar");

    private static Block shiningNeonPillar;

    public static synchronized void registerShiningNeonPillar() {
        if (shiningNeonPillar != null) {
            return;
        }
        Block pillar = Registry.register(
                Registries.BLOCK,
                SHINING_NEON_PILLAR_ID,
                new ShiningNeonPillarBlock(AbstractBlock.Settings.copy(WatheBlocks.NEON_PILLAR))
        );
        SparkDlcBlockEntities.registerShiningNeonPillar(pillar);
        Registry.register(Registries.ITEM, SHINING_NEON_PILLAR_ID, new BlockItem(pillar, new Item.Settings()));
        shiningNeonPillar = pillar;
    }

    public static Block shiningNeonPillar() {
        if (shiningNeonPillar == null) {
            throw new IllegalStateException("SparkDLC shining neon pillar is not registered yet");
        }
        return shiningNeonPillar;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Damp carpets / 潮湿地毯
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * Two map-maker props (PR #3): a thin damp carpet and its full-block version for stacked floors or wall coverings.
     * Pure decoration: vanilla's own CarpetBlock (1/16-high shape and collision, cannot be placed on air and breaks
     * when the block under it goes) and a plain Block, both with brown carpet / wool settings and a quieter, lower
     * wool sound group.
     * The thin carpet is listed in {@code minecraft:combination_step_sound_blocks} like every vanilla carpet: a walking
     * entity's step position is the floor under the carpet, and only that tag makes the carpet's own step sound play
     * (with the floor's at 15% volume). Each drops itself. Registered from {@code SparkDlcItems.registerRoleItems()}
     * after every existing item, so earlier raw ids keep their order; the BlockItems join the creative tab through its
     * namespace sweep.
     * <p>
     * 两件供地图作者使用的装饰（PR #3）：贴地的潮湿薄地毯，以及供堆叠地面或铺墙用的完整方块版本。纯装饰：直接使用原版
     * CarpetBlock（1/16 高的形状与碰撞箱，不能放在空气上，下方方块消失时随之破坏）与普通 Block，方块设置沿用
     * 棕色地毯 / 羊毛，并换成更轻更低的羊毛音组。
     * 薄地毯像所有原版地毯一样列入 {@code minecraft:combination_step_sound_blocks}：行走实体的脚步位置是地毯下面的地板，
     * 只有该标签才会让地毯自己的脚步声响起（同时以 15% 音量播放地板的脚步声）。两者都掉落自身。由
     * {@code SparkDlcItems.registerRoleItems()} 在所有既有物品之后注册，保持既有注册顺序；方块物品通过命名空间扫描进入
     * 创造物品栏。
     */

    public static final Identifier DAMP_CARPET_ID = SparkDLC.id("damp_carpet");
    public static final Identifier DAMP_CARPET_BLOCK_ID = SparkDLC.id("damp_carpet_block");

    private static Block dampCarpet;
    private static Block dampCarpetBlock;

    public static synchronized void registerDampCarpets() {
        if (dampCarpet != null) {
            return;
        }
        // Wool sounds, quieter and lower than wool's own (1.0, 1.0). Built here rather than in a static field, so
        // loading this class (its ids are read by tables such as RoleItemCooldownNominals) never touches SoundEvents.
        // 羊毛音效，比羊毛本身（1.0，1.0）更轻更低。在此处而非静态字段中创建，这样加载本类（其 id 会被
        // RoleItemCooldownNominals 等表读取）时不会触及 SoundEvents。
        BlockSoundGroup sounds = new BlockSoundGroup(
                0.6F, 0.55F,
                SoundEvents.BLOCK_WOOL_BREAK,
                SoundEvents.BLOCK_WOOL_STEP,
                SoundEvents.BLOCK_WOOL_PLACE,
                SoundEvents.BLOCK_WOOL_HIT,
                SoundEvents.BLOCK_WOOL_FALL
        );
        dampCarpet = registerWithItem(DAMP_CARPET_ID,
                new CarpetBlock(AbstractBlock.Settings.copy(Blocks.BROWN_CARPET).sounds(sounds)));
        dampCarpetBlock = registerWithItem(DAMP_CARPET_BLOCK_ID,
                new Block(AbstractBlock.Settings.copy(Blocks.BROWN_WOOL).sounds(sounds)));
    }

    public static Block dampCarpet() {
        return dampCarpet;
    }

    public static Block dampCarpetBlock() {
        return dampCarpetBlock;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Station timetable / 车站时刻表
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The map-maker timetable block, its block item and the pocket watch that gives the same reading (see
     * ScheduleBlock). Registered from SparkDlcItems.registerRoleItems(), after every existing item, so earlier raw ids
     * keep their order. No listener: the reading cooldown is the watch's item cooldown.
     * 供地图作者使用的时刻表方块、其方块物品，以及给出同样读数的怀表（见 ScheduleBlock）。由
     * SparkDlcItems.registerRoleItems() 在所有既有物品之后注册，保持既有注册顺序。没有监听器：读数冷却就是怀表的物品冷却。
     */

    public static final Identifier SCHEDULE_ID = SparkDLC.id("schedule");
    public static final Identifier SCHEDULE_WATCH_ID = SparkDLC.id("schedule_watch");

    private static Block schedule;
    private static Item scheduleWatch;

    public static synchronized void registerSchedule() {
        if (schedule != null) {
            return;
        }
        schedule = registerWithItem(SCHEDULE_ID, new ScheduleBlock(AbstractBlock.Settings.copy(Blocks.OAK_PLANKS)));
        scheduleWatch = Registry.register(
                Registries.ITEM,
                SCHEDULE_WATCH_ID,
                new ScheduleWatchItem(ScheduleWatchItem.createSettings())
        );
    }

    public static Block schedule() {
        if (schedule == null) {
            throw new IllegalStateException("SparkDLC timetable is not registered yet");
        }
        return schedule;
    }

    public static Item scheduleWatch() {
        if (scheduleWatch == null) {
            throw new IllegalStateException("SparkDLC timetable is not registered yet");
        }
        return scheduleWatch;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Vending machine / 售货机
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The map-maker vending machine (owner 2026-12-01): two blocks tall, its goods and prices set by a creative-mode
     * operator, bought by players during a round (see block.vending.VendingMachineService). A map fixture like the
     * sabotage blocks: unbreakable outside creative, no drops. Its own block entity type keeps the goods in the saved
     * chunk. Registered from SparkDlcItems.registerRoleItems(), after every existing item, so earlier raw ids keep
     * their order.
     * 供地图作者使用的售货机（所有者 2026-12-01）：两格高，货品与价格由创造模式管理员设置，玩家在对局中购买（见
     * block.vending.VendingMachineService）。与破坏系统的设施一样是地图设施：创造模式以外无法破坏，不掉落。它自己的方块
     * 实体类型把货品保存在区块里。由 SparkDlcItems.registerRoleItems() 在所有既有物品之后注册，保持既有注册顺序。
     */

    public static final Identifier VENDING_MACHINE_ID = SparkDLC.id("vending_machine");

    private static Block vendingMachine;

    public static synchronized void registerVendingMachine() {
        if (vendingMachine != null) {
            return;
        }
        Block machine = Registry.register(Registries.BLOCK, VENDING_MACHINE_ID, new VendingMachineBlock(
                AbstractBlock.Settings.create()
                        .mapColor(MapColor.DARK_CRIMSON)
                        .strength(-1.0F, 3_600_000.0F)
                        .sounds(BlockSoundGroup.METAL)
                        .nonOpaque()
                        .dropsNothing()
                        .pistonBehavior(PistonBehavior.BLOCK)));
        SparkDlcBlockEntities.registerVendingMachine(machine);
        Registry.register(Registries.ITEM, VENDING_MACHINE_ID, new BlockItem(machine, new Item.Settings()));
        vendingMachine = machine;
    }

    public static Block vendingMachine() {
        if (vendingMachine == null) {
            throw new IllegalStateException("SparkDLC vending machine is not registered yet");
        }
        return vendingMachine;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Teleport blocks / 传送方块
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The map-maker teleport pad and landing and the linker that joins them (owner 2026-12-14): a player who stands on
     * a linked pad is moved onto its landing (one way) or its partner pad (both ways), see
     * block.teleport.TeleportPadService. Map fixtures like the sabotage blocks: unbreakable outside creative, no drops.
     * The pad's own block entity type keeps the link in the saved chunk as an offset, so templates and their match
     * copies keep it. Registered from SparkDlcItems.registerRoleItems(), after every existing item, so earlier raw ids
     * keep their order.
     * 供地图作者使用的传送点、落点以及把两者绑在一起的绑定器（所有者 2026-12-14）：站上已绑定传送点的玩家会被移到其落点（单向）
     * 或配对传送点（双向），见 block.teleport.TeleportPadService。与破坏系统的设施一样是地图设施：创造模式以外无法破坏，不掉落。
     * 传送点自己的方块实体类型把绑定以偏移形式保存在区块里，因此模板及其对局副本都保留绑定。由
     * SparkDlcItems.registerRoleItems() 在所有既有物品之后注册，保持既有注册顺序。
     */

    public static final Identifier TELEPORT_PAD_ID = SparkDLC.id("teleport_pad");
    public static final Identifier TELEPORT_LANDING_ID = SparkDLC.id("teleport_landing");
    public static final Identifier TELEPORT_LINKER_ID = SparkDLC.id("teleport_linker");

    private static Block teleportPad;
    private static Block teleportLanding;
    private static Item teleportLinker;

    public static synchronized void registerTeleportBlocks() {
        if (teleportPad != null) {
            return;
        }
        Block pad = Registry.register(Registries.BLOCK, TELEPORT_PAD_ID, new TeleportPadBlock(teleportSettings()));
        SparkDlcBlockEntities.registerTeleportPad(pad);
        Registry.register(Registries.ITEM, TELEPORT_PAD_ID, new BlockItem(pad, new Item.Settings()));
        teleportLanding = registerWithItem(TELEPORT_LANDING_ID, new TeleportLandingBlock(teleportSettings()));
        teleportLinker = Registry.register(Registries.ITEM, TELEPORT_LINKER_ID,
                new TeleportLinkerItem(TeleportLinkerItem.createSettings()));
        teleportPad = pad;
    }

    private static AbstractBlock.Settings teleportSettings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.IRON_GRAY)
                .strength(-1.0F, 3_600_000.0F)
                .sounds(BlockSoundGroup.METAL)
                .dropsNothing()
                .pistonBehavior(PistonBehavior.BLOCK);
    }

    public static Block teleportPad() {
        if (teleportPad == null) {
            throw new IllegalStateException("SparkDLC teleport blocks are not registered yet");
        }
        return teleportPad;
    }

    public static Block teleportLanding() {
        if (teleportLanding == null) {
            throw new IllegalStateException("SparkDLC teleport blocks are not registered yet");
        }
        return teleportLanding;
    }

    public static Item teleportLinker() {
        if (teleportLinker == null) {
            throw new IllegalStateException("SparkDLC teleport blocks are not registered yet");
        }
        return teleportLinker;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Incense burner / 香炉
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The map-maker incense burner (owner 2026-12-16): the bronze censer of the Rain-Prayer Village's altar as a block
     * of its own, decoration only. A map fixture like the sabotage blocks: unbreakable outside creative, no drops.
     * Registered from SparkDlcItems.registerRoleItems(), after every existing item, so earlier raw ids keep their
     * order.
     * 供地图作者使用的香炉（所有者 2026-12-16）：祈雨村祭坛上的青铜香炉，单独成为一个方块，只作装饰。与破坏系统的设施一样是
     * 地图设施：创造模式以外无法破坏，不掉落。由 SparkDlcItems.registerRoleItems() 在所有既有物品之后注册，保持既有注册顺序。
     */

    public static final Identifier INCENSE_BURNER_ID = SparkDLC.id("incense_burner");

    /** The light of its three burning sticks: that of three vanilla candles. / 三支燃香的亮度：与三支原版蜡烛相同。 */
    private static final int INCENSE_BURNER_LIGHT = 9;

    private static Block incenseBurner;

    public static synchronized void registerIncenseBurner() {
        if (incenseBurner != null) {
            return;
        }
        incenseBurner = registerWithItem(INCENSE_BURNER_ID, new IncenseBurnerBlock(
                fixtureSettings().mapColor(MapColor.ORANGE).luminance(state -> INCENSE_BURNER_LIGHT)));
    }

    public static Block incenseBurner() {
        if (incenseBurner == null) {
            throw new IllegalStateException("SparkDLC incense burner is not registered yet");
        }
        return incenseBurner;
    }
}
