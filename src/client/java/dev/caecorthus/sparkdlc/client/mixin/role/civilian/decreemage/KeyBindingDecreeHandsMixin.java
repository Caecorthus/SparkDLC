/*
 * Derived from StarRailExpress DecreeKeysMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeInputClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The keys a decree releases for the local player ({@link DecreeInputClient#releasesKey}: hotbar, pick-item,
 * swap-hands and drop under 禁止切换物品, inventory under 禁止打开背包, sprint under 禁止疾跑). RETURN hooks that only turn
 * true into false: the original {@code wasPressed} has already taken the press off the queue, so nothing fires when
 * the decree ends, and a call another lock cancelled at HEAD (stuns, time stop) never gets here. No new key is
 * registered.
 * 律令为本地玩家松开的按键（{@link DecreeInputClient#releasesKey}：“禁止切换物品”下的快捷栏、选取物品、换手与丢弃，“禁止打开背包”下
 * 的背包键，“禁止疾跑”下的疾跑键）。RETURN 钩子只会把 true 改成 false：原版 {@code wasPressed} 已把这次按下从队列中取走，因此律令结束
 * 时不会补发；被其他锁在 HEAD 取消的调用（眩晕、时停）不会到达这里。不注册任何新按键。
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingDecreeHandsMixin {
    @ModifyReturnValue(method = "isPressed", at = @At("RETURN"))
    private boolean sparkdlc$releaseDecreedHeldKey(boolean original) {
        return original && !DecreeInputClient.releasesKey((KeyBinding) (Object) this);
    }

    @ModifyReturnValue(method = "wasPressed", at = @At("RETURN"))
    private boolean sparkdlc$releaseDecreedClick(boolean original) {
        return original && !DecreeInputClient.releasesKey((KeyBinding) (Object) this);
    }
}
