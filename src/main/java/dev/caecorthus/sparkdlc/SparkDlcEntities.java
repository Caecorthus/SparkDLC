package dev.caecorthus.sparkdlc;

import dev.caecorthus.sparkdlc.entity.AromaOrbEntity;
import dev.caecorthus.sparkdlc.entity.BananaPeelEntity;
import dev.caecorthus.sparkdlc.entity.CapsuleEntity;
import dev.caecorthus.sparkdlc.entity.CaptureDeviceEntity;
import dev.caecorthus.sparkdlc.entity.CoolingOilEntity;
import dev.caecorthus.sparkdlc.entity.DroneEntity;
import dev.caecorthus.sparkdlc.entity.M67GrenadeEntity;
import dev.caecorthus.sparkdlc.entity.NinjaGrapplingHookEntity;
import dev.caecorthus.sparkdlc.entity.NinjaShurikenEntity;
import dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity;
import dev.caecorthus.sparkdlc.entity.PartygoerEntity;
import dev.caecorthus.sparkdlc.entity.PlantedBombEntity;
import dev.caecorthus.sparkdlc.entity.RealityAnchorEntity;
import dev.caecorthus.sparkdlc.entity.SphinxHaoFistEntity;
import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import dev.caecorthus.sparkdlc.entity.TaotieHeadEntity;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseProjectileEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScanner;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScannerEntity;
import dev.caecorthus.sparkdlc.entity.TomatoProjectileEntity;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeBookFangEntity;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeMischiefPencilEntity;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeShopRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * The entity types of the mod that have no role registry of their own (a role with several entities keeps its
 * {@code <Role>Entities} class). Each part registers through its own method, at the moment it always did.
 * 本模组中没有独立职业注册类的实体类型（拥有多个实体的职业保留各自的 {@code <Role>Entities} 类）。每个部分通过自己的方法、
 * 在一贯的时刻注册。
 */
