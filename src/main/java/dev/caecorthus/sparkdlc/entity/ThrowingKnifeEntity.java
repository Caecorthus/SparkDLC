/*
 * Derived from StarRailExpress ThrowingKnifeEntity at commit 398b503c46e278a11b310343c47264121cebacea
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.entity;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeRules;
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

/**
 * A thrown Throwing Knife (飞刀, 2026-12-08). It flies straight (no gravity, no slow-down in water), leaves a crit trail,
 * and is gone after {@link ThrowingKnifeRules#LIFETIME_TICKS} in the air or in a wall, or at once when it hits a
 * player. Nobody can pick it up (StarRailExpress's {@code Pickup.DISALLOWED}): a thrown knife is spent. During a time
 * stop it is frozen with every other entity of the world and flies on when time resumes.
 * The seams are the ninja shuriken's (itself derived from the same StarRailExpress entity): a Seeker device in the path
 * breaks and stops it, a Magician puppet takes the hit as its copied player would, a Raven Form crow stands in for its
 * owner, the Vendetta target rule decides who it may hit, and the Rys-T and the Bodyguard shield read its origin one
 * step back along the flight ({@link RangedOriginScope}). The thrower is the owner the item set; the owner's role is
 * never read.
 * 投出的飞刀（2026-12-08）。直线飞行（无重力，入水不减速），带暴击粒子拖尾；在空中或插在墙上 {@link ThrowingKnifeRules#LIFETIME_TICKS}
 * 后消失，命中玩家时立即消失。任何人都无法拾取（StarRailExpress 的 {@code Pickup.DISALLOWED}）：投出的飞刀即已用掉。时停期间它与
 * 世界中所有其他实体一起冻结，时间恢复后继续飞行。
 * 接缝与忍者手里剑（本身也源自同一个 StarRailExpress 实体）相同：路径上的搜寻者设备被打坏并挡下它，魔术师皮套与其复制的玩家一样
 * 承受命中，化鸦乌鸦替其主人承受，复仇者目标规则决定它能命中谁，Rys-T 与保镖盾从沿飞行方向回退一步处读取来源
 * （{@link RangedOriginScope}）。投掷者即物品设置的主人；从不读取其职业。
 */
public final class ThrowingKnifeEntity extends PersistentProjectileEntity implements FlyingItemEntity {
    public ThrowingKnifeEntity(EntityType<? extends ThrowingKnifeEntity> type, World world) {
        super(type, world);
        pickupType = PickupPermission.DISALLOWED;
    }

    public ThrowingKnifeEntity(World world, LivingEntity owner, ItemStack stack) {
        super(SparkDlcEntities.throwingKnife(), owner, world, stack.copyWithCount(1), null);
        pickupType = PickupPermission.DISALLOWED;
    }

