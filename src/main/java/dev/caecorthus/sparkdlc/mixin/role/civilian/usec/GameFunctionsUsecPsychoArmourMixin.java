package dev.caecorthus.sparkdlc.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * O3: a scoped shield-pierce kill pierces Wathe psycho armour, Jester-moment armour included (owner). Pinned Wathe
 * 1.5.6 asks {@code ShouldPiercePsychoArmour} once in {@code killPlayer}, after BEFORE and before its absorb branch;
 * for a kill inside a {@link UsecShieldPierce} scope only, this strips one armour layer per pierce left, each recorded
 * as {@code shield_blocked}, and returns the original answer, so Wathe itself then absorbs with the next layer, or
 * stops psycho mode and lets the death through at 0. Two kinds of scope exist: the AXMC shot (a round is scoped,
 * source {@code sparkdlc:usec_rifle}) and the Dream's brewed strength (no round, source {@code sparkdlc:dream_brew},
 * one layer on any of the Dream's kill reasons, transitionally from his attack's pierce budget since the retired
 * {@code GameFunctionsDreamStrengthMixin}'s scope became a pierce floor, 2026-12-03). A forced kill or an answer
 * that already pierces is left alone, and every other kill (the Ceremonial Sword included) is untouched.
 * O3：限定作用域的穿盾击杀可击穿 Wathe 疯魔护甲，含小丑时刻护甲（所有者）。固定版本 Wathe 1.5.6 在 {@code killPlayer} 中、
 * BEFORE 之后且吸收分支之前询问一次 {@code ShouldPiercePsychoArmour}；仅对处于 {@link UsecShieldPierce} 作用域内的击杀，这里按
 * 剩余穿透次数逐层剥去护甲，每层都记为 {@code shield_blocked}，然后返回原答案，于是由 Wathe 自身用下一层吸收，或在护甲为 0 时
 * 结束疯魔并放行死亡。作用域有两种：AXMC 射击（作用域带弹种，来源 {@code sparkdlc:usec_rifle}）与巨幕的药水力量（无弹种，
 * 来源 {@code sparkdlc:dream_brew}，巨幕任一击杀死因可穿一层；自已退役的 {@code GameFunctionsDreamStrengthMixin} 的作用域变为穿透下限
 * 起（2026-12-03），过渡性地从他攻击的穿透额度中花费）。强制击杀或已经穿透
 * 的答案不做处理，其他所有击杀（含仪礼剑）不受影响。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsUsecPsychoArmourMixin {
    @ModifyExpressionValue(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/api/event/ShouldPiercePsychoArmour;pierces(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)Z")
    )
    private static boolean sparkdlc$pierceUsecPsychoArmour(boolean original, ServerPlayerEntity victim,
            boolean spawnBody, @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force) {
        if (original || force) {
            return original;
        }
        boolean scoped = UsecShieldPierce.isScoped(victim, killer, deathReason);
        // Transitional (2026-12-03, mode parity, owner ruling 4): the Dream's brewed strength is no longer a scope but a
        // pierce floor of his attack (DreamRole.strengthPierce), so his layer is spent from the classic attack's budget
        // until this hook spends that budget for every attack (ClassicProtection.pierceNativeLayer).
        // 过渡用（2026-12-03，模式互通，所有者裁决 4）：巨幕的药水力量不再是作用域，而是他攻击的穿透下限（DreamRole.strengthPierce），
        // 因此在本钩子为每次攻击花费原模式攻击的额度（ClassicProtection.pierceNativeLayer）之前，他的那一层从该额度中花费。
        boolean strong = !scoped && killer != null && DreamRole.strengthActive(killer);
        if (!scoped && !strong) {
            return original;
        }
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        while (psycho.getPsychoTicks() > 0 && psycho.getArmour() > 0
                && (scoped ? UsecShieldPierce.tryPierce(victim, killer, deathReason)
                : ClassicProtection.pierceNativeLayer(victim))) {
            psycho.setArmour(psycho.getArmour() - 1);
            psycho.sync();
            victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
            // No round is the Dream's brewed strength. / 不带弹种即巨幕的药水力量。
            Identifier source = UsecShieldPierce.scopedAmmo(victim, killer, deathReason) == null
                    ? DreamRole.BREW : UsecRules.RIFLE_ITEM_ID;
            var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED).actor(victim)
                    .put("source", source.toString()).put("death_reason", deathReason.toString())
                    .putInt("armour_remaining", psycho.getArmour());
            if (killer != null) {
                event.target(killer);
            }
            event.record();
        }
        return original;
    }
}
