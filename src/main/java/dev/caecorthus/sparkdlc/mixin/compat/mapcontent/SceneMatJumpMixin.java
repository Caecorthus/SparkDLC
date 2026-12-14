package dev.caecorthus.sparkdlc.mixin.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts hay-mat jumps at the takeoff itself. A server player never jumps by its own simulation: vanilla's
 * {@code ServerPlayNetworkHandler.onPlayerMove} calls {@code jump()} when a movement packet shows the player leaving
 * the ground upwards, before the player is moved, so the player still stands where it took off. Sampling positions
 * once per tick instead would miss a landing and the next takeoff arriving between two ticks. TAIL: a jump another
 * rule cancelled never counts. Server players only.
 * 在起跳那一刻计数草垫蹦跶。服务端玩家不会由自己的模拟起跳：原版 {@code ServerPlayNetworkHandler.onPlayerMove} 在移动数据包显示
 * 玩家向上离地时、移动玩家之前调用 {@code jump()}，此时玩家仍站在起跳处。改为每刻采样位置会漏掉在两刻之间先后到达的落地与
 * 下一次起跳。位于 TAIL：被其他规则取消的跳跃永不计数。仅作用于服务端玩家。
 */
@Mixin(PlayerEntity.class)
public abstract class SceneMatJumpMixin {
    @Inject(method = "jump", at = @At("TAIL"))
    private void sparkdlc$countHayMatJump(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            MapTaskService.onJump(player);
        }
    }
}
