package dev.caecorthus.sparkdlc.mixin.role.neutral.taotie;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieRules;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Owner request 2026-12-13: a player inside a Taotie's stomach (NoellesRoles' synced swallowed flag) no longer loses
 * sanity to pending tasks. Zeroes the {@code MOOD_DRAIN} read itself ({@link TaotieRules#stomachMoodDrain}), so
 * {@code setMood(mood - tasks.size() * MOOD_DRAIN)} becomes a no-op delta. Pinned Wathe 1.5.6 bytecode: serverTick and
 * clientTick each read GETSTATIC {@code MOOD_DRAIN} exactly once ({@code require = 2, allow = 2}). Every other handler
 * on that read (Zephyr Perfume, Sherry's dim light, the Bell Echo and Natsume scales) multiplies it, and the {@code
 * Map.size()} handlers (Noa, the Planner, the Abyss Listener's pseudo task) change the factor it is multiplied by, so
 * MixinExtras chains them in any order and the product stays zero; the traits' and the Professor sedative's delta-based
 * {@code setMood} argument modifiers then see no change. Task completion gains and every other {@code setMood} caller
 * are untouched. Both sides: the swallowed flag syncs to every client, so the client drain prediction matches. Selectors
 * use only Wathe types, so {@code remap = false} holds everywhere.
 * 所有者 2026-12-13 要求：在饕餮肚子里的玩家（NoellesRoles 已同步的被吞标记）不再因待办任务掉理智。直接把 {@code MOOD_DRAIN}
 * 的读取清零（{@link TaotieRules#stomachMoodDrain}），使 {@code setMood(mood - tasks.size() * MOOD_DRAIN)} 的变化量为零。
 * 锁定 Wathe 1.5.6 字节码：serverTick 与 clientTick 各恰有一次 GETSTATIC {@code MOOD_DRAIN}（{@code require = 2, allow = 2}）。
 * 同一读取上的其他处理器（晨风香水、雪莉的昏暗光线、敲钟人回响与夏目的倍率）都是相乘，{@code Map.size()} 上的处理器（诺亚、
 * 规划师、聆渊者的临时任务）只改变与之相乘的因子，因此 MixinExtras 以任意顺序串联后乘积仍为零；天赋与教授镇静剂按差值计算的
 * {@code setMood} 参数修改随之不产生变化。完成任务的理智回复与其他所有 {@code setMood} 调用方均不受影响。双端：被吞标记同步给
 * 所有客户端，因此客户端的消耗预测一致。选择器只含 Wathe 类型，{@code remap = false} 在任何环境都成立。
 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class PlayerMoodComponentTaotieStomachMixin {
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
    private float sparkdlc$noDrainInTaotieStomach(float drain) {
        return TaotieRules.stomachMoodDrain(drain, NoellesTaotieSeekerBridge.isSwallowed(player));
    }
}
