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
 * Puts the cross sword through Wathe's own knife crosshair branch: the branch is selected as soon as the other
 * duelist of the holder's duel is within the 3-block knife reach ({@link CrossSwordClientStab#hintedDuelOpponent},
 * which also applies the server's feet-to-feet distance so the hint cannot outrun the stab), not only after the hold
 * threshold, and never outside a duel or at a third player (owner 2026-12-02: the sword works only between the two
 * duelists; the duel is read, no role). The shared knife-cooldown read is forced off because the cross sword never
 * cools down. Wathe then draws its knife target reticle (five-dot X) exactly as it does for the vanilla knife.
 * Client-only presentation; the server decides.
 * 十字剑直接走 Wathe 自己的小刀准星分支：持有者所在决斗的另一名决斗者进入 3 格刀距时
 * （{@link CrossSwordClientStab#hintedDuelOpponent}，同时采用服务端的脚到脚距离，提示不会超出真正能刺中的范围）
 * 就选中该分支，而不是只在举够时长后；决斗之外或瞄向第三人时从不选中（所有者 2026-12-02：十字剑只在决斗双方之间有效；
 * 读取的是决斗，不读取职业）。同时强制关闭共用的刀冷却读取，因为十字剑永不冷却。随后 Wathe 与原版小刀一样绘制五点 X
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
            // Hint only: a duel opponent out of the server's reach or hidden by BEAR smoke keeps the plain crosshair;
            // the release still sends the stab from aimedDuelOpponent, without either filter.
            // 仅提示：超出服务端距离或被 BEAR 烟雾挡住的决斗对手保持普通准星；松手仍按 aimedDuelOpponent 发送刺击，两项过滤都不加。
            PlayerEntity target = player == null ? null : CrossSwordClientStab.hintedDuelOpponent(player);
            return target != null && !SmokeTargetOcclusion.hides(player, target);
        }
        return original.call(stack, item);
    }

    /**
     * The knife branch shows its cooldown bar while {@code ItemCooldownManager.isCoolingDown(KNIFE)} is true. The cross
     * sword has no cooldown of its own, so a foreign knife cooldown must not replace its target reticle.
     * 小刀分支在 {@code ItemCooldownManager.isCoolingDown(KNIFE)} 为真时显示冷却条。十字剑自身没有冷却，不能因为他人的刀
     * 冷却而顶掉目标准星。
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
