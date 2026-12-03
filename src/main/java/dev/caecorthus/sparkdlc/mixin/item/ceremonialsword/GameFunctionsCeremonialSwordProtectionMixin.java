package dev.caecorthus.sparkdlc.mixin.item.ceremonialsword;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pinned Wathe 1.5.6: preserve one armour cost, then use native psycho cleanup and normal death. In the kill of a
 * hit on the body-health pool whose shields have already been asked ({@code attack.api.AttackScope}) that layer was
 * spent by the hit ({@code WathePsychoArmourCompat.answerHit}) and is not spent again.
 * 锁定 Wathe 1.5.6：保留一层疯魔盾消耗，再走原生疯魔清理与正常死亡。在部位血量池上一次已询问过护盾的受击的击杀中
 * （{@code attack.api.AttackScope}），那一层已由该受击消耗（{@code WathePsychoArmourCompat.answerHit}），不会再消耗一次。 */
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
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        if (!force && !AttackScope.answered(victim, AttackScope.Stage.SHIELDS) && psycho.getPsychoTicks() > 0 && psycho.getArmour() > 0) {
            psycho.setArmour(psycho.getArmour() - 1);
            psycho.sync();
            victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
            var event = GameRecordManager.event("shield_blocked").actor(victim)
                    .put("source", "wathe:psycho_mode").put("death_reason", deathReason.toString())
                    .putInt("armour_remaining", psycho.getArmour());
            if (killer != null) {
                event.target(killer);
            }
            event.record();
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
