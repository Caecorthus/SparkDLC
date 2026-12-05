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

/**
 * Server half of the speaking-player HUD. Voice threads only enqueue immutable facts; world reads and per-listener
 * packets run on the server thread, every second tick, and a listener gets a packet only when its list changed or
 * every 500 ms while it is non-empty (one empty packet clears it).
 * 说话玩家列表的服务端部分。语音线程只登记不可变的事实；读取世界与逐听者发包都在服务端线程上每两 tick 进行一次，
 * 听者只在列表变化时、或列表非空期间每 500 ms 收到一个包（一个空包清空列表）。
 */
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
                    || speaker.isInvisibleTo(viewer) || SpeakerHudRules.identityMasked(speaker)
                    || !ServerPlayNetworking.canSend(viewer, SpeakerActivityPayload.ID)) continue;
            if (!SpeakerHudRules.activePlayer(GameWorldComponent.KEY.get(viewer.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    GameFunctions.isPlayerPlayingAndAlive(viewer), viewer.isSpectator(), viewer.isCreative())) continue;
            if (observation.kind() != SpeakerActivityPayload.GROUP) {
                Vec3d source = observation.kind() == SpeakerActivityPayload.PROXIMITY ? speaker.getPos() : observation.position();
                if (source == null || !SpeakerHudRules.withinIdentificationRange(viewer.getPos().squaredDistanceTo(source), observation.distance())) continue;
            }
            UUID appearance = SpeakerAppearance.identityOf(speaker);
            if (appearance == null || appearance.equals(new UUID(0, 0))) continue;
            // Proximity and relayed locational voice (Wathe walkie-talkies, the NoellesRoles Noisemaker broadcast) name
            // only a speaker the viewer sees in the light, or a tablet-linked contact: a voice alone never names an
            // unseen player, which would expose who holds a walkie-talkie or which player is the Noisemaker. Group and
            // static relays (Reporter, Simple Voice Chat groups) already show the speaker's name to their listeners.
            // 近距离语音与转发的定位语音（Wathe 对讲机、NoellesRoles 喧哗者广播）只显示观察者在光亮中看得见的说话者，
            // 或平板互认的对象：单凭声音绝不显示看不见的玩家，否则会暴露谁持有对讲机、谁是喧哗者。
            // 分组与静态转发（记者、Simple Voice Chat 分组）本就向听者显示说话者名字。
            if (observation.kind() != SpeakerActivityPayload.GROUP
                    && !(viewer.canSee(speaker) && !SpeakerHudRules.tooDarkToRecognise(viewer.getWorld(), viewer.getEyePos()))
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
