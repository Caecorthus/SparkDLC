package dev.caecorthus.sparkdlc.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Thrown Shock Device. Server-authoritative: only the server decides which players stop it and resolves the landing
 * stun; the client merely predicts the flight. It is a role-owned entity rather than a Wathe grenade, so grenade-only
 * trait and addon hooks never apply. It is non-lethal, never outlives the round and is never saved with the world.
 * 投出的电击装置。由服务端权威决定：只有服务端判定哪些玩家会挡下它并结算落点电击，客户端只预测飞行轨迹。
 * 它是本职业自有实体而非 Wathe 手雷，因此只针对手雷的词条与附属模组钩子永不生效。它不致命，永不跨出本局，
 * 也从不随世界保存。
 */
public final class ShockDeviceEntity extends ThrownItemEntity {
    private static final float TRAIL_CHANCE = 0.3F;
    private static final int SPARK_COUNT = 40;
    private static final double SPARK_SPREAD_HORIZONTAL = 0.75;
    private static final double SPARK_SPREAD_VERTICAL = 0.5;
    private static final double SPARK_SPEED = 0.1;
    /** The Taser's arc crackle without its crossbow pop. / 电击枪的电弧噼啪声，但不带弩“啪”声。 */
    private static final SoundEvent SHOCK_SOUND = SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE;
    private static final float SHOCK_VOLUME = 1.0F;
    private static final float SHOCK_PITCH = 1.6F;

    public ShockDeviceEntity(EntityType<? extends ShockDeviceEntity> type, World world) {
        super(type, world);
    }

    public ShockDeviceEntity(World world, LivingEntity owner) {
        super(ControlExpertEntities.shockDevice(), owner, world);
    }

