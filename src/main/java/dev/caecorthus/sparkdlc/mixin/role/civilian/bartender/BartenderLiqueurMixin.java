package dev.caecorthus.sparkdlc.mixin.role.civilian.bartender;

import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import org.agmas.noellesroles.item.BaseSpiritItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The sole int local feeds both debuffs and the delayed task. Leave the captured multiplier for the benefits.
 * 唯一的 int 局部变量同时决定两种负面效果和延迟任务的时长。保留任务捕获的增益倍率。
 */
@Mixin(BaseSpiritItem.class)
public abstract class BartenderLiqueurMixin {
    @ModifyVariable(method = "finishUsing", at = @At("STORE"), ordinal = 0)
    private int sparkdlc$baseDebuffOnly(int ticks) {
        return Math.min(ticks, BartenderRules.BASE_DEBUFF_TICKS);
    }
}
