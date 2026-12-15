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

    /** Older SRE imports kept canJump only as source provenance. A native override wins. */
    static NbtCompound withLegacyJump(NbtCompound metadata) {
        NbtCompound config = metadata.getCompound("MapConfiguration");
        var settings = metadata.getCompound("SparkDLCImport").getCompound("sourceData").getCompound("settings");
        if (config.contains("jump") || !settings.contains("canJump", net.minecraft.nbt.NbtElement.NUMBER_TYPE)) return metadata;
        var result = metadata.copy();
        config = config.copy();
        var jump = new NbtCompound();
        jump.putBoolean("allowed", settings.getBoolean("canJump"));
        config.put("jump", jump);
        result.put("MapConfiguration", config);
        return result;
    }

    public static NbtCompound capture(ServerWorld source) {
        var manager = MapEnhancementsConfigurationManager.getInstance();
        MapEnhancementsConfiguration config = manager.getConfiguration(source.getRegistryKey().getValue());
        if (config == null) config = manager.getConfiguration();
        if (config == null) config = empty();
        return (NbtCompound) MapEnhancementsConfiguration.CODEC
                .encodeStart(source.getRegistryManager().getOps(NbtOps.INSTANCE), config).getOrThrow();
    }

    /**
     * Decodes the published configuration against the server's own registries. Template copies
     * are server-scoped, never source-world-scoped: no world object is required or consulted,
     * so a copy can be created while the logical source dimension does not exist at all.
     */
    public static MapEnhancementsConfiguration read(net.minecraft.registry.DynamicRegistryManager registries, NbtCompound metadata) {
            if (!metadata.contains("MapConfiguration")) return empty();
            return MapEnhancementsConfiguration.CODEC
                    .parse(registries.getOps(NbtOps.INSTANCE), metadata.get("MapConfiguration")).getOrThrow();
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
