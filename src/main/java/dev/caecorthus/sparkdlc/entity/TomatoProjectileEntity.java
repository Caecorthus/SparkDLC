/*
 * Derived from StarRailExpress TomatoProjectileEntity at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.entity;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * A thrown Tomato ({@code sparkdlc:tomato}; a snowball's flight and look). It never hits its owner. A participant it
 * hits ({@link TomatoRules#PARTICIPANT}) receives the tomato, has their screen covered in sauce, and shares the 20 s
 * cooldown with the thrower ({@link TomatoThrows#hit}); anything else, a block included, turns it into a ground item
 * at the impact with 0.15 of its velocity, remembering the thrower. It hurts nobody: it is no attack in either damage
 * mode. The thrower is the owner the item set; the owner's role is never read.
 * 投出的西红柿（{@code sparkdlc:tomato}；飞行与外观同雪球）。它从不命中自己的主人。被它砸中的参与者（{@link TomatoRules#PARTICIPANT}）
 * 获得这颗西红柿、屏幕被番茄酱糊住，并与投掷者一同进入 20 秒冷却（{@link TomatoThrows#hit}）；砸中其他任何东西（包括方块）则在撞击点
 * 变成掉落物，保留 0.15 的速度并记住投掷者。它不伤害任何人：在两种伤害模式下都不是攻击。投掷者即物品设置的主人；从不读取主人的职业。
 */
public final class TomatoProjectileEntity extends ThrownItemEntity {
    /** Vanilla's item entity is 0.25 wide and high. / 原版掉落物宽高均为 0.25。 */
    private static final double GROUND_ITEM_HEIGHT = 0.25D;

    public TomatoProjectileEntity(EntityType<? extends TomatoProjectileEntity> type, World world) {
        super(type, world);
    }

    public TomatoProjectileEntity(World world, LivingEntity owner) {
        super(SparkDlcEntities.tomatoProjectile(), owner, world);
    }

    @Override
    protected Item getDefaultItem() {
        return SparkDlcItems.tomato();
    }

    @Override
    protected boolean canHit(Entity entity) {
        return entity != getOwner() && super.canHit(entity);
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);
        if (!(getWorld() instanceof ServerWorld world) || isRemoved()) {
            return;
        }
        Entity owner = getOwner();
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof ServerPlayerEntity target
                && target != owner
                && TomatoRules.PARTICIPANT.test(target)) {
            TomatoThrows.hit(target, owner);
        } else {
            TomatoThrows.spawnGroundDrop(world, landingPoint(hitResult),
                    getVelocity().multiply(TomatoRules.LANDING_VELOCITY_SHARE), owner);
        }
        discard();
    }

    /**
     * Where the ground item appears: the impact itself (the entity is still a tick of flight short of it when the
     * collision is reported), moved off a block's face by the item's own half width, or its height under a ceiling,
     * so it never starts inside the block.
     * 掉落物出现的位置：撞击点本身（报告碰撞时实体距离它还差一刻的飞行），并从方块表面退开掉落物自身的半宽（天花板下则退开其高度），
     * 使它不会生成在方块内部。
     */
    private static Vec3d landingPoint(HitResult hitResult) {
        Vec3d at = hitResult.getPos();
        if (hitResult instanceof BlockHitResult blockHit) {
            Direction side = blockHit.getSide();
            if (side == Direction.DOWN) {
                return at.add(0.0, -GROUND_ITEM_HEIGHT - 0.01, 0.0);
            }
            if (side.getAxis().isHorizontal()) {
                double clear = GROUND_ITEM_HEIGHT / 2.0 + 0.01;
                return at.add(side.getOffsetX() * clear, 0.0, side.getOffsetZ() * clear);
            }
        }
        return at;
    }
}
