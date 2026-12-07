package dev.caecorthus.sparkdlc.client.mixin.hotbar;

import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The press queue of a key binding, so the hotbar wheel can hand a pick to vanilla as one press of a hotbar key
 * ({@code hotbar.HotbarWheel}); {@code KeyBinding#onKeyPressed} is keyed by physical key and would miss a hotbar key
 * that is unbound or shares its key.
 * 按键绑定的按下队列，使快捷栏轮盘能把选择以按下一次快捷栏数字键的形式交给原版（hotbar.HotbarWheel）；
 * KeyBinding#onKeyPressed 按物理按键查找，未绑定或与其他绑定共用按键的数字键会被漏掉。
 */
@Mixin(KeyBinding.class)
public interface HotbarKeyPressAccessor {
    @Accessor("timesPressed")
    int sparkdlc$getTimesPressed();

    @Accessor("timesPressed")
    void sparkdlc$setTimesPressed(int timesPressed);
}
