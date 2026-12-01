package dev.caecorthus.sparkdlc.client.mixin.item.blade;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.caecorthus.sparkdlc.client.item.blade.BladeStancePose;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Third-person pose of a raised blade, for every rendered player whose synced stance says so ({@code BladeStancePose};
 * body-health mode only): while the use key is held vanilla already answers {@code THROW_SPEAR} for the knife, and in
 * the stance the hand it is in (the main hand, or the off hand when only it holds a blade) keeps that answer after the
 * key is let go. Only vanilla's plain {@code ITEM} answer is
 * changed, so a pose somebody else chose on purpose stays (Wathe's bat, NoellesRoles' Jester Moment).
 *
 * <p>The scheme of {@code UsecRifleArmPoseMixin} (see there for why a {@code @ModifyReturnValue} would miss the final
 * {@code return ITEM}): a {@code @WrapMethod} at priority 1600, outside Wathe's and NoellesRoles' TAIL injects and
 * inside the Blind gate (2000), whose viewers keep seeing {@code EMPTY}; the stack is the one read at the STORE of
 * vanilla's only {@code ItemStack} local, after Wathe's display substitution, so a viewer who is shown a fake item in
 * that hand never sees a raised blade. The other 1600 wrappers (launcher, AXMC, M16A4, M32A1) change the same
 * {@code ITEM} answer for their own shown item only, so their nesting with this one does not matter.</p>
 *
 * 举起的刀的第三人称姿势，适用于每个已同步架势表明如此的被渲染玩家（{@code BladeStancePose}；仅部位血量模式）：按住使用键时原版
 * 本就为小刀返回 {@code THROW_SPEAR}，而在架势中，松开按键后架势所在的那只手（主手，或只有副手持刀时的副手）仍保持这一结果。只改动原版普通的 {@code ITEM} 结果，因此别人有意
 * 选定的姿势保持不变（Wathe 球棒、NoellesRoles 小丑时刻）。
 *
 * <p>沿用 {@code UsecRifleArmPoseMixin} 的方案（{@code @ModifyReturnValue} 为何织不进最后的 {@code return ITEM}，见该类）：优先级
 * 1600 的 {@code @WrapMethod}，位于 Wathe 与 NoellesRoles 的 TAIL 注入之外、盲人闸门（2000）之内——盲人观察者看到的仍是
 * {@code EMPTY}；物品堆取自原版唯一 {@code ItemStack} 局部变量的 STORE 处，位于 Wathe 的显示替换之后，因此那只手被显示为假物品的
 * 观察者永远看不到举起的刀。其他优先级 1600 的包装（炮筒、AXMC、M16A4、M32A1）只为各自的显示物品改动同一个 {@code ITEM} 结果，
 * 因此它们与本包装的嵌套顺序无关紧要。</p>
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1600)
public abstract class BladeStanceArmPoseMixin {
    @ModifyVariable(method = "getArmPose", at = @At("STORE"))
    private static ItemStack sparkdlc$noteRaisedBlade(ItemStack shown, AbstractClientPlayerEntity player, Hand hand,
                                                      @Share("bladeRaised") LocalBooleanRef bladeRaised) {
        bladeRaised.set(BladeStancePose.isRaised(player, hand, shown));
        return shown;
    }

    @WrapMethod(method = "getArmPose(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/client/render/entity/model/BipedEntityModel$ArmPose;")
    private static BipedEntityModel.ArmPose sparkdlc$keepBladeRaised(
            AbstractClientPlayerEntity player, Hand hand, Operation<BipedEntityModel.ArmPose> original,
            @Share("bladeRaised") LocalBooleanRef bladeRaised) {
        BipedEntityModel.ArmPose pose = original.call(player, hand);
        return bladeRaised.get() && pose == BipedEntityModel.ArmPose.ITEM ? BipedEntityModel.ArmPose.THROW_SPEAR : pose;
    }
}
