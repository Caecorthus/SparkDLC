package dev.caecorthus.sparkdlc.client.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Item;
import dev.caecorthus.sparkdlc.role.civilian.bear.launcher.M32A1Item;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleItem;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A1, client half of {@code mixin/usec/ServerPlayerInteractionManagerUsecScopeMixin}: vanilla's client
 * {@code interactItem} checks the cooldown inside the sequenced-packet lambda {@code method_41929} and answers PASS
 * without calling {@code ItemStack#use} (the packet is still sent). For {@link UsecRifleItem} only, that check reads
 * "not cooling down", so Shift + right-click and scoping work during the round-start lock and the bolt. Presentation
 * and intent only: the server applies the same rule on its own, and firing stays cooldown-gated there. BEAR
 * (2026-11-05): the M32A1 gets the same exemption, so the M2A1 sight works during its 1 s shot cooldown. M1903A4
 * (owner 2026-12-05): right click now only raises its scope and left click fires, so the rifle gets the exemption too
 * and its scope comes up during its cooldowns (60 s round start, 10 s after a shot, 2 s after a load); firing stays
 * cooldown-gated on the server.
 * A1，{@code mixin/usec/ServerPlayerInteractionManagerUsecScopeMixin} 的客户端一半：原版客户端 {@code interactItem}
 * 在顺序数据包 lambda {@code method_41929} 中检查冷却，冷却时返回 PASS 且不调用 {@code ItemStack#use}（数据包仍会发出）。
 * 仅对 {@link UsecRifleItem}，这一处检查视为“未冷却”，因此开局锁定与拉栓期间也能 Shift + 右键跳转倍率并开镜。仅为表现与
 * 意图：服务端独立执行同样的规则，开火在服务端仍受冷却限制。BEAR（2026-11-05）：M32A1 享有同样的豁免，因此 1 秒射击冷却期间
 * M2A1 瞄具照常可用。M1903A4（所有者 2026-12-05）：右键现在只负责举镜、左键开火，因此该步枪也享有这一豁免，冷却期间（开局 60 秒、
 * 开火后 10 秒、装填后 2 秒）照常可以举镜；开火在服务端仍受冷却限制。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class UsecRifleUseCooldownMixin {
    @WrapOperation(
            method = "method_41929(Lnet/minecraft/util/Hand;Lnet/minecraft/entity/player/PlayerEntity;Lorg/apache/commons/lang3/mutable/MutableObject;I)Lnet/minecraft/network/packet/Packet;",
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
