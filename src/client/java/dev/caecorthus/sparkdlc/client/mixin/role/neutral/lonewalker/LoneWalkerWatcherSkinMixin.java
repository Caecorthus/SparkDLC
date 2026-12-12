package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import dev.caecorthus.sparkdlc.client.ponder.ActorSkinCompat;
import dev.caecorthus.sparkdlc.client.render.WraithSteveProjection;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Disguises and psycho skins can return at HEAD before the normal Steve texture override. Keep Ponder's actor
 * wrapper (1000) outside this one so demo actors keep their own textures.
 * 伪装和狂暴皮肤可能在方法开头就返回，跳过常规的史蒂夫贴图覆盖。思索演员的包装（1000）在外层，仍显示演示皮肤。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 900)
public abstract class LoneWalkerWatcherSkinMixin {
    @WrapMethod(method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;")
    private Identifier sparkdlc$hideOtherSkinsFromWatcher(AbstractClientPlayerEntity player, Operation<Identifier> original) {
        if (!LoneWalkerWatcherClient.hidesSkinAndBody(player.getUuid())) {
            return original.call(player);
        }
        ActorSkinCompat.forgetSkinFeatures((PlayerEntityRenderer) (Object) this);
        return WraithSteveProjection.steveTexture();
    }
}
