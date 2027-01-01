package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Both vanilla chat keys and command suggestions open a ChatScreen here, independently of Wathe's message filter.
 * 聊天键、命令键和命令建议都从这里打开聊天栏，和 Wathe 的消息过滤分开。
 */
@Mixin(MinecraftClient.class)
public abstract class LoneWalkerChatMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$blockMomentChat(@Nullable Screen screen, CallbackInfo ci) {
        if (LoneWalkerWatcherClient.blocksChat(screen)) {
            ci.cancel();
        }
    }
}
