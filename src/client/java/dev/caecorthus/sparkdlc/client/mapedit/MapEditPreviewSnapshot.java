package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** A small immutable rendering model, rebuilt on geometry changes rather than on render frames. */
public record MapEditPreviewSnapshot(List<Region> regions, List<Point> points) {
    public static final MapEditPreviewSnapshot EMPTY = new MapEditPreviewSnapshot(List.of(), List.of());
    public static final int[] ROOM_COLORS = {0x9DB891, 0xD9B375, 0xDB9B91, 0xA7C4CB, 0xC2ACD4, 0xD9C873};
    private static final String KEY = "screen.sparkdlc.mapedit.";

    public MapEditPreviewSnapshot {
        regions = List.copyOf(regions);
        points = List.copyOf(points);
    }

    public record Region(Box box, int color, MapEditPickTarget target) { }
    public record Point(Vec3d pos, float yaw, float pitch, Text label, int color, MapEditPickTarget target) { }

    public static MapEditPreviewSnapshot map(NbtCompound config) {
        List<Region> regions = new ArrayList<>();
        List<Point> points = new ArrayList<>();
        var play = MapEditConfig.playArea(config);
        if (MapEditValidation.hasVolume(play)) regions.add(new Region(play, 0x6DBEB5, MapEditPickTarget.playArea()));
        var rooms = MapEditConfig.rooms(config);
        // The match bootstrap uses room spawns first; the global spawn is only a roomless-map fallback.
        // 对局启动优先使用房间落点；全局出生点仅作为无房间地图的备用，不重复预览无效点。
        if (rooms.isEmpty()) add(points, MapEditConfig.spawnPos(config), "spawnPos", 0xD9C873, MapEditPickTarget.spawnPos());
        add(points, MapEditConfig.spectatorSpawnPos(config), "spectatorSpawnPos", 0xA7C4CB, MapEditPickTarget.spectatorSpawnPos());
        for (int i = 0; i < rooms.size(); i++) {
            var room = rooms.get(i);
            String name = room.name() == null || room.name().isBlank()
                    ? Text.translatable(KEY + "drawer.room", i + 1).getString() : room.name();
            for (int j = 0; j < room.spawnPoints().size(); j++) {
                var p = room.spawnPoints().get(j);
                if (!finite(p.x(), p.y(), p.z(), p.yaw(), p.pitch())) continue;
                points.add(new Point(p.pos(), p.yaw(), p.pitch(), Text.literal(name + " · " + (j + 1)),
                        ROOM_COLORS[i % ROOM_COLORS.length], new MapEditPickTarget.RoomSpawn(i, j)));
            }
        }
        return new MapEditPreviewSnapshot(regions, points);
    }

    public static MapEditPreviewSnapshot lobby(NbtCompound config) {
        Box box = MapEditConfig.readLobbyReadyArea(config);
        return MapEditValidation.hasVolume(box)
                ? new MapEditPreviewSnapshot(List.of(new Region(box, 0x9DB891, MapEditPickTarget.lobbyReadyArea())), List.of())
                : EMPTY;
    }

    private static void add(List<Point> points, MapEditConfig.OrientedPos p, String key, int color, MapEditPickTarget target) {
        if (MapEditValidation.isConfigured(p) && finite(p.x(), p.y(), p.z(), p.yaw(), p.pitch()))
            points.add(new Point(p.pos(), p.yaw(), p.pitch(), Text.translatable(KEY + "field." + key), color, target));
    }

    private static boolean finite(double x, double y, double z, float yaw, float pitch) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Float.isFinite(yaw) && Float.isFinite(pitch);
    }
}
