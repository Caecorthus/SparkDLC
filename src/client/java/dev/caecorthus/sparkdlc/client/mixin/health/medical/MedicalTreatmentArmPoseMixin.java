package dev.caecorthus.sparkdlc.client.mixin.health.medical;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The treating pose of a medical use from the inventory, for every rendered player (owner 2026-12-01: a treatment
 * must be as visible as a bow being drawn). A timed item or a medkit held in the hand reports {@code UseAction.BOW},
 * so vanilla's {@code getArmPose} already answers {@code BOW_AND_ARROW} for it while it is in use. A use started on
 * the inventory portrait is no item use (the item is on the cursor, the hands hold whatever they held), so vanilla
 * ends at {@code EMPTY} or {@code ITEM}; while the server's synced session runs ({@link MedicalUse#sessionKind}) that
 * plain main-hand answer becomes {@code BOW_AND_ARROW} here, the same two-armed pose, with empty hands if they are
 * empty. Any other inner pose (a weapon's own stance, Wathe's bat, NoellesRoles' Jester Moment) is kept; the
 * {@code @WrapMethod} at priority 1600 nests outside Wathe's and NoellesRoles' TAIL injects and inside the Blind gate
 * (2000), like the weapons' wrappers. Presentation only.
 *
 * 背包中医疗使用的治疗姿势，对所有被渲染的玩家生效（所有者 2026-12-01：治疗要像拉弓一样明显）。手持的计时物品或急救包返回
 * {@code UseAction.BOW}，因此使用期间原版的 {@code getArmPose} 本来就回答 {@code BOW_AND_ARROW}。在背包肖像上开始的使用并不是
 * 物品使用（物品在光标上，双手拿着原来的东西），原版因此停在 {@code EMPTY} 或 {@code ITEM}；只要服务端同步的会话在进行
 * （{@link MedicalUse#sessionKind}），这里就把主手这个普通结果改为 {@code BOW_AND_ARROW}——同样的双臂姿势，手是空的就空着手。内层
 * 其他姿势（武器自己的架势、Wathe 球棒、NoellesRoles 小丑时刻）保持不变；优先级 1600 的 {@code @WrapMethod} 与各武器的包装一样，
 * 嵌套在 Wathe 与 NoellesRoles 的 TAIL 注入之外、盲人拦截（2000）之内。仅为展示。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1600)
public abstract class MedicalTreatmentArmPoseMixin {
    @WrapMethod(method = "getArmPose(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/client/render/entity/model/BipedEntityModel$ArmPose;")
    private static BipedEntityModel.ArmPose sparkdlc$treatFromInventory(AbstractClientPlayerEntity player, Hand hand,
                                                                         Operation<BipedEntityModel.ArmPose> original) {
        BipedEntityModel.ArmPose pose = original.call(player, hand);
        return hand == Hand.MAIN_HAND
                && (pose == BipedEntityModel.ArmPose.EMPTY || pose == BipedEntityModel.ArmPose.ITEM)
                && MedicalUse.sessionKind(player) != null
                ? BipedEntityModel.ArmPose.BOW_AND_ARROW
                : pose;
    }
}
