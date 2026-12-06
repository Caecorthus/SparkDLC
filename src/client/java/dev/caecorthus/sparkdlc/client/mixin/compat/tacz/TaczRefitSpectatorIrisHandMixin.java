package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TeamFightRefitClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Optional Iris seam of {@code TaczRefitSpectatorHandMixin} (the modpack ships no Iris; players bring their own
 * version). With a shader pack in use Iris skips vanilla {@code GameRenderer.renderHand} and draws the hand in its
 * own passes ({@code HandRenderer.renderSolid} / {@code renderTranslucent}), both behind
 * {@code HandRenderer.canRender(Camera, GameRenderer)}, which refuses a spectator by the same
 * {@code interactionManager.getCurrentGameMode() != SPECTATOR} read as vanilla. That read, inside {@code canRender}
 * only, answers {@code ADVENTURE} for a spectator while the refit screen the mod opened is showing on its preview gun
 * ({@link TeamFightRefitClient#isShowingPreviewGun}); Iris's other conditions (first person, hand not hidden, HUD
 * shown, not sleeping) are left to it.
 *
 * <p>{@code canRender} is Iris's own method, so its name is the same in every environment and is given without a
 * descriptor and not remapped; the wrapped call is vanilla's, hence {@code remap = true} on the {@code @At}. Not a
 * public API of Iris: {@code @Pseudo}, {@code remap = false}, {@code require = 0}. With Iris absent or a renamed seam
 * nothing is applied, and a spectator's refit under a shader pack goes without the gun model as before (fail open).
 * Client-only presentation.</p>
 *
 * {@code TaczRefitSpectatorHandMixin} 的可选 Iris 接缝（整合包不带 Iris，玩家自带版本）。使用光影包时 Iris 跳过原版
 * {@code GameRenderer.renderHand}，在自己的阶段里绘制手部（{@code HandRenderer.renderSolid} / {@code renderTranslucent}），
 * 两者都以 {@code HandRenderer.canRender(Camera, GameRenderer)} 为前提，而它与原版一样通过
 * {@code interactionManager.getCurrentGameMode() != SPECTATOR} 这次读取拒绝旁观者。仅在 {@code canRender} 内的这次读取，在本模组
 * 打开的改枪界面正显示其预览枪时（{@link TeamFightRefitClient#isShowingPreviewGun}），对旁观者回答 {@code ADVENTURE}；Iris 的其他
 * 条件（第一人称、未隐藏手部、显示 HUD、未在睡觉）仍由它自己判断。
 *
 * <p>{@code canRender} 是 Iris 自己的方法，因此在任何环境下名称都相同，这里不带描述符给出且不参与重映射；被包装的调用属于原版，
 * 所以 {@code @At} 上写 {@code remap = true}。并非 Iris 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}。
 * 没有 Iris 或接缝改名时什么都不应用，光影包下旁观者的改装与之前一样看不到枪模型（失败即放行）。纯客户端展示。</p>
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pathways.HandRenderer", remap = false)
public abstract class TaczRefitSpectatorIrisHandMixin {
    @WrapOperation(method = "canRender", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;getCurrentGameMode()Lnet/minecraft/world/GameMode;"),
            require = 0, remap = false)
    private GameMode sparkdlc$drawRefitGunForSpectator(ClientPlayerInteractionManager manager,
                                                       Operation<GameMode> original) {
        GameMode mode = original.call(manager);
        return mode == GameMode.SPECTATOR && TeamFightRefitClient.isShowingPreviewGun() ? GameMode.ADVENTURE : mode;
    }
}
