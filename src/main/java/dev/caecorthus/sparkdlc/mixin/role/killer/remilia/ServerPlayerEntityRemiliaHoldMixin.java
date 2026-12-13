package dev.caecorthus.sparkdlc.mixin.role.killer.remilia;

import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Holds the view of a player Remilia's kill marked, until they answer the servant question (owner 2026-12-12, "类似
 * 假死"): written like {@code ServerPlayerEntityLoneWalkerWatcherMixin}. Vanilla changes a spectator's camera in
 * several places (the sneak key in {@code tick}, a dead or removed target, {@code teleport}, {@code attack} on another
 * entity, {@code changeGameMode}); all of them end in {@code setCameraEntity}, so the requested entity is replaced
 * here: their corpse while it lies where it fell, otherwise themselves. Everyone else's argument is passed through
 * unchanged ({@link RemiliaConversionService#heldCamera}).
 * 把被蕾米莉亚的击杀标记的玩家的视角固定住，直到其答复是否成为仆从（所有者 2026-12-12，“类似假死”）：写法同
 * {@code ServerPlayerEntityLoneWalkerWatcherMixin}。原版在多处更换旁观者的镜头（{@code tick} 中的潜行键、目标死亡或被移除、
 * {@code teleport}、对别的实体 {@code attack}、{@code changeGameMode}）；它们最终都走 {@code setCameraEntity}，因此在这里替换
 * 所请求的实体：尸体仍躺在倒下之处时为尸体，否则为其自身。其他所有人的参数原样通过（{@link RemiliaConversionService#heldCamera}）。
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityRemiliaHoldMixin {
    @ModifyVariable(method = "setCameraEntity", at = @At("HEAD"), argsOnly = true)
    private @Nullable Entity sparkdlc$holdRemiliaMarkedCamera(@Nullable Entity requested) {
        return RemiliaConversionService.heldCamera((ServerPlayerEntity) (Object) this, requested);
    }
}
