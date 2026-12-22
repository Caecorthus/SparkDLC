package dev.caecorthus.sparkdlc.mixin.wathe;

import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The Moment rewind needs Wathe's type as well as the timer: quiet forms do not count towards the sound.
 * 孤行者时刻回溯时，除了计时还需读取 Wathe 的疯魔类型：静音形态不计入全场音效。
 */
@Mixin(value = PlayerPsychoComponent.class, remap = false)
public interface PlayerPsychoComponentAccessor {
    @Accessor("psychoType")
    PsychoType sparkdlc$getPsychoType();
}
