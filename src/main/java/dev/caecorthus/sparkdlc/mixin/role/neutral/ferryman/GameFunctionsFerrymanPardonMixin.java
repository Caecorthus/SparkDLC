package dev.caecorthus.sparkdlc.mixin.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Charon's pardon window and gaze feign (Wathe member, {@code remap = false}) as a cancellable HEAD guard on the
 * 5-arg {@code killPlayer}, the only overload that sees {@code force} and {@code spawnBody}: a forced kill is never
 * held, and the replay keeps the original {@code spawnBody}. Order: HEAD callbacks run in ascending mixin priority,
 * so 1200 runs after every default-1000 guard (the faction core's affect veto, Saint, Vendetta, Wraith capture, Knight
 * duel, Witch Maiden Voodoo, Ceremonial Sword), the Specter (1040), BEAR's ricochet (1050), the Fiend (1090) and the
 * Bodyguard vest (1100) — those still spend first, exactly as when the pardon was a {@code KillPlayer.BEFORE}
 * listener — and before every BEFORE listener, psycho armour, Tofana and the Schrödinger's Cat takeover. Returning
 * without a cancel leaves the BEFORE chain untouched. The traits' and the Judge's {@code @WrapMethod}s run before it.
 * The hook is the pardon's classic hook: it asks the rule ({@code FerrymanPardonService.answer}, an immunity) through
 * the classic adapter, the call's {@code spawnBody} handed over for the replay ({@code FerrymanPardonService.heldWith});
 * the replay itself stands this hook down ({@code AttackScope.replayHeld}).
 * 卡戎的宽恕窗口与「瞥视」假死（Wathe 成员，{@code remap = false}）：五参 {@code killPlayer} 上可取消的 HEAD 守卫，
 * 这是唯一能看到 {@code force} 与 {@code spawnBody} 的重载：强制击杀从不扣住，重放保留原 {@code spawnBody}。
 * 顺序：HEAD 回调按 mixin 优先级升序执行，因此 1200 排在所有默认 1000 的守卫（阵营核心的影响否决、圣徒、仇杀、
 * 冤魂捕获、骑士决斗、巫女巫毒、仪礼剑）、幽魂（1040）、BEAR 跳弹（1050）以及魔人（1090）与保镖防弹衣（1100）之后——
 * 它们仍先结算，与宽恕曾是 {@code KillPlayer.BEFORE} 监听器时一致——并先于所有 BEFORE 监听器、疯魔护甲、托法娜与
 * 薛定谔之猫的接管。不取消时 BEFORE 链完全不受影响。天赋与法官的 {@code @WrapMethod} 先于它执行。本钩子即宽恕在原模式下的
 * 钩子：经原模式适配器询问其规则（{@code FerrymanPardonService.answer}，一项免疫），并把调用的 {@code spawnBody} 交给重放使用
 * （{@code FerrymanPardonService.heldWith}）；重放本身会让本钩子让位（{@code AttackScope.replayHeld}）。
 */
@Mixin(value = GameFunctions.class, remap = false, priority = 1200)
public abstract class GameFunctionsFerrymanPardonMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void sparkdlc$holdCharonKill(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (FerrymanPardonService.heldWith(spawnBody, () -> ClassicProtection.cancels(
                FerrymanPardonService.PARDON_PROTECTION, victim, killer, deathReason))) {
            ci.cancel();
        }
    }
}
