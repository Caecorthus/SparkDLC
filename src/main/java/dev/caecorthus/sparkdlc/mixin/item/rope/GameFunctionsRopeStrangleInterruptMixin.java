package dev.caecorthus.sparkdlc.mixin.item.rope;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rope interrupt ("若你期间受到攻击则立刻中止") at HEAD of Wathe's 5-arg {@code killPlayer} (Wathe member,
 * {@code remap = false}): the interrupt's classic hook, asking its rule ({@code RopeStrangleService.answer}, a
 * protection that never voids) through the classic adapter, so a kill attempt on a strangling player by another player
 * breaks the strangle here. A pure observer, it never cancels and never changes an argument. Order is the contract:
 * HEAD callbacks run in ascending mixin priority, so 1030 runs after the default-1000 structural guards (the
 * faction-core affect veto, the Jester's fake corpse, the Knight duel's interference, the Saint guard, Vendetta, the
 * forced-shot guard: an attack they refuse is no attack, the Fiend's precedent) and before everything that can block
 * or absorb a real attack: the Specter's Otherworld void (1040), the Rys-T ricochet (1050), the Fiend (1090) and the
 * Bodyguard's vest (1100), the Charon's pardon (1200), every {@code KillPlayer.BEFORE} listener and psycho armour. So a
 * shielded user is interrupted too. The traits' and the Judge's {@code @WrapMethod}s run before it; a re-entry finds
 * no session and does nothing.
 * 绳索打断（「若你期间受到攻击则立刻中止」），挂在 Wathe 五参 {@code killPlayer} 的 HEAD（Wathe 成员，{@code remap = false}）：
 * 打断在原模式下的击杀钩子，经原模式适配器询问其规则（{@code RopeStrangleService.answer}，从不判无效的保护），因此其他玩家对勒杀者
 * 的击杀尝试在此打断勒杀。纯观察者，绝不取消、绝不改参数。顺序即契约：HEAD 回调按 mixin 优先级升序执行，1030 位于默认 1000 的
 * 结构性守卫之后（阵营核心的影响否决、小丑假尸体、骑士决斗干扰、圣徒守卫、仇杀、强制开枪守卫：被它们拒绝的攻击不算攻击，沿用
 * 魔人先例），并位于所有能挡下或吸收真实攻击的机制之前：幽魂里世界作废（1040）、Rys-T 跳弹（1050）、魔人（1090）与保镖防弹衣
 * （1100）、卡戎宽恕（1200）、所有 {@code KillPlayer.BEFORE} 监听与疯魔护甲。因此带盾的使用者同样会被打断。天赋与法官的
 * {@code @WrapMethod} 先于它执行；重入时找不到会话，不做任何事。
 */
@Mixin(value = GameFunctions.class, remap = false, priority = 1030)
public abstract class GameFunctionsRopeStrangleInterruptMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            require = 1,
            allow = 1
    )
    private static void sparkdlc$interruptRopeStrangle(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        // A protection that never voids: the answer is always "go on". / 从不判无效的保护：答复永远是“继续”。
        ClassicProtection.cancels(RopeStrangleService.INTERRUPT_PROTECTION, victim, killer, deathReason);
    }
}
