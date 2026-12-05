package dev.caecorthus.sparkdlc.client.mixin.health.medical;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.health.medical.MedicalRules;
import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The use slowdown of the medical items (owner 2026-12-02: using a medical item slows like eating or drawing a bow).
 * Vanilla slows a player who uses an item on that player's own client, in {@code ClientPlayerEntity.tickMovement}:
 * {@code if (isUsingItem() && !hasVehicle())} it multiplies the walk input by 0.2 and forbids the double-tap sprint.
 * Wathe turns that off for every item ({@code wathe$disableItemSlowdown}: a {@code @ModifyExpressionValue} that makes
 * that {@code isUsingItem()} false), and that stays as it is. This mixin does not go through the expression Wathe
 * forces: it scales the input itself, right after {@code Input.tick} (the drone pilot's injection point, before
 * sprint, jump and travel read the input), by {@link MedicalUse#movementFactor}, which is vanilla's factor
 * ({@link MedicalRules#USE_MOVEMENT_FACTOR}) while a timed item or a medkit is in use in the hand or an inventory
 * session is synced, and 1 otherwise. So nothing has to be ordered against Wathe's mixin, vanilla's own branch stays
 * dead for every item (no double slowdown), and any other item is untouched. Like vanilla, not while riding.
 *
 * <p>Sprinting, as for an item use: a sprint that runs when the use begins is stopped here (vanilla 1.21.1 keeps it
 * running; the Democracy Shield stops its own the same way), which the client reports to the server as usual, so no
 * sprint state is left on either side; and no sprint starts, by vanilla's own {@code canStartSprinting}, whose
 * {@code !isUsingItem()} Wathe leaves alone and which is made to count an inventory session as a use as well. Nothing
 * is sent and no attribute changes: the server only ever sees a player who walks slowly.</p>
 *
 * 医疗物品的使用减速（所有者 2026-12-02：使用医疗物品要像进食或拉弓一样减速）。原版在玩家自己的客户端上、于
 * {@code ClientPlayerEntity.tickMovement} 中让使用物品的玩家减速：{@code if (isUsingItem() && !hasVehicle())} 时把行走输入乘以
 * 0.2，并禁止双击疾跑。Wathe 对所有物品关闭了它（{@code wathe$disableItemSlowdown}：一个把该处 {@code isUsingItem()} 变为 false 的
 * {@code @ModifyExpressionValue}），这一点保持不变。本 mixin 不经过被 Wathe 强制的那个表达式：它在紧接 {@code Input.tick} 之后
 * （无人机驾驶的注入点，早于疾跑、跳跃与移动读取输入）自行把输入乘以 {@link MedicalUse#movementFactor}——手中正在使用计时物品或
 * 急救包、或背包会话已同步时为原版系数（{@link MedicalRules#USE_MOVEMENT_FACTOR}），否则为 1。因此无需相对 Wathe 的 mixin 排序，
 * 原版自己的分支对所有物品仍然不生效（不会双重减速），其他物品也不受影响。与原版一样，骑乘时不减速。
 *
 * <p>疾跑与物品使用一致：使用开始时正在进行的疾跑在这里被停止（原版 1.21.1 会让它继续；民主盾牌以同样方式停止自己的疾跑），客户端
 * 照常把它上报给服务端，因此两端都不会残留疾跑状态；并且不能开始疾跑——依靠原版自己的 {@code canStartSprinting}，其中的
 * {@code !isUsingItem()} Wathe 并未改动，这里让它把背包会话也算作一次使用。不发送任何数据，也不改任何属性：服务端看到的只是一名
 * 走得慢的玩家。</p>
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMedicalUseSlowdownMixin {
    @Inject(method = "tickMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/input/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void sparkdlc$slowDownDuringMedicalUse(CallbackInfo ci) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        Input input = self.input;
        if (input == null || self.hasVehicle()) {
            return;
        }
        float factor = MedicalUse.movementFactor(self);
        if (factor >= 1.0F) {
            return;
        }
        input.movementSideways *= factor;
        input.movementForward *= factor;
        if (self.isSprinting()) {
            self.setSprinting(false);
        }
    }

    @ModifyExpressionValue(method = "canStartSprinting()Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean sparkdlc$noSprintStartDuringMedicalUse(boolean original) {
        return original || MedicalUse.movementFactor((ClientPlayerEntity) (Object) this) < 1.0F;
    }
}
