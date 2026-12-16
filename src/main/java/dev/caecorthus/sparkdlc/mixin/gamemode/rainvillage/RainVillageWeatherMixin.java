package dev.caecorthus.sparkdlc.mixin.gamemode.rainvillage;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla tells every player on the server when rain starts or stops in any world. The underworld's rain stays in the
 * world of its round: the lobby and other matches do not see it.
 * 任何世界开始或停止下雨时，原版都会通知服务器上的所有玩家。里世界的雨只留在其对局所在的世界：大厅与其他对局看不到。
 */
@Mixin(ServerWorld.class)
public abstract class RainVillageWeatherMixin {
    @WrapOperation(
            method = "tickWeather",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/PlayerManager;sendToAll(Lnet/minecraft/network/packet/Packet;)V"
            )
    )
    private void sparkdlc$rainOfItsOwnWorld(PlayerManager players, Packet<?> packet, Operation<Void> original) {
        ServerWorld world = (ServerWorld) (Object) this;
        if (RainVillageRoundComponent.KEY.get(world).active()) {
            players.sendToDimension(packet, world.getRegistryKey());
        } else {
            original.call(players, packet);
        }
    }
}
