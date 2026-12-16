package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Owner request 2026-12-16 ("因独舞者陷入假死的玩家假死期间不会再掉san"): a player held in the Solo Dancer's feign no longer
 * loses sanity to pending tasks. The feign leaves its victim alive in Wathe's ledger, so the mood loop keeps running
 * for them; this zeroes the {@code MOOD_DRAIN} read itself ({@link DancerFeignService#moodDrain}), exactly as
 * {@code mixin.role.neutral.taotie.PlayerMoodComponentTaotieStomachMixin} does for a Taotie's stomach, and composes
 * with it and with every other handler on that read for the reasons given there (they multiply, so the product stays
 * zero in any order). Pinned Wathe 1.5.6 bytecode: serverTick and clientTick each read GETSTATIC {@code MOOD_DRAIN}
 * exactly once ({@code require = 2, allow = 2}). Both sides: the victim's client learns its own feigned bit from the
 * {@code DualFacedRound} sync, so its drain prediction matches. Task dealing, task completion gains and every other
 * {@code setMood} caller are untouched. Selectors use only Wathe types, so {@code remap = false} holds everywhere.
 * 所有者 2026-12-16 要求（“因独舞者陷入假死的玩家假死期间不会再掉san”）：被独舞者假死的玩家不再因待办任务掉理智。假死的受害者在
 * Wathe 的名册里仍然活着，情绪循环照常为其运行；这里直接把 {@code MOOD_DRAIN} 的读取清零
 * （{@link DancerFeignService#moodDrain}），做法与饕餮肚子的
 * {@code mixin.role.neutral.taotie.PlayerMoodComponentTaotieStomachMixin} 相同，并因那里说明的理由与它及同一读取上的其他处理器
 * 兼容（都是相乘，任意顺序乘积仍为零）。锁定 Wathe 1.5.6 字节码：serverTick 与 clientTick 各恰有一次 GETSTATIC
 * {@code MOOD_DRAIN}（{@code require = 2, allow = 2}）。双端：受害者的客户端从 {@code DualFacedRound} 的同步得知自己的假死
 * 标记，因此消耗预测一致。任务发放、完成任务的理智回复与其他所有 {@code setMood} 调用方均不受影响。选择器只含 Wathe 类型，
 * {@code remap = false} 在任何环境都成立。
 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class PlayerMoodComponentDancerFeignMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @ModifyExpressionValue(
            method = {"serverTick", "clientTick"},
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/game/GameConstants;MOOD_DRAIN:F",
                    opcode = Opcodes.GETSTATIC
            ),
            require = 2,
            allow = 2
    )
    private float sparkdlc$noDrainInDancerFeign(float drain) {
        return DancerFeignService.moodDrain(player, drain);
    }
}
