package dev.caecorthus.sparkdlc.voice.hud;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** Voice threads only enqueue immutable facts; world reads and per-listener packets run on the server thread. */
public final class SpeakerActivityService {
    private static final int MAX_OBSERVATIONS = 8192;
    private static final long OBSERVATION_MS = 350;
    private static final Map<Key, Observation> OBSERVED = new ConcurrentHashMap<>();
    private static final Map<UUID, Sent> SENT = new HashMap<>();
    private static boolean registered;
    private static long nextWarningTick;

    private record Key(UUID receiver, UUID channel) { }
    private record Observation(UUID speaker, byte kind, float distance, Vec3d position, long heardAt) { }
    private record Sent(Identifier world, List<SpeakerActivityPayload.Entry> entries, long at) { }

    private SpeakerActivityService() { }

    public static void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(SpeakerActivityService::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            OBSERVED.clear();
            SENT.clear();
            nextWarningTick = 0;
        });
    }

    public static void observe(UUID receiver, UUID channel, UUID speaker, byte kind, float distance, Vec3d position, long now) {
        if (receiver == null || channel == null || speaker == null || receiver.equals(speaker)
                || kind < SpeakerActivityPayload.PROXIMITY || kind > SpeakerActivityPayload.GROUP
                || !Float.isFinite(distance) || distance < 0) return;
        Key key = new Key(receiver, channel);
        if (OBSERVED.size() >= MAX_OBSERVATIONS && !OBSERVED.containsKey(key)) return;
        OBSERVED.put(key, new Observation(speaker, kind, distance, position, now));
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % 2 != 0 || OBSERVED.isEmpty() && SENT.isEmpty()) return;
        try {
            flush(server);
        } catch (RuntimeException exception) {
            OBSERVED.clear();
            SENT.clear();
            if (server.getTicks() >= nextWarningTick) {
                nextWarningTick = server.getTicks() + 200L;
                SparkDLC.LOGGER.warn("Speaking-player HUD update failed; voice routing is unchanged", exception);
            }
        }
    }

    private static void flush(MinecraftServer server) {
        long now = System.nanoTime() / 1_000_000;
        Map<UUID, List<SpeakerActivityPayload.Entry>> perViewer = new HashMap<>();
        for (var item : OBSERVED.entrySet()) {
            Observation observation = item.getValue();
            if (now - observation.heardAt() > OBSERVATION_MS) {
                OBSERVED.remove(item.getKey(), observation);
                continue;
            }
            if (now < observation.heardAt()) continue;
            ServerPlayerEntity viewer = server.getPlayerManager().getPlayer(item.getKey().receiver());
            ServerPlayerEntity speaker = server.getPlayerManager().getPlayer(observation.speaker());
            if (viewer == null || speaker == null || viewer.getWorld() != speaker.getWorld()
                    || speaker.isInvisibleTo(viewer) || !ServerPlayNetworking.canSend(viewer, SpeakerActivityPayload.ID)) continue;
            if (!SpeakerHudRules.activePlayer(GameWorldComponent.KEY.get(viewer.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    GameFunctions.isPlayerPlayingAndAlive(viewer), viewer.isSpectator(), viewer.isCreative())) continue;
            if (observation.kind() != SpeakerActivityPayload.GROUP) {
                Vec3d source = observation.kind() == SpeakerActivityPayload.PROXIMITY ? speaker.getPos() : observation.position();
                if (source == null || !SpeakerHudRules.withinIdentificationRange(viewer.getPos().squaredDistanceTo(source), observation.distance())) continue;
            }
            UUID appearance = SpeakerAppearance.identityOf(speaker);
            if (appearance == null || appearance.equals(new UUID(0, 0))) continue;
            if (observation.kind() == SpeakerActivityPayload.PROXIMITY && !viewer.canSee(speaker)
                    && !TabletWorldComponent.KEY.get(viewer.getServerWorld()).isLinked(viewer.getUuid(), appearance)) continue;
            perViewer.computeIfAbsent(viewer.getUuid(), ignored -> new ArrayList<>()).add(new SpeakerActivityPayload.Entry(
                    item.getKey().channel(), speaker.getUuid(), appearance, observation.kind(), observation.distance()));
        }
        for (var item : perViewer.entrySet()) {
            ServerPlayerEntity viewer = server.getPlayerManager().getPlayer(item.getKey());
            if (viewer == null) continue;
            List<SpeakerActivityPayload.Entry> entries = item.getValue().stream()
                    .sorted(Comparator.comparing(SpeakerActivityPayload.Entry::channel))
                    .limit(SpeakerActivityPayload.MAX_ENTRIES).toList();
            Identifier world = viewer.getWorld().getRegistryKey().getValue();
            Sent before = SENT.get(viewer.getUuid());
            if (before == null || !before.world().equals(world) || !before.entries().equals(entries) || now - before.at() >= 500) {
                ServerPlayNetworking.send(viewer, new SpeakerActivityPayload(world, entries));
                SENT.put(viewer.getUuid(), new Sent(world, entries, now));
            }
        }
        for (UUID viewerId : List.copyOf(SENT.keySet())) {
            if (perViewer.containsKey(viewerId)) continue;
            ServerPlayerEntity viewer = server.getPlayerManager().getPlayer(viewerId);
            if (viewer != null && ServerPlayNetworking.canSend(viewer, SpeakerActivityPayload.ID)) {
                ServerPlayNetworking.send(viewer, new SpeakerActivityPayload(viewer.getWorld().getRegistryKey().getValue(), List.of()));
            }
            SENT.remove(viewerId);
        }
    }

}
