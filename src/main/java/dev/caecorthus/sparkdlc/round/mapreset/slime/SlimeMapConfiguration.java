package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfigurationManager;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.dimension.DimensionOptions;

/** Immutable map-specific configuration bound to the same published snapshot as terrain and map coordinates. */
public final class SlimeMapConfiguration {
    private SlimeMapConfiguration() { }

    public static NbtCompound capture(ServerWorld source) {
        var manager = MapEnhancementsConfigurationManager.getInstance();
        MapEnhancementsConfiguration config = manager.getConfiguration(source.getRegistryKey().getValue());
        if (config == null) config = manager.getConfiguration();
        if (config == null) config = empty();
        return (NbtCompound) MapEnhancementsConfiguration.CODEC
                .encodeStart(source.getRegistryManager().getOps(NbtOps.INSTANCE), config).getOrThrow();
    }

    public static MapEnhancementsConfiguration read(ServerWorld source, NbtCompound metadata) {
            if (!metadata.contains("MapConfiguration")) return empty();
            return MapEnhancementsConfiguration.CODEC
                    .parse(source.getRegistryManager().getOps(NbtOps.INSTANCE), metadata.get("MapConfiguration")).getOrThrow();
        }


    public static NbtCompound dimensionOptions(ServerWorld source) {
        var options = new DimensionOptions(source.getDimensionEntry(), source.getChunkManager().getChunkGenerator());
        return (NbtCompound) DimensionOptions.CODEC.encodeStart(source.getRegistryManager().getOps(NbtOps.INSTANCE), options).getOrThrow();
    }


    private static MapEnhancementsConfiguration empty() {
        return new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }
}