    @Override
    public void tick() {
        // A device still flying when the round stops is dropped at once; the finalize sweep covers unticked ones.
        // 对局停止时仍在飞行的装置立即移除；未被 tick 的装置由收尾清理处理。
        if (!getWorld().isClient() && !GameWorldComponent.KEY.get(getWorld()).isRunning()) {
            discard();
            return;
        }
        // Seeker seam (server): a Seeker device in this tick's path breaks and the device lands here as on a collision.
        // 搜寻者接缝（服务端）：本刻路径上的搜寻者设备被打坏，装置按普通碰撞在此处落地。
        if (!getWorld().isClient()
                && SeekerDeviceHits.onShockDeviceSweep(this, getOwner(), getPos(), getPos().add(getVelocity()))) {
            onCollision(BlockHitResult.createMissed(getPos(), Direction.UP, getBlockPos()));
            return;
        }
        super.tick();
        if (getWorld().isClient() && random.nextFloat() < TRAIL_CHANCE) {
            getWorld().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected boolean canHit(Entity entity) {
        return super.canHit(entity) && (!(entity instanceof PlayerEntity player) || collidesWith(player));
    }

    /**
     * Players the device may not affect (the thrower, Wraiths, spectators, dead or creative players, Last Escape,
     * Vendetta-isolated or faction-vetoed players) neither stop nor detonate the device; the same {@link #canShock}
     * decides who stops it and who is stunned. The check is server-only, so the client's flight prediction treats every
     * player as transparent and the server's removal settles the landing.
     * 装置无法影响的玩家（投掷者本人、冤魂、旁观、死亡或创造模式玩家、最后逃脱、复仇者隔离或被阵营否决者）
     * 既不会挡下也不会引爆装置；由同一个 {@link #canShock} 决定谁会挡下它、谁会被电击。判定仅在服务端进行，
     * 因此客户端的飞行预测把所有玩家视为透明，落点以服务端移除实体为准。
     */
    private boolean collidesWith(PlayerEntity player) {
        Entity owner = getOwner();
        return ControlExpertRules.shockDeviceCollides(isThrower(owner, player),
                () -> player instanceof ServerPlayerEntity target && canShock(liveThrower(owner), target));
    }

    private static boolean isThrower(@Nullable Entity owner, PlayerEntity player) {
        return owner != null && (owner == player || owner.getUuid().equals(player.getUuid()));
    }

    /**
     * The thrower while still a participant; null once they died, left or stopped participating mid-flight.
     * 仍为参与者的投掷者；若其在飞行途中死亡、离开或不再参与则为 null。
     */
    @Nullable
    private static ServerPlayerEntity liveThrower(@Nullable Entity owner) {
        return owner instanceof ServerPlayerEntity thrower && ControlExpertTargeting.isParticipant(thrower)
                ? thrower
                : null;
    }

    /**
     * Server only. With a live thrower the usual Control Expert gate; without one (T-0069) the actor-less rule the
     * Holy Flash uses: no faction veto, Last Escape still honoured, active Vendetta endpoints untouched.
     * 仅服务端。投掷者仍在时使用控场专家的常规判定；投掷者已不在时（T-0069）使用圣光弹的无发起者规则：
     * 不做阵营否决，仍遵守最后逃脱，不影响处于激活状态的复仇者一端。
     */
    private static boolean canShock(@Nullable ServerPlayerEntity thrower, ServerPlayerEntity target) {
        return thrower != null
                ? ControlExpertTargeting.canAffect(thrower, target, ControlExpertRules.SHOCK_ACTION)
                : ControlExpertTargeting.canAffectWithoutActor(target);
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (!(getWorld() instanceof ServerWorld world) || isRemoved()) {
            return;
        }
        // A device already thrown still shocks after its thrower died, left or stopped participating mid-flight
        // (T-0069); targets are then judged without an actor, and the stun is credited to the owner if still present.
        // 已投出的装置在投掷者飞行途中死亡、离开或不再参与后仍会电击（T-0069）；此时按无发起者规则判定目标，
        // 眩晕来源记为仍存在的所有者（若有）。
        if (GameWorldComponent.KEY.get(world).isRunning()) {
            Entity owner = getOwner();
            shock(world, liveThrower(owner), owner instanceof ServerPlayerEntity source ? source : null,
                    hitResult.getPos());
        }
        discard();
    }

    /**
     * Stuns every affectable participant whose bounding box overlaps the landing area. The sparks and sound are
     * identical whether nobody or many were stunned, so a landing reveals nothing about transparent players.
     * 电击碰撞箱与落点范围重叠的每名可被影响的参与者。无论无人还是多人被电击，火花与音效都完全相同，
     * 因此落点不会泄露任何关于透明玩家的信息。
     */
    private static void shock(ServerWorld world, @Nullable ServerPlayerEntity thrower,
                              @Nullable ServerPlayerEntity source, Vec3d landing) {
        for (ServerPlayerEntity target : world.getPlayers()) {
            if (ControlExpertRules.inShockArea(landing, target.getBoundingBox())
                    && canShock(thrower, target)) {
                ControlExpertStun.apply(source, target, ControlExpertRules.SHOCK_TAIL_TICKS);
            }
        }
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, landing.x, landing.y + SPARK_SPREAD_VERTICAL, landing.z,
                SPARK_COUNT, SPARK_SPREAD_HORIZONTAL, SPARK_SPREAD_VERTICAL, SPARK_SPREAD_HORIZONTAL, SPARK_SPEED);
        world.playSound(null, landing.x, landing.y, landing.z, SHOCK_SOUND, SoundCategory.PLAYERS,
                SHOCK_VOLUME, SHOCK_PITCH);
    }

    /**
     * Round-end sweep, called at Wathe's finalize (the game-stop event carries no world): no device carries into the
     * lobby or the next round.
     * 回合结束清理，在 Wathe 收尾时调用（游戏停止事件不携带世界）：任何装置都不会带入大厅或下一局。
     */
    public static void discardAll(ServerWorld world) {
        for (ShockDeviceEntity device
                : world.getEntitiesByType(ControlExpertEntities.shockDevice(), EntityPredicates.VALID_ENTITY)) {
            device.discard();
        }
    }

    @Override
    protected Item getDefaultItem() {
        return SparkDlcItems.shockDevice();
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
