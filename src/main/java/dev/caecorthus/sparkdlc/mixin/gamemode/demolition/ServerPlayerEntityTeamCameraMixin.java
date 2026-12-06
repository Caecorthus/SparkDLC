package dev.caecorthus.sparkdlc.mixin.gamemode.demolition;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Who died in a demolition round watches it through a living teammate and cannot fly off (owner 2026-12-06). Vanilla
 * {@code ServerPlayerEntity.tick} releases a camera that sits on another entity as soon as {@code shouldDismount()}
 * says so, which for a player is the sneak key; while {@link DemolitionService#holdsCamera} that question is answered
 * "no" here, and the mode uses the key to go to the next teammate instead. Only this call site: riding and every
 * other asker of {@code shouldDismount} are untouched, and so is every player the mode does not hold. Vanilla target,
 * default remap.
 * 在爆破对局中死亡的人通过一名存活的队友观战，不能自行飞走（所有者 2026-12-06）。原版 {@code ServerPlayerEntity.tick} 在
 * {@code shouldDismount()} 为真时（对玩家即按下潜行键）立刻松开位于其他实体上的视角；{@link DemolitionService#holdsCamera}
 * 期间这里对该询问回答“否”，模式改用该键切换到下一名队友。只作用于这一处调用：骑乘以及 {@code shouldDismount} 的其他询问方都
 * 不受影响，未被本模式固定的玩家同样不受影响。原版目标，默认重映射。
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityTeamCameraMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerPlayerEntity;shouldDismount()Z"))
    private boolean sparkdlc$keepTeamCamera(ServerPlayerEntity player, Operation<Boolean> original) {
        return !DemolitionService.holdsCamera(player) && original.call(player);
    }
}
