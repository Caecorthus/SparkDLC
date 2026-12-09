/*
 * Derived from StarRailExpress YouluSmokeBallEntity (the Barbarian's branch) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.network.EntityTrackerEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The smoke ball left by the Barbarian's Smoke Breath (owner 2026-12-09): a still, untouchable entity that lives
 * {@link BarbarianRules#SMOKE_TICKS} of an ACTIVE round and every {@link BarbarianRules#SMOKE_EFFECT_INTERVAL_TICKS}
 * renews vanilla Blindness on everyone {@link BarbarianSmokeRules#blinds} says, the Barbarian included. The radius and
 * the lifetime are tracked for the renderer and the client's "no instinct inside" gate; the caster's UUID is a
 * server-only field (nobody learns from the entity who breathed), used only to pass the caster as the effect's source
 * so Wraith isolation holds. The age travels in the spawn packet, so a client that starts tracking the ball late draws
 * it at its real age. Never saved, never summoned; it stands still during a time stop like every entity (it is simply
 * not ticked) and is swept at round end by {@link BarbarianSmokeService}.
 * 野人烟雾吐息留下的烟雾球（所有者 2026-12-09）：静止、不可触碰的实体，在 ACTIVE 回合中存在 {@link BarbarianRules#SMOKE_TICKS}，
 * 每 {@link BarbarianRules#SMOKE_EFFECT_INTERVAL_TICKS} 为 {@link BarbarianSmokeRules#blinds} 认定的所有人（包括野人自己）刷新
 * 原版失明。半径与寿命会同步，供渲染器与客户端“烟雾内无本能”的拦截使用；施放者 UUID 是仅服务端的字段（无人能从实体得知是谁吐的），
 * 只用于把施放者作为效果来源传入，使冤魂隔离成立。年龄随生成包发送，因此较晚开始追踪烟雾球的客户端会按其真实年龄绘制。从不存盘、
 * 不可召唤；时停期间与所有实体一样静止（只是不被 tick），并在回合结束时由 {@link BarbarianSmokeService} 清扫。
 */
public class BarbarianSmokeEntity extends Entity {
    /** Blocks; also what "inside" means on the client. / 格；客户端也据此判断“在烟雾内”。 */
    private static final TrackedData<Float> RADIUS =
            DataTracker.registerData(BarbarianSmokeEntity.class, TrackedDataHandlerRegistry.FLOAT);
    /** Ticks; the renderer's dissipation runs against it. / 刻；渲染器的消散进度以此为准。 */
    private static final TrackedData<Integer> MAX_LIFETIME =
            DataTracker.registerData(BarbarianSmokeEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** The ball is drawn to 96 blocks whatever its box. / 无论碰撞箱大小，烟雾球都渲染到 96 格。 */
    private static final double RENDER_DISTANCE_SQUARED = 96.0 * 96.0;
    /**
     * The dissipating ball grows to 2.8 radii and rises 2 blocks (see the renderer), so the visibility box covers that.
     * 消散中的烟雾球会膨胀到 2.8 倍半径并上升 2 格（见渲染器），可见包围盒需覆盖这一范围。
     */
    private static final double VISIBILITY_RADIUS_FACTOR = 3.0D;
    private static final double VISIBILITY_RISE = 2.0D;
    private static final int CLIENT_PARTICLES_PER_TICK = 3;

    @Nullable
    private UUID caster;
    private int livedTicks;

    public BarbarianSmokeEntity(EntityType<? extends BarbarianSmokeEntity> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    /**
     * Server only: leaves a ball of the role's radius and lifetime at the caster's feet plus
     * {@link BarbarianRules#SMOKE_Y_OFFSET}. Null when the world refused the entity.
     * 仅服务端：在施放者脚底上方 {@link BarbarianRules#SMOKE_Y_OFFSET} 处留下一个按职业半径与寿命的烟雾球。世界拒绝该实体时返回 null。
     */
    @Nullable
    public static BarbarianSmokeEntity spawn(ServerWorld world, ServerPlayerEntity caster) {
        BarbarianSmokeEntity smoke = new BarbarianSmokeEntity(SparkDlcEntities.barbarianSmoke(), world);
        smoke.caster = caster.getUuid();
        smoke.dataTracker.set(RADIUS, BarbarianRules.SMOKE_RADIUS);
        smoke.dataTracker.set(MAX_LIFETIME, BarbarianRules.SMOKE_TICKS);
        smoke.setPosition(caster.getX(), caster.getY() + BarbarianRules.SMOKE_Y_OFFSET, caster.getZ());
        return world.spawnEntity(smoke) ? smoke : null;
    }

    /** Round-edge sweep of every smoke ball in one world. / 对局边界清扫某世界的所有烟雾球。 */
    public static void discardAll(ServerWorld world) {
        for (BarbarianSmokeEntity smoke : world.getEntitiesByType(
                TypeFilter.instanceOf(BarbarianSmokeEntity.class), EntityPredicates.VALID_ENTITY)) {
            smoke.discard();
        }
    }

    /** Both sides. / 双端。 */
    public float radius() {
        return dataTracker.get(RADIUS);
    }

    /** Both sides. / 双端。 */
    public int maxLifetime() {
        return dataTracker.get(MAX_LIFETIME);
    }

    /** Ticks this ball has lived; on a client, seeded from the spawn packet. / 已存在的刻数；客户端由生成包初始化。 */
    public int livedTicks() {
        return livedTicks;
    }

    /** Both sides: whether {@code eyes} are inside the ball. / 双端：{@code eyes} 是否在烟雾球内。 */
    public boolean contains(Vec3d eyes) {
        return BarbarianSmokeRules.inside(eyes.squaredDistanceTo(getPos()), radius());
    }

    @Override
    public void tick() {
        super.tick();
        livedTicks++;
        if (!(getWorld() instanceof ServerWorld world)) {
            spawnClientParticles();
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || BarbarianSmokeRules.expired(livedTicks, maxLifetime())) {
            discard();
            return;
        }
        if (BarbarianSmokeRules.renewsEffect(livedTicks)) {
            blindPlayersInside(world, game);
        }
    }

    private void blindPlayersInside(ServerWorld world, GameWorldComponent game) {
        double radius = radius();
        // Only the caster while online is a known actor (living or dead), as for the area grenades.
        // 只有在线的施放者才是已知的行为人（无论存活与否），与范围手雷相同。
        ServerPlayerEntity actor = caster != null && world.getPlayerByUuid(caster) instanceof ServerPlayerEntity online
                ? online : null;
        boolean actorVendetta = actor != null && VendettaInteractionService.isActiveVendetta(actor);
        // Eyes decide, so the search box is taller than the ball by a player's height.
        // 以眼睛为准，因此搜索范围比烟雾球高出一名玩家的身高。
        Box search = new Box(getPos(), getPos()).expand(radius, radius + 2.0D, radius);
        for (ServerPlayerEntity target : world.getEntitiesByClass(ServerPlayerEntity.class, search, p -> true)) {
            boolean self = target == actor;
            if (!BarbarianSmokeRules.blinds(
                    RoundParticipants.ROLE_HOLDER.test(target, game),
                    contains(target.getEyePos()),
                    SparkTraitsApi.isLastEscapeActive(target),
                    self,
                    actor != null,
                    actorVendetta,
                    VendettaInteractionService.isActiveVendetta(target),
                    !self && actor != null && VendettaInteractionService.isExactPair(actor, target))) {
                continue;
            }
            // StarRailExpress's flags: ambient, no particles, icon shown. The caster is the effect's source, so the
            // Wraith safety net (WraithStatusEffectMixin) can tell who breathed.
            // 与 StarRailExpress 相同的标志：环境效果、无粒子、显示图标。施放者作为效果来源，冤魂兜底规则
            // （WraithStatusEffectMixin）据此判断是谁吐的。
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS,
                    BarbarianRules.SMOKE_EFFECT_TICKS, 0, true, false, true), actor);
        }
    }

