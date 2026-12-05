package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A thrown Noose in flight ({@code sparkdlc:noose_projectile}, owner 2026-12-04): a snowball-like item projectile that
 * never hits an entity ({@link #canHit} is always false, so it flies through players, nooses and everything else).
 * The first block it strikes decides its fate on the server ({@link NooseThrow#land}): the underside of a block hangs a
 * noose there, anything else drops it as an item. A flight longer than {@link NooseRules#MAX_FLIGHT_TICKS} drops it
 * too. The thrower is kept server-only (for the per-owner cap and the landing gate). Never saved.
 * 飞行中的投掷套绳（{@code sparkdlc:noose_projectile}，所有者 2026-12-04）：类似雪球的物品投掷物，永远不会命中实体（{@link #canHit}
 * 恒为 false，因此会穿过玩家、套绳以及其他一切实体）。它撞到的第一个方块在服务端决定结果（{@link NooseThrow#land}）：撞到方块底面
 * 就挂在那里，其他情况作为物品掉落。飞行超过 {@link NooseRules#MAX_FLIGHT_TICKS} 也会掉落。投掷者只保存在服务端（用于每人上限与
 * 落地判定）。从不存盘。
 */
public final class NooseProjectileEntity extends ThrownItemEntity {
    /** Server only: who threw it. / 仅服务端：投掷者。 */
    @Nullable
    private UUID thrower;

    public NooseProjectileEntity(EntityType<? extends NooseProjectileEntity> type, World world) {
        super(type, world);
    }

    NooseProjectileEntity(ServerWorld world, ServerPlayerEntity thrower) {
        super(SparkDlcEntities.nooseProjectile(), thrower, world);
        this.thrower = thrower.getUuid();
    }

    @Override
    protected Item getDefaultItem() {
        return SparkDlcItems.noose();
    }

    @Nullable
    UUID thrower() {
        return thrower;
    }

    boolean isThrownBy(UUID owner) {
        return owner.equals(thrower);
    }

    /**
     * Never an entity: a rope bundle sails through players (owner 2026-12-04), so only blocks stop it.
     * 永不命中实体：一捆绳子会穿过玩家飞过去（所有者 2026-12-04），只有方块能挡住它。
     */
    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }

    @Override
    protected void onEntityHit(EntityHitResult entityHitResult) {
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        if (getWorld() instanceof ServerWorld world && !isRemoved()) {
            NooseThrow.land(world, this, hit);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld() instanceof ServerWorld world && !isRemoved() && age > NooseRules.MAX_FLIGHT_TICKS) {
            NooseThrow.drop(world, this, getPos());
        }
    }
}
