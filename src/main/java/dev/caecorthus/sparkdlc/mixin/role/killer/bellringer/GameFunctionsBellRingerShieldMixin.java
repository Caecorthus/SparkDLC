package dev.caecorthus.sparkdlc.mixin.role.killer.bellringer;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Bell Ringer's earned layer, its classic kill hook at Wathe's ordinary psycho armour step (the step's first
 * {@code getPsychoTicks()}): the layer's rule ({@code BellRingerBuffs.answerHit}) asked through the classic adapter
 * ({@link ClassicProtection}), which stands down in the kill of an attack already answered and spends the attack's one
 * pierce budget.
 * 敲钟人获得的护盾层，其原模式击杀钩子位于 Wathe 的常规疯魔护甲结算点（该结算点第一次 {@code getPsychoTicks()}）：经原模式适配器
 * （{@link ClassicProtection}）询问该层的规则（{@code BellRingerBuffs.answerHit}），适配器会在已作答攻击的击杀中让位，并花费这次
 * 攻击唯一的穿透额度。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsBellRingerShieldMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerPsychoComponent;getPsychoTicks()I",
                    ordinal = 0
            ),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private static void sparkdlc$absorbWithBellRingerShield(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(BellRingerBuffs.EARNED_LAYER_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
