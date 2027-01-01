package dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastGeometry;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.gate.RiftGateEntity;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * A Mini Wither skull. NORMAL and BLESSED (a Conscience owner) fly at 1 block a tick for 3 s and burst into the 2x2x2
 * cube on the first player, puppet or block they meet; CRIMSON flies at 4 blocks a tick for 48 blocks and kills the
 * first player it meets (owner Q3/Q4). Skulls move in straight lines (no drag, no gravity), never save, and fly only
 * while the round is exactly ACTIVE.
 * 小凋灵的头颅。NORMAL 与 BLESSED（主人善良时）每刻 1 格、飞 3 秒，遇到第一个玩家、皮套或方块时在 2x2x2 立方体内爆炸；
 * CRIMSON 每刻 4 格、飞 48 格，杀死遇到的第一名玩家（所有者 Q3/Q4）。头颅直线飞行（无阻力、无重力），从不存盘，
 * 只在对局恰为 ACTIVE 时飞行。
 */
public class MiniWitherSkullEntity extends ThrownEntity {
    /** Synced for the renderer and trail. / 同步给渲染与尾迹。 */
    private static final TrackedData<Byte> KIND = DataTracker.registerData(MiniWitherSkullEntity.class,
            TrackedDataHandlerRegistry.BYTE);
    /** The margin vanilla projectile collision grows every entity box by. / 原版投射物碰撞为实体箱体增加的余量。 */
    private static final double PLAYER_HIT_MARGIN = 0.3;
    /** The faction core's action for player-owned projectiles. / 阵营核心对玩家发射物使用的行为 id。 */
    private static final Identifier PROJECTILE_ACTION = Identifier.of("sparkdlc", "projectile");
    private static final int CRIMSON_TRAIL_STEPS = 6;
    private static final DustParticleEffect CRIMSON_DUST = new DustParticleEffect(new Vector3f(0.85F, 0.1F, 0.08F),
            1.0F);

    public enum Kind {
        NORMAL,
        BLESSED,
        CRIMSON;

        static Kind byId(byte id) {
            Kind[] values = values();
            return id >= 0 && id < values.length ? values[id] : NORMAL;
        }
    }

    /** Server only, set at launch. / 仅服务端，发射时写入。 */
    @Nullable
    private ServerPlayerEntity shooter;
    private MiniWitherRules.Mode mode = MiniWitherRules.Mode.HOSTILE;
    private boolean impacted;
    /** Server only: the velocity a Rift Gate left the skull with this tick. / 仅服务端：本刻裂隙门留下的速度。 */
    @Nullable
    private Vec3d riftGateVelocity;

    public MiniWitherSkullEntity(EntityType<? extends MiniWitherSkullEntity> type, World world) {
        super(type, world);
    }

