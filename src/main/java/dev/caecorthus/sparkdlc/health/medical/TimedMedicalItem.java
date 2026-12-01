package dev.caecorthus.sparkdlc.health.medical;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

/**
 * A medical item with a use time (the sedatives, the stimulant, the experimental hemostatic, the regenerative
 * injector, R-03 and the surgery kits): hold right-click for {@link MedicalKind#useTicks()}. A use that would be
 * refused fails up front and says why; vanilla calls {@link #finishUsing} only when the full hold elapsed, where the
 * server checks again and applies ({@link MedicalTreatments#apply}, target chosen then). Letting go early
 * ({@link #onStoppedUsing}) spends nothing and says "interrupted". No hit interrupts the hold (owner); switching the
 * item or a stun's {@code clearActiveItem} ends it silently.
 *
 * 有使用时间的医疗物品（两种镇静药、耐力增强剂、试验性止血剂、再生强效剂、R-03 与两种手术包）：按住右键
 * {@link MedicalKind#useTicks()}。会被拒绝的使用一开始就失败并说明原因；只有按满时间原版才调用 {@link #finishUsing}，服务端在那里
 * 再次判定并生效（{@link MedicalTreatments#apply}，届时才选目标）。提前松开（{@link #onStoppedUsing}）不消耗任何东西，并提示
 * “治疗被打断”。受击不会打断按住（所有者）；切换物品或眩晕的 {@code clearActiveItem} 会静默结束它。
 */
public final class TimedMedicalItem extends AbstractMedicalItem {

    public TimedMedicalItem(MedicalKind kind) {
        super(requireTimed(kind));
    }

    private static MedicalKind requireTimed(MedicalKind kind) {
        if (kind.instant() || kind.continuous()) {
            throw new IllegalArgumentException("not a timed kind: " + kind);
        }
        return kind;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!readiness(user, stack).ok()) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /**
     * NONE: no eating or drinking sound and particles for everyone nearby, and no shield pose.
     * NONE：不向附近所有人播放进食或饮用的声音与粒子，也没有举盾姿势。
     */
    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return medicalKind().useTicks();
    }

    /**
     * Reached only when the full hold elapsed; vanilla puts the returned stack back in the hand. The client returns
     * the stack untouched (the server syncs the slot).
     * 只有按满时间才会到达这里；原版会把返回的物品堆放回手中。客户端原样返回（由服务端同步槽位）。
     */
    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (!(user instanceof ServerPlayerEntity player)) {
            return stack;
        }
        MedicalTreatments.apply(player, stack, medicalKind(), null);
        return stack.isEmpty() ? ItemStack.EMPTY : stack;
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (user instanceof ServerPlayerEntity player) {
            MedicalTreatments.sendInterrupted(player);
        }
    }
}
