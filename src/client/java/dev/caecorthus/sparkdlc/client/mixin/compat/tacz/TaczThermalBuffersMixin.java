package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.compat.tacz.TaczThermalSceneVertices;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * TACZ Refabricated's thermal scope wraps the vertex provider of every heat-source entity
 * ({@code ScopeThermalRenderer.ThermalBuffers}) and answers an outline-capable layer with
 * {@code VertexConsumers.union(scene, mask)}. Here the scene half of that one union becomes a
 * {@link TaczThermalSceneVertices} over the same buffer, which fetches the layer's buffer again when it was drawn in
 * the middle of a model. Without it, Entity Texture Features' emissive or enchanted overlay ended the scene buffer and
 * the next model part crashed the client with "Not building!" (owner 2026-12-06, a corpse seen through a thermal
 * scope). The mask half, the layers TACZ wraps and every other answer of the provider are untouched.
 *
 * <p>{@code getBuffer} keeps its name in every environment, so the method is given as a string that is not remapped;
 * the union call is vanilla's and is remapped with the rest of the mod.</p>
 *
 * <p>Not a public API of TACZ: {@code @Pseudo}, {@code remap = false}, {@code require = 0}. Without TACZ, or with a
 * renamed seam, nothing is applied.</p>
 *
 * TACZ Refabricated 的热成像瞄具会包装每个热源实体的顶点 provider（{@code ScopeThermalRenderer.ThermalBuffers}），并对可描边图层
 * 回答 {@code VertexConsumers.union(scene, mask)}。这里把这一个 union 的“场景”一半换成同一缓冲之上的
 * {@link TaczThermalSceneVertices}：缓冲在模型中途被绘制后，它会重新取该图层的缓冲。没有它时，Entity Texture Features 的发光或
 * 附魔覆盖层会结束场景缓冲，下一个模型部件便以 “Not building!” 让客户端崩溃（所有者 2026-12-06，透过热成像瞄具看到尸体）。遮罩
 * 一半、TACZ 包装哪些图层、以及 provider 的其他回答都不受影响。
 *
 * <p>{@code getBuffer} 在任何环境下名称都相同，因此方法以不参与重映射的字符串给出；union 调用是原版的，与模组其余部分一起重映射。</p>
 *
 * <p>并非 TACZ 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}。没有 TACZ 或接缝改名时什么都不应用。</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.renderer.scope.ScopeThermalRenderer$ThermalBuffers", remap = false)
public abstract class TaczThermalBuffersMixin {
    @Shadow(remap = false)
    @Final
    private VertexConsumerProvider source;

    @WrapOperation(
            method = "getBuffer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/VertexConsumers;union(Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/VertexConsumer;)Lnet/minecraft/client/render/VertexConsumer;",
                    remap = true
            ),
            require = 0,
            remap = false
    )
    private VertexConsumer sparkdlc$keepSceneVerticesAlive(VertexConsumer scene, VertexConsumer mask,
                                                           Operation<VertexConsumer> original,
                                                           @Local(argsOnly = true) RenderLayer layer) {
        return original.call(new TaczThermalSceneVertices(this.source, layer, scene), mask);
    }
}
