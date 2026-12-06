package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit.TeamFightRefitClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A spectator sees the gun of a team fight refit (owner 2026-12-06: spectators refit too). TACZ Refabricated's refit
 * screen shows no model of its own: the gun it works on is the first-person held item, and vanilla
 * {@code GameRenderer.renderHand} calls {@code HeldItemRenderer.renderItem} only when
 * {@code interactionManager.getCurrentGameMode()} is not {@code SPECTATOR}, so a spectator got the screen around an
 * empty view. That one read, inside {@code renderHand} only, answers {@code ADVENTURE} for a spectator while the
 * refit screen the mod opened is showing on its preview gun ({@link TeamFightRefitClient#isShowingPreviewGun});
 * nothing else in {@code renderHand} or below it asks about spectators. {@code getCurrentGameMode()} itself is
 * untouched, so every other reader still sees a spectator, and outside a refit, for TACZ's screen opened by its own
 * key and without TACZ the read is passed through. With an Iris shader pack the hand is drawn by Iris instead:
 * {@code TaczRefitSpectatorIrisHandMixin}. Client-only presentation.
 * 旁观者能看到团队战改装中的枪（所有者 2026-12-06：旁观者也可以改装）。TACZ Refabricated 的改枪界面自己不显示模型：它操作的枪
 * 就是第一人称手持物品，而原版 {@code GameRenderer.renderHand} 只有在 {@code interactionManager.getCurrentGameMode()} 不是
 * {@code SPECTATOR} 时才调用 {@code HeldItemRenderer.renderItem}，于是旁观者只能看到界面围着空画面。仅在 {@code renderHand}
 * 内的这一次读取，在本模组打开的改枪界面正显示其预览枪时（{@link TeamFightRefitClient#isShowingPreviewGun}），对旁观者回答
 * {@code ADVENTURE}；{@code renderHand} 及其下游没有别处询问旁观者。{@code getCurrentGameMode()} 本身不受影响，其他读取方看到的
 * 仍是旁观者；不在改装中、由 TACZ 自己的按键打开其界面、或没有 TACZ 时，读取原样传递。使用 Iris 光影包时手部改由 Iris 绘制：见
 * {@code TaczRefitSpectatorIrisHandMixin}。纯客户端展示。
 */
@Mixin(GameRenderer.class)
public abstract class TaczRefitSpectatorHandMixin {
    @WrapOperation(
            method = "renderHand",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;getCurrentGameMode()Lnet/minecraft/world/GameMode;"
            )
    )
    private GameMode sparkdlc$drawRefitGunForSpectator(ClientPlayerInteractionManager manager,
                                                       Operation<GameMode> original) {
        GameMode mode = original.call(manager);
        return mode == GameMode.SPECTATOR && TeamFightRefitClient.isShowingPreviewGun() ? GameMode.ADVENTURE : mode;
    }
}
