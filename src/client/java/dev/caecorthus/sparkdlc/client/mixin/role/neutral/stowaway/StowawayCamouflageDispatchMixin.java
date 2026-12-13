package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayCamouflageTextures;
import java.util.Map;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dispatcher side of the Stowaway's camouflage (owner 2026-12-12), for every viewer:
 * <ul>
 *   <li>{@code render}: a camouflaged Stowaway casts no round entity shadow (the shadow radius the renderer answers
 *   becomes 0, which vanilla reads as "no shadow").</li>
 *   <li>{@code getRenderer} HEAD: a camouflaged Stowaway is drawn by the renderer of its own skin model, the one the
 *   camouflage texture is painted for ({@code StowawayCamouflageTextures}, slim or wide arms). NoellesRoles swaps the
 *   model to a shuffled player's for a low-sanity viewer ({@code insaneSeesMorphs}); that hallucination must not reach
 *   the camouflage. Priority 400: HEAD callbacks run in ascending priority, so this answers before NoellesRoles (1100),
 *   the Morphling reagent (1000) and the Wraith projection (1200), as the camouflage texture does.</li>
 * </ul>
 * 偷渡客变色在渲染分发器上的部分（所有者 2026-12-12），对所有观察者生效：
 * <ul>
 *   <li>{@code render}：已变色的偷渡客没有圆形实体阴影（渲染器给出的阴影半径变为 0，原版视为“无阴影”）。</li>
 *   <li>{@code getRenderer} HEAD：已变色的偷渡客使用其自身皮肤模型的渲染器绘制，即变色贴图所对应的模型
 *   （{@code StowawayCamouflageTextures}，细臂或宽臂）。NoellesRoles 会为低理智观察者把模型换成被洗牌玩家的模型
 *   （{@code insaneSeesMorphs}）；这种幻觉不得作用于变色。优先级 400：HEAD 回调按优先级从低到高执行，因此它先于 NoellesRoles
 *   （1100）、变形者试剂（1000）与冤魂投影（1200）作答，与变色贴图一致。</li>
 * </ul>
 */
@SuppressWarnings("unchecked")
@Mixin(value = EntityRenderDispatcher.class, priority = 400)
public abstract class StowawayCamouflageDispatchMixin {
    @Shadow
    private Map<SkinTextures.Model, EntityRenderer<? extends PlayerEntity>> modelRenderers;

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/EntityRenderer;getShadowRadius(Lnet/minecraft/entity/Entity;)F"))
    private float sparkdlc$noCamouflageShadow(float radius, @Local(argsOnly = true) Entity entity) {
        return entity instanceof AbstractClientPlayerEntity player && StowawayCamouflageTextures.disguised(player)
                ? 0.0F : radius;
    }

    @Inject(method = "getRenderer", at = @At("HEAD"), cancellable = true)
    private <T extends Entity> void sparkdlc$ownModelWhileCamouflaged(T entity,
            CallbackInfoReturnable<EntityRenderer<? super T>> cir) {
        if (!(entity instanceof AbstractClientPlayerEntity player) || !StowawayCamouflageTextures.disguised(player)) {
            return;
        }
        EntityRenderer<? extends PlayerEntity> renderer = modelRenderers.get(player.getSkinTextures().model());
        if (renderer != null) {
            cir.setReturnValue((EntityRenderer<? super T>) renderer);
        }
    }
}
