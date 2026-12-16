package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DancerFeignService;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.silencer.SilencedPlayerComponent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The second half of "nobody loses sanity in the Solo Dancer's feign" (owner 2026-12-16): NoellesRoles' Silencer
 * doubles a silenced player's drain with its own {@code setMood(mood - tasks.size() * MOOD_DRAIN)} in
 * {@code SilencedPlayerComponent.serverTick}, outside Wathe's mood loop, so
 * {@link PlayerMoodComponentDancerFeignMixin} does not reach it. The same rule ({@link DancerFeignService#moodDrain})
 * zeroes that one {@code MOOD_DRAIN} read while the feign holds the player; the silence itself still counts down.
 * Pinned NoellesRoles 1.7.6 bytecode: serverTick reads GETSTATIC {@code MOOD_DRAIN} exactly once ({@code require} /
 * {@code allow} fail loudly on drift); the Taotie's handler on the same read multiplies too. Server only; the selector
 * names only NoellesRoles and Wathe members, so {@code remap = false} holds in every environment.
 * “被独舞者假死的人不再掉理智”（所有者 2026-12-16）的另一半：NoellesRoles 的禁言者在 {@code SilencedPlayerComponent.serverTick}
 * 中用自己的 {@code setMood(mood - tasks.size() * MOOD_DRAIN)} 让被禁言玩家的理智下降翻倍，它在 Wathe 的情绪循环之外，
 * {@link PlayerMoodComponentDancerFeignMixin} 够不到。同一规则（{@link DancerFeignService#moodDrain}）在玩家被假死期间把这一次
 * {@code MOOD_DRAIN} 读取归零；禁言本身照常倒计时。锁定 NoellesRoles 1.7.6 字节码：serverTick 恰好读取一次 GETSTATIC
 * {@code MOOD_DRAIN}（变动时 {@code require} / {@code allow} 直接报错）；同一读取上饕餮的处理器同样是相乘。仅服务端；选择器只含
 * NoellesRoles 与 Wathe 成员，因此 {@code remap = false} 在任何环境都成立。
 */
@Mixin(value = SilencedPlayerComponent.class, remap = false)
public abstract class SilencedPlayerComponentDancerFeignMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @ModifyExpressionValue(
            method = "serverTick",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/doctor4t/wathe/game/GameConstants;MOOD_DRAIN:F",
                    opcode = Opcodes.GETSTATIC
            ),
            require = 1,
            allow = 1
    )
    private float sparkdlc$noSilenceDrainInDancerFeign(float drain) {
        return DancerFeignService.moodDrain(player, drain);
    }
}
