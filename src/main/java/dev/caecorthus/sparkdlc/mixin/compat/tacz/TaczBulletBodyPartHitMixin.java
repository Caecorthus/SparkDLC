package dev.caecorthus.sparkdlc.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.compat.tacz.TaczBulletHits;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * With health mode on, a bullet of TACZ Refabricated hits a player through its body-part boxes, not its vanilla box
 * (owner 2026-12-05; {@link TaczBulletHits}). TACZ's bullet does not use vanilla's {@code ProjectileUtil}, so
 * {@code mixin.health.ProjectileUtilBodyPartPickMixin} never sees it: every entity on the bullet's path goes through
 * {@code EntityUtil.getHitResult}. That method first applies TACZ's own refusals (its ignore list, friendly fire
 * between team mates) and then tests the entity's box; the first handler stands right before that box is fetched,
 * so the refusals stay TACZ's and only the geometry and the headshot flag are answered here, for a player on the
 * server. The second handler widens the entity lookup around the bullet's path (the {@code 1.0} both lookups grow
 * their box by), which is built around vanilla boxes and would not find a prone body lying beside its box.
 *
 * <p>Not a public API of TACZ: {@code @Pseudo}, {@code remap = false}, {@code require = 0}, and the selectors name no
 * Minecraft type, so they are the same in a development run and in a released game. Without TACZ, or with a renamed
 * seam, nothing is applied and TACZ's bullets keep their own test.</p>
 *
 * 健康模式开启时，TACZ Refabricated 的子弹按玩家的身体部位箱体、而非原版碰撞箱命中玩家（所有者 2026-12-05；
 * {@link TaczBulletHits}）。TACZ 的子弹不使用原版的 {@code ProjectileUtil}，因此 {@code mixin.health.ProjectileUtilBodyPartPickMixin}
 * 管不到它：子弹路径上的每个实体都经过 {@code EntityUtil.getHitResult}。该方法先执行 TACZ 自己的排除（忽略列表、队友之间的
 * 友伤），再检测实体的碰撞箱；第一个处理器正好位于取碰撞箱之前，因此排除规则仍由 TACZ 决定，这里只为服务端的玩家回答几何
 * 判定与爆头标记。第二个处理器扩大围绕子弹路径的实体查找（两处查找扩大箱体所用的 {@code 1.0}）：该查找围绕原版碰撞箱构建，
 * 找不到躺在自身碰撞箱旁边的趴下身体。
 *
 * <p>并非 TACZ 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}，且选择器不含任何 Minecraft 类型，
 * 因此在开发环境与正式游戏中写法相同。没有 TACZ 或接缝改名时什么都不应用，TACZ 的子弹保留自己的检测。</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
public abstract class TaczBulletBodyPartHitMixin {
    @Inject(method = "getHitResult",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/util/HitboxHelper;getFixedBoundingBox", remap = false),
            cancellable = true, require = 0, remap = false)
    private static void sparkdlc$hitThroughBodyParts(ProjectileEntity bullet, Entity entity, Vec3d start, Vec3d end,
                                                     CallbackInfoReturnable<Object> cir) {
        if (entity instanceof ServerPlayerEntity target && TaczBulletHits.applies(target)) {
            // Null is TACZ's own "this entity is not hit". / null 即 TACZ 自己的“未命中该实体”。
            cir.setReturnValue(TaczBulletHits.hit(bullet, target, start, end));
        }
    }

    @ModifyExpressionValue(method = {"findEntityOnPath", "findEntitiesOnPath"},
            at = @At(value = "CONSTANT", args = "doubleValue=1.0"), require = 0, remap = false)
    private static double sparkdlc$lookUpWholeBodies(double reach,
                                                     @Local(argsOnly = true) ProjectileEntity bullet) {
        return TaczBulletHits.lookupReach(bullet, reach);
    }
}
