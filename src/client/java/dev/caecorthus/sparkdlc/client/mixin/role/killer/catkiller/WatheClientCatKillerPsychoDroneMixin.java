package dev.caecorthus.sparkdlc.client.mixin.role.killer.catkiller;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.role.killer.catkiller.CatKillerPsychoMusic;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets Wathe's psycho drone wait while the Cat Killer's psycho music plays ({@link CatKillerPsychoMusic}), so the
 * music replaces the drone as in StarRailExpress, whose ambience list played only the higher-priority loop. Ratatouille
 * plays every background ambience whose predicate holds, so Wathe's own drone registration in
 * {@code onInitializeClient} gets its predicate wrapped: the drone's loop fades out when the predicate turns false and
 * starts again after the music ends. Only the {@code AMBIENT_PSYCHO_DRONE} registration is touched; every other Wathe
 * ambience is passed through unchanged.
 * 猫娘杀手的疯魔音乐（{@link CatKillerPsychoMusic}）播放期间让 Wathe 的疯魔低鸣暂停，使音乐像在 StarRailExpress 中那样取代
 * 低鸣（StarRailExpress 的环境音列表只播放优先级更高的循环）。Ratatouille 会播放所有条件成立的背景环境音，因此包装 Wathe 在
 * {@code onInitializeClient} 中登记低鸣时的条件：条件变为 false 时低鸣循环淡出，音乐结束后重新开始。只改动
 * {@code AMBIENT_PSYCHO_DRONE} 这一条登记，其余 Wathe 环境音原样通过。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class WatheClientCatKillerPsychoDroneMixin {
    @WrapOperation(
            method = "onInitializeClient",
            at = @At(
                    value = "NEW",
                    target = "(Lnet/minecraft/sound/SoundEvent;Ldev/doctor4t/ratatouille/client/util/ambience/BackgroundAmbience$PlayPredicate;I)Ldev/doctor4t/ratatouille/client/util/ambience/BackgroundAmbience;"
            )
    )
    private BackgroundAmbience sparkdlc$psychoDroneWaitsForCatMusic(
            SoundEvent sound,
            BackgroundAmbience.PlayPredicate predicate,
            int fadeTicks,
            Operation<BackgroundAmbience> original
    ) {
        if (sound != WatheSounds.AMBIENT_PSYCHO_DRONE) {
            return original.call(sound, predicate, fadeTicks);
        }
        BackgroundAmbience.PlayPredicate wrapped =
                player -> predicate.shouldPlay(player) && !CatKillerPsychoMusic.playing(player);
        return original.call(sound, wrapped, fadeTicks);
    }
}