public final class SparkDlcEntities {
    private SparkDlcEntities() {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Role kit entities / 职业套件实体
    // ---------------------------------------------------------------------------------------------------------------

    public static final Identifier CAPSULE_ID = SparkDLC.id("capsule");
    public static final Identifier CAPTURE_DEVICE_ID = SparkDLC.id("capture_device");
    public static final Identifier M67_ID = SparkDLC.id("m67");
    public static final Identifier COOLING_OIL_ID = SparkDLC.id("cooling_oil");
    public static final Identifier AROMA_ORB_ID = SparkDLC.id("aroma_orb");
    public static final Identifier GRENADE_DRONE_ID = SparkDLC.id("grenade_drone");
    public static final Identifier BOMB_DRONE_ID = SparkDLC.id("bomb_drone");
    public static final Identifier TAOTIE_HEAD_ID = SparkDLC.id("taotie_head");
    public static final Identifier PARTYGOER_ID = SparkDLC.id("partygoer");
    public static final Identifier REALITY_ANCHOR_ID = SparkDLC.id("reality_anchor");
    private static EntityType<M67GrenadeEntity> m67;
    private static EntityType<CapsuleEntity> capsule;
    private static EntityType<CaptureDeviceEntity> captureDevice;
    private static EntityType<CoolingOilEntity> coolingOil;
    private static EntityType<AromaOrbEntity> aromaOrb;
    private static EntityType<DroneEntity> grenadeDrone;
    private static EntityType<DroneEntity> bombDrone;
    private static EntityType<TaotieHeadEntity> taotieHead;
    private static EntityType<PartygoerEntity> partygoer;
    private static EntityType<RealityAnchorEntity> realityAnchor;
    private static boolean roleKitEntitiesRegistered;

    public static synchronized void registerRoleKitEntities() {
        if (roleKitEntitiesRegistered) {
            return;
        }
        capsule = Registry.register(
                Registries.ENTITY_TYPE,
                CAPSULE_ID,
                EntityType.Builder.<CapsuleEntity>create(CapsuleEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .build(CAPSULE_ID.toString())
        );
        captureDevice = Registry.register(
                Registries.ENTITY_TYPE,
                CAPTURE_DEVICE_ID,
                EntityType.Builder.<CaptureDeviceEntity>create(CaptureDeviceEntity::new, SpawnGroup.MISC)
                        .dimensions(0.35F, 0.08F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(10)
                        .build(CAPTURE_DEVICE_ID.toString())
        );
        m67 = Registry.register(
                Registries.ENTITY_TYPE,
                M67_ID,
                EntityType.Builder.<M67GrenadeEntity>create(M67GrenadeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(1)
                        .disableSaving()
                        .disableSummon()
                        .build(M67_ID.toString())
        );
        coolingOil = Registry.register(
                Registries.ENTITY_TYPE,
                COOLING_OIL_ID,
                EntityType.Builder.<CoolingOilEntity>create(CoolingOilEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .disableSummon()
                        .build(COOLING_OIL_ID.toString())
        );
        aromaOrb = Registry.register(
                Registries.ENTITY_TYPE,
                AROMA_ORB_ID,
                EntityType.Builder.<AromaOrbEntity>create(AromaOrbEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .disableSummon()
                        .build(AROMA_ORB_ID.toString())
        );
        // Transient round entities; tracked every tick for smooth remote flight. Range is widened further for the
        // pilot by the drone streaming hooks.
        // 临时回合实体；每刻追踪以保证远端飞行平滑。驾驶者的追踪范围由无人机串流钩子进一步放宽。
        grenadeDrone = Registry.register(
                Registries.ENTITY_TYPE,
                GRENADE_DRONE_ID,
                EntityType.Builder.<DroneEntity>create(DroneEntity::new, SpawnGroup.MISC)
                        .dimensions(0.7F, 0.3F)
                        .maxTrackingRange(16)
                        .trackingTickInterval(1)
                        .alwaysUpdateVelocity(true)
                        .disableSaving()
                        .disableSummon()
                        .build(GRENADE_DRONE_ID.toString())
        );
        bombDrone = Registry.register(
                Registries.ENTITY_TYPE,
                BOMB_DRONE_ID,
                EntityType.Builder.<DroneEntity>create(DroneEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 0.3F)
                        .maxTrackingRange(16)
                        .trackingTickInterval(1)
                        .alwaysUpdateVelocity(true)
                        .disableSaving()
                        .disableSummon()
                        .build(BOMB_DRONE_ID.toString())
        );
        // Transient round projectile; tracked every tick with velocity so remote clients can follow its homing.
        // 临时回合弹射物；每刻追踪并同步速度，使远端客户端能跟上其追踪转向。
        taotieHead = Registry.register(
                Registries.ENTITY_TYPE,
                TAOTIE_HEAD_ID,
                EntityType.Builder.<TaotieHeadEntity>create(TaotieHeadEntity::new, SpawnGroup.MISC)
                        .dimensions(0.5F, 0.5F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(1)
                        .alwaysUpdateVelocity(true)
                        .disableSaving()
                        .disableSummon()
                        .build(TAOTIE_HEAD_ID.toString())
        );
        // The Party Animal's summoned zombie: a round-only mob moved by its own brain, tracked every tick so the carry
        // looks smooth. / 派对狂召唤的僵尸：仅存在于本局、由自身大脑驱动的生物；每刻追踪，扛人画面才流畅。
        partygoer = Registry.register(
                Registries.ENTITY_TYPE,
                PARTYGOER_ID,
                EntityType.Builder.<PartygoerEntity>create(PartygoerEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 1.95F)
                        .eyeHeight(1.74F)
                        .maxTrackingRange(10)
                        .trackingTickInterval(1)
                        .makeFireImmune()
                        .disableSaving()
                        .disableSummon()
                        .build(PARTYGOER_ID.toString())
        );
        FabricDefaultAttributeRegistry.register(partygoer, PartygoerEntity.createAttributes());
        // Reality stabilization anchor: a static, saved entity; its NBT carries its own light block and its match.
        // 现实稳定锚：静态、会存盘的实体；其 NBT 记录自己的光源方块与所属对局。
        realityAnchor = Registry.register(
                Registries.ENTITY_TYPE,
                REALITY_ANCHOR_ID,
                EntityType.Builder.<RealityAnchorEntity>create(RealityAnchorEntity::new, SpawnGroup.MISC)
                        .dimensions(0.5F, 0.5F)
                        .maxTrackingRange(16)
                        .trackingTickInterval(20)
                        .build(REALITY_ANCHOR_ID.toString())
        );
        roleKitEntitiesRegistered = true;
    }

    public static EntityType<M67GrenadeEntity> m67() {
        if (m67 == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return m67;
    }

    public static EntityType<CapsuleEntity> capsule() {
        if (capsule == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return capsule;
    }

    public static EntityType<RealityAnchorEntity> realityAnchor() {
        if (realityAnchor == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return realityAnchor;
    }

    public static EntityType<CaptureDeviceEntity> captureDevice() {
        if (captureDevice == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return captureDevice;
    }

    public static EntityType<CoolingOilEntity> coolingOil() {
        if (coolingOil == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return coolingOil;
    }

    public static EntityType<AromaOrbEntity> aromaOrb() {
        if (aromaOrb == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return aromaOrb;
    }

    public static EntityType<DroneEntity> grenadeDrone() {
        if (grenadeDrone == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return grenadeDrone;
    }

    public static EntityType<DroneEntity> bombDrone() {
        if (bombDrone == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return bombDrone;
    }

    public static EntityType<TaotieHeadEntity> taotieHead() {
        if (taotieHead == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return taotieHead;
    }

    public static EntityType<PartygoerEntity> partygoer() {
        if (partygoer == null) {
            throw new IllegalStateException("SparkDLC role kit entities are not registered yet");
        }
        return partygoer;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Entities of the mod's own roles that have no role registry of their own / 本模组自有职业中没有独立注册类的实体
    // ---------------------------------------------------------------------------------------------------------------

    public static final Identifier NINJA_SHURIKEN_ID = SparkDLC.id("ninja_shuriken");
    public static final Identifier MAGICIAN_PLAYBACK_ID = SparkDLC.id("magician_playback");
    public static final Identifier NINJA_GRAPPLING_HOOK_ID = SparkDLC.id("ninja_grappling_hook");
    public static final Identifier SPHINX_HAO_FIST_ID = SphinxHaoRules.FIST_ENTITY_ID;
    public static final Identifier BANANA_PEEL_ID = SparkDLC.id("banana_peel");
    public static final Identifier STATIC_ROPE_ID = SparkDLC.id("static_rope");
    public static final Identifier NOOSE_ID = NooseRules.ENTITY_ID;
    public static final Identifier NOOSE_PROJECTILE_ID = NooseRules.PROJECTILE_ENTITY_ID;
    public static final Identifier NATSUME_BOOK_FANG_ID = SparkDLC.id("natsume_book_fang");
    public static final Identifier NATSUME_MISCHIEF_PENCIL_ID = NatsumeShopRules.MISCHIEF_ID;
    /** The thrown Throwing Knife (2026-12-08). / 投出的飞刀（2026-12-08）。 */
    public static final Identifier THROWING_KNIFE_ID = SparkDLC.id("throwing_knife");
    /** The thrown Slime and Incendiary Grenades (2026-12-08). / 投出的粘液弹与燃烧弹（2026-12-08）。 */
    public static final Identifier SLIME_GRENADE_ID = SparkDLC.id("slime_grenade");
    public static final Identifier INCENDIARY_GRENADE_ID = SparkDLC.id("incendiary_grenade");
    /** The Effigy ghost art's decoy (2026-12-09). / 替身草人诡物的诱饵（2026-12-09）。 */
    public static final Identifier SACK_GHOST_EFFIGY_ID = SackGhostRules.EFFIGY_ENTITY_ID;
    /** The smoke ball of the Barbarian's Smoke Breath (2026-12-09). / 野人烟雾吐息的烟雾球（2026-12-09）。 */
    public static final Identifier BARBARIAN_SMOKE_ID = SparkDLC.id("barbarian_smoke");
    /** A thrown Tomato (2026-12-09). / 投出的西红柿（2026-12-09）。 */
    public static final Identifier TOMATO_ID = SparkDLC.id("tomato");
    /** The demolition mode's planted bomb (owner 2026-12-06). / 爆破模式中已安放的炸弹（所有者 2026-12-06）。 */
    public static final Identifier PLANTED_BOMB_ID = SparkDLC.id("planted_bomb");

    private static EntityType<NinjaShurikenEntity> ninjaShuriken;
    private static EntityType<MagicianPlaybackEntity> magicianPlayback;
    private static EntityType<NinjaGrapplingHookEntity> ninjaGrapplingHook;
    private static EntityType<SphinxHaoFistEntity> sphinxHaoFist;
    private static EntityType<BananaPeelEntity> bananaPeel;
    private static EntityType<StaticRopeEntity> staticRope;
    private static EntityType<NooseEntity> noose;
    private static EntityType<NooseProjectileEntity> nooseProjectile;
    private static EntityType<NatsumeBookFangEntity> natsumeBookFang;
    private static EntityType<NatsumeMischiefPencilEntity> natsumeMischiefPencil;
    private static EntityType<ThrowingKnifeEntity> throwingKnife;
    private static EntityType<AreaGrenadeEntity> slimeGrenade;
    private static EntityType<AreaGrenadeEntity> incendiaryGrenade;
    private static EntityType<SackGhostEffigyEntity> sackGhostEffigy;
    private static EntityType<BarbarianSmokeEntity> barbarianSmoke;
    private static EntityType<TomatoProjectileEntity> tomatoProjectile;
    private static EntityType<SeekerScannerEntity> reconScanner;
    private static EntityType<SeekerScannerEntity> detectionDevice;
    private static EntityType<PlantedBombEntity> plantedBomb;
    private static boolean roleEntitiesRegistered;

    public static synchronized void registerRoleEntities() {
        if (roleEntitiesRegistered) {
            return;
        }
        ninjaShuriken = Registry.register(
                Registries.ENTITY_TYPE,
                NINJA_SHURIKEN_ID,
                EntityType.Builder.<NinjaShurikenEntity>create(NinjaShurikenEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(1)
                        .build(NINJA_SHURIKEN_ID.toString())
        );
        // 播放体是可追踪的非生物实体；服务端只用它承载轨迹，伤害由魔术师管理器显式处理。
        magicianPlayback = Registry.register(
                Registries.ENTITY_TYPE,
                MAGICIAN_PLAYBACK_ID,
                EntityType.Builder.<MagicianPlaybackEntity>create(MagicianPlaybackEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 1.8F)
                        .maxTrackingRange(92)
                        .trackingTickInterval(1)
                        // 皮套是 LivingEntity 子类，不应被存档持久化；播放结束后由管理器负责清理。
                        .disableSaving()
                        // Only the playback manager spawns puppets; /summon would create an ownerless puppet.
                        // 只有回放管理器生成皮套；/summon 会产生无主皮套。
                        .disableSummon()
                        .build(MAGICIAN_PLAYBACK_ID.toString())
        );
        /*
         * 自定义 LivingEntity 必须有默认属性容器。自改版 NoellesRoles 在实体注册后
         * 显式执行了同样的注册；若缺失，开始播放时实体初始化会失败，客户端表现为
         * 点击播放没有任何反应，录制阶段则不受影响。
         */
        FabricDefaultAttributeRegistry.register(
                magicianPlayback,
                MagicianPlaybackEntity.createAttributes()
        );
        // A plain Entity, never a ProjectileEntity, so projectile-only hooks never see it; one hook cycle, never saved.
        // 普通 Entity 而非 ProjectileEntity，只针对投射物的钩子不会处理它；只存活一次钩爪循环，从不保存。
        ninjaGrapplingHook = Registry.register(
                Registries.ENTITY_TYPE,
                NINJA_GRAPPLING_HOOK_ID,
                EntityType.Builder.<NinjaGrapplingHookEntity>create(NinjaGrapplingHookEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(1)
                        .disableSaving()
                        // Only a thrown item owns a hook; /summon would create an ownerless one.
                        // 只有投出的物品拥有钩爪；/summon 会产生无主钩爪。
                        .disableSummon()
                        .build(NINJA_GRAPPLING_HOOK_ID.toString())
        );
        // Sphinx Hao spring fist: presentation only (the shot is a server hitscan), a plain Entity like the grappling
        // hook, one shot long, never saved; appended last.
        // 狮身豪的弹簧拳头：仅用于表现（射击是服务端即时射线），与钩爪一样是普通 Entity，只存在一次射击，从不保存；追加在最后。
        sphinxHaoFist = Registry.register(
                Registries.ENTITY_TYPE,
                SPHINX_HAO_FIST_ID,
                EntityType.Builder.<SphinxHaoFistEntity>create(SphinxHaoFistEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(1)
                        .disableSaving()
                        // Only a fired gun owns a fist; /summon would create an ownerless one.
                        // 只有开火的手枪拥有拳头；/summon 会产生无主拳头。
                        .disableSummon()
                        .makeFireImmune()
                        .build(SPHINX_HAO_FIST_ID.toString())
        );
        // The Fruit Vendor's banana peel on the floor (owner 2026-11-28, PR #16), appended last so every earlier raw
        // id keeps its place. A flat decal that does not move: a round sweeps its peels, so it is never saved.
        // 水果贩丢在地上的香蕉皮（所有者 2026-11-28，PR #16），追加在最后以保持既有 id。不会移动的贴地薄片：对局会清掉
        // 自己的果皮，因此从不存盘。
        bananaPeel = Registry.register(
                Registries.ENTITY_TYPE,
                BANANA_PEEL_ID,
                EntityType.Builder.<BananaPeelEntity>create(BananaPeelEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 0.06F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(20)
                        .disableSaving()
                        .build(BANANA_PEEL_ID.toString())
        );
        // The thrown or planted static rope (owner 2026-12-04), appended last so every earlier raw id keeps its place.
        // A plain Entity like the grappling hook: it lives 30 s at most, so it is never saved; the long tracking range
        // keeps a 30-block rope visible from the far end.
        // 投出或插下的包芯静力绳（所有者 2026-12-04），追加在最后以保持既有 id。与钩爪一样是普通 Entity：最多存在 30 秒，
        // 因此从不存盘；较大的追踪距离让 30 格长的绳子从另一端也看得见。
        staticRope = Registry.register(
                Registries.ENTITY_TYPE,
                STATIC_ROPE_ID,
                EntityType.Builder.<StaticRopeEntity>create(StaticRopeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(1)
                        .disableSaving()
                        // Only a used deployer owns a rope. / 只有使用过的放置器才产生绳索。
                        .disableSummon()
                        .makeFireImmune()
                        .build(STATIC_ROPE_ID.toString())
        );
        // 二阶堂希罗's Noose (owner 2026-12-04), appended last so every earlier raw id keeps its place. A Seeker device
        // subclass (it borrows the Seeker break pipeline), registered like the Seeker devices: never saved, never
        // summoned, swept at round end; tracked often enough that a hanged victim's lift looks smooth.
        // 二阶堂希罗的套绳（所有者 2026-12-04），追加在最后以保持既有 id。它是搜寻者设备的子类（借用搜寻者损坏管线），注册方式与
        // 搜寻者设备相同：从不存盘、不可召唤、回合结束时清扫；追踪频率足以让被吊者的提起过程平滑。
        noose = Registry.register(
                Registries.ENTITY_TYPE,
                NOOSE_ID,
                EntityType.Builder.<NooseEntity>create(NooseEntity::new, SpawnGroup.MISC)
                        .dimensions(NooseRules.BOX_SIZE, NooseRules.BOX_SIZE)
                        .maxTrackingRange(8)
                        .trackingTickInterval(2)
                        .disableSaving()
                        .disableSummon()
                        .build(NOOSE_ID.toString())
        );
        // The thrown Noose in flight (owner 2026-12-04), appended last. A snowball-sized item projectile tracked like
        // the other small throws; it lives one flight, so it is never saved or summoned.
        // 飞行中的投掷套绳（所有者 2026-12-04），追加在最后。与其他小型投掷物一样大小与追踪方式的物品投掷物；只存在一次飞行，
        // 因此从不存盘、不可召唤。
        nooseProjectile = Registry.register(
                Registries.ENTITY_TYPE,
                NOOSE_PROJECTILE_ID,
                EntityType.Builder.<NooseProjectileEntity>create(NooseProjectileEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .disableSummon()
                        .build(NOOSE_PROJECTILE_ID.toString())
        );
        // 夏目安安's book fang (owner 2026-12-04), appended last. Presentation only like the vanilla evoker fang it
        // copies (same box and tracking): the Book Fangs service decides the hits, so it lives about a second, is never
        // saved and cannot be summoned.
        // 夏目安安的书页尖牙（所有者 2026-12-04），追加在最后。与其仿照的原版唤魔者尖牙一样仅用于表现（相同的碰撞箱与追踪参数）：
        // 命中由书页尖牙服务判定，因此只存在约一秒，从不存盘，也不可召唤。
        natsumeBookFang = Registry.register(
                Registries.ENTITY_TYPE,
                NATSUME_BOOK_FANG_ID,
                EntityType.Builder.<NatsumeBookFangEntity>create(NatsumeBookFangEntity::new, SpawnGroup.MISC)
                        .dimensions(0.5F, 0.8F)
                        .maxTrackingRange(6)
                        .trackingTickInterval(2)
                        .disableSaving()
                        .disableSummon()
                        .build(NATSUME_BOOK_FANG_ID.toString())
        );
        // 夏目安安's placed Mischief pencil (owner 2026-12-04), appended last. A Seeker-style guest device (same small
        // box and tracking as the Seeker camera): it belongs to its round, so it is never saved and cannot be summoned.
        // 夏目安安放置的捣蛋鬼铅笔（所有者 2026-12-04），追加在最后。搜查者式的客体装置（与搜查者摄像头相同的小碰撞箱与追踪参数）：
        // 只属于其所在的对局，因此从不存盘，也不可召唤。
        natsumeMischiefPencil = Registry.register(
                Registries.ENTITY_TYPE,
                NATSUME_MISCHIEF_PENCIL_ID,
                EntityType.Builder.<NatsumeMischiefPencilEntity>create(NatsumeMischiefPencilEntity::new, SpawnGroup.MISC)
                        .dimensions(NatsumeMischiefPencilEntity.SIZE, NatsumeMischiefPencilEntity.SIZE)
                        .maxTrackingRange(8)
                        .trackingTickInterval(20)
                        .disableSaving()
                        .disableSummon()
                        .build(NATSUME_MISCHIEF_PENCIL_ID.toString())
        );
        // The thrown Throwing Knife (2026-12-08), appended last. Box and tracking of the shuriken (a thrown blade from
        // the same StarRailExpress entity), synced every tick so a fast knife is drawn where it is.
        // 投出的飞刀（2026-12-08），追加在最后。碰撞箱与追踪参数同手里剑（源自同一个 StarRailExpress 实体的投掷利刃），每刻同步，
        // 使快速飞行的飞刀画在它实际所在的位置。
        throwingKnife = Registry.register(
                Registries.ENTITY_TYPE,
                THROWING_KNIFE_ID,
                EntityType.Builder.<ThrowingKnifeEntity>create(ThrowingKnifeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(1)
                        .build(THROWING_KNIFE_ID.toString())
        );
        // The thrown Slime and Incendiary Grenades (2026-12-08), appended last: vanilla thrown-item tracking (snowball
        // box, 4-chunk range, 10-tick updates), as StarRailExpress registered them. They belong to their round, so
        // they are never saved.
        // 投出的粘液弹与燃烧弹（2026-12-08），追加在最后：原版投掷物追踪参数（雪球碰撞箱、4 区块范围、每 10 刻更新），与
        // StarRailExpress 的注册一致。它们只属于所在的对局，因此从不存盘。
        slimeGrenade = Registry.register(
                Registries.ENTITY_TYPE,
                SLIME_GRENADE_ID,
                EntityType.Builder.<AreaGrenadeEntity>create(AreaGrenadeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .build(SLIME_GRENADE_ID.toString())
        );
        incendiaryGrenade = Registry.register(
                Registries.ENTITY_TYPE,
                INCENDIARY_GRENADE_ID,
                EntityType.Builder.<AreaGrenadeEntity>create(AreaGrenadeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .build(INCENDIARY_GRENADE_ID.toString())
        );
        // The Effigy ghost art's decoy (owner 2026-12-09), appended after the grenades so earlier raw ids keep their
        // order. A LivingEntity with a player's size that only the art spawns; never saved, never summoned.
        // 替身草人诡物的诱饵（所有者 2026-12-09），追加在手雷之后，保持既有 id 顺序不变。玩家体型的 LivingEntity，只由诡物生成；
        // 从不保存，不可召唤。
        sackGhostEffigy = Registry.register(
                Registries.ENTITY_TYPE,
                SACK_GHOST_EFFIGY_ID,
                EntityType.Builder.<SackGhostEffigyEntity>create(SackGhostEffigyEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 1.8F)
                        .maxTrackingRange(16)
                        .trackingTickInterval(1)
                        .disableSaving()
                        .disableSummon()
                        .build(SACK_GHOST_EFFIGY_ID.toString())
        );
        // A custom LivingEntity needs its default attribute container (see the Magician puppet above).
        // 自定义 LivingEntity 必须有默认属性容器（见上方的魔术师皮套）。
        FabricDefaultAttributeRegistry.register(sackGhostEffigy, SackGhostEffigyEntity.createAttributes());
        // The Barbarian's smoke ball (2026-12-09), appended last: a still entity of its round, tracked to 8 chunks
        // (the ball has a radius of 6 blocks and seen from afar), never saved, never summoned. Its small box is not what is
        // drawn or what blinds: the tracked radius is.
        // 野人的烟雾球（2026-12-09），追加在最后：只属于所在对局的静止实体，追踪 8 区块（烟雾球半径 6 格，远处也要看得到），从不
        // 存盘，也不可召唤。绘制与致盲用的都不是它的小碰撞箱，而是同步的半径。
        barbarianSmoke = Registry.register(
                Registries.ENTITY_TYPE,
                BARBARIAN_SMOKE_ID,
                EntityType.Builder.<BarbarianSmokeEntity>create(BarbarianSmokeEntity::new, SpawnGroup.MISC)
                        .dimensions(0.5F, 0.5F)
                        .maxTrackingRange(8)
                        .trackingTickInterval(20)
                        .disableSaving()
                        .disableSummon()
                        .build(BARBARIAN_SMOKE_ID.toString())
        );
        // The thrown Tomato (2026-12-09), appended last: vanilla thrown-item box and tracking (the snowball's), never
        // saved: a tomato in the air belongs to its round.
        // 投出的西红柿（2026-12-09），追加在最后：原版投掷物的碰撞箱与追踪参数（同雪球），从不存盘：空中的西红柿只属于所在对局。
        tomatoProjectile = Registry.register(
                Registries.ENTITY_TYPE,
                TOMATO_ID,
                EntityType.Builder.<TomatoProjectileEntity>create(TomatoProjectileEntity::new, SpawnGroup.MISC)
                        .dimensions(0.25F, 0.25F)
                        .maxTrackingRange(4)
                        .trackingTickInterval(10)
                        .disableSaving()
                        .build(TOMATO_ID.toString())
        );
        // The Seeker's scanning gadgets (owner 2026-12-16), appended last: the recon scanner placed like the Seeker
        // camera, the detection device synced every tick because it flies. They belong to their round.
        // 搜寻者的探测道具（所有者 2026-12-16），追加在最后：侦查器像搜寻者摄像头一样放置；探测装置会飞行，因此每刻同步。它们只属于
        // 所在的对局。
        reconScanner = Registry.register(
                Registries.ENTITY_TYPE,
                SeekerRules.RECON_SCANNER_ID,
                EntityType.Builder.<SeekerScannerEntity>create(SeekerScannerEntity::recon, SpawnGroup.MISC)
                        .dimensions(SeekerScanner.RECON.size(), SeekerScanner.RECON.size())
                        .maxTrackingRange(SeekerRules.CAMERA_TRACKING_RANGE)
                        .trackingTickInterval(2)
                        .disableSaving()
                        .disableSummon()
                        .build(SeekerRules.RECON_SCANNER_ID.toString())
        );
        detectionDevice = Registry.register(
                Registries.ENTITY_TYPE,
                SeekerRules.DETECTION_DEVICE_ID,
                EntityType.Builder.<SeekerScannerEntity>create(SeekerScannerEntity::detector, SpawnGroup.MISC)
                        .dimensions(SeekerScanner.DETECTOR.size(), SeekerScanner.DETECTOR.size())
                        .maxTrackingRange(SeekerRules.CAMERA_TRACKING_RANGE)
                        .trackingTickInterval(1)
                        .disableSaving()
                        .disableSummon()
                        .build(SeekerRules.DETECTION_DEVICE_ID.toString())
        );
        // The demolition mode's planted bomb (owner 2026-12-06), appended last. It belongs to its round, whose
        // component keeps where it stands and puts it back, so it is never saved and cannot be summoned. Tracked far:
        // the attackers see it through walls from across the map.
        // 爆破模式中已安放的炸弹（所有者 2026-12-06），追加在最后。它只属于其所在的对局，对局组件记着它的位置并会把它放回去，
        // 因此从不存盘，也不可召唤。追踪距离很远：进攻方要隔着整张地图透视到它。
        plantedBomb = Registry.register(
                Registries.ENTITY_TYPE,
                PLANTED_BOMB_ID,
                EntityType.Builder.<PlantedBombEntity>create(PlantedBombEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6F, 0.6F)
                        .maxTrackingRange(16)
                        .trackingTickInterval(20)
                        .makeFireImmune()
                        .disableSaving()
                        .disableSummon()
                        .build(PLANTED_BOMB_ID.toString())
        );
        roleEntitiesRegistered = true;
    }

    public static EntityType<NinjaShurikenEntity> ninjaShuriken() {
        if (ninjaShuriken == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return ninjaShuriken;
    }

    public static EntityType<MagicianPlaybackEntity> magicianPlayback() {
        if (magicianPlayback == null) throw new IllegalStateException("SparkDLC role entities are not registered yet");
        return magicianPlayback;
    }

    public static EntityType<NinjaGrapplingHookEntity> ninjaGrapplingHook() {
        if (ninjaGrapplingHook == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return ninjaGrapplingHook;
    }

    public static EntityType<SphinxHaoFistEntity> sphinxHaoFist() {
        if (sphinxHaoFist == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return sphinxHaoFist;
    }

    public static EntityType<BananaPeelEntity> bananaPeel() {
        if (bananaPeel == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return bananaPeel;
    }

    public static EntityType<StaticRopeEntity> staticRope() {
        if (staticRope == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return staticRope;
    }

    public static EntityType<NooseEntity> noose() {
        if (noose == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return noose;
    }

    public static EntityType<NooseProjectileEntity> nooseProjectile() {
        if (nooseProjectile == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return nooseProjectile;
    }

    public static EntityType<NatsumeBookFangEntity> natsumeBookFang() {
        if (natsumeBookFang == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return natsumeBookFang;
    }

    public static EntityType<PlantedBombEntity> plantedBomb() {
        if (plantedBomb == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return plantedBomb;
    }

    public static EntityType<NatsumeMischiefPencilEntity> natsumeMischiefPencil() {
        if (natsumeMischiefPencil == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return natsumeMischiefPencil;
    }

    public static EntityType<ThrowingKnifeEntity> throwingKnife() {
        if (throwingKnife == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return throwingKnife;
    }

    public static EntityType<AreaGrenadeEntity> slimeGrenade() {
        if (slimeGrenade == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return slimeGrenade;
    }

    public static EntityType<AreaGrenadeEntity> incendiaryGrenade() {
        if (incendiaryGrenade == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return incendiaryGrenade;
    }

    /** The Effigy ghost art's decoy, {@code sparkdlc:sack_ghost_effigy}. / 替身草人诡物的诱饵。 */
    public static EntityType<SackGhostEffigyEntity> sackGhostEffigy() {
        if (sackGhostEffigy == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return sackGhostEffigy;
    }

    public static EntityType<TomatoProjectileEntity> tomatoProjectile() {
        if (tomatoProjectile == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return tomatoProjectile;
    }

    public static EntityType<BarbarianSmokeEntity> barbarianSmoke() {
        if (barbarianSmoke == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return barbarianSmoke;
    }

    public static EntityType<SeekerScannerEntity> reconScanner() {
        if (reconScanner == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return reconScanner;
    }

    public static EntityType<SeekerScannerEntity> detectionDevice() {
        if (detectionDevice == null) {
            throw new IllegalStateException("SparkDLC role entities are not registered yet");
        }
        return detectionDevice;
    }
}
