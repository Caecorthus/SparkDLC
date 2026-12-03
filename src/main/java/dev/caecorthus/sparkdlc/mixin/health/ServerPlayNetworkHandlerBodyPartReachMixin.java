package dev.caecorthus.sparkdlc.mixin.health;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * With health mode on, the server's reach check on an attack or use aimed at a player measures to the player's whole
 * drawn body ({@link PlayerHitVolumes#envelope}) instead of its vanilla box, so a hit the client's crosshair found on a
 * part outside that box (an arm, a crawling or sleeping body) is not refused as out of reach. Other entities, and
 * every player with health mode off, keep the vanilla box.
 * 健康模式开启时，服务端对指向玩家的攻击或使用所做的距离检查改为量到该玩家整个绘制身体（{@link PlayerHitVolumes#envelope}），
 * 而非其原版碰撞箱，因此客户端准星在碰撞箱外的部位（手臂、爬行或睡觉的身体）上找到的命中不会因超出距离被拒绝。其他实体，
 * 以及健康模式关闭时的所有玩家，仍使用原版碰撞箱。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerBodyPartReachMixin {
    @WrapOperation(method = "onPlayerInteractEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getBoundingBox()Lnet/minecraft/util/math/Box;"))
    private Box sparkdlc$reachBodyParts(Entity entity, Operation<Box> original) {
        if (entity instanceof PlayerEntity player && PlayerHitVolumes.usesBodyParts(player.getWorld())) {
            return PlayerHitVolumes.envelope(player);
        }
        return original.call(entity);
    }
}