    /**
     * Spawns a skull at {@code from} flying straight toward {@code toward}. Only while the round is exactly ACTIVE.
     * 在 {@code from} 处生成一枚朝 {@code toward} 直线飞行的头颅。仅在对局恰为 ACTIVE 时。
     */
    public static boolean launch(ServerPlayerEntity owner, Kind kind, MiniWitherRules.Mode mode, Vec3d from,
                                 Vec3d toward) {
        if (owner == null || kind == null || from == null || toward == null
                || !(owner.getWorld() instanceof ServerWorld world) || !isRoundActive(world)) {
            return false;
        }
        Vec3d direction = toward.subtract(from);
        if (!(direction.lengthSquared() > 1.0E-6)) {
            direction = owner.getRotationVec(1.0F);
        }
        double speed = kind == Kind.CRIMSON ? MiniWitherRules.CRIMSON_SPEED : MiniWitherRules.SKULL_SPEED;
        MiniWitherSkullEntity skull = new MiniWitherSkullEntity(MiniWitherEntities.skull(), world);
        skull.setOwner(owner);
        skull.shooter = owner;
        skull.mode = mode == null ? MiniWitherRules.Mode.HOSTILE : mode;
        skull.getDataTracker().set(KIND, (byte) kind.ordinal());
        skull.refreshPositionAndAngles(from.x, from.y, from.z, 0.0F, 0.0F);
        skull.setVelocity(direction.normalize().multiply(speed));
        skull.updateRotation();
        skull.prevYaw = skull.getYaw();
        skull.prevPitch = skull.getPitch();
        return world.spawnEntity(skull);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, (byte) Kind.NORMAL.ordinal());
    }

    public Kind kind() {
        return Kind.byId(getDataTracker().get(KIND));
    }

    private int lifetime() {
        return kind() == Kind.CRIMSON ? MiniWitherRules.CRIMSON_LIFETIME_TICKS : MiniWitherRules.SKULL_LIFETIME_TICKS;
    }

    @Override
    protected double getGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        if (!getWorld().isClient()) {
            if (!isRoundActive(getWorld())) {
                discard();
                return;
            }
            if (age >= lifetime()) {
                fizzle(getPos());
                return;
            }
            Vec3d from = getPos();
            Vec3d to = from.add(getVelocity());
            // Seeker seam, crimson only (a harmless skull breaks nothing): a device in the path breaks and stops it,
            // unless a puppet its owner may end lies nearer. / 搜寻者接缝，仅赤首（无害的头颅不打坏任何东西）：路径上的
            // 设备被打坏并挡下赤首，除非更近处有主人可结束的皮套。
            // A Raven Form crow before the device is skipped the same way. / 设备之前的化鸦乌鸦同样跳过。
            if (kind() == Kind.CRIMSON && !MagicianPuppetHits.puppetBeforeDevice(this, getOwner(), from, to)
                    && !BlackRavenCrowHits.crowBeforeDevice(this, getOwner(), from, to)) {
                Vec3d device = SeekerDeviceHits.onCrimsonSkullSweep(this, getOwner(), from, to);
                if (device != null) {
                    fizzle(device);
                    return;
                }
            }
            ServerPlayerEntity lagged = lagCompensatedPlayerHit(from, to);
            if (lagged != null) {
                hitPlayer(lagged, PotionBlastGeometry.entityImpact(from, to, lagged.getBoundingBox()), from, to,
                        false);
                return;
            }
        }
        // Straight flight: ThrownEntity applies 0.99 drag inline, so the pre-tick velocity is restored afterwards
        // (or a Rift Gate's exit velocity). / 直线飞行：ThrownEntity 内联施加 0.99 阻力，因此之后恢复本刻开始时的速度
        // （或裂隙门的出口速度）。
        Vec3d velocity = getVelocity();
        riftGateVelocity = null;
        super.tick();
        if (!isRemoved()) {
            setVelocity(riftGateVelocity != null ? riftGateVelocity : velocity);
        }
        if (getWorld().isClient() && !isRemoved()) {
            spawnTrail();
        }
    }

    /**
     * Corpses never stop a skull, nor do players its blast or kill could never reach; the owner and (for a hostile
     * skull) the killer team are passed on the server, and so is a Raven Form crow whose owner the faction core shields
     * from the shooter. Every other entity stops it; a Rift Gate deflects it.
     * 尸体永不挡下头颅，爆炸或击杀不可能触及的玩家也一样；服务端还会让主人以及（敌对头颅时）杀手队伍放行，阵营核心禁止
     * 射手影响其主人的化鸦乌鸦亦然。其他实体都会挡下头颅；裂隙门会使其偏转。
     */
    @Override
    protected boolean canHit(Entity entity) {
        if (!super.canHit(entity) || entity instanceof PlayerBodyEntity
                || !MagicianPuppetHits.projectileMayHit(getOwner(), entity)
                || !BlackRavenCrowHits.projectileMayHit(getOwner(), entity)) {
            return false;
        }
        if (!(entity instanceof PlayerEntity player)) {
            return true;
        }
        if (!GameFunctions.isPlayerAliveAndSurvival(player) || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        boolean self = player.getUuid().equals(ownerUuid()) || player == getOwner();
        if (getWorld().isClient()) {
            return !self;
        }
        if (SparkTraitsApi.isLastEscapeActive(player)) {
            return false;
        }
        if (kind() == Kind.CRIMSON) {
            return !MiniWitherRules.crimsonPassesThrough(self);
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(getWorld());
        return !MiniWitherRules.skullPassesThrough(mode, self, MiniWitherTargeting.isKillerTeam(player, game));
    }

    @Override
    protected void onDeflected(@Nullable Entity deflector, boolean fromAttack) {
        super.onDeflected(deflector, fromAttack);
        if (deflector instanceof RiftGateEntity) {
            riftGateVelocity = getVelocity();
        }
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (getWorld().isClient() || impacted) {
            return;
        }
        if (hitResult instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            Vec3d from = getPos();
            Vec3d to = from.add(getVelocity());
            Vec3d at = PotionBlastGeometry.entityImpact(from, to, entity.getBoundingBox());
            // Raven Form seam: a crimson skull kills a crow's owner as it kills a player. / 化鸦接缝：赤首像击杀玩家一样处死乌鸦的主人。
            Entity standIn = kind() == Kind.CRIMSON ? BlackRavenCrowHits.projectileStandIn(getOwner(), entity) : entity;
            if (standIn instanceof ServerPlayerEntity player) {
                hitPlayer(player, at, from, to, standIn != entity);
            } else if (kind() == Kind.CRIMSON
                    && MagicianPuppetHits.onCrimsonSkullHit(this, getOwner(), entityHit)) {
                impacted = true;
                discard();
            } else {
                impact(at);
            }
        } else if (hitResult instanceof BlockHitResult blockHit && hitResult.getType() == HitResult.Type.BLOCK) {
            Direction side = blockHit.getSide();
            impact(PotionBlastGeometry.blockImpact(hitResult.getPos(), side.getOffsetX(), side.getOffsetY(),
                    side.getOffsetZ()));
        }
    }

    /**
     * A player stops the skull: a burst, or the crimson kill. {@code from → to} is this tick's flight, the segment
     * that struck; {@code standIn} says the victim is a Raven Form crow's owner, whom the skull struck through the crow.
     * 玩家挡下头颅：爆炸，或赤首击杀。{@code from → to} 为本刻的飞行线段，即命中的那一段；{@code standIn} 表示受害者是化鸦
     * 乌鸦的主人，头颅是通过乌鸦命中他的。
     */
    private void hitPlayer(ServerPlayerEntity victim, Vec3d at, Vec3d from, Vec3d to, boolean standIn) {
        if (impacted) {
            return;
        }
        if (kind() != Kind.CRIMSON) {
            impact(at);
            return;
        }
        impacted = true;
        ServerWorld world = (ServerWorld) getWorld();
        ServerPlayerEntity owner = getOwner() instanceof ServerPlayerEntity player ? player : null;
        world.spawnParticles(CRIMSON_DUST, at.x, at.y, at.z, 16, 0.2, 0.3, 0.2, 0.0);
        world.playSound(null, at.x, at.y, at.z, SparkDlcSounds.miniWither(MiniWitherSoundSlot.CRIMSON_HIT),
                SoundCategory.PLAYERS, 0.5F, 1.6F);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // A non-forced kill with the live owner as killer: money, records and every protection apply, and the trait
        // feature judges a Conscience owner's innocent victim (小脑) from this killer. Where the body-health pool covers
        // the victim it is a body hit by the same killer, and that kill runs only if the pool is then lethal (strike).
        // 非强制击杀，凶手为在线主人：金币、记录与所有防护照常生效，词条功能也据此判定善良主人误杀好人（小脑）。部位血量池
        // 覆盖受害者时，这是同一凶手的一次部位受击，只有血量池因此致死才执行该击杀（strike）。
        if (owner == null || MiniWitherTargeting.mayAffect(owner, victim, game)) {
            // BEAR: this skull is the Rys-T attack source; the body hit lands inside the scope, one roll per skull.
            // BEAR：这颗头颅即 Rys-T 的攻击来源；部位受击在该作用域内落下，每颗头颅只掷一次骰。
            RangedOriginScope.run(getPos().subtract(getVelocity()), getUuid(),
                    () -> strike(world, owner, victim, from, to, standIn));
        }
        discard();
    }

    /**
     * The crimson blow on {@code victim}, one attack in both modes through {@code Attacks.strike} (2026-12-03, mode
     * parity). Where the body-health pool covers a victim the skull itself struck, the
     * part its flight {@code from → to} enters takes {@link MiniWitherRules#CRIMSON_SKULL_DAMAGE} through the armour
     * over it, from one step back along the flight, and the old kill runs only if that leaves the pool lethal. The
     * part is resolved as the skull's own pick was made, rewinding only the view delay ({@code BodyHitboxes.resolve}
     * with no shooter), for a hit its vanilla collision found as for one its lag-compensated pick found. A skull whose
     * owner is offline lands with no killer and a damage source without the skull, as its kill had none (so the
     * Judge's immunity cannot find the owner the kill never named). Nothing of the Gohei depends on the kill (mana and
     * cooldown are paid at the shot). Elsewhere (health mode off, a victim outside the round) and for a Raven Form
     * crow's owner ({@code standIn}) the old kill runs as it always did.
     * 赤首对 {@code victim} 的一击，两种模式下都是经 {@code Attacks.strike} 的一次攻击（2026-12-03，模式互通）。部位血量池覆盖被头颅
     * 直接命中的受害者时，其飞行线段 {@code from → to} 进入的部位经其上
     * 护甲承受 {@link MiniWitherRules#CRIMSON_SKULL_DAMAGE}，来源为沿飞行方向回退一步处，只有血量池因此致死才执行原有的击杀。
     * 部位的求法与头颅自身的选取一致，只回溯视图滞后（不带射手的 {@code BodyHitboxes.resolve}），无论命中是原版碰撞还是延迟
     * 补偿选取找到的。主人离线的头颅以无凶手、伤害来源不含头颅的方式落下，与其击杀没有凶手一致（因此法官的免疫找不到击杀从未
     * 指明的主人）。御币的任何东西都不依赖击杀（魔力与冷却在射出时
     * 已支付）。其余情况（血量模式关闭、受害者不在对局中）以及化鸦乌鸦的主人（{@code standIn}）照旧执行原有的击杀。
     */
    private void strike(ServerWorld world, @Nullable ServerPlayerEntity owner, ServerPlayerEntity victim, Vec3d from,
                        Vec3d to, boolean standIn) {
        Runnable kill = () -> GameFunctions.killPlayer(victim, true, owner, SparkDlcDeathReasons.CRIMSON_WITHER_SKULL);
        BodyPart part = BodyHitboxes.resolve(null, victim, from, to).part();
        // An ownerless skull's kill names nobody and runs in no Judge scope, so the hit must not expose the skull
        // either: the Judge's pool immunity would read the projectile's remembered owner and refuse a hit that the
        // kill, with health mode off, is never refused.
        // 无主头颅的击杀不指明任何人，也不在任何法官作用域内执行，因此受击同样不得暴露头颅：否则法官在血量池上的免疫会读出
        // 投射物记住的主人，拒绝一次在血量模式关闭时从不会被拒绝的击杀。
        DamageSource source = owner == null
                ? world.getDamageSources().create(DamageTypes.THROWN)
                : world.getDamageSources().thrown(this, owner);
        Attacks.strike(BodyHit
                .of(victim, source, owner,
                        SparkDlcDeathReasons.CRIMSON_WITHER_SKULL)
                .on(EnumSet.of(part), MiniWitherRules.CRIMSON_SKULL_DAMAGE)
                .from(from.subtract(to.subtract(from)))
                .outright(standIn)
                .build(), kill);
    }

    /** NORMAL/BLESSED burst; CRIMSON just fizzles. / NORMAL/BLESSED 爆炸；CRIMSON 只会消散。 */
    private void impact(Vec3d at) {
        if (impacted) {
            return;
        }
        if (kind() == Kind.CRIMSON) {
            fizzle(at);
            return;
        }
        impacted = true;
        MiniWitherBurstService.burst(this, at);
        discard();
    }

    private void fizzle(Vec3d at) {
        impacted = true;
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(kind() == Kind.CRIMSON ? CRIMSON_DUST : ParticleTypes.SMOKE, at.x, at.y, at.z, 6,
                    0.1, 0.1, 0.1, 0.01);
        }
        discard();
    }

    /**
     * Server only: the nearest player whose lag-compensated volume this tick's path enters strictly before vanilla's own
     * collision, so the owner hits where they saw the target (Potion Gunner shell rule); null leaves the tick to vanilla.
     * 仅服务端：本刻路径严格先于原版碰撞进入其延迟补偿体积的最近玩家，主人因此能在自己看到目标的位置命中（药炮手炮弹规则）；
     * 返回 null 时本刻交给原版处理。
     */
    @Nullable
    private ServerPlayerEntity lagCompensatedPlayerHit(Vec3d from, Vec3d to) {
        if (!(getWorld() instanceof ServerWorld world)) {
            return null;
        }
        Entity owner = getOwner();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ServerPlayerEntity hit = null;
        double hitEntry = Double.POSITIVE_INFINITY;
        for (ServerPlayerEntity candidate : world.getPlayers()) {
            if (candidate == owner || candidate.getUuid().equals(ownerUuid())) {
                continue;
            }
            // A start inside the real box counts only once the skull has moved. / 起点位于真实箱体内只在头颅移动过后才算。
            double entry = HitscanLagRules.laggedEntrySquared(from, to,
                    PlayerHitboxHistory.projectileHitVolumes(candidate, PLAYER_HIT_MARGIN), PLAYER_HIT_MARGIN, age > 0);
            if (entry < 0.0 || entry >= hitEntry || !canHit(candidate)
                    || owner instanceof ServerPlayerEntity shooter
                    && !SparkFactionApi.canAffectPlayer(shooter, candidate, PROJECTILE_ACTION, game)) {
                continue;
            }
            hit = candidate;
            hitEntry = entry;
        }
        if (hit == null || !(hitEntry < vanillaEntrySquared(ProjectileUtil.getCollision(this, this::canHit), from,
                to))) {
            return null;
        }
        return hit;
    }

    private static double vanillaEntrySquared(HitResult vanilla, Vec3d from, Vec3d to) {
        if (vanilla instanceof EntityHitResult entityHit) {
            return Math.max(0.0, HitscanLagRules.entryDistanceSquared(from, to,
                    List.of(entityHit.getEntity().getBoundingBox().expand(PLAYER_HIT_MARGIN))));
        }
        return vanilla.getType() == HitResult.Type.BLOCK
                ? from.squaredDistanceTo(vanilla.getPos())
                : Double.POSITIVE_INFINITY;
    }

    private void spawnTrail() {
        World world = getWorld();
        Entity owner = getOwner();
        Vec3d eye = owner != null ? owner.getEyePos() : null;
        switch (kind()) {
            case CRIMSON -> {
                Vec3d start = new Vec3d(prevX, prevY, prevZ);
                Vec3d step = getPos().subtract(start).multiply(1.0 / CRIMSON_TRAIL_STEPS);
                for (int i = 0; i < CRIMSON_TRAIL_STEPS; i++) {
                    Vec3d point = start.add(step.multiply(i));
                    if (eye == null || !MiniWitherRules.withinOwnerClearance(eye, point)) {
                        world.addParticle(CRIMSON_DUST, point.x, point.y, point.z, 0.0, 0.0, 0.0);
                    }
                }
            }
            case BLESSED -> {
                if (random.nextFloat() < 0.5F && trailVisible(eye)) {
                    world.addParticle(ParticleTypes.END_ROD, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
                }
            }
            default -> {
                if (random.nextFloat() < 0.5F && trailVisible(eye)) {
                    world.addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
                }
            }
        }
    }

    private boolean trailVisible(@Nullable Vec3d ownerEye) {
        return ownerEye == null || !MiniWitherRules.withinOwnerClearance(ownerEye, getPos());
    }

    static boolean isRoundActive(World world) {
        return GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    /** Server only. / 仅服务端。 */
    @Nullable
    UUID ownerUuid() {
        return shooter == null ? null : shooter.getUuid();
    }

    /**
     * The wild guard needs the shooter's faction even after disconnect. Only a live owner gets kill credit.
     * 野性抵挡在发射者离线后仍需判断其阵营。击杀归属仍只认在线主人。
     */
    public static @Nullable ServerPlayerEntity crimsonShooter(ServerWorld world) {
        return RangedOriginScope.currentSource() instanceof UUID id
                && world.getEntity(id) instanceof MiniWitherSkullEntity skull && skull.kind() == Kind.CRIMSON
                ? skull.shooter : null;
    }

    MiniWitherRules.Mode mode() {
        return mode;
    }

    /** Round-end sweep: no skull outlives the round. / 回合结束清理：任何头颅都不会延续到对局之外。 */
    public static void discardAll(ServerWorld world) {
        for (MiniWitherSkullEntity skull
                : world.getEntitiesByType(MiniWitherEntities.skull(), EntityPredicates.VALID_ENTITY)) {
            skull.discard();
        }
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
