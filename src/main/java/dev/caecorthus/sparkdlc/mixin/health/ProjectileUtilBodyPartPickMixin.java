package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartRayPicks;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

import java.util.function.Predicate;

/**
 * With health mode on, vanilla's two entity ray picks hit a player through its body-part boxes instead of its vanilla
 * box ({@link BodyPartRayPicks}; owner 2026-12-03): the crosshair ({@code raycast}, so melee and every use on a
 * player) and {@code getEntityCollision} (Wathe's gun and knife picks on the client, arrows and other vanilla
 * projectiles on the server). With it off the original runs untouched. Both sides (common config): a client asks its
 * synced switch. The Wraith's wrap of {@code getCollision} (client config) sits outside and only filters the predicate.
 * 健康模式开启时，原版的两种实体射线选取改为按玩家的身体部位箱体、而非原版碰撞箱命中（{@link BodyPartRayPicks}；所有者
 * 2026-12-03）：准星（{@code raycast}，因而包括近战与一切对玩家的使用）与 {@code getEntityCollision}（客户端上 Wathe 的枪与刀
 * 选靶，服务端上的箭与其他原版投射物）。关闭时原方法原样运行。两端生效（通用配置）：客户端询问其同步的开关。冤魂对
 * {@code getCollision} 的包装（客户端配置）位于外层，只过滤判定条件。
 */
@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilBodyPartPickMixin {
    @WrapMethod(method = "raycast(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;D)Lnet/minecraft/util/hit/EntityHitResult;")
    private static EntityHitResult sparkdlc$raycastBodyParts(Entity entity, Vec3d min, Vec3d max, Box box,
                                                             Predicate<Entity> predicate, double maxDistance,
                                                             Operation<EntityHitResult> original) {
        if (!PlayerHitVolumes.usesBodyParts(entity.getWorld())) {
            return original.call(entity, min, max, box, predicate, maxDistance);
        }
        return BodyPartRayPicks.raycast(entity, min, max, box, predicate, maxDistance);
    }

    @WrapMethod(method = "getEntityCollision(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;F)Lnet/minecraft/util/hit/EntityHitResult;")
    private static EntityHitResult sparkdlc$collideBodyParts(World world, Entity entity, Vec3d min, Vec3d max, Box box,
                                                             Predicate<Entity> predicate, float margin,
                                                             Operation<EntityHitResult> original) {
        if (!PlayerHitVolumes.usesBodyParts(world)) {
            return original.call(world, entity, min, max, box, predicate, margin);
        }
        return BodyPartRayPicks.entityCollision(world, entity, min, max, box, predicate, margin);
    }
}
