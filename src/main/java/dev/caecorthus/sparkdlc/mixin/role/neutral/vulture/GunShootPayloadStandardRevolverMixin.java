package dev.caecorthus.sparkdlc.mixin.role.neutral.vulture;

import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverService;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Standard Revolver (制式左轮, owner 2026-12-13: "机制同左轮手枪，但是射击需要装弹") in Wathe's own revolver receiver
 * ({@code wathe:gunshoot}): what the revolver goes through stays (spectator, gun-tag and cooldown checks, the click,
 * the 65-block target cap, the record, the kill, the mood cost, the muzzle and the cooldown from
 * {@code GameConstants.ITEM_COOLDOWNS}, which holds the revolver's value for it), plus two steps that touch only a
 * Standard Revolver in the main hand:
 * <ul>
 *   <li>HEAD: an empty one is refused, silently (its own client never sends for an empty gun; this is a forged or
 *   stale packet): no click, no shot, no cooldown.</li>
 *   <li>At the accepted-shot anchor (the receiver's one {@code recordItemUse}, reached only past the spectator, gun,
 *   cooldown and derringer checks, the anchor the BEAR and reality-anchor hooks use) one round is spent, except in
 *   creative, as Wathe spends a derringer.</li>
 * </ul>
 * The one thing it does not share with the revolver is the innocent-shot punishment (owner 2026-12-14: "秃鹫的制式左轮
 * 会掉。不应该掉的"): Wathe's punishment tests {@code mainHand.isOf(WatheItems.REVOLVER)}, which a Standard Revolver is
 * not, and nothing here answers for it, so shooting a good player never backfires, takes or drops this gun, zeroes
 * the mood or blocks gun pickup, whoever holds it. Do not redirect that {@code WatheItems.REVOLVER} read.
 * Wathe members: class-level {@code remap = false}, full descriptors, {@code require = 1, allow = 1}.
 * 制式左轮（所有者 2026-12-13：“机制同左轮手枪，但是射击需要装弹”）在 Wathe 自己的左轮接收器（{@code wathe:gunshoot}）中：左轮
 * 经过的流程保持不变（旁观、枪械标签与冷却检查、点击声、65 格目标上限、记录、击杀、理智代价、枪口特效，以及来自
 * {@code GameConstants.ITEM_COOLDOWNS} 的冷却——其中为它登记了左轮的数值），另加两步，只作用于主手中的制式左轮：
 * <ul>
 *   <li>HEAD：空枪被静默拒绝（它自己的客户端不会为空枪发包；这是伪造或过期的数据包）：无点击声、不开枪、不进冷却。</li>
 *   <li>在“已接受射击”锚点（接收器中唯一一次 {@code recordItemUse}，只有通过旁观、枪械、冷却与德林加检查后才会到达，BEAR 与
 *   现实稳定锚钩子用的也是它）消耗一发子弹；创造模式除外，与 Wathe 消耗德林加相同。</li>
 * </ul>
 * 它与左轮唯一不同之处是误伤好人的惩罚（所有者 2026-12-14：“秃鹫的制式左轮会掉。不应该掉的”）：Wathe 的惩罚检查
 * {@code mainHand.isOf(WatheItems.REVOLVER)}，制式左轮不满足，这里也不替它作答，因此无论谁持有，射击好人都不会走火、不会收走或
 * 掉落这把枪、不会让理智归零，也不会禁止拾枪。不要重定向那一次 {@code WatheItems.REVOLVER} 读取。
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
}
