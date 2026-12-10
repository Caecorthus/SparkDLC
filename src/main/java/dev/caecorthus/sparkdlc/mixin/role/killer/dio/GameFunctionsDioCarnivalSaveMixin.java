package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe seam: the save of Dio's Final Carnival (最后的狂欢), a death-saver in both damage modes. HEAD of the
 * five-argument {@code killPlayer}, mixin priority 1045: HEAD callbacks of default order run by mixin priority, so it
 * runs after the wraps (Last Escape's window, the Judge's sentence) and the HEAD immunities up to the Otherworld
 * target void (1040), which decide who may hurt whom, and before the first shield hook (the Rys-T ricochet's 1050, the
 * Democracy Shield's 1100), every {@code KillPlayer.BEFORE} listener and the psycho-armour step: no shield layer is
 * spent on the hit that starts the Carnival (owner 2026-12-09; StarRailExpress spends it before armour). The Charon's
 * pardon (1200) and Stands Firm come after it, so the Carnival answers before they are asked. On the pool the kill of
 * a lethal hit reaches the same hook, and the landing rolls the hit back. A forced kill reaches it too; the service
 * refuses it. Every victim whose Carnival is not ready returns at once. Server only.
 * Wathe 接缝：迪奥「最后的狂欢」的保命，两种伤害模式下都是保命效果。位于五参 {@code killPlayer} 的 HEAD，mixin 优先级 1045：
 * 默认 order 的 HEAD 回调按 mixin 优先级执行，因此它在各包装（脱险窗口、法官的判决）与直到里世界索敌作废（1040）为止的 HEAD
 * 免疫（它们决定谁能伤害谁）之后，在第一个护盾钩子（Rys-T 跳弹的 1050、民主盾牌的 1100）、所有 {@code KillPlayer.BEFORE} 监听
 * 与疯魔护甲结算点之前执行：开启狂欢的那一击不消耗任何护盾层（所有者 2026-12-09；StarRailExpress 在护甲之前消耗它）。卡戎的
 * 宽恕（1200）与立场坚定排在它之后，因此狂欢在它们被询问之前作答。在血量池上，致命受击的击杀会到达同一个钩子，落点随后撤回
 * 那次受击。强制击杀同样会到达此处，由服务拒绝。狂欢未就绪的受害者立即返回。仅服务端。
 */
@Mixin(value = GameFunctions.class, remap = false, priority = 1045)
public abstract class GameFunctionsDioCarnivalSaveMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void sparkdlc$startFinalCarnivalInsteadOfDying(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (DioCarnival.onKill(victim, deathReason, force)) {
            ci.cancel();
        }
    }
}
