package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayClientVisibility;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = WatheClient.class, remap = false, priority = 2900)
public abstract class StowawayInstinctMixin {
    // Applies even to outlines that return before Wathe's event. / 对绕过 Wathe 事件提前返回的描边也生效。
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$camouflage(Entity target, Operation<Integer> original) {
        Integer result = SparkDlcServerConnection.isConfirmedServer()
                ? StowawayClientVisibility.override(MinecraftClient.getInstance().player, target) : null;
        return result == null ? original.call(target) : result;
    }
}
