package dev.caecorthus.sparkdlc.mixin.role.neutral.vulture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.neutral.vulture.NoellesVultureEatReceiver;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureEatService;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.VultureEatC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}): the Vulture eat receiver
 * {@code lambda$registerPackets$2} under the owner's 2026-12-13 rework.
 * <ul>
 *   <li>HEAD: a {@code noellesroles:vulture} packet from a client no longer eats; it only starts the 3 s eat channel
 *   ({@code VultureEatService.startFromKey}), and the receiver returns. The channel's completion calls the receiver
 *   itself inside {@link NoellesVultureEatReceiver#isCompleting()}, which this hook lets through, so the meal is still
 *   NoellesRoles' with every other hook on the lambda (the traits' HEAD silence guard, which may answer first,
 *   {@code NoellesVultureMealBodiesMixin}, the Fiend's and the Charon's post-eat hooks) unchanged.</li>
 *   <li>The meal's single {@code addStatusEffect} (Speed III for 10 s) is skipped ("秃鹫吃尸体不再获得速度III"); the
 *   cooldown, particles, 10 s highlight, discard and record stay.</li>
 * </ul>
 * Full descriptor with {@code require = 1, allow = 1}: a rebuilt NoellesRoles jar fails at load. Class-level
 * {@code remap = false} (NoellesRoles/Fabric members); the vanilla {@code addStatusEffect} target says
 * {@code remap = true}. Server only.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}）：所有者 2026-12-13 重做下的秃鹫进食接收器
 * {@code lambda$registerPackets$2}。
 * <ul>
 *   <li>HEAD：来自客户端的 {@code noellesroles:vulture} 数据包不再直接进食，只开始 3 秒的进食引导
 *   （{@code VultureEatService.startFromKey}），随后接收器返回。引导完成时在 {@link NoellesVultureEatReceiver#isCompleting()}
 *   之内亲自调用接收器，本钩子放行这次调用，因此进食仍由 NoellesRoles 完成，该 lambda 上的其他钩子（可能先作答的词条 HEAD
 *   沉默守卫、{@code NoellesVultureMealBodiesMixin}、魔人与卡戎的进食后钩子）都不受影响。</li>
 *   <li>跳过进食中唯一一次 {@code addStatusEffect}（10 秒速度 III）（“秃鹫吃尸体不再获得速度III”）；冷却、粒子、10 秒透视、移除
 *   尸体与记录保持不变。</li>
 * </ul>
 * 完整描述符加 {@code require = 1, allow = 1}：NoellesRoles jar 重编后会在加载时报错。类级 {@code remap = false}（NoellesRoles/Fabric
 * 成员）；原版 {@code addStatusEffect} 目标显式声明 {@code remap = true}。仅服务端。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesVultureEatChannelMixin {
    @Inject(
            method = "lambda$registerPackets$2(Lorg/agmas/noellesroles/packet/VultureEatC2SPacket;"
                    + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private static void sparkdlc$keyOnlyStartsTheChannel(
            VultureEatC2SPacket payload,
            ServerPlayNetworking.Context context,
            CallbackInfo ci
    ) {
        if (NoellesVultureEatReceiver.isCompleting()) {
            return;
        }
        ci.cancel();
        VultureEatService.startFromKey(context.player(), payload.playerBody());
    }

    @WrapOperation(
            method = "lambda$registerPackets$2(Lorg/agmas/noellesroles/packet/VultureEatC2SPacket;"
                    + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;addStatusEffect("
                            + "Lnet/minecraft/entity/effect/StatusEffectInstance;)Z",
                    remap = true
            ),
            require = 1,
            allow = 1
    )
    private static boolean sparkdlc$noSpeedAfterTheMeal(
            ServerPlayerEntity vulture,
            StatusEffectInstance speed,
            Operation<Boolean> original
    ) {
        return false;
    }
}
