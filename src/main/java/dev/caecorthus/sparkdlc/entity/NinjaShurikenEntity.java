/*
 * Derived from StarRailExpress ThrowingKnifeEntity at commit
 * 220d03ede335fc7971fcffbc302bc68bb91b0209 (GPL-3.0-only).
 * SparkWitch adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.entity;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.FlyingItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;

public final class NinjaShurikenEntity extends PersistentProjectileEntity implements FlyingItemEntity {
    public static final int MAX_LIFETIME_TICKS = 8 * 20;

    public NinjaShurikenEntity(EntityType<? extends NinjaShurikenEntity> type, World world) {
        super(type, world);
        pickupType = PickupPermission.DISALLOWED;
    }

    public NinjaShurikenEntity(World world, LivingEntity owner, ItemStack stack) {
        super(
                SparkDlcEntities.ninjaShuriken(),
                owner,
                world,
                stack.copyWithCount(1),
                null
        );
        pickupType = PickupPermission.DISALLOWED;
    }

    @Override
    public void tick() {
        // Seeker seam (server, in flight): a Seeker device in this tick's path breaks and stops the shuriken, unless a
        // Magician puppet lies before it (vanilla collision then takes the puppet or a nearer player).
        // 搜寻者接缝（服务端、飞行中）：本刻路径上的搜寻者设备被打坏，手里剑随之停下；若魔术师皮套位于设备之前则跳过
        // （由原版碰撞处理该皮套或更近的玩家）。
        // A Raven Form crow before the device is skipped the same way (vanilla collision then hits it).
        // 设备之前的化鸦乌鸦同样跳过扫掠（随后由原版碰撞命中它）。
        if (!getWorld().isClient() && !inGround
                && !MagicianPuppetHits.puppetBeforeDevice(this, getOwner(), getPos(), getPos().add(getVelocity()))
                && !BlackRavenCrowHits.crowBeforeDevice(this, getOwner(), getPos(), getPos().add(getVelocity()))
                && SeekerDeviceHits.onShurikenSweep(this, getOwner(), getPos(), getPos().add(getVelocity()))) {
            discard();
            return;
        }
        super.tick();
        if (getWorld().isClient() && random.nextFloat() < 0.2F) {
            getWorld().addParticle(ParticleTypes.CRIT, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        }
        if (age >= MAX_LIFETIME_TICKS) {
            discard();
        }
    }

    @Override
    protected double getGravity() {
        return 0.0;
    }

    /**
     * Magician seam: a puppet its thrower may not end (the Magician's own) is transparent; Raven Form seam: so is a crow
     * whose owner the faction core shields from the thrower ({@code BlackRavenCrowHits.projectileMayHit}); any other
     * entity keeps the vanilla filter. / 魔术师接缝：投掷者不能结束的皮套（魔术师自己的）对手里剑透明；化鸦接缝：阵营核心
     * 禁止投掷者影响其主人的乌鸦同样透明；其他实体保持原版过滤。
     */
    @Override
    protected boolean canHit(Entity entity) {
        if (!BlackRavenCrowHits.projectileMayHit(getOwner(), entity)) {
            return false;
        }
        return super.canHit(entity) && MagicianPuppetHits.projectileMayHit(getOwner(), entity);
    }

    @Override
    protected void onEntityHit(EntityHitResult entityHitResult) {
        Entity owner = getOwner();
        // Magician seam: a puppet takes the hit as its copied player would, then the shuriken stops.
        // 魔术师接缝：皮套与其复制的玩家一样承受命中，随后手里剑停下。
        if (MagicianPuppetHits.onShurikenHit(this, owner, entityHitResult, getItemStack())) {
            discard();
            return;
        }
        // Raven Form seam: a crow takes the hit as its owner, through the player branch below.
        // 化鸦接缝：乌鸦以其主人身份经下方玩家分支承受命中。
        Entity hitEntity = BlackRavenCrowHits.projectileStandIn(owner, entityHitResult.getEntity());
        if (!(owner instanceof ServerPlayerEntity thrower)
                || !(hitEntity instanceof ServerPlayerEntity victim)
                || victim.getUuid().equals(thrower.getUuid())
                || !VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(thrower, victim)
                || !GameFunctions.isPlayerAliveAndSurvival(victim)) {
            return;
        }

        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(
                    ParticleTypes.CRIT,
                    entityHitResult.getPos().x,
                    entityHitResult.getPos().y + 1.25,
                    entityHitResult.getPos().z,
                    10,
                    0.3,
                    0.3,
                    0.3,
                    0.15
            );
            serverWorld.playSound(
                    null,
                    getX(),
                    getY(),
                    getZ(),
                    SoundEvents.BLOCK_CHAIN_HIT,
                    SoundCategory.PLAYERS,
                    1.0F,
                    1.0F
            );
            // BEAR: one step back along the flight is the origin; this shuriken is the attack source. The body hit
            // lands inside the scope, so the Rys-T shield rolls once per shuriken, as for the kill.
            // BEAR：沿飞行方向回退一步即来源点；这枚手里剑即攻击来源。部位受击在该作用域内落下，因此 Rys-T 护盾与击杀时一样，
            // 每枚手里剑只掷一次骰。
            boolean standIn = hitEntity != entityHitResult.getEntity();
            RangedOriginScope.run(getPos().subtract(getVelocity()), getUuid(),
                    () -> strike(serverWorld, thrower, victim, standIn));
            discard();
        }
    }

    /**
     * The shuriken's blow on {@code victim}. Where the body-health pool covers a victim the shuriken itself struck,
     * the part its flight enters takes {@link NinjaRules#NINJA_SHURIKEN_DAMAGE} through the armour over it, from one
     * step back along the flight, and the old kill runs only if that leaves the pool lethal; nothing of the shuriken
     * depends on the kill (its use and cooldown are paid at the throw). Elsewhere (health mode off, a victim outside
     * the round) and for a Raven Form crow's owner ({@code standIn}: the flight struck the crow, not the body) the
     * old kill runs as it always did.
     * 手里剑对 {@code victim} 的一击。部位血量池覆盖被手里剑直接命中的受害者时，其飞行轨迹进入的部位经其上护甲承受
     * {@link NinjaRules#NINJA_SHURIKEN_DAMAGE}，来源为沿飞行方向回退一步处，只有血量池因此致死才执行原有的击杀；手里剑的任何
     * 东西都不依赖击杀（消耗与冷却在投出时已支付）。其余情况（血量模式关闭、受害者不在对局中）以及化鸦乌鸦的主人
     * （{@code standIn}：飞行轨迹击中的是乌鸦而非身体）照旧执行原有的击杀。
     */
    private void strike(ServerWorld world, ServerPlayerEntity thrower, ServerPlayerEntity victim, boolean standIn) {
        Runnable kill = () -> GameFunctions.killPlayer(
                victim,
                true,
                thrower,
                SparkDlcDeathReasons.NINJA_SHURIKEN_KILL
        );
        if (standIn || !BodyDamageService.applies(victim)) {
            kill.run();
            return;
        }
        BodyDamageService.land(BodyHit
                .of(victim, world.getDamageSources().thrown(this, thrower), thrower,
                        SparkDlcDeathReasons.NINJA_SHURIKEN_KILL)
                .onProjectile(getPos(), getVelocity(), NinjaRules.NINJA_SHURIKEN_DAMAGE)
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                .build(), kill);
    }

    @Override
    protected ItemStack getDefaultItemStack() {
        return SparkDlcItems.ninjaShuriken().getDefaultStack();
    }

    @Override
    public ItemStack getStack() {
        return getItemStack();
    }
}
