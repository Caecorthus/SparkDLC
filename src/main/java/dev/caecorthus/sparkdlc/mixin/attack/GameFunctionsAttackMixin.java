package dev.caecorthus.sparkdlc.mixin.attack;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.attack.ClassicKills;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Wathe seam, the shared core of attacks: the OUTERMOST wrap of the five-argument {@code killPlayer} (the shorter
 * overloads delegate to it), which opens the classic attack of every kill call, runs the call inside it and closes it
 * ({@code attack.ClassicKills}): the attack a classic {@code Attacks.strike} declared for this victim, else an implicit
 * one; a repeat when a shield took it whole and a registered repeat says so; nothing but a pass-through inside the kill
 * of an attack a landing has answered (a lethal pool hit, a condition's kill). Every hook on this call, every other
 * wrap included, therefore runs inside the attack.
 *
 * <p>Priority 3000. With MixinExtras 0.5 the {@code @WrapMethod}s of one method nest by priority: a higher value is
 * applied later and wraps the ones applied before it. Read back from the class Mixin produces
 * ({@code AttackCoreGameTest}), the chain before this wrap was: the traits' guard (2000, outermost), the Dream's
 * strength, the Savior observation and the kill snapshot (1000), the Judge's guard (500, innermost, despite what its
 * own comment says), then the body with its HEAD callbacks. 3000 is above every one of them, so this wrap encloses
 * them all, and room is left for a wrap that must sit between. Its config entry is appended at the end: no other
 * wrap of this method has its priority, so the entry order decides nothing.</p>
 *
 * Wathe 接缝，攻击的共享核心：五参 {@code killPlayer}（较短的重载都委托给它）<b>最外层</b>的包装，为每次击杀调用打开原模式
 * 攻击、在其中执行调用后关闭（{@code attack.ClassicKills}）：原模式 {@code Attacks.strike} 为该受害者声明的那次，否则隐式构造；
 * 护盾整个接下且已注册的重复规则这样说时再来一次；在落点已作答的攻击的击杀之内（致死的血量池受击、伤病状态的击杀）只做透传。
 * 因此该调用上的每个钩子（包括其他所有包装）都在攻击之内执行。
 *
 * <p>优先级 3000。在 MixinExtras 0.5 中，同一方法上的各 {@code @WrapMethod} 按优先级嵌套：数值较高者较晚应用，并包住在它之前
 * 应用的那些。从 Mixin 实际生成的类中读回（{@code AttackCoreGameTest}），本包装之前的链为：词条的守卫（2000，最外层）、巨幕的
 * 力量、救世主观察与击杀快照（1000）、法官的守卫（500，最内层，与其自身注释所说相反），然后是带 HEAD 回调的方法体。3000 高于
 * 它们全部，因此本包装把它们全部包在里面，并为必须位于其间的包装留出余地。配置条目追加在末尾：本方法上没有其他包装与它同优先级，
 * 条目顺序不决定任何事。</p>
 */
@Mixin(value = GameFunctions.class, priority = 3000, remap = false)
public abstract class GameFunctionsAttackMixin {
    @WrapMethod(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V")
    private static void sparkdlc$openAttack(ServerPlayerEntity victim, boolean spawnBody, ServerPlayerEntity killer,
                                           Identifier reason, boolean force, Operation<Void> original) {
        ClassicKills.run(victim, killer, reason, force, () -> original.call(victim, spawnBody, killer, reason, force));
    }
}
