package dev.caecorthus.sparkdlc.mixin.compat.globe;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.SlimeModStorageCompat;
import dev.caecorthus.sparkdlc.compat.globe.SlimeGlobeCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Pinpoint re-routing of exactly one Moonlight saved-data type: Supplementaries'
 * {@code supplementaries_globe_data}.
 *
 * <p>Moonlight's {@code SINGLE_OVERWORLD} scope hard-resolves {@code server.getOverworld()} for every
 * world that asks. The globe seed/pixels are per-map presentation state (a map maker themes the globes
 * of their own map), so a runtime instance reading or reseeding its globes through the overworld
 * manager would see and mutate the source world's file on real disk. When the asking world is a Slime
 * runtime instance, the scope result is replaced by that world itself; its own saved-data manager is
 * bound to instance memory, and the frozen publication bytes seed the first read.
 *
 * <p>This deliberately does <b>not</b> generalize over {@code WorldSavedDataType}: the name check is
 * a literal string comparison, and every other type — including types whose data is genuinely global
 * player or server state — keeps the native overworld scope untouched, inside or outside a round.
 * 仅对 Moonlight saved-data 类型中的 supplementaries_globe_data 做逐点改路由。SINGLE_OVERWORLD 作用域无条件解析
 * overworld；地球仪种子/像素属逐地图表现状态，runtime 实例必须读写自身实例内存。此处仅当请求世界是 runtime 实例
 * 时把作用域结果替换为该世界本身；不做任何泛化——字面名比对之外的类型（含真正的全服玩家/服务器状态）保持原生作用域。
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.moonlight.api.misc.WorldSavedDataType", remap = false)
public abstract class MoonlightGlobeSavedDataMixin {
    static {
        SlimeModStorageCompat.install();
    }

    @Shadow(remap = false)
    private String name;

    @ModifyExpressionValue(
            method = {
                    "getData(Lnet/minecraft/class_1937;)Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;",
                    "setData(Lnet/minecraft/class_1937;Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;)V"
            },
            at = @At(value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedDataType$Scope;getTargetLevel(Lnet/minecraft/class_3218;)Lnet/minecraft/class_3218;")
    )
    private ServerWorld sparkdlc$pinpointGlobeToInstance(ServerWorld original, World world) {
        if (!SlimeGlobeCompat.GLOBE_TYPE_NAME.equals(name)) return original;
        if (!(world instanceof ServerWorld serverWorld) || !SlimeRuntimeAccess.isInstance(serverWorld)) return original;
        return serverWorld;
    }
}
