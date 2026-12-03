package dev.caecorthus.sparkdlc.mixin.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayKillRewardService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Stowaway bounty's earned shield, its classic kill hook at Wathe's ordinary psycho armour step (the step's first
 * {@code getPsychoTicks()}, which Wathe reaches after its force and shield-piercing gates): the shield's rule
 * ({@code StowawayKillRewardService.answerHit}) asked through the classic adapter ({@link ClassicProtection}). Its
 * config entry keeps the place PR #31 gave the hook, ahead of the Otherworld, curtain and Bell Ringer layers.
 * 偷渡客悬赏的奖励护盾，其原模式击杀钩子位于 Wathe 的常规疯魔护甲结算点（该结算点第一次 {@code getPsychoTicks()}，Wathe 在强制击杀
 * 与穿盾判定之后才到达）：经原模式适配器（{@link ClassicProtection}）询问该护盾的规则（{@code StowawayKillRewardService.answerHit}）。
 * 其配置条目保留 PR #31 给该钩子的位置，位于里世界护盾、谢幕护盾与敲钟人护盾层之前。 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsStowawayShieldMixin {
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
    private static void sparkdlc$absorbWithEarnedShield(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(StowawayKillRewardService.EARNED_SHIELD_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
