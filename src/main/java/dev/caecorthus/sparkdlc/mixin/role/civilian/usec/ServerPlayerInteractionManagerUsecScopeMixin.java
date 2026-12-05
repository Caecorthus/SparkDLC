package dev.caecorthus.sparkdlc.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Item;
import dev.caecorthus.sparkdlc.role.civilian.bear.launcher.M32A1Item;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleItem;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A1: the USEC rifle scopes while its cooldown runs (the 60 s round-start lock, the 2 s bolt). Vanilla's server
 * {@code interactItem} answers PASS before {@code ItemStack#use} while the held item cools down; for
 * {@link UsecRifleItem} only, that one check reads "not cooling down", so {@code use} (which only scopes) runs and
 * the server's {@code isUsingItem} matches the client's. Firing is a separate payload that {@code UsecFireRules}
 * still refuses while the cooldown runs; every other item keeps vanilla's check. BEAR (2026-11-05): the M32A1 gets the
 * same exemption, so its M2A1 sight stays up during the 1 s shot cooldown; {@code M32FireRules} still refuses its fire.
 * Owner 2026-12-05: the Sniper's {@link M1903A4Item} gets it too, now that its use only raises the scope: the rifle
 * raises during its cooldowns (60 s at round start, 10 s after a shot, 2 s after a load) and during any outside lock
 * on the item. Its fire is the separate {@code sparkdlc:fire_m1903a4} payload, which the gate
 * ({@code M1903A4Combat#decide}) still refuses while the cooldown runs.
 * A1：USEC 步枪在冷却期间（开局 60 秒锁定、2 秒拉栓）也能开镜。原版服务端 {@code interactItem} 在手持物品冷却时于
 * {@code ItemStack#use} 之前返回 PASS；仅对 {@link UsecRifleItem}，这一处检查视为“未冷却”，于是 {@code use}（只负责开镜）
 * 照常执行，服务端的 {@code isUsingItem} 与客户端一致。开火是独立的数据包，冷却期间仍由 {@code UsecFireRules} 拒绝；
 * 其他物品保持原版检查。BEAR（2026-11-05）：M32A1 享有同样的豁免，因此 1 秒射击冷却期间 M2A1 瞄具保持举起；
 * 其开火仍由 {@code M32FireRules} 拒绝。所有者 2026-12-05：狙击手的 {@link M1903A4Item} 在使用键改为只负责举镜之后同样享有
 * 该豁免：步枪在自身冷却（开局 60 秒、开火后 10 秒、装填后 2 秒）以及任何外部施加的物品锁定期间都能举起。其开火是独立的
 * {@code sparkdlc:fire_m1903a4} 数据包，冷却期间仍由门槛（{@code M1903A4Combat#decide}）拒绝。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerUsecScopeMixin {
    @WrapOperation(
            method = "interactItem(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/ActionResult;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;isCoolingDown(Lnet/minecraft/item/Item;)Z"
            )
    )
    private boolean sparkdlc$scopeUsecRifleWhileCooling(ItemCooldownManager manager, Item item,
                                                           Operation<Boolean> original) {
        return !(item instanceof UsecRifleItem || item instanceof M32A1Item || item instanceof M1903A4Item)
                && original.call(manager, item);
    }
}
