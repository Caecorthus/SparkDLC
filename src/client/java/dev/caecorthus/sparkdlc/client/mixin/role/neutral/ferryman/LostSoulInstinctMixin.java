package dev.caecorthus.sparkdlc.client.mixin.role.neutral.ferryman;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = WatheClient.class, remap = false, priority = 2900)
public abstract class LostSoulInstinctMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$hideLostSoul(Entity target, Operation<Integer> original) {
        if (SparkDlcServerConnection.isConfirmedServer() && target instanceof PlayerEntity player) {
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            var role = game.getRole(player);
            if (game.isRunning() && role != null && FerrymanRules.LOST_SOUL_ID.equals(role.identifier())) return -1;
        }
        return original.call(target);
    }
}
