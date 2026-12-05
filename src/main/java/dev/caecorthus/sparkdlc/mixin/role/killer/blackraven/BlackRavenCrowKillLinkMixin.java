package dev.caecorthus.sparkdlc.mixin.role.killer.blackraven;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Raven Form kill link for owner substitution ({@code BlackRavenCrowTargets#substitute}): the link's classic hook, at
 * the HEAD of Wathe's 5-argument {@code killPlayer} (every overload delegates to it), asking its rule
 * ({@code BlackRavenCrowTargets.answer}, a protection that never voids) through the classic adapter: a victim that a
 * weapon substituted for its crow this tick loses its session first ({@code CROW_KILLED}, no Homing Feather), exactly
 * as {@code BlackRavenCrowSessions.killOwnerVia} does before its own kill, unless the kill cannot land
 * ({@code BlackRavenCrowTargets.killCanLand}: the faction core refuses the killer on that victim for the death reason,
 * or the Specter's Otherworld rule voids it, so the crow and its session stay). It also records the victims of an open
 * blast scope (the Wathe grenade crow pass). Any other victim is untouched; never cancels, so the kill, its protections
 * and every other HEAD hook run as for any player. Its place is the contract: default priority and order, after the
 * Knight duel's interference (config entry) and before the Rope's interrupt (1030), the same place as its rule in
 * {@code SparkDLC#registerProtections}. Server only.
 * 化鸦主人替身（{@code BlackRavenCrowTargets#substitute}）的击杀链接在原模式下的钩子，位于 Wathe 5 参数 {@code killPlayer}（所有
 * 重载都委托给它）的 HEAD，经原模式适配器询问其规则（{@code BlackRavenCrowTargets.answer}，从不判无效的保护）：本刻被武器替身为乌鸦
 * 的受害者先结束会话（{@code CROW_KILLED}，不使用归羽），与 {@code BlackRavenCrowSessions.killOwnerVia} 在自身击杀前所做的完全
 * 一致；但该击杀无法生效时除外（{@code BlackRavenCrowTargets.killCanLand}：阵营核心以该死因拒绝凶手影响该受害者，或被幽魂里世界
 * 规则作废，因此乌鸦与会话保持不变）。它还记录打开的爆炸作用域中的受害者（Wathe 手雷的乌鸦扫描）。其他受害者不受影响；从不取消，
 * 因此击杀、其保护与其他 HEAD 钩子都与任何玩家一样执行。位置即契约：默认优先级与 order，位于骑士决斗干扰（配置条目）之后、绳索打断
 * （1030）之前，与其规则在 {@code SparkDLC#registerProtections} 中的位置相同。仅服务端。
 */
@Mixin(GameFunctions.class)
public abstract class BlackRavenCrowKillLinkMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"), require = 1)
    private static void sparkdlc$endSubstitutedCrowSession(ServerPlayerEntity victim, boolean spawnBody,
                                                             @Nullable ServerPlayerEntity killer, Identifier deathReason,
                                                             boolean force, CallbackInfo ci) {
        // A protection that never voids: the answer is always "go on". / 从不判无效的保护：答复永远是“继续”。
        ClassicProtection.cancels(BlackRavenCrowTargets.KILL_LINK_PROTECTION, victim, killer, deathReason);
    }
}
