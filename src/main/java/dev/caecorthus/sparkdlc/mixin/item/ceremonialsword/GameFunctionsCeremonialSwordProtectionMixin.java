package dev.caecorthus.sparkdlc.mixin.item.ceremonialsword;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pinned Wathe 1.5.6: preserve one armour cost, then use native psycho cleanup and normal death. The layer is spent
 * through the one copy of Wathe's spend ({@code WathePsychoArmourCompat.spendLayer}), as the pool's rule spends it for
 * the sword ({@code spent}). Answering "pierces" here is also what makes every layer asked later at this step (the
 * Otherworld shield, the curtain, the Bell Ringer's layer) let the sword through unspent
 * ({@code WathePsychoArmourCompat.passesStep}). In the kill of a hit on the body-health pool whose shields have already
 * been asked ({@code attack.api.AttackScope}) that layer was spent by the hit ({@code WathePsychoArmourCompat.answerHit})
 * and is not spent again.
 * 锁定 Wathe 1.5.6：保留一层疯魔盾消耗，再走原生疯魔清理与正常死亡。该层经 Wathe 消耗方式唯一的一份复现消耗
 * （{@code WathePsychoArmourCompat.spendLayer}），与血量池规则为仪礼剑消耗它（{@code spent}）一致。在此答复“穿甲”也使该结算点之后
 * 被询问的各护盾层（里世界护盾、谢幕护盾、敲钟人护盾层）让仪礼剑不消耗地通过（{@code WathePsychoArmourCompat.passesStep}）。在部位
 * 血量池上一次已询问过护盾的受击的击杀中（{@code attack.api.AttackScope}），那一层已由该受击消耗
 * （{@code WathePsychoArmourCompat.answerHit}），不会再消耗一次。 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsCeremonialSwordProtectionMixin {
    @ModifyExpressionValue(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/api/event/ShouldPiercePsychoArmour;pierces(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)Z"),
            require = 1, allow = 1
    )
    private static boolean sparkdlc$consumePsychoThenPierce(boolean original, ServerPlayerEntity victim,
            boolean spawnBody, @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force) {
        if (!CeremonialSwordProtectionPolicy.pierces(deathReason)) {
            return original;
        }
        if (!force && !AttackScope.answered(victim, AttackScope.Stage.SHIELDS)) {
            WathePsychoArmourCompat.spendLayer(victim, killer, deathReason, WathePsychoArmourCompat.SOURCE);
        }
        return true;
    }

    // NoellesCeremonialSwordProtectionMixin skips Noelles' BEFORE listener (whose allowWithoutBody() would stop all later
    // listeners) for the ceremonial sword and the Savior's terminal reasons, so its "swallowed player leaves no body"
    // rule is re-applied here for exactly those reasons.
    // NoellesCeremonialSwordProtectionMixin 对仪礼剑与救世主终结死因跳过 Noelles 的 BEFORE 监听（其 allowWithoutBody()
    // 会终止后续监听），因此「被吞噬者不留尸体」规则在此仅对这些死因重新应用。
    @ModifyVariable(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1, allow = 1
    )
    private static boolean sparkdlc$preserveSwallowedBodyRule(boolean original, ServerPlayerEntity victim,
            boolean spawnBody, @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force) {
        return original && !((CeremonialSwordProtectionPolicy.pierces(deathReason)
                || SaviorRules.isTerminalKill(deathReason))
                && SwallowedPlayerComponent.KEY.get(victim).isSwallowed());
    }
}
