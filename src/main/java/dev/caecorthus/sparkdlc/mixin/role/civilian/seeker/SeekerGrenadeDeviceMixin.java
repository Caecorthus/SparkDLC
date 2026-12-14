package dev.caecorthus.sparkdlc.mixin.role.civilian.seeker;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe grenade (incl. Bomb Maniac): onCollision HEAD blast (sphere + shared blast cover) breaks devices; server
 * only. The blast is an area effect, not an aimed ray: devices inside a 3.5-block sphere around the grenade box centre
 * that the shared blast cover reaches (a straight ray to some sample point, its reach shortened by the hardness of the
 * blocks it crosses; {@code GrenadeBlastService.targetCover}) break, attributed to the thrower when it is an online
 * player; players are still killed by Wathe's own loop afterwards, unchanged (no cancel, no redirect).
 * {@code onCollision} is a vanilla override, so the selector keeps {@code remap = true}.
 * Wathe 手雷（含炸弹狂人）：onCollision HEAD 处的爆炸（球 + 共用爆炸遮挡）打坏设备；仅服务端。爆炸是范围效果而非瞄准射线：
 * 以手雷碰撞箱中心为球心、半径 3.5 格内且共用爆炸遮挡判定能波及（到任一采样点的直线射线，射程随途经方块的硬度缩短；
 * {@code GrenadeBlastService.targetCover}）的设备都会被打坏，投掷者为在线玩家时归属于他；
 * 玩家随后仍由 Wathe 自己的循环照常击杀（不取消、不重定向）。{@code onCollision} 是原版覆写，选择器保持 {@code remap = true}。
 */
@Mixin(GrenadeEntity.class)
public abstract class SeekerGrenadeDeviceMixin {
    @Inject(method = "onCollision(Lnet/minecraft/util/hit/HitResult;)V", at = @At("HEAD"))
    private void sparkdlc$breakSeekerDevicesInBlast(HitResult hitResult, CallbackInfo ci) {
        GrenadeEntity grenade = (GrenadeEntity) (Object) this;
        if (grenade.isRemoved() || !(grenade.getWorld() instanceof ServerWorld world)) {
            return;
        }
        ServerPlayerEntity thrower = grenade.getOwner() instanceof ServerPlayerEntity player ? player : null;
        SeekerDeviceHits.onBlast(world, grenade.getBoundingBox().getCenter(), SeekerDamageRules.GRENADE_RADIUS,
                thrower, SeekerBreakSource.GRENADE);
    }
}
