package dev.caecorthus.sparkdlc.client.mixin.item.pistol;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.pistol.PistolLeftClick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The right click's half of the chosen gun fire button ({@code PistolLeftClick}). Only {@code doItemUse}'s own
 * {@code interactItem} calls are touched; block and entity interactions that run before them (doors, bodies) are not,
 * and the left click's direct {@code interactItem} call never passes here.
 * <ul>
 *   <li>On the left button, a right click no longer uses a gun of {@code sparkdlc:fire_button_guns}: for a hand that
 *   holds one the call answers PASS without calling through (nothing is sent, no use runs), and vanilla tries the
 *   other hand as for any passed use.</li>
 *   <li>On the right button (the default), right before the first call: while the Serial Killer's main pistol cools
 *   down, the same right click fires the off-hand left pistol and ends the click. This is the rule that sat in
 *   {@code SerialKillerClientUseMixin} until 2026-12-03, unchanged.</li>
 * </ul>
 * 所选开枪键的右键一半（{@code PistolLeftClick}）。只改动 {@code doItemUse} 自己的 {@code interactItem} 调用；在它之前进行的
 * 方块与实体交互（门、尸体）不受影响，左键对 {@code interactItem} 的直接调用也从不经过此处。选左键时，右键不再使用
 * {@code sparkdlc:fire_button_guns} 中的枪：对持有此类枪的那只手直接返回 PASS 而不继续调用（不发送任何内容，不运行任何使用），
 * 原版随后像对待任何未被接受的使用一样尝试另一只手。选右键（默认）时，在第一次调用之前：连环杀手主手枪冷却期间，同一次右键改开
 * 副手左手枪并结束本次点击；这就是 2026-12-03 之前位于 {@code SerialKillerClientUseMixin} 中的规则，未作改动。
 */
@Mixin(MinecraftClient.class)
public abstract class PistolRightClickMixin {
    @Shadow
    public ClientPlayerEntity player;

    @Shadow
    public ClientPlayerInteractionManager interactionManager;

    @Inject(method = "doItemUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;",
            ordinal = 0), cancellable = true)
    private void sparkdlc$serialPistolOffHandOnRightClick(CallbackInfo ci) {
        if (player != null && interactionManager != null
                && PistolLeftClick.rightClickFiresOffHand((MinecraftClient) (Object) this)) {
            // Reaching interactItem means no entity or block interaction accepted this click.
            // 能走到 interactItem 说明实体/方块交互没有接受本次点击。
            interactionManager.interactItem(player, Hand.OFF_HAND);
            ci.cancel();
        }
    }

    @WrapOperation(method = "doItemUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;"))
    private ActionResult sparkdlc$refuseGunRightClick(ClientPlayerInteractionManager manager, PlayerEntity player,
                                                      Hand hand, Operation<ActionResult> original) {
        if (PistolLeftClick.refusesRightClick((MinecraftClient) (Object) this, hand)) {
            return ActionResult.PASS;
        }
        return original.call(manager, player, hand);
    }
}
