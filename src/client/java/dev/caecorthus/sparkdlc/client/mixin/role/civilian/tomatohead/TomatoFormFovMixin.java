package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps the tomato form's walking hold out of the speed-based FOV change. The server holds a tomato with a ×0
 * movement-speed modifier ({@code TomatoHeadTransformService#hold}, synced like every speed modifier); vanilla reads
 * the attribute here and would narrow the view to half for the 30 s of the form. While the hold's modifier is on the
 * player the read answers the attribute's base value instead, which is vanilla's neutral FOV; a tomato neither walks
 * nor sprints, so no other speed source is lost. The same {@code getAttributeValue} read as the Skateboard's and the
 * Bandit revolver's modifiers (MixinExtras chains them; each only answers for its own modifier); Wathe's RETURN
 * inject is unaffected. Vanilla target, remap = true.
 * 让西红柿形态的行走定身不参与基于速度的视野变化。服务端用 ×0 的移速修饰符定住西红柿（{@code TomatoHeadTransformService#hold}，与
 * 所有移速修饰符一样会同步）；原版在此读取该属性，否则形态的 30 秒内视野会缩到一半。定身修饰符在玩家身上时，这次读取改为返回属性的
 * 基础值，即原版的中性视野；西红柿既不行走也不疾跑，因此不会丢失其他速度来源。与滑板、强盗左轮的修改器是同一次
 * {@code getAttributeValue} 读取（MixinExtras 会串联它们，各自只处理自己的修饰符）；Wathe 自身的 RETURN 注入不受影响。原版目标，
 * remap = true。
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class TomatoFormFovMixin {
    @ModifyExpressionValue(
            method = "getFovMultiplier",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getAttributeValue(Lnet/minecraft/registry/entry/RegistryEntry;)D"
            )
    )
    private double sparkdlc$ignoreTomatoFormHold(double speed) {
        EntityAttributeInstance attribute = ((AbstractClientPlayerEntity) (Object) this)
                .getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return attribute != null && attribute.hasModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID)
                ? attribute.getBaseValue()
                : speed;
    }
}
