package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.doctor4t.wathe.util.AdventureUsable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Mischief item ({@code sparkdlc:mischief_pencil}, 捣蛋鬼): right-click ANY block face (floor, wall or ceiling) to
 * stick a {@link NatsumeMischiefPencilEntity} there, its tip pointing straight out of the clicked face. Usable in
 * adventure mode ({@link AdventureUsable}), which is how rounds run. Sold only in 夏目安安's shop
 * ({@link NatsumeMischiefService}); whoever holds one may place it, and the pencil is then theirs.
 * 捣蛋鬼物品（{@code sparkdlc:mischief_pencil}）：右键任意方块表面（地面、墙面或天花板），在该处插上一支
 * {@link NatsumeMischiefPencilEntity}，笔尖从被点击的面笔直朝外。冒险模式下可用（{@link AdventureUsable}），对局内正是冒险模式。
 * 只在夏目安安的商店出售（{@link NatsumeMischiefService}）；持有者都可以放置，铅笔随即归其所有。
 */
public final class NatsumeMischiefPencilItem extends Item implements AdventureUsable {
    private static final int TOOLTIP_LINES = 3;

    public NatsumeMischiefPencilItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(16);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        World world = context.getWorld();
        if (player == null) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        NatsumeMischiefPencilEntity pencil = SparkDlcEntities.natsumeMischiefPencil().create(world);
        if (pencil == null) {
            return ActionResult.FAIL;
        }
        Direction side = context.getSide();
        Vec3d pos = NatsumeMischiefPencilEntity.placement(context.getHitPos(), side);
        pencil.setPosition(pos.x, pos.y, pos.z);
        pencil.setFacing(side);
        // Bound to the placer and to the match it is placed in (none outside a recorded match).
        // 绑定放置者与放置时所在的对局（在未记录的对局之外放置时无绑定）。
        pencil.setOwner(player.getUuid(), SeekerTargeting.currentMatchId(world));
        if (!world.spawnEntity(pencil)) {
            // Nothing was placed: keep the item. / 没有放出任何东西：保留物品。
            return ActionResult.FAIL;
        }
        if (world instanceof ServerWorld) {
            world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8F, 1.4F);
        }
        if (!player.isCreative()) {
            context.getStack().decrement(1);
        }
        return ActionResult.CONSUME;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.mischief_pencil.tooltip.line" + line)
                    .formatted(Formatting.GRAY));
        }
    }
}
