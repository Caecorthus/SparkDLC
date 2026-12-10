/*
 * Derived from StarRailExpress PriestHeavenCameraMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Once time accelerates, everyone's camera glides from the eyes to a point straight overhead and looks down, until
 * the sequence is over (StarRailExpress {@code PriestHeavenCameraMixin}). It works on whatever entity the camera
 * follows, so a spectator (Wathe's dead players included) and a Seeker or crow pilot get the same shot. Only the
 * camera is moved: the player's position and look are untouched.
 *
 * <p>Order. {@code update} RETURN at mixin priority 2000, as upstream: mixins apply in ascending priority and each
 * RETURN hook is inserted right before the return, so this one runs after every default-priority hook on the method
 * (Wathe's train shake, the Rival Blades intro and roll cameras, the tomato camera inside the third-person branch) and
 * places the camera absolutely: for these 38 s the shot is this one, without shake. The two HEAD hooks (Seeker remote,
 * Raven crow) only snap the eye height and are unaffected.</p>
 *
 * <p>The focused entity. Vanilla does not draw the entity the camera follows unless {@code Camera#isThirdPerson}; as
 * soon as the camera has left that entity's head the flag is raised here, for this frame only ({@code update} writes
 * it again at its head), so the player is seen from above without touching the perspective option (Wathe pins that to
 * first person). The first-person hands are hidden by {@code PriestHeavenHandMixin}. Vanilla target, remap = true.</p>
 *
 * 时间开始加速后，所有人的镜头从眼睛滑到正上方并朝下看，直到流程结束（StarRailExpress {@code PriestHeavenCameraMixin}）。它作用于镜头
 * 跟随的任何实体，因此旁观者（包括 Wathe 的死亡玩家）以及搜寻者或乌鸦的操控者看到同样的镜头。只移动镜头：玩家的位置与朝向不变。
 *
 * <p>顺序。{@code update} 的 RETURN，mixin 优先级 2000，与上游相同：mixin 按优先级升序应用，每个 RETURN 钩子都插在 return 之前，因此
 * 本钩子在该方法上所有默认优先级的钩子（Wathe 的列车晃动、对立双刃的开场与翻滚镜头、第三人称分支内的西红柿镜头）之后运行，并以绝对
 * 位置放置镜头：这 38 秒内只有这一个镜头，没有晃动。两个 HEAD 钩子（搜寻者遥控、黑羽鸦乌鸦）只对齐眼高，不受影响。</p>
 *
 * <p>焦点实体。原版只在 {@code Camera#isThirdPerson} 时才绘制镜头跟随的实体；镜头一离开该实体的头部，这里就把该标记置为 true，只对本帧
 * 有效（{@code update} 在开头会重新写入它），因此能从上方看到玩家而无需改动视角选项（Wathe 把它固定为第一人称）。第一人称的手由
 * {@code PriestHeavenHandMixin} 隐藏。原版目标，remap = true。</p>
 */
@Mixin(value = Camera.class, priority = 2000)
public abstract class PriestHeavenCameraMixin {
    @Shadow
    private boolean thirdPerson;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Inject(method = "update", at = @At("RETURN"))
    private void sparkdlc$placePriestHeavenCamera(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                                  boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (!PriestHeavenClient.isOverheadCamera()) {
            return;
        }
        PriestHeavenClient.Pose pose = PriestHeavenClient.overheadPose(focusedEntity, tickDelta);
        if (pose == null) {
            return;
        }
        this.setRotation(pose.yaw(), pose.pitch());
        this.setPos(pose.pos());
        if (pose.drawsFocusedEntity()) {
            this.thirdPerson = true;
        }
    }
}
