package dev.caecorthus.sparkdlc.mixin.role.killer.assassin;

import dev.caecorthus.sparkdlc.role.killer.assassin.AssassinGuessService;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.AssassinGuessRoleC2SPacket;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Assassin's rules inside NoellesRoles' guess handler. An Assassin may be assassinated (owner 2026-12-14:
 * "刺客现在可以刺杀刺客"): the handler's one {@code Object.equals} call is its "the target is an Assassin, drop the guess"
 * test, and it now answers false. The buff: a forgiven miss skips the misfire gunshot at the Assassin (second
 * {@code playSound}) and the misfire kill (second {@code killPlayer}), and the cooldown {@code useGuess()} just set is
 * shortened after a correct guess. All four bind the exact lambda the Undercover immunity uses, with
 * {@code require = 0}; {@code verifyNoellesRolesLambdaSelectors} pins the selectors, and that one {@code equals} call,
 * against the libs jar so a renumbered NoellesRoles build fails the build instead of silently dropping them. The lambda
 * name cannot be remapped, hence {@code remap = false}; only the {@code playSound} target names Minecraft types and
 * turns remapping back on for itself.
 * NoellesRoles 猜测处理函数里的刺客规则。刺客可以被刺杀（所有者 2026-12-14：“刺客现在可以刺杀刺客”）：处理函数中唯一的
 * {@code Object.equals} 调用就是“目标是刺客则丢弃这次猜测”的判断，现在它回答 false。加强部分：被宽恕的猜错跳过刺客脚下的反噬枪声
 * （第二个 playSound）与反噬击杀（第二个 killPlayer）；猜对后把 useGuess() 刚设好的冷却缩短。四处都以 require = 0 绑定卧底免疫
 * 所用的同一个 lambda；{@code verifyNoellesRolesLambdaSelectors} 会对照 libs jar 锁定选择器以及那一个 {@code equals} 调用，
 * NoellesRoles 编号变化时构建失败，而不是悄悄失效。lambda 名无法重映射，故 remap = false；只有 playSound 的目标含 Minecraft
 * 类型，单独为它重新开启重映射。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class AssassinGuessOutcomeMixin {
    private static final String GUESS_HANDLER = "lambda$registerPackets$6("
            + "Lorg/agmas/noellesroles/packet/AssassinGuessRoleC2SPacket;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V";

    /**
     * {@code targetRole.equals(ASSASSIN)}, after the self, Vigilante, no-role and special-role tests: the only test that
     * kept an Assassin from being guessed. Any other comparison this selector may match one day is left as it is.
     * {@code targetRole.equals(ASSASSIN)}，位于自己、义警、无身份与特殊身份的判断之后：唯一阻止刺客被猜的判断。此选择器将来若
     * 匹配到别的比较，则保持原样。
     */
    @WrapOperation(
            method = GUESS_HANDLER,
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/Object;equals(Ljava/lang/Object;)Z"
            ),
            require = 0,
            remap = false
    )
    private static boolean sparkdlc$anAssassinCanBeGuessed(Object targetRole, Object other, Operation<Boolean> original) {
        return other != Noellesroles.ASSASSIN && original.call(targetRole, other);
    }

    @WrapOperation(
            method = GUESS_HANDLER,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;playSound(Lnet/minecraft/entity/player/PlayerEntity;DDD"
                            + "Lnet/minecraft/sound/SoundEvent;Lnet/minecraft/sound/SoundCategory;FF)V",
                    ordinal = 1,
                    remap = true
            ),
            require = 0,
            remap = false
    )
    private static void sparkdlc$forgivenMissIsSilent(
            World world,
            @Nullable PlayerEntity except,
            double x,
            double y,
            double z,
            SoundEvent sound,
            SoundCategory category,
            float volume,
            float pitch,
            Operation<Void> original,
            @Local(ordinal = 0) ServerPlayerEntity assassin
    ) {
        // Runs just before the misfire kill below, which is what spends the free miss. / 紧接在下面的反噬击杀之前；免死机会由后者消耗。
        if (!AssassinGuessService.missWillBeForgiven(assassin)) {
            original.call(world, except, x, y, z, sound, category, volume, pitch);
        }
    }

    @WrapOperation(
            method = GUESS_HANDLER,
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer",
                    ordinal = 1
            ),
            require = 0,
            remap = false
    )
    private static void sparkdlc$firstMissIsForgiven(
            ServerPlayerEntity assassin,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            Operation<Void> original,
            @Local(ordinal = 1) ServerPlayerEntity target
    ) {
        if (!AssassinGuessService.forgiveMiss(assassin, target)) {
            original.call(assassin, spawnBody, killer, deathReason);
        }
    }

    @Inject(
            method = GUESS_HANDLER,
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/assassin/AssassinPlayerComponent;useGuess()V",
                    shift = At.Shift.AFTER
            ),
            require = 0,
            remap = false
    )
    private static void sparkdlc$correctGuessCoolsDownFast(
            AssassinGuessRoleC2SPacket payload,
            ServerPlayNetworking.Context context,
            CallbackInfo ci,
            @Local boolean guessedCorrectly
    ) {
        AssassinGuessService.afterGuess(context.player(), guessedCorrectly);
    }
}
