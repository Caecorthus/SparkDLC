package dev.caecorthus.sparkdlc.mixin.role.civilian.judge;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.UUID;

/**
 * The Judge's guard on Wathe's five-argument {@code killPlayer}: the sentence's classic kill hook (a sentenced player's
 * attack is refused, forced kills and terminal HEAD paths included) and the attempt the commit point records.
 *
 * <p>Priority 500. With MixinExtras 0.5 a higher {@code @WrapMethod} priority wraps a lower one, so this is the
 * INNERMOST wrap of the method: the attack core's 3000, the traits' 2000 (Last Escape) and the 1000 wraps (the Dream's
 * strength, the Savior observation, the kill snapshot) all run before it, and every HEAD hook after it. Classic mode
 * therefore meets Last Escape before the sentence, the order {@code SparkDLC#registerProtections} keeps.</p>
 *
 * 法官在 Wathe 五参 {@code killPlayer} 上的守卫：判决在原模式下的击杀钩子（被判决者的攻击被拒绝，强制击杀与终结 HEAD 路径
 * 也包括在内），以及由提交点记录的那次尝试。
 *
 * <p>优先级 500。在 MixinExtras 0.5 中，{@code @WrapMethod} 优先级较高者包住较低者，因此这是该方法<b>最内层</b>的包装：攻击核心的
 * 3000、词条的 2000（脱险）与各 1000 包装（巨幕的力量、救世主观察、击杀快照）都先于它执行，所有 HEAD 钩子则在它之后。原模式因此先
 * 遇到脱险、后遇到判决，{@code SparkDLC#registerProtections} 保持的正是这一顺序。</p>
 */
@Mixin(value = GameFunctions.class, priority = 500)
public abstract class JudgeKillCompletionMixin {
    @WrapMethod(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V")
    private static void sparkdlc$judgeGuard(ServerPlayerEntity victim, boolean spawnBody,
                                            ServerPlayerEntity killer, Identifier reason, boolean force,
                                            Operation<Void> original) {
        // The sentence, asked through the classic adapter (JudgeKillAttribution.answer). / 判决，经原模式适配器询问
        // （JudgeKillAttribution.answer）。
        if (ClassicProtection.cancels(JudgeKillAttribution.SENTENCE_PROTECTION, victim, killer, reason)) {
            return;
        }
        JudgeKillAttribution.attempt(victim, killer,
                () -> original.call(victim, spawnBody, killer, reason, force));
    }

    @WrapOperation(method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;markPlayerDead(Ljava/util/UUID;)V"))
    private static void sparkdlc$judgeRecordCommit(GameWorldComponent game, UUID victimId,
                                                     Operation<Void> original,
                                                     ServerPlayerEntity victim, boolean spawnBody,
                                                     ServerPlayerEntity killer, Identifier reason, boolean force) {
        boolean wasDead = game.isPlayerDead(victimId);
        original.call(game, victimId);
        if (!wasDead && game.isPlayerDead(victimId)) JudgeKillAttribution.committed(victim);
    }
}
