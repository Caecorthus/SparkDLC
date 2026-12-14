package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Exception-safe attribution around the actual player action, including nested block writes. An accepted use also
 * counts as an edit when it wrote no block (an entity placed, a bucket emptied into a cauldron). A player who is not
 * inside an editing copy takes the plain path: one volatile read, no scope allocated.
 * 围绕玩家实际操作的异常安全归属，包含嵌套的方块写入。被接受的使用即使没有写方块（放下实体、往炼药锅倒水）也计为编辑。
 * 不在编辑副本内的玩家走普通路径：一次 volatile 读取，不分配作用域。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerMapEditLedgerMixin {
    @Shadow @Final protected ServerPlayerEntity player;

    @WrapMethod(method = "tryBreakBlock")
    private boolean sparkdlc$mapEditBreak(BlockPos pos, Operation<Boolean> original) {
        if (SlimeMapEdits.resetFrozen(player.getWorld())) return false;
        if (!SlimeMapEdits.isEditingCopy(player.getWorld())) return original.call(pos);
        try (var scope = MapEditChangeLedger.begin(player)) { return original.call(pos); }
    }

    @WrapMethod(method = "interactBlock")
    private ActionResult sparkdlc$mapEditPlace(ServerPlayerEntity actor, World world, ItemStack stack,
                                               Hand hand, BlockHitResult hit, Operation<ActionResult> original) {
        if (SlimeMapEdits.resetFrozen(actor.getWorld())) return ActionResult.FAIL;
        if (!SlimeMapEdits.isEditingCopy(actor.getWorld())) return original.call(actor, world, stack, hand, hit);
        ActionResult result;
        try (var scope = MapEditChangeLedger.begin(actor)) {
            result = original.call(actor, world, stack, hand, hit);
        }
        // Opening a container only looks; what changes inside it counts through the slot clicks.
        // 打开容器只是查看；容器里的改动经由格子点击计入。
        if (result.isAccepted() && actor.currentScreenHandler == actor.playerScreenHandler) SlimeMapEdits.markPlayerEdit(actor);
        return result;
    }

    @WrapMethod(method = "interactItem")
    private ActionResult sparkdlc$mapEditItem(ServerPlayerEntity actor, World world, ItemStack stack,
                                              Hand hand, Operation<ActionResult> original) {
        if (SlimeMapEdits.resetFrozen(actor.getWorld())) return ActionResult.FAIL;
        if (!SlimeMapEdits.isEditingCopy(actor.getWorld())) return original.call(actor, world, stack, hand);
        ActionResult result;
        try (var scope = MapEditChangeLedger.begin(actor)) { result = original.call(actor, world, stack, hand); }
        if (result.isAccepted()) SlimeMapEdits.markPlayerEdit(actor);
        return result;
    }
}
