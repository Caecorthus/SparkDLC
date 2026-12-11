/*
 * Derived from StarRailExpress EntityCantUpdatePositionMixin and PlayerAnimationStopMixin at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.timestop;

import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Another player drawn frozen ({@code TimeStopClient#rendersFrozen}) does not tick on this client: no position or
 * rotation lerp toward the server's updates, no limb swing, no age (so no idle sway). Its previous and last-render
 * position and rotations are set to the current ones first, so the world renderer's interpolation stands still too.
 * When time resumes it ticks again and lerps to wherever the server has it. StarRailExpress cancelled the position
 * lerp and drew a snapshot with zero partial ticks; skipping the remote player's tick does both at once.
 * 按冻结状态绘制的其他玩家（{@code TimeStopClient#rendersFrozen}）在本客户端不 tick：不向服务端的更新插值位置与朝向，不摆动四肢，
 * 不增长年龄（因此没有待机晃动）。先把其上一刻位置、上次渲染位置与朝向设为当前值，世界渲染器的插值也就静止。时间恢复后它重新
 * tick，并插值到服务端所在的位置。StarRailExpress 取消位置插值并以零部分刻绘制快照；跳过远程玩家的 tick 同时做到这两点。
 */
@Mixin(OtherClientPlayerEntity.class)
public abstract class TimeStopFrozenPlayerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$standStillInStoppedTime(CallbackInfo ci) {
        OtherClientPlayerEntity self = (OtherClientPlayerEntity) (Object) this;
        if (!TimeStopClient.rendersFrozen(self)) {
            return;
        }
        self.prevX = self.getX();
        self.prevY = self.getY();
        self.prevZ = self.getZ();
        self.lastRenderX = self.getX();
        self.lastRenderY = self.getY();
        self.lastRenderZ = self.getZ();
        self.prevYaw = self.getYaw();
        self.prevPitch = self.getPitch();
        self.prevBodyYaw = self.bodyYaw;
        self.prevHeadYaw = self.headYaw;
        ci.cancel();
    }
}
