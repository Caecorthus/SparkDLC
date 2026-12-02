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
 * A medkit (AFAK, professional medkit): held right-click runs a treatment that makes one step every
 * {@link MedicalRules#MEDKIT_STEP_TICKS} ticks from the start of the hold ({@link MedicalTreatments#medkitTick},
 * which applies and pays for it) until nothing is left to treat, the uses run out, or the hold ends. A use with
 * nothing to treat fails up front and says why. The hold has no end of its own ({@link #MAX_USE_TICKS}); when a step
 * says the treatment is over the server ends the hold with {@code clearActiveItem} (no "interrupted"), which the
 * user's client follows through the synced living flags. Letting go early says "interrupted"; what was spent stays
 * spent.
 *
 * 急救包（AFAK、专业急救包）：按住右键进行治疗，从开始按住起每 {@link MedicalRules#MEDKIT_STEP_TICKS} 刻做一步
 * （{@link MedicalTreatments#medkitTick} 负责执行并付费），直到无可治疗、次数用尽或停止按住。无可治疗的使用一开始就失败并说明
 * 原因。按住本身没有终点（{@link #MAX_USE_TICKS}）；当某一步表示治疗结束时，服务端用 {@code clearActiveItem} 结束按住（不提示
 * “治疗被打断”），使用者的客户端随同步的生物标志位跟随结束。提前松开会提示“治疗被打断”；已经扣除的不退还。
 */
public final class MedkitItem extends AbstractMedicalItem {
    /** The hold of a medkit: an hour, i.e. no end of its own. / 急救包的按住时长：一小时，即自身没有终点。 */
    public static final int MAX_USE_TICKS = 72_000;

    public MedkitItem(MedicalKind kind) {
        super(requireMedkit(kind));
    }

    private static MedicalKind requireMedkit(MedicalKind kind) {
        if (!kind.continuous()) {
            throw new IllegalArgumentException("not a medkit: " + kind);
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
     * BOW, as {@link TimedMedicalItem#getUseAction}: the hold shows as a bow being drawn, in first person and to
     * everyone else, for as long as the treatment runs. / BOW，同 {@link TimedMedicalItem#getUseAction}：治疗进行期间，按住在
     * 第一人称与其他人眼中都显示为拉弓。
     */
    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return MAX_USE_TICKS;
    }

    /**
     * Vanilla calls this every tick of the hold, first with the full use time left; a step is due every
     * {@link MedicalRules#MEDKIT_STEP_TICKS} ticks after that. Server only.
     * 原版在按住的每一刻调用它，第一次时剩余时间为完整的使用时间；此后每 {@link MedicalRules#MEDKIT_STEP_TICKS} 刻做一步。
     * 仅服务端。
     */
    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!(user instanceof ServerPlayerEntity player)) {
            return;
        }
        int held = MAX_USE_TICKS - remainingUseTicks;
        if (held <= 0 || held % MedicalRules.MEDKIT_STEP_TICKS != 0) {
            return;
        }
        if (MedicalTreatments.medkitTick(player, stack, medicalKind(), null)) {
            return;
        }
        Hand hand = player.getActiveHand();
        player.clearActiveItem();
        if (stack.isEmpty() && player.getStackInHand(hand) == stack) {
            // A used-up kit leaves the hand empty. / 用尽的急救包让手变空。
            player.setStackInHand(hand, ItemStack.EMPTY);
        }
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (user instanceof ServerPlayerEntity player) {
            MedicalTreatments.endTreatment(player);
            MedicalTreatments.sendInterrupted(player);
        }
    }
}
