package dev.caecorthus.sparkdlc.client.mixin.role.witch.grandwitch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeTargetOcclusion;
import dev.caecorthus.sparkdlc.client.role.civilian.knight.CrossSwordClientStab;
import dev.doctor4t.wathe.client.gui.CrosshairRenderer;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Puts the cross sword through Wathe's own knife crosshair branch, for whoever holds it: the branch is selected as soon
 * as a target is within the 3-block knife reach ({@link CrossSwordClientStab#aimedTarget}), not only after the hold
 * threshold, and never while the sword itself cools down (after a blow outside a duel); the shared knife-cooldown
 * read is forced off because the knife's cooldown is not the sword's. Wathe then draws its knife
 * target reticle (five-dot X) exactly as it does for the vanilla knife. Client-only presentation; the server decides.
 * 十字剑直接走 Wathe 自己的小刀准星分支，谁持有都一样：目标进入 3 格刀距时（{@link CrossSwordClientStab#aimedTarget}）就选中
 * 该分支，而不是只在举够时长后；十字剑自身处于冷却（决斗之外的一击之后）时不选中；同时强制关闭共用的刀冷却读取，因为小刀的
 * 冷却不是十字剑的冷却。随后 Wathe 与原版小刀一样绘制五点 X
 * 目标准星。仅为客户端表现，判定由服务端负责。
 */
@Mixin(CrosshairRenderer.class)
public abstract class CrossSwordWatheCrosshairMixin {
    /**
     * Ordinal 2 is the {@code mainHandStack.isOf(WatheItems.KNIFE)} branch selector (after the revolver and derringer).
     * 第 2 个 isOf 是 {@code mainHandStack.isOf(WatheItems.KNIFE)} 分支选择（排在左轮与德林加之后）。
     */
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z", ordinal = 2))
    private static boolean sparkdlc$crossSwordKnifeCrosshair(ItemStack stack, Item item,
                                                                Operation<Boolean> original) {
        if (item == WatheItems.KNIFE && stack.isOf(SparkDlcItems.crossSword())) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            // Hint only: a target hidden by BEAR smoke keeps the plain crosshair; the release still sends the
            // stab from the unfiltered aimedTarget. / 仅提示：被 BEAR 烟雾挡住的目标保持普通准星；松手仍按未过滤
            // 的 aimedTarget 发送刺击。
            PlayerEntity target = player == null ? null : CrossSwordClientStab.aimedTarget(player);
            return target != null && !player.getItemCooldownManager().isCoolingDown(stack.getItem())
                    && !SmokeTargetOcclusion.hides(player, target);
        }
        return original.call(stack, item);
    }

    /**
     * The knife branch shows its cooldown bar while {@code ItemCooldownManager.isCoolingDown(KNIFE)} is true. The
     * knife's cooldown is not the cross sword's, so it must not replace the sword's target reticle (a cooling sword
     * does not reach this branch at all).
     * 小刀分支在 {@code ItemCooldownManager.isCoolingDown(KNIFE)} 为真时显示冷却条。小刀的冷却不是十字剑的冷却，不能因为它
     * 而顶掉十字剑的目标准星（冷却中的十字剑根本不会进入该分支）。
     */
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/ItemCooldownManager;isCoolingDown(Lnet/minecraft/item/Item;)Z"))
    private static boolean sparkdlc$crossSwordIgnoresKnifeCooldown(ItemCooldownManager manager, Item item,
                                                                     Operation<Boolean> original) {
        if (item == WatheItems.KNIFE) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player != null && player.getMainHandStack().isOf(SparkDlcItems.crossSword())) {
                return false;
            }
        }
        return original.call(manager, item);
    }
}
