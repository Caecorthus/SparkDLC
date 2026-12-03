package dev.caecorthus.sparkdlc.health.medical;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * A medical item that acts on a click (Band-Aid, bandage, tourniquet, hemostatic, splint): a right-click treats the
 * part {@link MedicalRules#pickTarget} chooses, at once, on the server ({@link MedicalTreatments#apply}, which spends
 * the uses and says the result). The client changes nothing on the stack (the server syncs the slot) and swings only
 * when its own {@link MedicalRules#check} agrees, so a refused click neither swings nor desyncs. While the use key is
 * held, vanilla's client asks again every 4 ticks; the server first answers such a repeat with
 * {@link AbstractMedicalItem#readiness} ({@link MedicalTreatments#checkHandUse}), which keeps quiet about a refused
 * repeat right after an outcome, so "used on X" stays readable instead of being overwritten by "nothing to treat".
 *
 * 点击即生效的医疗物品（创口贴、绷带、止血带、止血剂、夹板）：右键立即在服务端治疗 {@link MedicalRules#pickTarget} 选出的部位
 * （{@link MedicalTreatments#apply} 负责扣除次数并说明结果）。客户端不改动物品堆（由服务端同步槽位），只有在它自己的
 * {@link MedicalRules#check} 同意时才挥手，因此被拒绝的点击既不挥手也不会不同步。按住使用键时原版客户端每 4 刻再次请求；服务端先以
 * {@link AbstractMedicalItem#readiness}（{@link MedicalTreatments#checkHandUse}）回答这种重复，它对紧接在结果之后被拒绝的重复保持
 * 沉默，因此“已对某部位使用”保持可读，不会被“无可治疗”覆盖。
 */
public final class InstantMedicalItem extends AbstractMedicalItem {

    public InstantMedicalItem(MedicalKind kind) {
        super(requireInstant(kind));
    }

    private static MedicalKind requireInstant(MedicalKind kind) {
        if (!kind.instant()) {
            throw new IllegalArgumentException("not an instant kind: " + kind);
        }
        return kind;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(user instanceof ServerPlayerEntity player)) {
            return readiness(user, stack).ok() ? TypedActionResult.success(stack) : TypedActionResult.fail(stack);
        }
        // The held key's repeat: a refusal right after an outcome is not said (MedicalTreatments#checkHandUse).
        // 按住使用键的重复：紧接在结果之后的拒绝不予说明（MedicalTreatments#checkHandUse）。
        if (!readiness(player, stack).ok()) {
            return TypedActionResult.fail(stack);
        }
        beginHandUse(player);
        if (!MedicalTreatments.apply(player, stack, medicalKind(), null).ok()) {
            return TypedActionResult.fail(stack);
        }
        // The last use removes the item instead of leaving an empty stack in the hand. / 最后一次使用直接移除物品。
        return TypedActionResult.success(stack.isEmpty() ? ItemStack.EMPTY : stack);
    }
}
