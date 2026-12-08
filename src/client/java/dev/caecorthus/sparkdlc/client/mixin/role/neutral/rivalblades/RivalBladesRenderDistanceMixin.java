package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesGlow;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A glowing duellist is drawn past the vanilla player render distance (about 64 blocks), so its outline is seen across
 * the map. The server keeps it tracked map-wide ({@code RivalDuelTrackingMixin}); the client's own chunk render
 * distance still applies.
 * 发光的决斗者在超过原版玩家渲染距离（约 64 格）时仍会绘制，使其描边全图可见。服务端让它保持全图追踪
 * （{@code RivalDuelTrackingMixin}）；客户端自身的区块渲染距离仍然有效。
 */
@Mixin(Entity.class)
public abstract class RivalBladesRenderDistanceMixin {
    @ModifyReturnValue(method = "shouldRender(D)Z", at = @At("RETURN"))
    private boolean sparkdlc$drawGlowingDuellistFar(boolean original) {
        return original || RivalBladesGlow.drawsFar((Entity) (Object) this);
    }
}
