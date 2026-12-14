package dev.caecorthus.sparkdlc.client.mixin.role.neutral.pathogen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenMomentService;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client only, owner 2026-12-14 (「病原时刻病原的追踪改为追踪没有商店买的病毒的人」): in the Pathogen Moment the Pathogen's
 * compass (the action-bar arrow and distance) points at the nearest player who does not carry the shop Virus yet,
 * instead of the nearest uninfected one. NoellesRoles searches its target in the end-client-tick lambda
 * {@code lambda$onInitializeClient$13(MinecraftClient)} of the pinned 1.7.6-h1.5.6-spark jar and skips a player on its
 * one {@code InfectedPlayerComponent.isInfected()} read; that answer goes through
 * {@code PathogenMomentService.compassSkips}, which keeps it outside the moment. Everything else of the search (who is
 * listed, the arrow, the distance) stays NoellesRoles' own. Selected by name only because the descriptor holds a
 * Minecraft class that is intermediary in production but Yarn-named in Loom dev runs; {@code require = 1} fails
 * loading on a renumbered lambda instead of silently losing the compass.
 * 仅客户端，所有者 2026-12-14（「病原时刻病原的追踪改为追踪没有商店买的病毒的人」）：病原时刻中病原体的指针（动作栏的箭头与距离）
 * 指向最近的尚未携带商店病毒的玩家，而不是最近的未感染者。NoellesRoles 在固定的 1.7.6-h1.5.6-spark jar 的客户端刻末 lambda
 * {@code lambda$onInitializeClient$13(MinecraftClient)} 中搜索目标，并凭唯一一次 {@code InfectedPlayerComponent.isInfected()}
 * 读取跳过玩家；这个回答经过 {@code PathogenMomentService.compassSkips}，时刻之外保持原样。搜索的其余部分（列出谁、箭头、距离）
 * 仍是 NoellesRoles 自己的。只按名称选择，因为描述符含 Minecraft 类，生产环境为 intermediary 名而 Loom 开发环境为 Yarn 名；
 * lambda 重新编号时 {@code require = 1} 让加载失败，而不是静默丢失指针。
 */
@Mixin(targets = "org.agmas.noellesroles.client.NoellesrolesClient", remap = false)
public abstract class NoellesPathogenMomentCompassMixin {
    @WrapOperation(
            method = "lambda$onInitializeClient$13",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/pathogen/InfectedPlayerComponent;isInfected()Z",
                    remap = false
            ),
            require = 1,
            allow = 1,
            remap = false
    )
    private static boolean sparkdlc$momentCompassSeeksTheUncarrying(InfectedPlayerComponent infected,
                                                                    Operation<Boolean> original) {
        return PathogenMomentService.compassSkips(infected, original.call(infected));
    }
}
