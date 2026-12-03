package dev.caecorthus.sparkdlc.mixin.role.civilian.bear;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rys-T ricochet (BEAR D2) at HEAD of Wathe's 5-arg {@code killPlayer} (Wathe member, {@code remap = false}): its
 * classic kill hook, whose body is the ricochet's one rule for both modes ({@code BearRicochetService.answerHit})
 * asked through the classic adapter ({@link ClassicProtection}); a forced kill never ricochets. HEAD callbacks run in ascending mixin priority, so 1050 lands after every default-1000 HEAD
 * guard (the faction core's affect veto, Saint, Vendetta, the forced-shot guard, Voodoo, the Jester and
 * Undercover guards: a vetoed attack never rolls or dazes) and before the Fiend (1090) and the Bodyguard's vest (1100), every
 * {@code KillPlayer.BEFORE} listener, psycho armour, Tofana and the Cat, so a deflected hit spends nothing.
 * The traits' and the Judge's {@code @WrapMethod}s stay outermost; their re-entries reuse the memoised roll. A victim
 * the body-health pool covers is never deflected here: in health mode the ricochet acts on the hit.
 * Rys-T 跳弹（BEAR D2），挂在 Wathe 五参 {@code killPlayer} 的 HEAD（Wathe 成员，{@code remap = false}）：其原模式击杀钩子，
 * 钩子体是经原模式适配器（{@link ClassicProtection}）询问的、两种模式共用的跳弹规则（{@code BearRicochetService.answerHit}）；强制
 * 击杀永不跳弹。
 * HEAD 回调按 mixin 优先级升序执行，因此 1050 位于所有默认 1000 的 HEAD 守卫之后（阵营核心的影响否决、圣徒、仇杀、
 * 强制开枪守卫、巫毒、小丑与卧底守卫：被否决的攻击既不掷骰也不眩晕），并位于魔人（1090）与保镖护甲（1100）、
 * 所有 {@code KillPlayer.BEFORE} 监听、疯魔护甲、托法娜与猫之前，因此被弹开的命中不消耗任何东西。天赋与法官的
 * {@code @WrapMethod} 仍在最外层；它们的重入沿用已记忆的掷骰结果。部位血量池覆盖的受害者在此从不被弹开：血量模式下跳弹作用于
 * 受击。
 */
@Mixin(value = GameFunctions.class, remap = false, priority = 1050)
public abstract class RicochetKillPlayerMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void sparkdlc$rysTRicochet(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(BearRicochetService.RICOCHET_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
