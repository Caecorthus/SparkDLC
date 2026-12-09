package dev.caecorthus.sparkdlc.mapedit;

import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;

/** Editing cameras are independent of the positions a match assigns to its players. */
public final class MapEditEntryPoint {
    private MapEditEntryPoint() { }

    public static MapEditConfig.OrientedPos select(NbtCompound config,
            @Nullable MapEditConfig.OrientedPos remembered, MapEditConfig.OrientedPos fallback, int bottomY, int topY) {
        if (usable(remembered, bottomY, topY)) return remembered;
        var area = MapEditConfig.playArea(config);
        var spectator = MapEditConfig.spectatorSpawnPos(config);
        if (usable(spectator, bottomY, topY) && MapEditValidation.isConfigured(spectator)
                && (!MapEditValidation.hasVolume(area) || area.contains(spectator.pos()))) return spectator;
        if (MapEditValidation.hasVolume(area)) {
            var overview = new MapEditConfig.OrientedPos((area.minX + area.maxX) / 2,
                    Math.max(bottomY + 2, Math.min(topY - 2, area.maxY + 3)),
                    (area.minZ + area.maxZ) / 2, 0, 60);
            if (usable(overview, bottomY, topY)) return overview;
        }
        return fallback;
    }

    private static boolean usable(@Nullable MapEditConfig.OrientedPos pos, int bottomY, int topY) {
        return pos != null && Double.isFinite(pos.x()) && Double.isFinite(pos.y()) && Double.isFinite(pos.z())
                && Float.isFinite(pos.yaw()) && Float.isFinite(pos.pitch()) && Math.abs(pos.x()) < 30_000_000
                && Math.abs(pos.z()) < 30_000_000 && pos.y() >= bottomY && pos.y() < topY - 1;
    }
}
