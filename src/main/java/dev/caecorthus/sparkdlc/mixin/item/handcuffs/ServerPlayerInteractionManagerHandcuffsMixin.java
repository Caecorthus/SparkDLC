package dev.caecorthus.sparkdlc.mixin.item.handcuffs;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * A cuffed player breaks no block (Handcuffs, owner 2026-12-16). The hands lock refuses only the start of a break
 * ({@code AttackBlockCallback}); a break begun before the cuffs went on can still be finished by a late
 * {@code STOP_DESTROY_BLOCK} or by the server's own catch-up in {@code update}, and both end in {@code tryBreakBlock}.
 * The wrap holds the whole method, so it runs before the crowbar's HEAD hook
 * ({@code mixin.item.crowbar.ServerPlayerInteractionManagerCrowbarWindowMixin}) and no window breaks; vanilla then
 * sends the true block back. Last Escape wraps the same method ({@code mixin.trait.LastEscapeMiningMixin}); either
 * refusal keeps the block.
 * 被铐的玩家破坏不了任何方块（手铐，所有者 2026-12-16）。双手锁只拒绝破坏的开始（{@code AttackBlockCallback}）；戴上手铐之前开始的
 * 破坏仍可能被迟到的 {@code STOP_DESTROY_BLOCK} 或服务端在 {@code update} 中的补完完成，两者都止于 {@code tryBreakBlock}。本包装包住
 * 整个方法，因此先于撬棍的 HEAD 钩子（{@code mixin.item.crowbar.ServerPlayerInteractionManagerCrowbarWindowMixin}）运行，窗户不会破碎；
 * 随后原版把真实方块发回。绝境逃脱包装同一方法（{@code mixin.trait.LastEscapeMiningMixin}）；任何一方拒绝，方块都保留。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerHandcuffsMixin {
    @Shadow
    @Final
    protected ServerPlayerEntity player;

    @WrapMethod(method = "tryBreakBlock")
    private boolean sparkdlc$refuseCuffedBreak(BlockPos pos, Operation<Boolean> original) {
        return !Handcuffs.isCuffed(player) && original.call(pos);
    }
}
