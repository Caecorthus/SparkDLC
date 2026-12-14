package dev.caecorthus.sparkdlc.mixin.role.neutral.vulture;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverItem;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverService;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Standard Revolver (制式左轮, owner 2026-12-13: "机制同左轮手枪，但是射击需要装弹") in Wathe's own revolver receiver
 * ({@code wathe:gunshoot}): everything the revolver goes through stays (spectator, gun-tag and cooldown checks, the
 * click, the 65-block target cap, the record, the kill, the punishment, the mood cost, the muzzle and the cooldown
 * from {@code GameConstants.ITEM_COOLDOWNS}, which holds the revolver's value for it), plus three steps that touch only
 * a Standard Revolver in the main hand:
 * <ul>
 *   <li>HEAD: an empty one is refused, silently (its own client never sends for an empty gun; this is a forged or
 *   stale packet): no click, no shot, no cooldown.</li>
 *   <li>At the accepted-shot anchor (the receiver's one {@code recordItemUse}, reached only past the spectator, gun,
 *   cooldown and derringer checks, the anchor the BEAR and reality-anchor hooks use) one round is spent, except in
 *   creative, as Wathe spends a derringer.</li>
 *   <li>Wathe's innocent-shot punishment tests {@code mainHand.isOf(WatheItems.REVOLVER)} and removes / drops that
 *   item: the receiver's single {@code WatheItems.REVOLVER} read answers the Standard Revolver instead, so shooting a
 *   good player costs this gun exactly what it costs the revolver (a fresh, unloaded Standard Revolver drops for a
 *   shooter who cannot use killer features, mood 0, gun pickup blocked; backfire and KILL_SHOOTER for an innocent
 *   shooter).</li>
 * </ul>
 * Wathe members: class-level {@code remap = false}, full descriptors, {@code require = 1, allow = 1}.
 * 制式左轮（所有者 2026-12-13：“机制同左轮手枪，但是射击需要装弹”）在 Wathe 自己的左轮接收器（{@code wathe:gunshoot}）中：左轮
 * 经过的一切保持不变（旁观、枪械标签与冷却检查、点击声、65 格目标上限、记录、击杀、惩罚、理智代价、枪口特效，以及来自
 * {@code GameConstants.ITEM_COOLDOWNS} 的冷却——其中为它登记了左轮的数值），另加三步，只作用于主手中的制式左轮：
 * <ul>
 *   <li>HEAD：空枪被静默拒绝（它自己的客户端不会为空枪发包；这是伪造或过期的数据包）：无点击声、不开枪、不进冷却。</li>
 *   <li>在“已接受射击”锚点（接收器中唯一一次 {@code recordItemUse}，只有通过旁观、枪械、冷却与德林加检查后才会到达，BEAR 与
 *   现实稳定锚钩子用的也是它）消耗一发子弹；创造模式除外，与 Wathe 消耗德林加相同。</li>
 *   <li>Wathe 的误伤好人惩罚检查 {@code mainHand.isOf(WatheItems.REVOLVER)} 并移除 / 掉落该物品：接收器中唯一一次读取
 *   {@code WatheItems.REVOLVER} 改为返回制式左轮，因此射击好人对这把枪的代价与左轮完全相同（不能使用杀手功能的射手掉落一把全新、
 *   未装弹的制式左轮，理智归零，禁止拾枪；好人射手则有走火与 KILL_SHOOTER）。</li>
 * </ul>
 * Wathe 成员：类级 {@code remap = false}，完整描述符，{@code require = 1, allow = 1}。
 */
@Mixin(value = GunShootPayload.Receiver.class, remap = false)
public abstract class GunShootPayloadStandardRevolverMixin {
    @Inject(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;"
                    + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private void sparkdlc$refuseEmptyStandardRevolver(GunShootPayload payload, ServerPlayNetworking.Context context,
                                                      CallbackInfo ci) {
        if (StandardRevolverService.refusesShot(context.player().getMainHandStack())) {
            ci.cancel();
        }
    }

    @Inject(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;"
                    + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/record/GameRecordManager;recordItemUse("
                            + "Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;"
                            + "Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/nbt/NbtCompound;)V"),
            require = 1,
            allow = 1
    )
    private void sparkdlc$spendStandardRevolverRound(GunShootPayload payload, ServerPlayNetworking.Context context,
                                                     CallbackInfo ci) {
        StandardRevolverService.spendRound(context.player());
    }

    @ModifyExpressionValue(
            method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;"
                    + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "FIELD",
                    target = "Ldev/doctor4t/wathe/index/WatheItems;REVOLVER:Lnet/minecraft/item/Item;"),
            require = 1,
            allow = 1
    )
    private Item sparkdlc$standardRevolverIsTheRevolver(Item revolver, @Local ItemStack mainHandStack) {
        return StandardRevolverItem.isStandardRevolver(mainHandStack) ? mainHandStack.getItem() : revolver;
    }
}
