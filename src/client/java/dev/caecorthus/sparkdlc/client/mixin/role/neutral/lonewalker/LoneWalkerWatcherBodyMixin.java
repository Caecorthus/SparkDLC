package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Skip the entire draw, including debug boxes. Inside MorphlingCorpseStandInMixin (1000) the stand-in is a body too.
 * 跳过整次绘制，包括调试碰撞箱。在 MorphlingCorpseStandInMixin（1000）内侧，变形者的尸体替身也已是尸体实体。
 */
@Mixin(value = EntityRenderDispatcher.class, priority = 900)
public abstract class LoneWalkerWatcherBodyMixin {
    @WrapMethod(method = "render(Lnet/minecraft/entity/Entity;DDDFFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V")
    private void sparkdlc$hideOtherBodiesFromWatcher(Entity entity, double x, double y, double z, float yaw,
                                                      float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers,
                                                      int light, Operation<Void> original) {
        if (entity instanceof PlayerBodyEntity body && LoneWalkerWatcherClient.hidesSkinAndBody(body.getPlayerUuid())) {
            return;
        }
        original.call(entity, x, y, z, yaw, tickDelta, matrices, consumers, light);
    }
}
