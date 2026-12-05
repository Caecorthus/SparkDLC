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
 * item or a stun's {@code clearActiveItem} ends it silently. The hold shows as a bow being drawn
 * ({@link #getUseAction}) and slows its user like one ({@link MedicalUse#movementFactor}); the hold of a surgery kit
 * is also released for its user the moment they move ({@link MedicalUse#interruptSurgery}, owner 2026-12-02).
 *
 * 有使用时间的医疗物品（两种镇静药、耐力增强剂、试验性止血剂、再生强效剂、R-03 与两种手术包）：按住右键
 * {@link MedicalKind#useTicks()}。会被拒绝的使用一开始就失败并说明原因；只有按满时间原版才调用 {@link #finishUsing}，服务端在那里
 * 再次判定并生效（{@link MedicalTreatments#apply}，届时才选目标）。提前松开（{@link #onStoppedUsing}）不消耗任何东西，并提示
 * “治疗被打断”。受击不会打断按住（所有者）；切换物品或眩晕的 {@code clearActiveItem} 会静默结束它。按住期间显示为拉弓
 * （{@link #getUseAction}），并像拉弓一样让使用者减速（{@link MedicalUse#movementFactor}）；按住手术包时，使用者一动就等同于
 * 替他松开（{@link MedicalUse#interruptSurgery}，所有者 2026-12-02）。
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
        beginHandUse(user);
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /**
     * BOW (owner 2026-12-01: a treatment in progress must be as visible as a bow being drawn): for the whole hold
     * the user's first-person hand raises the item and draws it like a bow, and everyone else sees both arms in the
     * bow-drawing pose. Both read the item use itself (vanilla's first-person renderer and {@code getArmPose} ask
     * the use action and the use time left, never the bow item), so they end with the hold. Nothing else follows the
     * action: no sound and no particles (those belong to EAT and DRINK) and no zoom (vanilla's FOV asks for the bow
     * item itself). The slowdown of an item use does not follow the action either: Wathe removes it for every item,
     * and the medical feature puts it back for its own uses ({@link MedicalUse#movementFactor}).
     * BOW（所有者 2026-12-01：进行中的治疗要像拉弓一样明显）：整个按住期间，使用者第一人称的手会举起物品并像拉弓一样拉开，其他人
     * 则看到双臂呈拉弓姿势。两者读取的都是物品使用本身（原版第一人称渲染与 {@code getArmPose} 询问的是使用动作与剩余使用时间，
     * 而不是弓这个物品），因此随按住一同结束。这个动作不带来别的东西：没有声音与粒子（那属于 EAT 与 DRINK），没有视野缩放（原版
     * 视野只认弓这个物品）。物品使用的减速同样不随动作而来：Wathe 移除了所有物品的使用减速，医疗功能再为自己的使用把它加回来
     * （{@link MedicalUse#movementFactor}）。
     */
    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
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
