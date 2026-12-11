package dev.caecorthus.sparkdlc.mixin.compat.globe;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.SlimeModStorageCompat;
import dev.caecorthus.sparkdlc.compat.globe.SlimeGlobeCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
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
 *
 * <p>Moonlight is a real optional mod: the injector has {@code require = 0}, and the type's name is read through
 * {@link SlimeGlobeCompat#isGlobeType} (Moonlight's public {@code getName()}) instead of a shadow of its private
 * field, so a release that renamed either cannot crash the game at class load. The adapter is then off and every
 * type keeps Moonlight's own scope.
 * Moonlight 是真实的可选模组：注入器为 {@code require = 0}，类型名通过 {@link SlimeGlobeCompat#isGlobeType}（Moonlight
 * 公开的 {@code getName()}）读取，而不是 shadow 其私有字段，因此改了其中任何一个名字的新版本都不会让游戏在类加载时崩溃。
 * 那时适配关闭，所有类型保持 Moonlight 自身的作用域。
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.moonlight.api.misc.WorldSavedDataType", remap = false)
public abstract class MoonlightGlobeSavedDataMixin {
    static {
        SlimeModStorageCompat.install();
    }

    @ModifyExpressionValue(
            method = {
                    "getData(Lnet/minecraft/class_1937;)Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;",
                    "setData(Lnet/minecraft/class_1937;Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;)V"
            },
            at = @At(value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedDataType$Scope;getTargetLevel(Lnet/minecraft/class_3218;)Lnet/minecraft/class_3218;"),
            require = 0
    )
    private ServerWorld sparkdlc$pinpointGlobeToInstance(ServerWorld original, World world) {
        if (!SlimeGlobeCompat.isGlobeType(this)) return original;
        if (!(world instanceof ServerWorld serverWorld) || !SlimeRuntimeAccess.isInstance(serverWorld)) return original;
        return serverWorld;
    }
}
