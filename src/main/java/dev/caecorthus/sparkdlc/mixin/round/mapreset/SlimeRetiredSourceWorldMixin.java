package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.dimension.DimensionOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps retired and already-templated source dimensions out of the startup world creation:
 * vanilla iterates the dimension registry's entry set in {@code createWorlds}, and the redirect
 * removes exactly the entries {@link SourceMapRetirement#skipSourceWorldCreation} refuses —
 * never the overworld, never anything template-less. The dimension type definitions themselves
 * stay registered; only the legacy world objects are no longer materialized, because matches and
 * editors boot their template copies on demand.
 */
@Mixin(MinecraftServer.class)
public abstract class SlimeRetiredSourceWorldMixin {
    @Redirect(method = "createWorlds", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/registry/Registry;getEntrySet()Ljava/util/Set;"), require = 1)
    private Set<Map.Entry<RegistryKey<DimensionOptions>, DimensionOptions>> sparkdlc$skipRetiredSourceWorlds(
            net.minecraft.registry.Registry<DimensionOptions> registry) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        Set<Map.Entry<RegistryKey<DimensionOptions>, DimensionOptions>> filtered = new LinkedHashSet<>();
        for (Map.Entry<RegistryKey<DimensionOptions>, DimensionOptions> entry : registry.getEntrySet()) {
            if (!SourceMapRetirement.skipSourceWorldCreation(server, entry.getKey().getValue())) {
                filtered.add(entry);
            }
        }
        return filtered;
    }
}
