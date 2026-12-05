package dev.caecorthus.sparkdlc.mixin.role.civilian.veteran;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
 * 服务端侧阻止老兵进入 Wathe 原版举刀流程。
 *
 * <p>上一层客户端 mixin 只负责“自己本机不蓄力、不播举刀声、直接发刺杀包”。
 * 但右键物品仍会同步给服务端，服务端如果继续执行 {@link KnifeItem#use}，
 * 就会调用 {@code PlayerEntity#playSound} 并把举刀准备声广播给附近其他玩家。
 * 这里在服务端直接消费老兵的用刀动作，避免任何玩家听到老兵举刀声。</p>
 *
 * <p>Body-health mode (owner, 2026-11-30): where the use key is an instant sharpening
 * ({@code mixin.item.knife.KnifeItemInstantSharpenMixin}, HEAD at priority 900) that mixin answers first, raises the
 * blade stance and ends the use the same silent way; this handler then is not reached. With health mode off, and for
 * a holder outside the round, it runs as it always did.
 * 部位血量模式（所有者，2026-11-30）：当使用键属于“立刻磨好”时（{@code mixin.item.knife.KnifeItemInstantSharpenMixin}，HEAD，
 * 优先级 900），由该 mixin 先行作答：举起举刀架势，并以同样无声的方式结束这次使用；此时本处理器不会被执行。血量模式关闭时，
 * 以及持有者不在对局中时，它一切照旧。</p>
 */
@Mixin(KnifeItem.class)
public abstract class VeteranServerKnifeUseMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$veteranSilentServerUse(
            World world,
            PlayerEntity user,
            Hand hand,
            CallbackInfoReturnable<TypedActionResult<ItemStack>> cir
    ) {
        if (world.isClient) {
            return;
        }

        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        if (!VeteranRules.isVeteran(game.getRole(user)) && !CoronerService.hasInstantSilentKnifeDisguise(user)) {
            return;
        }

        if (SparkTraitsApi.blocksWeaponAction(user, user.getStackInHand(hand))) {
            cir.setReturnValue(TypedActionResult.fail(user.getStackInHand(hand)));
            return;
        }

        // 老兵的实际刺杀由客户端即时发送 KnifeStabPayload 后交给 VeteranKnifeService 处理；
        // 服务端这里只负责拦住原版 use，防止它设置蓄力状态或广播举刀准备声。
        cir.setReturnValue(TypedActionResult.consume(user.getStackInHand(hand)));
    }
}
