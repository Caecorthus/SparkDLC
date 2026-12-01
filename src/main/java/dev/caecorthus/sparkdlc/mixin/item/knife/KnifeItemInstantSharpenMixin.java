package dev.caecorthus.sparkdlc.mixin.item.knife;

import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Instant sharpening of the Wathe knife in body-health mode ({@code item.knife.WatheKnife}, owner 2026-11-30): for a
 * holder who sharpens the knife at once (the Veteran, a Coroner with the instant-knife disguise, the NoellesRoles
 * Scavenger) the press of the use key raises the blade stance on the spot and that is the whole use, in whichever
 * hand the blade mechanic reads ({@code BladeStance.bladeHand}: the off hand when only it holds a blade). Both sides: the
 * server raises the stance ({@code BladeStance.sharpenAtOnce}), the client only ends its own {@code use} the same way,
 * so that neither side starts an item use, plays Wathe's prepare sound, or runs what these holders' use key did
 * before, which was to stab straight away.
 *
 * <p>HEAD at priority 900, so it answers before every default-1000 handler on {@code KnifeItem.use}: the client
 * {@code VeteranInstantKnifeMixin} and NoellesRoles' client {@code ScavengerInstantKnifeMixin} (both send the stab
 * packet from the use key), the server {@code VeteranServerKnifeUseMixin} and {@code SilencerKnifeUseMixin}. Where the
 * press is no instant sharpening (health mode off, a holder outside the round, any other holder, the knife in a hand
 * the blade mechanic does not read, i.e. the off hand while the main hand holds a blade too, a blocked weapon
 * action) nothing is answered here and all of them run as they always did. While the stance
 * runs the use key never gets this far: {@code BladeStance.blocksUse} refuses it in Fabric's {@code UseItemCallback}.
 * The result is {@code consume}, as the Veteran's server handler already answered: no hand swing.</p>
 *
 * 部位血量模式下 Wathe 小刀的“立刻磨好”（{@code item.knife.WatheKnife}，所有者 2026-11-30）：对能立刻磨好小刀的持有者（老兵、
 * 带瞬发刀伪装的验尸官、NoellesRoles 的清道夫），按下使用键即当场举起举刀架势，这次使用到此为止；刀刃机制读取哪只手就在哪只手
 * （{@code BladeStance.bladeHand}：只有副手持刀时即副手）。两端生效：服务端举起架势
 * （{@code BladeStance.sharpenAtOnce}），客户端只是以同样的方式结束自己的 {@code use}，因此两端都不会开始物品使用、不会播放 Wathe
 * 的举刀准备音效，也不会执行这些持有者的使用键以往的行为——直接刺出。
 *
 * <p>HEAD，优先级 900，因此先于 {@code KnifeItem.use} 上所有默认 1000 的处理器作答：客户端的 {@code VeteranInstantKnifeMixin}
 * 与 NoellesRoles 客户端的 {@code ScavengerInstantKnifeMixin}（两者都从使用键发出刺击包），以及服务端的
 * {@code VeteranServerKnifeUseMixin} 与 {@code SilencerKnifeUseMixin}。当这次按键不属于“立刻磨好”时（血量模式关闭、持有者不在
 * 对局中、其他任何持有者、小刀在刀刃机制不读取的那只手——即主手同样持刀时的副手、武器动作被禁用），这里不作答，上述处理器一切照旧。架势进行期间使用键根本到不了这里：
 * {@code BladeStance.blocksUse} 已在 Fabric 的 {@code UseItemCallback} 中拒绝。返回结果为 {@code consume}，与老兵服务端处理器
 * 原本的回答一致：不挥手。</p>
 */
@Mixin(value = KnifeItem.class, priority = 900)
public abstract class KnifeItemInstantSharpenMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$sharpenAtOnce(World world, PlayerEntity user, Hand hand,
                                        CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        if (BladeStance.sharpenAtOnce(user, hand)) {
            cir.setReturnValue(TypedActionResult.consume(user.getStackInHand(hand)));
        }
    }
}
