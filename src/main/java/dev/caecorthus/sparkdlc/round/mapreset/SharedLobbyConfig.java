package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Explicit public-lobby configuration, independent of every match template and Wathe's default train geometry. */
public final class SharedLobbyConfig {
    public static final String FILE = "sparkdlc/lobby.nbt";

    private SharedLobbyConfig() { }

    public static void load(MinecraftServer server) {
        var world = server.getOverworld();
        var component = MapVariablesWorldComponent.KEY.get(world);
        var spawn = world.getSpawnPos();
        component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
        component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(
                new Vec3d(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5), world.getSpawnAngle(), 0));
        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        if (!Files.isRegularFile(path)) return;
        try {
            NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.of(64 * 1024));
            if (root == null || root.getInt("Version") != 1) throw new IOException("Unsupported lobby configuration version");
            NbtCompound variables = root.getCompound("MapVariables");
            Box area = MapEditConfig.readLobbyReadyArea(variables);
            if (!MapEditValidation.isValidLobbyReadyArea(area)) throw new IOException("Invalid lobby ready area");
            component.setReadyArea(area);
            NbtCompound config = new NbtCompound();
            config.put("MapVariables", variables);
            var point = MapEditConfig.spawnPos(config);
            if (point != null && Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z())
                    && Float.isFinite(point.yaw()) && Float.isFinite(point.pitch())) {
                component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(point.pos(), point.yaw(), point.pitch()));
            }
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.error("Could not read shared lobby configuration {}; automatic starts remain disabled", path, error);
        }
    }

    /** Publish the explicit configuration first; callers apply and sync the world component after success. */
    public static void save(MinecraftServer server, Box readyArea) throws IOException {
        if (!MapEditValidation.isValidLobbyReadyArea(readyArea)) throw new IOException("Invalid lobby ready area");
        NbtCompound root = new NbtCompound();
        root.putInt("Version", 1);
        NbtCompound variables = new NbtCompound();
        var component = MapVariablesWorldComponent.KEY.get(server.getOverworld());
        component.writeToNbt(variables, server.getRegistryManager());
        NbtCompound minimal = new NbtCompound();
        for (String key : variables.getKeys()) {
            if (key.startsWith("spawnPos")) minimal.put(key, variables.get(key).copy());
        }
        MapEditConfig.writeLobbyReadyArea(minimal, readyArea);
        root.put("MapVariables", minimal);
        Path target = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "lobby-", ".tmp");
        try {
            NbtIo.writeCompressed(root, temporary);
            try (var channel = java.nio.channels.FileChannel.open(temporary, java.nio.file.StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
