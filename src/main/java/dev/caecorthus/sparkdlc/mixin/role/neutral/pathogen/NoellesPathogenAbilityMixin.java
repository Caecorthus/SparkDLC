package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenMomentService;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.AbilityC2SPacket;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * The Pathogen's ability key in NoellesRoles' shared ability receiver ({@code lambda$registerPackets$5}, pinned to the
 * NoellesRoles jar in {@code libs/}; {@code require = 1, allow = 1} fails loading on a stale number), reworked by the
 * owner on 2026-12-13:
 * <ul>
 *     <li>Its infection is silent: the one {@code InfectedPlayerComponent.setInfected} call in the receiver (the
 *     Pathogen's infect) is wrapped so the 10-30 s sneeze and "you feel unwell" line it schedules are cancelled for that
 *     call only.</li>
 *     <li>In the Pathogen Moment the key first gives the shop Virus to the nearest player without it, and with no
 *     such player in range detonates the nearest carrier (owner 2026-12-14): right before the receiver reads
 *     {@code Noellesroles.PATHOGEN} (once, the head of the Pathogen branch)
 *     {@code PathogenMomentService.useMomentAbility} runs with the same gates and, when it acted, starts the cooldown,
 *     so NoellesRoles' branch then does nothing; with nobody to act on NoellesRoles infects as before.</li>
 *     <li>In the moment the cooldown NoellesRoles writes after an infect ({@code getBaseCooldownTicks}, read once) is a
 *     fixed 6 s.</li>
 * </ul>
 * Nothing is cancelled here, so the HEAD guards on this receiver (silenced killers, decrees, the Corrupt Cop toggle)
 * keep their place before all of it.
 * NoellesRoles 共用技能接收器（{@code lambda$registerPackets$5}，固定到 {@code libs/} 中的 NoellesRoles jar；
 * {@code require = 1, allow = 1} 让过期编号在加载时报错）中的病原体技能键，所有者 2026-12-13 改版：
 * <ul>
 *     <li>技能感染无声：包装接收器中唯一一次 {@code InfectedPlayerComponent.setInfected} 调用（病原体的感染），只为这一次调用取消
 *     它安排的 10～30 秒喷嚏与“身体不太舒服”提示。</li>
 *     <li>病原时刻中技能键先让最近的未携带病毒者带上商店病毒，范围内没有这样的玩家时才引爆最近的带毒者（所有者 2026-12-14）：在
 *     接收器读取 {@code Noellesroles.PATHOGEN}（仅一次，即病原体分支的开头）之前，以相同门槛执行
 *     {@code PathogenMomentService.useMomentAbility}，生效时开始冷却，于是 NoellesRoles 的分支随后不做任何事；没有可作用的人时由
 *     NoellesRoles 照常感染。</li>
 *     <li>时刻中 NoellesRoles 感染后写入的冷却（{@code getBaseCooldownTicks}，只读取一次）固定为 6 秒。</li>
 * </ul>
 * 这里不取消任何东西，因此该接收器上的 HEAD 守卫（被沉默的杀手、律令、黑警切换）仍排在这一切之前。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesPathogenAbilityMixin {
    @Inject(
            method = "lambda$registerPackets$5(Lorg/agmas/noellesroles/packet/AbilityC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(
                    value = "FIELD",
                    target = "Lorg/agmas/noellesroles/Noellesroles;PATHOGEN:Ldev/doctor4t/wathe/api/Role;",
                    opcode = Opcodes.GETSTATIC
            ),
            require = 1,
            allow = 1,
            remap = false
    )
    private static void sparkdlc$momentAbility(AbilityC2SPacket payload,
                                               ServerPlayNetworking.Context context, CallbackInfo ci) {
        PathogenMomentService.useMomentAbility(context.player());
    }

    @WrapOperation(
            method = "lambda$registerPackets$5(Lorg/agmas/noellesroles/packet/AbilityC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/pathogen/InfectedPlayerComponent;setInfected(ZLjava/util/UUID;)V"
            ),
            require = 1,
            allow = 1,
            remap = false
    )
    private static void sparkdlc$infectSilently(InfectedPlayerComponent infected, boolean value, UUID source,
                                                Operation<Void> original) {
        PathogenMomentService.setInfectedWithoutDelayedNotice(infected,
                () -> original.call(infected, value, source));
    }

    @ModifyExpressionValue(
            method = "lambda$registerPackets$5(Lorg/agmas/noellesroles/packet/AbilityC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/pathogen/PathogenPlayerComponent;getBaseCooldownTicks()I"
            ),
            require = 1,
            allow = 1,
            remap = false
    )
    private static int sparkdlc$fixedMomentCooldown(int baseTicks,
                                                    @Local(argsOnly = true) ServerPlayNetworking.Context context) {
        return PathogenMomentService.abilityCooldown(context.player(), baseTicks);
    }
}
