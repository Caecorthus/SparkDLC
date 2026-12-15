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
    // Live-only progress anchors of the stove and hay-mat tasks, never saved: after a reload the player lights the
    // stove again, exactly like StarRailExpress's in-memory scene state. / 炉灶与草垫任务的仅运行期锚点，不存档：
    // 重载后玩家重新点一次炉灶，与残月内存中的场景状态一致。
    @Nullable net.minecraft.util.math.BlockPos stove;
    /** The owner's age at the last counted bounce. / 上次计数蹦跶时拥有者的年龄刻数。 */
    int bounceAge = Integer.MIN_VALUE / 2;

    public MapTaskPlayerComponent(PlayerEntity owner) { this.owner = owner; }
    public @Nullable UUID taskId() { return task; }
    public String scene() { return scene; }
    public int progress() { return progress; }
    public int required() {
        return switch (scene) {
            case "pray", "light_stove" -> 100;
            case "harvest_crop" -> MapTaskService.MAT_BOUNCES;
            case "transport" -> 2;
            default -> 1;
        };
    }
    public int tokens() { return tokens; }
    public long waterDraws() { return waterDraws; }
    public int completed() { return completed; }
    public void sync() { KEY.sync(owner); }
    @Override public boolean shouldSyncWith(ServerPlayerEntity recipient) { return recipient.getUuid().equals(owner.getUuid()); }
    @Override public void serverTick() {
        if (owner instanceof ServerPlayerEntity player) MapTaskService.tick(player);
    }
    void dropTask() { scene = ""; task = null; carrying = false; progress = 0; stove = null; bounceAge = Integer.MIN_VALUE / 2; }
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
        if (!owner.getWorld().isClient) {
            // A server-side restore (a Lone Walker rewind) brings back saved progress but no live anchor, so the
            // stove warm-up starts over at whichever stove is lit next. / 服务端恢复（独行者回溯）只带回存档进度而
            // 没有运行期锚点，因此炉灶取暖从下一次点燃的炉灶重新开始。
            stove = null;
            bounceAge = Integer.MIN_VALUE / 2;
            if ("light_stove".equals(scene)) progress = 0;
        }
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
