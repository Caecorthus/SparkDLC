package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.item.TimedBombItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (炸弹客平调): NoellesRoles' timed bomb
 * planting a bomb on a player ({@code TimedBombItem#useOnEntity} calling {@code BomberPlayerComponent#placeBomb}, its
 * only call, on the server) is a use of the item and an attachment. After the original call the planter's timed bomb
 * cools down 20 s and the bomb's owner may be paid for the attachment ({@link TimedBombService}). A pass of a beeping
 * bomb ({@code transferBomb}) is neither. The original is always called, so the Coroner's planting redirect and the
 * Fiend's ledger hook on {@code placeBomb} keep running. Server only (the call sits in the method's server branch).
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（炸弹客平调）：NoellesRoles 定时炸弹把炸弹放到
 * 玩家身上（服务端 {@code TimedBombItem#useOnEntity} 中对 {@code BomberPlayerComponent#placeBomb} 的唯一调用）既是一次物品使用，
 * 也是一次安装。原调用之后，放置者的定时炸弹冷却 20 秒，炸弹主人可因此次安装得到金币（{@link TimedBombService}）。传递滴滴响的炸弹
 * （{@code transferBomb}）两者都不是。原调用总会执行，因此验尸官的放置重定向与魔人记账在 {@code placeBomb} 上的钩子照常运行。
 * 仅服务端（该调用位于方法的服务端分支内）。
 *
 * <p>The plant itself is refused while the user's plant cooldown runs ({@link TimedBombService#plantCoolingDown}),
 * including the part a 3 s pass cooldown covered while they carried a bomb. A holder of a beeping bomb is never stopped here: that use is
 * NoellesRoles' pass, gated by its own cooldown.
 * 用户的放置冷却未结束时（{@link TimedBombService#plantCoolingDown}）拒绝放置本身，包括其带着炸弹期间被 3 秒传递冷却覆盖的部分。
 * 携带滴滴响炸弹的人在这里从不被拦下：那次使用是 NoellesRoles 的传递，由它自己的冷却限制。</p>
 */
@Mixin(TimedBombItem.class)
public abstract class TimedBombPlantMixin {
    @Inject(method = "useOnEntity", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$plantDeadline(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand,
                                        CallbackInfoReturnable<ActionResult> cir) {
        if (entity instanceof PlayerEntity && !user.getWorld().isClient
                && !BomberPlayerComponent.KEY.get(user).isBeeping()
                && TimedBombService.plantCoolingDown(user)) {
            // NoellesRoles' answer for a refused plant. / NoellesRoles 拒绝放置时的返回值。
            cir.setReturnValue(ActionResult.PASS);
        }
    }

    @WrapOperation(
            method = "useOnEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/bomber/BomberPlayerComponent;placeBomb(Lnet/minecraft/entity/player/PlayerEntity;)V"
            ),
            require = 1,
            allow = 1
    )
    private void sparkdlc$plantIsAUse(BomberPlayerComponent target, PlayerEntity bomber, Operation<Void> original,
                                      @Local(argsOnly = true) PlayerEntity user,
                                      @Local(argsOnly = true) LivingEntity entity) {
        original.call(target, bomber);
        TimedBombService.afterUse(user);
        if (entity instanceof ServerPlayerEntity victim && target.hasBomb()) {
            TimedBombService.onAttached(victim, target.getBomberUuid());
        }
    }
}
