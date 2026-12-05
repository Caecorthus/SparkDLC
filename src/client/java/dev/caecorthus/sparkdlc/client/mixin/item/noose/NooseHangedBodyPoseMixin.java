package dev.caecorthus.sparkdlc.client.mixin.item.noose;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.item.noose.NooseClientRules;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.doctor4t.wathe.client.render.entity.PlayerBodyEntityRenderer;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Draws the corpse a Noose strangled hanging in it (owner 2026-12-05: "希罗吊死的人就挂在套绳上吧（但看得出来已经死了）").
 * The corpse is Wathe's ordinary {@link PlayerBodyEntity} riding the {@link NooseEntity}, so only bodies whose vehicle
 * is a noose are touched; every other body (and Kidnapper's carried one) renders as before:
 * <ul>
 * <li>Upright instead of lying: {@code setupTransforms} only turns the model to its body yaw plus a slow twist on the
 *     rope ({@link NooseClientRules#corpseTwist}), as vanilla does for a standing entity; Wathe's fall-over, bounce and
 *     lying rotation are skipped.</li>
 * <li>Legs straight: the skin model's {@code riding} write (Wathe's only one, also wrapped by
 *     {@code KidnapperBodyPoseMixin}; the two chain) is false for a noose passenger, so it is not drawn seated.</li>
 * <li>Head lolling: the head is drawn in line with the body and drooped {@link NooseClientRules#CORPSE_HEAD_PITCH},
 *     the frame {@code NooseEntityRenderer} draws the neck loop in.</li>
 * <li>No sinking: Wathe sinks a decomposing body into the floor; a hanging one stays on the rope (it would slide out
 *     of the loop) and simply turns to the skeleton when decomposition ends.</li>
 * </ul>
 * Limb swing stays off by itself: Wathe animates limbs only for a body without a vehicle.
 * 绘制被套绳勒死后仍挂在绳上的尸体（所有者 2026-12-05：「希罗吊死的人就挂在套绳上吧（但看得出来已经死了）」）。尸体是 Wathe
 * 普通的 {@link PlayerBodyEntity}，骑乘在 {@link NooseEntity} 上，因此只改动载具为套绳的尸体；其他尸体（以及绑架者携带的尸体）照旧渲染：
 * 直立而非躺倒：{@code setupTransforms} 只把模型转到身体偏航加上在绳上的缓慢扭转（{@link NooseClientRules#corpseTwist}），与原版站立
 * 实体相同，跳过 Wathe 的倒地、弹跳与躺倒旋转。双腿伸直：皮肤模型的 {@code riding} 写入（Wathe 唯一的一处，
 * {@code KidnapperBodyPoseMixin} 同样包装，二者串联）对套绳乘客为 false，不会画成坐姿。头部低垂：头与身体同向并前倾
 * {@link NooseClientRules#CORPSE_HEAD_PITCH}，即 {@code NooseEntityRenderer} 绘制颈部绳圈所用的坐标系。不下沉：Wathe 会让腐烂中的
 * 尸体沉入地面；吊着的尸体留在绳上（否则会从绳圈中滑出），腐烂结束时直接变为骨架。肢体摆动自然关闭：Wathe 只为没有载具的尸体播放肢体动画。
 */
@Mixin(value = PlayerBodyEntityRenderer.class, remap = false)
public abstract class NooseHangedBodyPoseMixin {
    private static final String RENDER_ENTITY = "render(Ldev/doctor4t/wathe/entity/PlayerBodyEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V";
    private static final String RENDER_BODY = "render(Ldev/doctor4t/wathe/entity/PlayerBodyEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/render/entity/model/BipedEntityModel;Lnet/minecraft/client/render/RenderLayer;FF)V";

    /**
     * The decomposition sink, the only {@code translate} of the entity render. / 腐烂下沉，实体渲染中唯一的
     * {@code translate}。
     */
    @WrapOperation(
            method = RENDER_ENTITY,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V")
    )
    private void sparkdlc$hangingCorpseDoesNotSink(MatrixStack matrices, float x, float y, float z,
                                                   Operation<Void> original,
                                                   @Local(argsOnly = true) PlayerBodyEntity body) {
        if (body.getVehicle() instanceof NooseEntity) {
            return;
        }
        original.call(matrices, x, y, z);
    }

    @Inject(
            method = "setupTransforms(Ldev/doctor4t/wathe/entity/PlayerBodyEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$hangingCorpseStandsUpright(PlayerBodyEntity body, MatrixStack matrices,
                                                     float animationProgress, float bodyYaw, float tickDelta,
                                                     float scale, CallbackInfo ci) {
        if (!(body.getVehicle() instanceof NooseEntity noose)) {
            return;
        }
        float twist = NooseClientRules.corpseTwist(noose.age + tickDelta, noose.getId());
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - (bodyYaw + twist)));
        ci.cancel();
    }

    @ModifyArgs(
            method = RENDER_BODY,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/model/BipedEntityModel;setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V"
            )
    )
    private void sparkdlc$hangingCorpseHeadLolls(Args args) {
        PlayerBodyEntity body = args.get(0);
        if (body.getVehicle() instanceof NooseEntity) {
            args.set(4, 0.0F);
            args.set(5, NooseClientRules.CORPSE_HEAD_PITCH);
        }
    }

    @WrapOperation(
            method = RENDER_BODY,
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/render/entity/model/PlayerEntityModel;riding:Z",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void sparkdlc$hangingCorpseIsNotSeated(PlayerEntityModel<PlayerBodyEntity> model, boolean riding,
                                                   Operation<Void> original,
                                                   @Local(argsOnly = true) PlayerBodyEntity body) {
        original.call(model, riding && !(body.getVehicle() instanceof NooseEntity));
    }
}
