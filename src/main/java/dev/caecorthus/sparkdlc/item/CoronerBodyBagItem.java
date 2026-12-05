package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanMercyService;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * 验尸官采尸袋。
 *
 * <p>交互行为与 Wathe 裹尸袋保持一致：对准玩家尸体右键即可收走尸体。
 * 区别是这里没有任何使用冷却，并且服务端会给验尸官解锁该尸体原主的变形能力。</p>
 *
 * <p>Owner 2026-11-30: use never reads the role. Whoever holds the bag bags the corpse (the bag is consumed and the
 * corpse removed, same checks); only a real Coroner also gets the disguise unlock and the proximity coins.
 * 所有者 2026-11-30：使用从不读取职业。谁持有采尸袋谁就能收走尸体（消耗袋子、移除尸体，其余检查不变）；
 * 只有真正的验尸官才会同时解锁伪装并获得靠近金币。</p>
 *
 * <p>A fake corpse (its owner still alive in Wathe) is refused: the bag is kept and the corpse stays.
 * 假尸体（主人在 Wathe 中仍存活）会被拒绝：袋子不消耗，尸体留在原地。</p>
 */
public final class CoronerBodyBagItem extends Item {
    public CoronerBodyBagItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerBodyEntity body)) {
            return ActionResult.PASS;
        }

        if (user.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity serverPlayer)
                || !(serverPlayer.getWorld() instanceof ServerWorld serverWorld)
                || !CoronerService.collectBodyWithBag(serverPlayer, body)) {
            return ActionResult.PASS;
        }

        // Collecting a ferried body destroys it: the Charon is paid the second share and the bagger is marked (owner
        // spec), exactly as Wathe's own body bag does through its Ferryman seam.
        // 收走已摆渡的遗体等于毁掉它：卡戎拿到第二份报酬、收尸者被挂上「瞥视」（所有者设定），与 Wathe 原生裹尸袋经其
        // 摆渡人接缝所作的一致。
        FerrymanMercyService.onBodyDestroyed(body, serverPlayer);
        CoronerService.playBodyBagSound(serverWorld, body);
        body.discard();
        if (!serverPlayer.isCreative()) {
            stack.decrement(1);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            TooltipContext context,
            List<Text> tooltip,
            TooltipType type
    ) {
        tooltip.add(Text.translatable("item.sparkdlc.coroner_body_bag.tooltip")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
    }
}
