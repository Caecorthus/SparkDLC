package dev.caecorthus.sparkdlc.mixin.role.killer.dio;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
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
 * Wathe seam: the classic hook of the save of Dio's Final Carnival (最后的狂欢), the immunity
 * {@code DioCarnival.SAVE_PROTECTION}; its body is the one {@code ClassicProtection} line. HEAD of the five-argument
 * {@code killPlayer}, mixin priority 1045: HEAD callbacks of default order run by mixin priority, so it runs after the
 * wraps (Last Escape's window, the Judge's sentence) and the HEAD immunities up to the Otherworld target void (1040),
 * which decide who may hurt whom, and before the first shield hook (the Rys-T ricochet's 1050, the Democracy Shield's
 * 1100), every {@code KillPlayer.BEFORE} listener and the psycho-armour step: the Carnival is spent before any shield
 * and no shield layer is asked or spent by the hit that starts it (owner 2026-12-09; StarRailExpress spends it before
 * armour). The dormant Fiend (1090), the Charon's pardon (1200) and Stands Firm come after it. The rule is registered
 * at this same place among the immunities ({@code SparkDLC#registerProtections}), so the pool asks it in the same
 * order, before a lethal hit lands; inside the kill of a pool hit the rule has answered already and this hook stands
 * down. A forced kill reaches it too; the rule passes it. Every victim whose Carnival is not ready passes at once.
 * Server only.
 * Wathe 接缝：迪奥「最后的狂欢」保命（免疫 {@code DioCarnival.SAVE_PROTECTION}）的原模式钩子，钩子体就是一行
 * {@code ClassicProtection}。位于五参 {@code killPlayer} 的 HEAD，mixin 优先级 1045：默认 order 的 HEAD 回调按 mixin 优先级
 * 执行，因此它在各包装（脱险窗口、法官的判决）与直到里世界索敌作废（1040）为止的 HEAD 免疫（它们决定谁能伤害谁）之后，在
 * 第一个护盾钩子（Rys-T 跳弹的 1050、民主盾牌的 1100）、所有 {@code KillPlayer.BEFORE} 监听与疯魔护甲结算点之前执行：狂欢先于
 * 任何护盾被用掉，开启它的那一击不询问、不消耗任何护盾层（所有者 2026-12-09；StarRailExpress 在护甲之前消耗它）。休眠恶魔
 * （1090）、卡戎的宽恕（1200）与立场坚定排在它之后。该规则在免疫列表中登记于同一位置
 * （{@code SparkDLC#registerProtections}），因此血量池以同样的顺序、在致命受击落下之前询问它；在血量池受击的击杀之内，规则已经
 * 作过答，本钩子让位。强制击杀同样会到达此处，由规则放行。狂欢未就绪的受害者立即放行。仅服务端。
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
        if (ClassicProtection.cancels(DioCarnival.SAVE_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
