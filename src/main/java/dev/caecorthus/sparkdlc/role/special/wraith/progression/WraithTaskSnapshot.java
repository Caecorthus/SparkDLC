package dev.caecorthus.sparkdlc.role.special.wraith.progression;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.mixin.wathe.PlayerMoodComponentAccessor;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable copy of Wathe task progress and generation cadence crossing the death-conversion seam.
 * 穿过死亡转化接缝的 Wathe 任务进度与生成节奏不可变快照。
 */
public final class WraithTaskSnapshot {
    private final List<NbtCompound> tasks;
    private final Map<PlayerMoodComponent.Task, Integer> timesGotten;
    private final int nextTaskTimer;

    private WraithTaskSnapshot(
            List<NbtCompound> tasks,
            Map<PlayerMoodComponent.Task, Integer> timesGotten,
            int nextTaskTimer
    ) {
        this.tasks = tasks.stream().map(NbtCompound::copy).toList();
        EnumMap<PlayerMoodComponent.Task, Integer> times = new EnumMap<>(PlayerMoodComponent.Task.class);
        times.putAll(timesGotten);
        this.timesGotten = Map.copyOf(times);
        this.nextTaskTimer = nextTaskTimer;
    }

    static WraithTaskSnapshot capture(PlayerEntity player) {
        PlayerMoodComponent component = PlayerMoodComponent.KEY.get(player);
        List<NbtCompound> tasks = new ArrayList<>();
        for (PlayerMoodComponent.TrainTask task : component.tasks.values()) {
            tasks.add(task.toNbt().copy());
        }
        int timer = ((PlayerMoodComponentAccessor) component).sparkdlc$getNextTaskTimer();
        return new WraithTaskSnapshot(tasks, component.timesGotten, timer);
    }

    void restore(ServerPlayerEntity player) {
        PlayerMoodComponent component = PlayerMoodComponent.KEY.get(player);
        component.tasks.clear();
        for (NbtCompound taskNbt : tasks) {
            int ordinal = taskNbt.getInt("type");
            if (ordinal < 0 || ordinal >= PlayerMoodComponent.Task.values().length) {
                continue;
            }
            PlayerMoodComponent.Task type = PlayerMoodComponent.Task.values()[ordinal];
            // A restricted Wraith cannot use lecterns, seats or note blocks: such a task is not carried over.
            // 受限冤魂无法使用讲台、座位与音符盒：这类任务不带过去。
            if (!ExtraMoodTasks.performable(player, type)) {
                continue;
            }
            component.tasks.put(type, type.setFunction.apply(taskNbt.copy()));
        }
        component.timesGotten.clear();
        component.timesGotten.putAll(timesGotten);
        ((PlayerMoodComponentAccessor) component).sparkdlc$setNextTaskTimer(nextTaskTimer);
        component.sync();
    }
}