    /** A few vanilla smoke particles drifting inside the ball, as StarRailExpress. / 烟雾球内飘散少量原版烟雾粒子。 */
    private void spawnClientParticles() {
        double spread = radius() * 0.8D;
        for (int i = 0; i < CLIENT_PARTICLES_PER_TICK; i++) {
            getWorld().addParticle(ParticleTypes.SMOKE,
                    getX() + (random.nextDouble() * 2.0D - 1.0D) * spread,
                    getY() + (random.nextDouble() * 2.0D - 1.0D) * spread,
                    getZ() + (random.nextDouble() * 2.0D - 1.0D) * spread,
                    0.0D, 0.01D, 0.0D);
        }
    }

    // ---- Age in the spawn packet / 年龄随生成包发送 ----

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket(EntityTrackerEntry entityTrackerEntry) {
        return new EntitySpawnS2CPacket(this, entityTrackerEntry, livedTicks);
    }

    @Override
    public void onSpawnPacket(EntitySpawnS2CPacket packet) {
        super.onSpawnPacket(packet);
        livedTicks = Math.max(0, packet.getEntityData());
    }

    // ---- Untouchable, never an obstacle / 不可触碰、从不阻挡 ----

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isImmuneToExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    protected MoveEffect getMoveEffect() {
        return MoveEffect.NONE;
    }

    @Override
    public boolean canUsePortals(boolean allowVehicles) {
        return false;
    }

    @Override
    public boolean doesRenderOnFire() {
        return false;
    }

    // ---- Rendering bounds / 渲染范围 ----

    /**
     * The ball is far larger than the entity's half-block box, so frustum culling uses the ball (grown and risen as it
     * dissipates), not the box.
     * 烟雾球远大于实体半格的碰撞箱，因此视锥剔除按烟雾球（含消散时的膨胀与上升）而不是碰撞箱计算。
     */
    @Override
    public Box getVisibilityBoundingBox() {
        double reach = radius() * VISIBILITY_RADIUS_FACTOR;
        return new Box(getPos(), getPos()).expand(reach).stretch(0.0D, VISIBILITY_RISE, 0.0D);
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < RENDER_DISTANCE_SQUARED;
    }

    // ---- Persistence: never saved / 持久化：从不存盘 ----

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(RADIUS, BarbarianRules.SMOKE_RADIUS);
        builder.add(MAX_LIFETIME, BarbarianRules.SMOKE_TICKS);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
