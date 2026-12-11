package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No vanilla spectator outlines for a watcher of a Lone Walker Moment (owner 2026-12-11,
 * {@link LoneWalkerWatcherClient}). Vanilla outlines every player for a spectator who holds the "highlight players
 * (spectators)" key; Wathe releases that key for living players only, so a dead one could still mark everybody
 * through the walls. The one read of the key inside {@code hasOutline} answers "released" for a watcher; the key
 * binding itself and everybody else's outlines (Glowing, Wathe's instinct return, the other {@code hasOutline} hooks)
 * are untouched.
 * 孤行者时刻的观看者没有原版的旁观者高亮（所有者 2026-12-11，{@link LoneWalkerWatcherClient}）。旁观者按住“高亮玩家（旁观者）”键时，
 * 原版会给每名玩家描边；Wathe 只为存活玩家松开该键，因此死者仍可隔墙标出所有人。{@code hasOutline} 中对该键的唯一一次读取对观看者返回
 * “未按下”；按键绑定本身与其他一切描边（发光、Wathe 的本能返回值、其他 {@code hasOutline} 钩子）不受影响。
 */
@Mixin(MinecraftClient.class)
public abstract class LoneWalkerWatcherOutlineMixin {
    @WrapOperation(
            method = "hasOutline",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;isPressed()Z")
    )
    private boolean sparkdlc$releaseSpectatorOutlinesForLoneWalkerWatcher(KeyBinding key, Operation<Boolean> original) {
        return !LoneWalkerWatcherClient.isLocalWatcher() && original.call(key);
    }
}
