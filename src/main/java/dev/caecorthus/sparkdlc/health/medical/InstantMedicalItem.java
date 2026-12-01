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
 * when its own {@link MedicalRules#check} agrees, so a refused click neither swings nor desyncs.
 *
 * 点击即生效的医疗物品（创口贴、绷带、止血带、止血剂、夹板）：右键立即在服务端治疗 {@link MedicalRules#pickTarget} 选出的部位
 * （{@link MedicalTreatments#apply} 负责扣除次数并说明结果）。客户端不改动物品堆（由服务端同步槽位），只有在它自己的
 * {@link MedicalRules#check} 同意时才挥手，因此被拒绝的点击既不挥手也不会不同步。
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
        if (!MedicalTreatments.apply(player, stack, medicalKind(), null).ok()) {
            return TypedActionResult.fail(stack);
        }
        // The last use removes the item instead of leaving an empty stack in the hand. / 最后一次使用直接移除物品。
        return TypedActionResult.success(stack.isEmpty() ? ItemStack.EMPTY : stack);
    }
}
