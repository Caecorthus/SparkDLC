package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryTransform;
import dev.caecorthus.sparkdlc.mapedit.net.MapSceneryRequestC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapScenerySectionS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapSceneryViewS2CPacket;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Owns bounded source generations, local playback and the two scenery render passes. */
public final class MapSceneryClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLCScenery");
    private static final String KEY = "screen.sparkdlc.mapedit.scenery.status.";
    private static final long MAX_SNAPSHOT_BYTES = 32L * 1024 * 1024;
    private static final long MAX_GPU_BYTES = 128L * 1024 * 1024;
    private static final int MAX_SECTIONS = 256;
    private static final Map<String, Slot> slots = new LinkedHashMap<>();
    private static @Nullable Identifier worldId;
    private static long revision = Long.MIN_VALUE, nextRequestId, ticks, lastClock;
    private static long snapshotBytes;
    private static MapSceneryConfig.Scene scene = MapSceneryConfig.Scene.empty();
    private static boolean editor, inspecting, valid, registered, wasPresenting;
    private static int effectDepth;
    private static double distance;
    private static List<MapSceneryTransform.Placement> placements = List.of();

    private MapSceneryClient() { }

    private record SectionKey(int x, int y, int z) { }

    private static final class Slot {
        final String id;
        long requestId, lastActivity, retryAt;
        boolean requested, terminal;
        String error = "";
        final Map<SectionKey, NbtCompound> sections = new LinkedHashMap<>();
        @Nullable MapSceneryMesh mesh;
        Slot(String id) { this.id = id; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(MapScenerySectionS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> accept(packet)));
        ClientPlayNetworking.registerGlobalReceiver(MapSceneryViewS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> {
                    var client = context.client();
                    if (!SparkDlcServerConnection.isConfirmedServer() || client.world == null
                            || !packet.worldId().equals(client.world.getRegistryKey().getValue())) return;
                    boolean wasInspecting = inspecting;
                    inspecting = packet.inspecting();
                    lastClock = 0;
                    if (wasInspecting && !inspecting) refresh();
                }));
        ClientTickEvents.END_CLIENT_TICK.register(MapSceneryClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        WorldRenderEvents.AFTER_ENTITIES.register(context -> render(context, false));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> render(context, true));
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return SparkDLC.id("scenery_meshes"); }
            @Override public void reload(ResourceManager manager) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client != null) client.execute(MapSceneryClient::refresh);
            }
        });
    }

    public static boolean inspection() { return inspecting; }

    private static boolean worldMatches(@Nullable MinecraftClient client) {
        return client != null && client.world != null && worldId != null
                && worldId.equals(client.world.getRegistryKey().getValue())
                && SparkDlcServerConnection.isConfirmedServer();
    }

    private static boolean presentationScope(@Nullable MinecraftClient client) {
        if (!worldMatches(client)) return false;
        return editor ? MapEnvironmentClient.previewEnabled()
                : GameWorldComponent.KEY.get(client.world).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE;
    }

    /** The legacy renderer is suppressed only for a locally applicable custom layout or source inspection. */
    public static boolean suppressesLegacy() {
        MinecraftClient client = MinecraftClient.getInstance();
        return worldMatches(client) && (inspecting || scene.enabled() && presentationScope(client));
    }

    public static boolean active() {
        return scene.enabled() && valid && !inspecting && presentationScope(MinecraftClient.getInstance());
    }

    public static void beginEffects() { effectDepth++; }
    public static void endEffects() { effectDepth = Math.max(0, effectDepth - 1); }
    public static boolean readingEffects() { return effectDepth > 0; }

    /** Preserve Wathe's selected fog distances while its fixed terrain renderer is locally suppressed. */
    public static void applyFog() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!active() || client == null || client.world == null || client.player == null
                || client.player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION)) return;
        var profile = MapEnvironmentClient.currentProfile();
        if (profile == null || !profile.foggy()) return;
        var fog = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(client.world).getFogConfig();
        com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(fog.start());
        com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(profile.moving() ? fog.endMoving() : fog.endStationary());
    }

    public static boolean ready() {
        return valid && !slots.isEmpty() && slots.size() == scene.clips().size()
                && slots.values().stream().allMatch(slot -> slot.error.isEmpty() && slot.mesh != null && slot.mesh.ready());
    }

    public static String status() {
        if (inspecting) return Text.translatable(KEY + "inspection").getString();
        if (!scene.enabled()) return Text.translatable(KEY + "disabled").getString();
        if (!valid) return Text.translatable(KEY + "configure").getString();
        for (Slot slot : slots.values()) {
            if (!slot.error.isEmpty()) return Text.translatable(KEY + "error", errorMessage(slot.error)).getString();
            if (slot.retryAt > ticks) return Text.translatable(KEY + "busy").getString();
        }
        if (!presentationScope(MinecraftClient.getInstance())) return Text.translatable(KEY + "preview_off").getString();
        long count = slots.values().stream().filter(slot -> slot.mesh != null && slot.mesh.ready()).count();
        return Text.translatable(KEY + (ready() ? "ready" : "loading"), count, scene.clips().size()).getString();
    }

    private static String errorMessage(String error) {
        return switch (error) {
            case "clip_exceeds_section_budget", "section_budget", "snapshot_budget" -> Text.translatable(KEY + "source_budget").getString();
            case "gpu_budget" -> Text.translatable(KEY + "gpu_budget").getString();
            case "source_outside_world" -> Text.translatable("screen.sparkdlc.mapedit.problem.env_out_of_world").getString();
            default -> error.substring(0, Math.min(256, error.length()));
        };
    }

    public static void resetPlayback() { distance = 0; lastClock = 0; placements = List.of(); }

    public static void refresh() {
        discardSlots(true);
        lastClock = 0;
        if (valid) for (var clip : scene.clips()) slots.put(clip.id(), new Slot(clip.id()));
    }

    /** Safe in plain state tests: no client or GL context is read when no meshes exist. */
    public static void clear() {
        discardSlots(true);
        worldId = null; revision = Long.MIN_VALUE;
        scene = MapSceneryConfig.Scene.empty();
        editor = inspecting = valid = wasPresenting = false; effectDepth = 0;
        resetPlayback();
    }

    private static void discardSlots(boolean cancel) {
        for (Slot slot : slots.values()) {
            if (cancel) cancel(slot);
            if (slot.mesh != null) slot.mesh.close();
        }
        slots.clear(); snapshotBytes = 0; placements = List.of();
    }

    private static boolean canSend() {
        MinecraftClient client = MinecraftClient.getInstance();
        return worldMatches(client) && client.getNetworkHandler() != null;
    }

    private static void cancel(Slot slot) {
        if (slot.requested && !slot.terminal && slot.requestId > 0 && canSend())
            ClientPlayNetworking.send(new MapSceneryRequestC2SPacket(worldId, revision, slot.id, -slot.requestId));
    }

    private static void request(Slot slot) {
        if (!canSend()) return;
        slot.requestId = ++nextRequestId;
        slot.requested = true; slot.terminal = false;
        slot.error = ""; slot.retryAt = 0; slot.lastActivity = ticks;
        ClientPlayNetworking.send(new MapSceneryRequestC2SPacket(worldId, revision, slot.id, slot.requestId));
    }

    private static void fail(Slot slot, String error) {
        cancel(slot);
        slot.terminal = true; slot.error = error;
        if (slot.mesh != null) { slot.mesh.close(); slot.mesh = null; }
    }

    private static void accept(MapScenerySectionS2CPacket packet) {
        if (!Objects.equals(worldId, packet.worldId()) || packet.revision() != revision) return;
        Slot slot = slots.get(packet.clipId());
        if (slot == null || !slot.requested || packet.requestId() != slot.requestId || slot.terminal) return;
        slot.lastActivity = ticks;
        String error = packet.error();
        if (error != null && !error.isEmpty()) {
            if (error.equals("server_busy")) {
                slot.requested = false; slot.retryAt = ticks + 40;
            } else fail(slot, error);
            return;
        }
        NbtCompound frame = packet.section();
        if (frame.contains("states", NbtElement.INT_ARRAY_TYPE)) {
            if (frame.getIntArray("states").length != 4096
                    || frame.getByteArray("block_light").length != 2048
                    || frame.getByteArray("sky_light").length != 2048) {
                fail(slot, "invalid_section"); return;
            }
            SectionKey key = new SectionKey(frame.getInt("sx"), frame.getInt("sy"), frame.getInt("sz"));
            if (!slot.sections.containsKey(key)) {
                if (slot.sections.size() >= MAX_SECTIONS) { fail(slot, "section_budget"); return; }
                snapshotBytes += 20_480;
                if (snapshotBytes > MAX_SNAPSHOT_BYTES) { fail(slot, "snapshot_budget"); return; }
            }
            slot.sections.put(key, frame.copy());
        }
        if (packet.last()) slot.terminal = true;
    }

    private static void tick(MinecraftClient client) {
        ticks++;
        Identifier id = client.world == null ? null : client.world.getRegistryKey().getValue();
        if (!Objects.equals(worldId, id)) {
            clear(); worldId = id;
        }
        if (!worldMatches(client)) return;
        var snapshot = MapEnvironmentClient.scenerySnapshot();
        if (snapshot == null) return;
        if (snapshot.revision() != revision) {
            boolean oldReverse = scene.reverse();
            discardSlots(true);
            revision = snapshot.revision(); editor = snapshot.editor();
            scene = MapSceneryConfig.read(snapshot.configuration());
            valid = scene.enabled() && MapSceneryConfig.validate(snapshot.configuration()).isEmpty()
                    && scene.center() != null && scene.period() > 0 && !scene.clips().isEmpty();
            if (oldReverse != scene.reverse()) distance = -distance;
            lastClock = 0;
            if (valid) for (var clip : scene.clips()) slots.put(clip.id(), new Slot(clip.id()));
        }
        boolean presenting = active();
        if (wasPresenting && !presenting && !inspecting) refresh();
        wasPresenting = presenting;
        if (!presenting) { lastClock = 0; return; }
        for (Slot slot : slots.values()) {
            if (!slot.error.isEmpty()) continue;
            if (!slot.requested && slot.retryAt <= ticks) request(slot);
            if (slot.requested && !slot.terminal && ticks - slot.lastActivity > 200) {
                cancel(slot); slot.requested = false; slot.retryAt = ticks + 20;
                snapshotBytes -= slot.sections.size() * 20_480L; slot.sections.clear();
            }
            if (slot.terminal && slot.mesh == null) {
                var clip = scene.clips().stream().filter(value -> value.id().equals(slot.id)).findFirst().orElse(null);
                if (clip == null) continue;
                try {
                    slot.mesh = MapSceneryMesh.build(clip, new ArrayList<>(slot.sections.values()));
                    // The mesh/view owns its detached snapshot now; retain only one copy of the terrain arrays.
                    slot.sections.clear();
                } catch (RuntimeException failure) {
                    fail(slot, failure.getMessage() == null ? "mesh_build_failed" : failure.getMessage());
                    LOGGER.error("Could not prepare scenery clip {}", slot.id, failure);
                }
            }
        }
    }

    private static void render(WorldRenderContext context, boolean translucent) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!active() || client == null) return;
        applyFog();
        if (!translucent) {
            long now = System.nanoTime();
            if (lastClock != 0 && !client.isPaused() && (!editor || MapEnvironmentClient.previewPlaying())) {
                double seconds = Math.max(0, Math.min(0.25, (now - lastClock) / 1_000_000_000.0));
                distance += seconds * scene.speed() * (editor ? MapEnvironmentClient.previewSpeed() : 1);
            }
            lastClock = now;
            for (Slot slot : slots.values()) {
                if (slot.mesh != null && !slot.mesh.ready() && slot.error.isEmpty()) {
                    try {
                        slot.mesh.step();
                        long bytes = slots.values().stream().filter(value -> value.mesh != null).mapToLong(value -> value.mesh.byteSize()).sum();
                        if (bytes > MAX_GPU_BYTES) fail(slot, "gpu_budget");
                    } catch (RuntimeException failure) {
                        fail(slot, failure.getMessage() == null ? "mesh_bake_failed" : failure.getMessage());
                        LOGGER.error("Could not bake scenery clip {}", slot.id, failure);
                    }
                    break;
                }
            }
            int repeats = Math.min(16, Math.max(1, (int) Math.ceil(96 / scene.period()) + 1));
            placements = MapSceneryTransform.positions(scene, distance, repeats);
        }
        List<MapSceneryTransform.Placement> drawing = placements;
        if (translucent) {
            drawing = new ArrayList<>(drawing);
            var camera = context.camera().getPos();
            drawing.sort(Comparator.comparingDouble((MapSceneryTransform.Placement placement) -> placement.bounds().getCenter().squaredDistanceTo(camera)).reversed());
        }
        for (var placement : drawing) {
            Slot slot = slots.get(placement.clipId());
            if (slot == null || slot.mesh == null || !slot.error.isEmpty()) continue;
            if (context.frustum() != null && !context.frustum().isVisible(placement.bounds())) continue;
            try {
                slot.mesh.draw(context, placement, translucent);
            } catch (RuntimeException failure) {
                fail(slot, "mesh_draw_failed");
                LOGGER.error("Could not draw scenery clip {}", slot.id, failure);
            }
        }
    }
}
