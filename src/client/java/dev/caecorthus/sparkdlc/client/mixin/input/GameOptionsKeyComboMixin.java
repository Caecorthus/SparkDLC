package dev.caecorthus.sparkdlc.client.mixin.input;

import dev.caecorthus.sparkdlc.client.input.combo.KeyComboStore;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reads the chosen key combinations right after vanilla read the keys from {@code options.txt}, and writes them when
 * vanilla writes that file ({@link KeyComboStore}). {@code load} first runs inside the {@link GameOptions}
 * constructor, before {@code MinecraftClient.options} is assigned, so the bindings are taken from this object.
 * 在原版从 {@code options.txt} 读完按键之后读取所选组合键，并在原版写该文件时写入（{@link KeyComboStore}）。{@code load} 首次执行
 * 是在 {@link GameOptions} 的构造函数里，那时 {@code MinecraftClient.options} 尚未赋值，因此绑定取自本对象。
 */
@Mixin(GameOptions.class)
public abstract class GameOptionsKeyComboMixin {
    @Shadow
    @Final
    public KeyBinding[] allKeys;

    @Inject(method = "load", at = @At("RETURN"))
    private void sparkdlc$loadKeyCombos(CallbackInfo ci) {
        KeyComboStore.load(this.allKeys);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void sparkdlc$saveKeyCombos(CallbackInfo ci) {
        KeyComboStore.save(this.allKeys);
    }
}
