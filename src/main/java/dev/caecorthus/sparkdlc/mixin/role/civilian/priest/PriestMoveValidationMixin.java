package dev.caecorthus.sparkdlc.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Keeps vanilla's check of an applied move packet in step with the Priest's feet-relative block shapes
 * ({@code PriestBlockPassingMixin}). {@code isPlayerNotCollidingWithBlocks} asks which shapes the moved player's box
 * touches that the box before the move did not; it runs after the server moved the player, so the Priest's shapes
 * would be decided by the new feet height, while the client (and the server's own {@code move}) decided the very same
 * move by the old one. A rising move into a wall (a jump, a step onto a slab or a stair at speed) then finds that
 * wall solid and the server teleports the Priest back. For a mobile Priest the check is wrapped: for its length the
 * shapes are decided by the height the move started from ({@code box} is the bounding box before the move). Nobody
 * else's check changes. Vanilla target, remap = true.
 * 让原版对已应用移动包的校验与神父“相对脚底”的方块形状（{@code PriestBlockPassingMixin}）保持一致。
 * {@code isPlayerNotCollidingWithBlocks} 询问移动后的碰撞箱碰到了哪些移动前没有碰到的形状；它在服务端移动玩家之后执行，因此神父的
 * 形状会按新的脚底高度判定，而客户端（以及服务端自己的 {@code move}）对同一次移动是按旧高度判定的。上升着进入墙体的移动（跳跃、
 * 高速迈上台阶砖或楼梯）就会发现那面墙是实心的，服务端于是把神父传送回去。对可行动的神父，这次校验被包裹起来：校验期间形状按
 * 移动开始时的高度判定（{@code box} 即移动前的碰撞箱）。其他任何人的校验都不变。原版目标，remap = true。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class PriestMoveValidationMixin {
    @Shadow
    public ServerPlayerEntity player;

    @WrapMethod(method = "isPlayerNotCollidingWithBlocks")
    private boolean sparkdlc$validatePriestMoveAtStartHeight(WorldView world, Box box, double newX, double newY,
                                                             double newZ, Operation<Boolean> original) {
        if (!PriestMobility.isMobile(player)) {
            return original.call(world, box, newX, newY, newZ);
        }
        PriestMobility.beginMoveValidation(player, box.minY);
        try {
            return original.call(world, box, newX, newY, newZ);
        } finally {
            PriestMobility.endMoveValidation();
        }
    }
}
