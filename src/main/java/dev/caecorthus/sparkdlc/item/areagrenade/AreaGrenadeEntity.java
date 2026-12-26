/*
 * Derived from StarRailExpress SlimeGrenadeEntity and IncendiaryGrenadeEntity at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A thrown Slime or Incendiary Grenade (two entity types, {@code sparkdlc:slime_grenade} and
 * {@code sparkdlc:incendiary_grenade}, one class; the type says the kind). It flies like a vanilla thrown item and, on
 * its first block or entity impact during an ACTIVE round, opens its ground area there ({@link AreaGrenadeAreas#open})
 * with StarRailExpress's landing sound and particles, then is gone. The thrower is the UUID the throw set (kept even if
 * the thrower leaves mid-flight); the thrower's role is never read. A grenade still flying when the round stops is
 * dropped, and none is ever saved.
 * 投出的粘液弹或燃烧弹（两个实体类型 {@code sparkdlc:slime_grenade} 与 {@code sparkdlc:incendiary_grenade}，共用一个类；类型决定
 * 种类）。它像原版投掷物一样飞行，在 ACTIVE 对局中首次碰到方块或实体时在该处打开地面区域（{@link AreaGrenadeAreas#open}），
 * 伴随 StarRailExpress 的落地音效与粒子，随后消失。投掷者是投掷时记下的 UUID（投掷者中途离线也保留）；从不读取投掷者的职业。
 * 对局停止时仍在飞行的手雷被移除，且从不存盘。
 */
public final class AreaGrenadeEntity extends ThrownItemEntity {
    private static final int LANDING_PARTICLES = 120;

    // Server only, set by the throw, never tracked or saved. / 仅服务端，由投掷设置，不同步也不存盘。
    private @Nullable UUID thrower;

    public AreaGrenadeEntity(EntityType<? extends AreaGrenadeEntity> type, World world) {
        super(type, world);
    }

    /** Server: a grenade of {@code kind} thrown by {@code owner}. / 服务端：{@code owner} 投出的 {@code kind} 手雷。 */
    public AreaGrenadeEntity(ServerWorld world, ServerPlayerEntity owner, AreaGrenadeKind kind) {
        super(typeOf(kind), owner, world);
        this.thrower = owner.getUuid();
    }

    private static EntityType<AreaGrenadeEntity> typeOf(AreaGrenadeKind kind) {
        return kind == AreaGrenadeKind.SLIME ? SparkDlcEntities.slimeGrenade() : SparkDlcEntities.incendiaryGrenade();
    }

    public AreaGrenadeKind kind() {
        return getType() == SparkDlcEntities.slimeGrenade() ? AreaGrenadeKind.SLIME : AreaGrenadeKind.INCENDIARY;
    }

    @Override
    public void tick() {
        if (!getWorld().isClient() && !GameWorldComponent.KEY.get(getWorld()).isRunning()) {
            discard();
            return;
        }
        super.tick();
    }

    /**
     * Spectators, the dead, creative players and active Wraiths neither stop nor set off the grenade.
     * 旁观、死亡、创造模式与激活冤魂的玩家既不会挡下也不会引爆手雷。
     */
    @Override
    protected boolean canHit(Entity entity) {
        return super.canHit(entity)
                && (!(entity instanceof PlayerEntity player) || RoundParticipants.ROLE_HOLDER.test(player));
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (!(getWorld() instanceof ServerWorld world) || isRemoved()) {
            return;
        }
        if (GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            land(world, landingPoint(hitResult));
        }
        discard();
    }

    /**
     * On a block: the impact point; on an entity: under its feet, so the struck player stands in the area.
     * 命中方块：撞击点；命中实体：其脚下，使被砸中的玩家站在区域内。
     */
    private Vec3d landingPoint(HitResult hitResult) {
        if (hitResult instanceof BlockHitResult blockHit && hitResult.getType() == HitResult.Type.BLOCK) {
            return blockHit.getPos();
        }
        if (hitResult instanceof EntityHitResult entityHit) {
            return entityHit.getEntity().getPos();
        }
        return getPos();
    }

    private void land(ServerWorld world, Vec3d at) {
        AreaGrenadeKind kind = kind();
        double spread = kind.radius() * 0.5D;
        if (kind == AreaGrenadeKind.SLIME) {
            world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_SLIME_BLOCK_PLACE, SoundCategory.PLAYERS,
                    1.5F, 0.8F);
            world.spawnParticles(ParticleTypes.ITEM_SLIME, at.x, at.y + 0.3D, at.z, LANDING_PARTICLES,
                    spread, 0.3D, spread, 0.02D);
        } else {
            world.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS,
                    1.5F, 0.9F);
            world.spawnParticles(ParticleTypes.FLAME, at.x, at.y + 0.75D, at.z, LANDING_PARTICLES,
                    spread, 0.75D, spread, 0.03D);
            SeekerDeviceHits.breakInBlast(world, at, kind.radius(), world.getServer().getPlayerManager()
                    .getPlayer(thrower), SeekerBreakSource.INCENDIARY_GRENADE);
        }
        // A late landing must not reopen an area the end of the duel already closed.
        // 决斗结束已清理区域，迟到的投掷物不能重新铺开区域。
        Duellist duel = RivalDuelWorldComponent.grenadeDuel(this);
        if (duel == null || duel.equals(RivalDuelWorldComponent.KEY.get(world).get(thrower))) {
            AreaGrenadeAreas.open(world, kind, at, thrower);
        }
    }

    @Override
    protected Item getDefaultItem() {
        return getType() == SparkDlcEntities.slimeGrenade() ? SparkDlcItems.slimeGrenade()
                : SparkDlcItems.incendiaryGrenade();
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
