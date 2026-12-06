package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczLocalAim;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe's in-round crosshair is not drawn while the local player aims down the sights of a TACZ Refabricated gun
 * (owner 2026-12-05): the sight is the aiming point, and Wathe's dot would sit on top of it. In a round Wathe's
 * {@code @WrapMethod} on {@code InGameHud.renderCrosshair} calls {@code CrosshairRenderer.renderCrosshair} instead of
 * the vanilla body, so nothing that hides the vanilla crosshair reaches it; this HEAD cancel does. "Aiming" is
 * {@link TaczLocalAim}'s answer (a gun in the main hand, TACZ's {@code isAim()} and an aiming progress above 0), so
 * the crosshair goes as the gun starts to rise and is back when the aim key is released. Without TACZ, without a gun
 * or without an aim the handler returns and Wathe draws exactly as before.
 *
 * <p>A plain HEAD cancel at the default priority, like {@code DronePilotCrosshairMixin}: it returns before Wathe
 * touches the matrix stack or the blend state, and the TAIL glyphs of other features are skipped with it. The mod's
 * other HEAD handlers on this method answer for their own held items or for the drone view, never for a TACZ gun; the
 * forced-melee lock indicator and the Blind view's plain reticle (an outer whole-method wrap) are the mod's own
 * drawings and are not changed here. {@code remap = false}: Wathe class; Loom expands the bare method name through the
 * parameter list.</p>
 *
 * 本地玩家用 TACZ Refabricated 的枪械举枪瞄准时，不绘制 Wathe 的对局准星（所有者 2026-12-05）：此时瞄具就是瞄准点，Wathe 的
 * 准星点会压在它上面。对局中 Wathe 对 {@code InGameHud.renderCrosshair} 的 {@code @WrapMethod} 调用
 * {@code CrosshairRenderer.renderCrosshair} 来代替原版方法体，因此任何隐藏原版准星的做法都够不到它；这里的 HEAD 取消可以。
 * “瞄准”以 {@link TaczLocalAim} 的回答为准（主手是枪、TACZ 的 {@code isAim()} 为真且瞄准进度大于 0），所以枪刚开始抬起准星就
 * 消失，松开瞄准键即恢复。没有 TACZ、手上不是枪或没有瞄准时处理方法直接返回，Wathe 的绘制与原先完全一致。
 *
 * <p>与 {@code DronePilotCrosshairMixin} 一样，是默认优先级的普通 HEAD 取消：在 Wathe 动矩阵栈与混合状态之前返回，其他功能的
 * TAIL 图标也随之跳过。本模组在此方法上的其他 HEAD 处理只对各自的手持物品或无人机视角作答，不会对 TACZ 枪械作答；强制近战的
 * 锁定指示与盲人视图的普通准星（外层的整方法包裹）是本模组自己的绘制，这里不改动。{@code remap = false}：Wathe 类；Loom 通过
 * 参数列表把裸方法名展开。</p>
 */
@Mixin(value = CrosshairRenderer.class, remap = false)
public abstract class TaczAimCrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$hideWatheCrosshairWhileAiming(MinecraftClient client, ClientPlayerEntity player,
                                                                DrawContext context, RenderTickCounter tickCounter,
                                                                CallbackInfo ci) {
        if (TaczLocalAim.magnification(player) != TaczLocalAim.NOT_AIMING) {
            ci.cancel();
        }
    }
}
