package dev.caecorthus.sparkdlc.role.civilian.perfumer;

import dev.caecorthus.sparkdlc.component.PerfumerPlayerComponent;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Marks another living player in the user's own private state. The user's role is never read (owner 2026-11-30:
 * whoever holds the essence can use it); the mark, its promotion on the target's kill and both outlines follow the
 * player who applied it ({@link PerfumerRuntime}, {@link PerfumerFeatureService}).
 * 将另一名存活玩家写入使用者自己的私有标记状态。从不读取使用者的身份（owner 2026-11-30：谁持有香精谁就能用）；标记、目标击杀后的
 * 晋升以及两种轮廓都跟随施加标记的玩家（{@link PerfumerRuntime}、{@link PerfumerFeatureService}）。
 */
public final class PerfumeEssenceItem extends Item {
    public PerfumeEssenceItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerEntity target)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity serverUser)
                || !(target instanceof ServerPlayerEntity serverTarget)) {
            return ActionResult.PASS;
        }

        boolean allowed = PerfumerRules.canApplyPerfumeEssence(
                PerfumerRuntime.isActivePlayer(serverUser),
                PerfumerRuntime.isActivePlayer(serverTarget),
                serverUser.getUuid().equals(serverTarget.getUuid())
        );
        if (!allowed || !PerfumerPlayerComponent.KEY.get(serverUser).mark(serverTarget.getUuid())) {
            return ActionResult.FAIL;
        }

        stack.decrementUnlessCreative(1, serverUser);
        serverUser.sendMessage(
                Text.translatable("message.sparkdlc.perfumer.marked", serverTarget.getDisplayName()),
                true
        );
        AchievementRecords.perfumeMark(serverUser, serverTarget);
        return ActionResult.SUCCESS;
    }
}