    @Override
    public void tick() {
        // Seeker seam (server, in flight), as the shuriken's: a device in this tick's path breaks and stops the knife,
        // unless a Magician puppet or a Raven Form crow lies before it (vanilla collision then takes that one).
        // 搜寻者接缝（服务端、飞行中），与手里剑相同：本刻路径上的设备被打坏并挡下飞刀；若魔术师皮套或化鸦乌鸦位于设备之前则跳过
        // （由原版碰撞处理它们）。
        if (!getWorld().isClient() && !inGround
                && !MagicianPuppetHits.puppetBeforeDevice(this, getOwner(), getPos(), getPos().add(getVelocity()))
                && !BlackRavenCrowHits.crowBeforeDevice(this, getOwner(), getPos(), getPos().add(getVelocity()))
                && SeekerDeviceHits.onThrowingKnifeSweep(this, getOwner(), getPos(), getPos().add(getVelocity()))) {
            discard();
            return;
        }
        super.tick();
        if (getWorld().isClient() && random.nextFloat() < 0.2F) {
            getWorld().addParticle(ParticleTypes.CRIT, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        }
        if (age >= ThrowingKnifeRules.LIFETIME_TICKS) {
            discard();
        }
    }

    @Override
    protected double getGravity() {
        return 0.0;
    }

    /**
     * No slow-down in water (vanilla multiplies an arrow's speed by 0.6 each tick there), as in StarRailExpress.
     * 入水不减速（原版在水中每刻把箭的速度乘以 0.6），与 StarRailExpress 一致。
     */
    @Override
    protected float getDragInWater() {
        return 1.0F;
    }

    /**
     * Magician seam: a puppet its thrower may not end is transparent; Raven Form seam: so is a crow whose owner the
     * faction core shields from the thrower. Any other entity keeps the vanilla filter.
     * 魔术师接缝：投掷者不能结束的皮套对飞刀透明；化鸦接缝：阵营核心禁止投掷者影响其主人的乌鸦同样透明；其他实体保持原版过滤。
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
        if (MagicianPuppetHits.onThrowingKnifeHit(this, owner, entityHitResult, getItemStack())) {
            discard();
            return;
        }
        Entity hitEntity = BlackRavenCrowHits.projectileStandIn(owner, entityHitResult.getEntity());
        if (!(owner instanceof ServerPlayerEntity thrower)
                || !(hitEntity instanceof ServerPlayerEntity victim)
                || victim.getUuid().equals(thrower.getUuid())
                || !VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(thrower, victim)
                || !GameFunctions.isPlayerAliveAndSurvival(victim)) {
            return;
        }
        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.CRIT, entityHitResult.getPos().x,
                    entityHitResult.getPos().y + 1.25, entityHitResult.getPos().z, 10, 0.3, 0.3, 0.3, 0.15);
            serverWorld.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_CHAIN_HIT, SoundCategory.PLAYERS,
                    1.0F, 1.0F);
            boolean standIn = hitEntity != entityHitResult.getEntity();
            RangedOriginScope.run(getPos().subtract(getVelocity()), getUuid(),
                    () -> strike(serverWorld, thrower, victim, standIn));
            discard();
        }
    }

    /**
     * The knife's blow on {@code victim}: one attack through {@code Attacks.strike} in both damage modes. Classic mode
     * kills outright (StarRailExpress's {@code killPlayer}); on the body-health pool the part its flight enters takes
     * {@link ThrowingKnifeRules#DAMAGE} through the armour over it, and the kill runs only if that leaves the pool
     * lethal. A crow's owner ({@code standIn}) is killed outright, as by the shuriken. A thrower of the civilian side
     * whose knife kills a player of the civilian side, at once or by the bleeding of its wound, dies of
     * {@code wathe:shot_innocent} ({@link InnocentKillPunishment}, StarRailExpress's 小脑 for its
     * {@code throwing_knife}); a killer's knife, as Dio's, is never punished.
     * 飞刀对 {@code victim} 的一击：两种伤害模式下都是经 {@code Attacks.strike} 的一次攻击。原模式直接击杀（StarRailExpress 的
     * {@code killPlayer}）；在部位血量池上，其飞行轨迹进入的部位经其上护甲承受 {@link ThrowingKnifeRules#DAMAGE}，只有血量池因此致死才
     * 执行击杀。乌鸦的主人（{@code standIn}）与被手里剑命中时一样直接被击杀。平民一方的投掷者的飞刀杀死平民一方的玩家时（当场，或
     * 因其伤口流血而死），投掷者死于 {@code wathe:shot_innocent}（{@link InnocentKillPunishment}，即 StarRailExpress 对其
     * {@code throwing_knife} 的小脑）；杀手的飞刀（如迪奥的）永远不受罚。
     */
    private void strike(ServerWorld world, ServerPlayerEntity thrower, ServerPlayerEntity victim, boolean standIn) {
        Runnable kill = () -> GameFunctions.killPlayer(victim, true, thrower, SparkDlcDeathReasons.THROWING_KNIFE);
        Attacks.strike(BodyHit
                .of(victim, world.getDamageSources().thrown(this, thrower), thrower,
                        SparkDlcDeathReasons.THROWING_KNIFE)
                .onProjectile(getPos(), getVelocity(), ThrowingKnifeRules.DAMAGE)
                .outright(standIn)
                .whenVictimDies(InnocentKillPunishment.before(thrower, victim))
                .build(), kill);
    }

    @Override
    protected ItemStack getDefaultItemStack() {
        return SparkDlcItems.throwingKnife().getDefaultStack();
    }

    @Override
    public ItemStack getStack() {
        return getItemStack();
    }
}
