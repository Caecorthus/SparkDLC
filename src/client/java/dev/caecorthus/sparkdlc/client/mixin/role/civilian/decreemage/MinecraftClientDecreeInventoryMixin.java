/*
 * Derived from StarRailExpress DecreeMinecraftMixin (setScreen) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeInputClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 禁止打开背包 on the local client (the Knight duel lock's pattern):
 * <ul>
 *   <li>{@code setScreen} HEAD: every open path of an inventory or a container ends here (Wathe swaps in its
 *   {@code LimitedInventoryScreen} inside {@code handleInputEvents}, a container arrives with the server's open
 *   packet), so the refusal is here ({@link DecreeInputClient#blocksScreen}).</li>
 *   <li>{@code tick} HEAD: one that was already open when the decree began is closed.</li>
 * </ul>
 * “禁止打开背包”在本地客户端上的部分（沿用骑士决斗锁的写法）：
 * <ul>
 *   <li>{@code setScreen} HEAD：打开背包或容器的所有路径最终都到这里（Wathe 在 {@code handleInputEvents} 内换上它的
 *   {@code LimitedInventoryScreen}，容器随服务端的打开数据包到达），因此在这里拒绝（{@link DecreeInputClient#blocksScreen}）。</li>
 *   <li>{@code tick} HEAD：关闭律令开始时已打开的此类界面。</li>
 * </ul>
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientDecreeInventoryMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseDecreedInventory(Screen screen, CallbackInfo ci) {
        if (DecreeInputClient.blocksScreen(screen)) {
            DecreeInputClient.afterRefusedOpen(screen);
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void sparkdlc$closeDecreedInventory(CallbackInfo ci) {
        DecreeInputClient.tick((MinecraftClient) (Object) this);
    }
}
