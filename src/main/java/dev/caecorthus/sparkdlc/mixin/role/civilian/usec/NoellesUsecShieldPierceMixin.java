package dev.caecorthus.sparkdlc.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesShieldLayersCompat;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/**
 * NoellesRoles seam, a native layer's classic pierce: a classic attack with pierce left gets through NoellesRoles'
 * whiskey and Iron Man layers, one layer per pierce of the attack's one budget, and a layer that takes the attack
 * whole is recorded as a shield's stop ({@code NoellesShieldLayersCompat.classicListener}). The pinned 1.7.6 BEFORE
 * listener (the same lambda the Ceremonial Sword hooks) spends at most one of those layers per call and then cancels,
 * so it is re-invoked while each cancel spent exactly one layer and the budget pays for piercing it. Its earlier
 * non-shield branches (Jester stasis, the Jester moment, Taotie and Survival Master moments) keep running first and
 * are never pierced; a kill with no pierce calls the listener exactly once. Only this listener is re-invoked:
 * KillPlayer.BEFORE fires once. Named after the AXMC, whose round (O3) was the first attack to pierce these layers;
 * until 2026-12-03 only the AXMC's and the Dream's {@code UsecShieldPierce} scopes did.
 * NoellesRoles 接缝，原生护盾层在原模式下的穿透：带剩余穿透的原模式攻击按其唯一额度的每次穿透击穿 NoellesRoles 的一层威士忌或铁人
 * 护盾，整个接下这次攻击的护盾层记为一次护盾挡下（{@code NoellesShieldLayersCompat.classicListener}）。固定版本 1.7.6 的 BEFORE 监听
 * （与仪礼剑所挂的是同一个 lambda）每次调用至多消耗其中一层后取消，因此只要每次取消恰好消耗了一层且额度支付了穿透，就再次调用它。
 * 其前面的非护盾分支（小丑禁锢、小丑时刻、饕餮与生存大师时刻）仍先执行且从不被击穿；没有穿透的击杀只调用该监听一次。只重复调用
 * 这一个监听：KillPlayer.BEFORE 只触发一次。以 AXMC 命名，其子弹（O3）是第一个击穿这些护盾层的攻击；2026-12-03 之前只有 AXMC 与
 * 巨幕的 {@code UsecShieldPierce} 作用域能做到。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesUsecShieldPierceMixin {
    @WrapMethod(method = "lambda$registerEvents$5")
    private static @Nullable KillPlayer.KillResult sparkdlc$pierceUsecShieldLayers(ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer, Identifier deathReason,
            Operation<KillPlayer.KillResult> original) {
        return NoellesShieldLayersCompat.classicListener(victim, () -> original.call(victim, killer, deathReason));
    }
}
