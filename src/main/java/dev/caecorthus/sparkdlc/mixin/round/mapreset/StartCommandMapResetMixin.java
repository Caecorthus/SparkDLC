package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.command.StartCommand;
import net.minecraft.server.command.ServerCommandSource;
import org.spongepowered.asm.mixin.Mixin;

/** Both spellings and Wathe's synchronous supporter check share this executor, unlike the horn and auto-start.
 * 两种命令写法和 Wathe 的同步赞助者检查都经过这里，号角与自动开局不经过。
 */
@Mixin(value = StartCommand.class, remap = false)
public abstract class StartCommandMapResetMixin {
    @WrapMethod(method = "execute")
    private static int sparkdlc$useCommandMode(ServerCommandSource source, GameMode mode, MapEffect effect,
                                              int minutes, Operation<Integer> original) {
        return SlimeMaps.runStartCommand(source, () -> original.call(source, mode, effect, minutes));
    }
}
