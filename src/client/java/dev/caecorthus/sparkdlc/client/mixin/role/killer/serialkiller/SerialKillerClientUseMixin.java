package dev.caecorthus.sparkdlc.client.mixin.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft 默认右键会先处理实体/方块交互，再调用物品 use。主手枪进入冷却时，
 * 只有前面的交互都没有接受，才尝试真正的副手枪，避免右键开门等操作被副手射击抢走。
 *
 * <p>Decided by the two pistols in the two hands alone, never by the role or by psycho mode: whoever holds both fires
 * both (owner 2026-11-30: use never reads the role).</p>
 * <p>只看两只手上的两把手枪，不看身份也不看疯魔：谁同时持有两把，谁就能双枪开火（负责人 2026-11-30：使用从不读取身份）。</p>
 */
@Mixin(MinecraftClient.class)
public abstract class SerialKillerClientUseMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(
            method = "doItemUse",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;interactItem(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;",
                    ordinal = 0
            ),
            cancellable = true
    )
    private void sparkdlc$useOffhandAfterNormalInteraction(CallbackInfo ci) {
        if (player == null) return;
        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        if (!main.isOf(SparkDlcItems.serialPistol()) || !off.isOf(SparkDlcItems.serialLeftPistol())) return;
        if (!player.getItemCooldownManager().isCoolingDown(main.getItem())) return;
        // 能走到 interactItem 说明实体/方块交互没有接受；此时才把同一次右键交给副手枪。
        MinecraftClient client = (MinecraftClient) (Object) this;
        client.interactionManager.interactItem(player, Hand.OFF_HAND);
        ci.cancel();
    }
}
