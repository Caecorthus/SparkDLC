package dev.caecorthus.sparkdlc.client.mixin.item.pistol;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.pistol.PistolLeftClick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A right click no longer uses a pistol (owner 2026-12-03: pistols fire with the left button). Only
 * {@code doItemUse}'s own {@code interactItem} call is wrapped: for a hand that holds a pistol it answers PASS without
 * calling through (nothing is sent, no use runs), and vanilla tries the other hand as for any passed use. Block and
 * entity interactions that run before it (doors, bodies) are untouched, and the left click's direct
 * {@code interactItem} call ({@code PistolLeftClick}) never passes here.
 * 右键不再使用手枪（所有者 2026-12-03：手枪改为左键开火）。只包装 {@code doItemUse} 自己的 {@code interactItem} 调用：对持有
 * 手枪的那只手直接返回 PASS 而不继续调用（不发送任何内容，不运行任何使用），原版随后像对待任何未被接受的使用一样尝试另一只手。
 * 在它之前进行的方块与实体交互（门、尸体）不受影响；左键对 {@code interactItem} 的直接调用（{@code PistolLeftClick}）从不经过此处。
 */
@Mixin(MinecraftClient.class)
public abstract class PistolRightClickMixin {
    @WrapOperation(method = "doItemUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;"))
    private ActionResult sparkdlc$refusePistolRightClick(ClientPlayerInteractionManager manager, PlayerEntity player,
                                                         Hand hand, Operation<ActionResult> original) {
        if (PistolLeftClick.refusesRightClick((MinecraftClient) (Object) this, hand)) {
            return ActionResult.PASS;
        }
        return original.call(manager, player, hand);
    }
}
