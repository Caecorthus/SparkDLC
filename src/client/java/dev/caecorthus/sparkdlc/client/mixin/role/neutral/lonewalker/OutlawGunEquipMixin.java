package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No equip animation when the Outlaw Gun is fired (owner 2026-12-15: it read as an arm swing). Wathe cancels
 * {@code MinecraftClient.doItemUse}'s {@code resetEquipProgress} for its {@code wathe:guns} tag, which the Outlaw Gun
 * stays out of, so this does the same for this gun, like {@code XiaKeGunEquipMixin}.
 * 开亡命徒之枪时不播装备动画（所有者 2026-12-15：它看起来像挥动手臂）。Wathe 只对 {@code wathe:guns} 标签取消
 * {@code MinecraftClient.doItemUse} 中的 {@code resetEquipProgress}，而亡命徒之枪不在该标签内，因此这里与
 * {@code XiaKeGunEquipMixin} 一样为这把枪做同样处理。
 */
@Mixin(MinecraftClient.class)
public abstract class OutlawGunEquipMixin {
    @WrapWithCondition(
            method = "doItemUse()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;"
                            + "resetEquipProgress(Lnet/minecraft/util/Hand;)V"
            )
    )
    private boolean sparkdlc$keepOutlawGunEquipProgress(HeldItemRenderer renderer, Hand hand) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return player == null || !player.getStackInHand(hand).isOf(SparkDlcItems.outlawGun());
    }
}
