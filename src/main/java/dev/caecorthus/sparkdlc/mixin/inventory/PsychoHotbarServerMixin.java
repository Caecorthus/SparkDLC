package dev.caecorthus.sparkdlc.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.inventory.PsychoHotbarSelection;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTasks;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Wraps Wathe's priority-1000 slot check on the main thread. / 在主线程包住 Wathe 优先级 1000 的快捷栏检查。 */
@Mixin(value = ServerPlayNetworkHandler.class, priority = 1100)
public abstract class PsychoHotbarServerMixin {
    @Shadow public ServerPlayerEntity player;

    @WrapMethod(method = "onUpdateSelectedSlot")
    private void sparkdlc$letBatlessPsychoSwitch(UpdateSelectedSlotC2SPacket packet, Operation<Void> original) {
        NetworkThreadUtils.forceMainThread(packet, (ServerPlayNetworkHandler) (Object) this, player.getServerWorld());
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0 && (CommanderRole.isCommander(player) || NatsumeTasks.manic(player))) {
            PsychoHotbarSelection.runWithoutBatLock(psycho, () -> original.call(packet));
        } else {
            original.call(packet);
        }
    }
}
