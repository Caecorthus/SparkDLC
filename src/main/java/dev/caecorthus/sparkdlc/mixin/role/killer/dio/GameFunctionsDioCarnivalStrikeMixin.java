package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Wathe seam: "hit once and he dies" of Dio's Final Carnival (owner 2026-12-09: "期间被击中一次直接死亡"). A
 * {@code @WrapMethod} of the five-argument {@code killPlayer} at priority 2500: with MixinExtras a higher priority
 * wraps a lower one, so it sits inside the attack core's own wrap (3000, which has opened the attack of this call)
 * and outside every wrap and hook that could stop the kill (the traits' 2000, the 1000 wraps, the Judge's 500, the
 * HEAD hooks, the {@code KillPlayer.BEFORE} listeners, the psycho-armour step). For a Dio living on the Carnival's
 * temporary life it runs the call as the kill of an attack whose protections have all answered
 * ({@code DioCarnival.aroundKill}); every other kill call passes straight through.
 * Wathe 接缝：迪奥「最后的狂欢」的“被击中一次直接死亡”（所有者 2026-12-09）。五参 {@code killPlayer} 上优先级 2500 的
 * {@code @WrapMethod}：在 MixinExtras 中较高优先级包住较低优先级，因此它位于攻击核心自身的包装（3000，已为这次调用打开攻击）
 * 之内，位于所有可能挡下击杀的包装与钩子（词条的 2000、各 1000 包装、法官的 500、HEAD 钩子、{@code KillPlayer.BEFORE} 监听、
 * 疯魔护甲结算点）之外。对靠狂欢的临时生命活着的迪奥，它把这次调用作为“所有保护都已作答”的攻击的击杀来执行
 * （{@code DioCarnival.aroundKill}）；其他击杀调用原样通过。
 */
@Mixin(value = GameFunctions.class, priority = 2500, remap = false)
public abstract class GameFunctionsDioCarnivalStrikeMixin {
    @WrapMethod(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V")
    private static void sparkdlc$strikeThroughDuringFinalCarnival(
            ServerPlayerEntity victim, boolean spawnBody, ServerPlayerEntity killer,
            Identifier deathReason, boolean force, Operation<Void> original
    ) {
        DioCarnival.aroundKill(victim, deathReason, force,
                () -> original.call(victim, spawnBody, killer, deathReason, force));
    }
}
