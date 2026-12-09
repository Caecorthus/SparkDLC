package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEditGhostOutlines;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-only seams of the map editor's spawn-point mannequins ({@code MapEditGhostOutlines}) inside
 * {@code WorldRenderer#render}, mirroring {@code NavigationOutlineWorldRendererMixin} one-to-one: the same three
 * injection points, the same discipline of non-cancellable {@code @Inject}s without captured locals, so the two
 * passes coexist beside Wathe's {@code @Local} and NoellesRoles' {@code CAPTURE_FAILHARD} in this method.
 * <ul>
 *   <li>{@code render} HEAD (read-only): remembers the camera position and tick counter — both parameters, never
 *   locals — and arms the pass while the editor visualization is active.</li>
 *   <li>after {@code OutlineVertexConsumerProvider#draw()}: the mannequins join the outline target beside whatever
 *   the entities left in it.</li>
 *   <li>at the entity_outline post chain invocation: notes that vanilla ran the chain itself, so it is never run
 *   twice.</li>
 *   <li>at the first {@code Long2ObjectMap#long2ObjectEntrySet} (the destroyProgress stage, right after the
 *   conditional chain): when no entity outline ran the chain this frame, runs it once for the mannequins.</li>
 * </ul>
 * 地图编辑器落点人偶（{@code MapEditGhostOutlines}）在 {@code WorldRenderer#render} 内的纯客户端接缝，与
 * {@code NavigationOutlineWorldRendererMixin} 一比一对应：同样的三个注入点、同样的纪律——不可取消且不捕获局部变量的
 * {@code @Inject}，因此两条通道能与本方法中 Wathe 的 {@code @Local} 及 NoellesRoles 的 {@code CAPTURE_FAILHARD} 共存。
 * {@code render} HEAD（只读）：记录相机位置与 tick 计数器——都是参数而非局部变量——并在编辑器可视化激活时使本次渲染
 * 就绪；{@code OutlineVertexConsumerProvider#draw()} 之后：人偶与实体留下的内容一起进入描边目标；entity_outline
 * 后处理链的调用点：记录原版已自行运行后处理链，使其绝不重复执行；第一个 {@code Long2ObjectMap#long2ObjectEntrySet}
 * （destroyProgress 阶段，紧接有条件的后处理链之后）：本帧没有实体描边运行后处理链时，为人偶补运行一次。
 */
@Mixin(WorldRenderer.class)
public abstract class MapEditOutlineWorldRendererMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Shadow
    @Nullable
    private PostEffectProcessor entityOutlinePostProcessor;

    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$beginMapEditGhostPass(RenderTickCounter tickCounter, boolean renderBlockOutline,
                                                Camera camera, GameRenderer gameRenderer,
                                                LightmapTextureManager lightmapTextureManager,
                                                Matrix4f positionMatrix, Matrix4f projectionMatrix,
                                                CallbackInfo ci) {
        MapEditGhostOutlines.beginPass(camera, tickCounter);
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/OutlineVertexConsumerProvider;draw()V",
            shift = At.Shift.AFTER))
    private void sparkdlc$drawMapEditGhosts(CallbackInfo ci) {
        MapEditGhostOutlines.drawOutlines();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gl/PostEffectProcessor;render(F)V", ordinal = 0))
    private void sparkdlc$noteVanillaOutlineChainForGhosts(CallbackInfo ci) {
        MapEditGhostOutlines.noteChainRan();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;long2ObjectEntrySet()Lit/unimi/dsi/fastutil/objects/ObjectSet;",
            ordinal = 0))
    private void sparkdlc$finishMapEditGhosts(CallbackInfo ci) {
        if (entityOutlinePostProcessor != null && client.player != null) {
            MapEditGhostOutlines.finishOutlines(entityOutlinePostProcessor);
        }
    }
}
