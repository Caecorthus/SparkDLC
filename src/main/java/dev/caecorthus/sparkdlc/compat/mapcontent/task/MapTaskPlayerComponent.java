package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/** Owner-only, string-keyed task state. Wathe's native task ordinals remain untouched. */
public final class MapTaskPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<MapTaskPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("map_tasks"), MapTaskPlayerComponent.class);
    private final PlayerEntity owner;
    private NbtCompound preserved = new NbtCompound();
    String world = "";
    @Nullable UUID round;
    String scene = "";
    @Nullable UUID task;
    int progress;
    boolean carrying;
    int completed;
    long nextRefresh;
    int tokens;
    long waterDraws;
    long cleanupRewardAt;

    public MapTaskPlayerComponent(PlayerEntity owner) { this.owner = owner; }
    public @Nullable UUID taskId() { return task; }
    public String scene() { return scene; }
    public int progress() { return progress; }
    public int required() { return "pray".equals(scene) ? 100 : 2; }
    public int tokens() { return tokens; }
    public long waterDraws() { return waterDraws; }
    public int completed() { return completed; }
    public void sync() { KEY.sync(owner); }
    @Override public boolean shouldSyncWith(ServerPlayerEntity recipient) { return recipient.getUuid().equals(owner.getUuid()); }
    @Override public void serverTick() {
        if (owner instanceof ServerPlayerEntity player) MapTaskService.tick(player);
    }
    void dropTask() { scene = ""; task = null; carrying = false; progress = 0; }
    void clearRound() { dropTask(); world = ""; round = null; tokens = 0; completed = 0; nextRefresh = 0; cleanupRewardAt = 0; }
    @Override public void readFromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        preserved = nbt.copy();
        world = nbt.getString("World");
        round = nbt.containsUuid("Round") ? nbt.getUuid("Round") : null;
        scene = nbt.getString("Scene");
        task = nbt.containsUuid("Task") ? nbt.getUuid("Task") : null;
        progress = Math.max(0, Math.min(100, nbt.getInt("Progress")));
        carrying = nbt.getBoolean("Carrying");
        tokens = Math.max(0, Math.min(1_000_000, nbt.getInt("Tokens")));
        completed = Math.max(0, nbt.getInt("Completed"));
        waterDraws = Math.max(0, nbt.getLong("WaterDraws"));
        nextRefresh = Math.max(0, nbt.getLong("NextRefresh"));
        cleanupRewardAt = Math.max(0, nbt.getLong("CleanupRewardAt"));
    }
    @Override public void writeToNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        for (String key : preserved.getKeys()) nbt.put(key, preserved.get(key).copy());
        nbt.putString("World", world); nbt.putString("Scene", scene);
        if (round != null) nbt.putUuid("Round", round); else nbt.remove("Round");
        if (task != null) nbt.putUuid("Task", task); else nbt.remove("Task");
        nbt.putInt("Progress", progress); nbt.putBoolean("Carrying", carrying);
        nbt.putInt("Tokens", tokens); nbt.putInt("Completed", completed);
        nbt.putLong("WaterDraws", waterDraws); nbt.putLong("NextRefresh", nextRefresh);
        nbt.putLong("CleanupRewardAt", cleanupRewardAt);
    }
}
