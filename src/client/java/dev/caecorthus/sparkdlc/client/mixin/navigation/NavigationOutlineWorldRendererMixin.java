package dev.caecorthus.sparkdlc.client.mixin.navigation;

import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationOutlines;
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
 * Client-only seams of the navigation goal silhouette ({@code TaskNavigationOutlines}) inside
 * {@code WorldRenderer#render}, mirroring the smoke mask's discipline: non-cancellable {@code @Inject}s without
 * captured locals, so Wathe's {@code @Local} and NoellesRoles' {@code CAPTURE_FAILHARD} in the same method are
 * unaffected, and nothing runs while navigation is off or the goal is not a block.
 * <ul>
 *   <li>{@code render} HEAD (read-only): remembers the camera position and tick counter — both parameters, never
 *   locals — and arms the pass.</li>
 *   <li>after {@code OutlineVertexConsumerProvider#draw()}: the goal's real models join the outline target beside
 *   whatever the entities left in it.</li>
 *   <li>at the entity_outline post chain invocation: notes that vanilla ran the chain itself, so it is never run
 *   twice. The same invocation point the smoke mask brackets; the two callbacks are independent.</li>
 *   <li>at the first {@code Long2ObjectMap#long2ObjectEntrySet} (the destroyProgress stage, right after the
 *   conditional chain): when no entity outline ran the chain this frame, runs it once for the silhouette.</li>
 * </ul>
 * 导航目标剪影（{@code TaskNavigationOutlines}）在 {@code WorldRenderer#render} 内的纯客户端接缝，遵循烟雾遮罩的
 * 同一纪律：不可取消且不捕获局部变量的 {@code @Inject}，因此同一方法中 Wathe 的 {@code @Local} 与 NoellesRoles 的
 * {@code CAPTURE_FAILHARD} 不受影响；导航关闭或目标不是方块时什么都不执行。{@code render} HEAD（只读）：记录相机
 * 位置与 tick 计数器——都是参数而非局部变量——并使本次渲染进入就绪状态；{@code OutlineVertexConsumerProvider#draw()}
 * 之后：目标的真实模型与实体留下的内容一起进入描边目标；entity_outline 后处理链的调用点：记录原版已自行运行
 * 后处理链，使其绝不重复执行——与烟雾遮罩包夹的是同一个调用点，两组回调互不干扰；第一个
 * {@code Long2ObjectMap#long2ObjectEntrySet}（destroyProgress 阶段，紧接有条件的后处理链之后）：本帧没有实体描边
 * 运行后处理链时，为剪影补运行一次。
 */
@Mixin(WorldRenderer.class)
public abstract class NavigationOutlineWorldRendererMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Shadow
    @Nullable
    private PostEffectProcessor entityOutlinePostProcessor;

    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$beginNavigationOutlinePass(RenderTickCounter tickCounter, boolean renderBlockOutline,
                                                     Camera camera, GameRenderer gameRenderer,
                                                     LightmapTextureManager lightmapTextureManager,
                                                     Matrix4f positionMatrix, Matrix4f projectionMatrix,
                                                     CallbackInfo ci) {
        TaskNavigationOutlines.beginPass(camera, tickCounter);
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/OutlineVertexConsumerProvider;draw()V",
            shift = At.Shift.AFTER))
    private void sparkdlc$drawNavigationOutlines(CallbackInfo ci) {
        TaskNavigationOutlines.drawOutlines();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gl/PostEffectProcessor;render(F)V", ordinal = 0))
    private void sparkdlc$noteVanillaOutlineChain(CallbackInfo ci) {
        TaskNavigationOutlines.noteChainRan();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;long2ObjectEntrySet()Lit/unimi/dsi/fastutil/objects/ObjectSet;",
            ordinal = 0))
    private void sparkdlc$finishNavigationOutlines(CallbackInfo ci) {
        if (entityOutlinePostProcessor != null && client.player != null) {
            TaskNavigationOutlines.finishOutlines(entityOutlinePostProcessor);
        }
    }
}
