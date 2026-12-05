package dev.caecorthus.sparkdlc.mixin.role.killer.specter;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillService;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Specter's Otherworld shield inside Wathe's 5-arg {@code killPlayer} (Wathe member, {@code remap = false}), at the
 * first {@code PlayerPsychoComponent.getPsychoTicks()} call: its classic kill hook, whose body is the shield's rule
 * ({@code SpecterSecondSkillService.answerHit}) asked through the classic adapter ({@link ClassicProtection}), which
 * stands down in the kill of an attack already answered and spends the attack's one pierce budget. In pinned Wathe
 * 1.5.6 that call is the third operand of {@code !force && !piercesArmour && psycho.getPsychoTicks() > 0}, so it is
 * reached only after every {@code KillPlayer.BEFORE} listener, for a non-forced kill whose final
 * {@code ShouldPiercePsychoArmour} answer (with the Ceremonial Sword's expression hook already applied) does not
 * pierce, before Wathe's own psycho armour. It never reads or writes psycho state.
 * 幽魂里世界护盾，挂在 Wathe 五参 {@code killPlayer}（Wathe 成员，{@code remap = false}）中第一次
 * {@code PlayerPsychoComponent.getPsychoTicks()} 调用处：其原模式击杀钩子，钩子体是经原模式适配器（{@link ClassicProtection}）询问的
 * 护盾规则（{@code SpecterSecondSkillService.answerHit}），适配器会在已作答攻击的击杀中让位，并花费这次攻击唯一的穿透额度。在固定
 * 版本 Wathe 1.5.6 中该调用是 {@code !force && !piercesArmour && psycho.getPsychoTicks() > 0} 的第三个操作数，因此只会在所有
 * {@code KillPlayer.BEFORE} 监听之后、且仅对最终 {@code ShouldPiercePsychoArmour} 结果（已应用仪礼剑的表达式钩子）不穿甲的非强制
 * 击杀到达，先于 Wathe 自身的疯魔护甲。从不读取或写入疯魔状态。
 */
@Mixin(value = GameFunctions.class, remap = false)
public abstract class GameFunctionsSpecterShieldMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/cca/PlayerPsychoComponent;getPsychoTicks()I",
                    ordinal = 0
            ),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private static void sparkdlc$absorbWithOtherworldShield(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (ClassicProtection.cancels(SpecterSecondSkillService.OTHERWORLD_SHIELD_PROTECTION, victim, killer, deathReason)) {
            ci.cancel();
        }
    }
}
