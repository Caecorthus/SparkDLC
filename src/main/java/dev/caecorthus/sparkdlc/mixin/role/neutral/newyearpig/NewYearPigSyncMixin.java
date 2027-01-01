package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigPlayer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.sync.ComponentPacketWriter;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CCA disconnects recipients missing a required channel. Fabric's fake connection never drains that queue.
 * Skip only the recipient: real viewers still need the guest's Pig component.
 * CCA 会断开缺少必要频道的接收端，假连接却永远不会清空断开队列。只跳过接收方，真人仍要收到年猪的猪词条。
 */
@Mixin(value = ComponentKey.class, remap = false)
public abstract class NewYearPigSyncMixin {
    @Inject(method = "syncWith(Lnet/minecraft/server/network/ServerPlayerEntity;"
            + "Lorg/ladysnake/cca/api/v3/component/ComponentProvider;"
            + "Lorg/ladysnake/cca/api/v3/component/sync/ComponentPacketWriter;"
            + "Lorg/ladysnake/cca/api/v3/component/sync/PlayerSyncPredicate;)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$skipGuestRecipient(ServerPlayerEntity recipient, ComponentProvider provider,
            ComponentPacketWriter writer, PlayerSyncPredicate predicate, CallbackInfo ci) {
        if (recipient instanceof NewYearPigPlayer) {
            ci.cancel();
        }
    }
}
