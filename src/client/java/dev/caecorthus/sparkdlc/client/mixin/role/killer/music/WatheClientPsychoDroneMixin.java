package dev.caecorthus.sparkdlc.client.mixin.role.killer.music;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.role.killer.music.RolePsychoMusic;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fade just the psycho drone while a role theme is selected. Other Wathe ambiences are untouched.
 * 有专属配乐时只淡出疯魔低鸣，保留 Wathe 的其他环境音。 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class WatheClientPsychoDroneMixin {
    @WrapOperation(
            method = "onInitializeClient",
            at = @At(
                    value = "NEW",
                    target = "(Lnet/minecraft/sound/SoundEvent;Ldev/doctor4t/ratatouille/client/util/ambience/BackgroundAmbience$PlayPredicate;I)Ldev/doctor4t/ratatouille/client/util/ambience/BackgroundAmbience;"
            )
    )
    private BackgroundAmbience sparkdlc$psychoDroneWaitsForRoleMusic(
            SoundEvent sound,
            BackgroundAmbience.PlayPredicate predicate,
            int fadeTicks,
            Operation<BackgroundAmbience> original
    ) {
        if (sound != WatheSounds.AMBIENT_PSYCHO_DRONE) {
            return original.call(sound, predicate, fadeTicks);
        }
        BackgroundAmbience.PlayPredicate wrapped =
                player -> predicate.shouldPlay(player) && !RolePsychoMusic.replacesDrone(player);
        return original.call(sound, wrapped, fadeTicks);
    }
}
