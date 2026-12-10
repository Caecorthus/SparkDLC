package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Conductor's door control: one skill event {@code sparkdlc:conductor_door_control} per control that
 * started, with whether it opened or shut the doors. Only keys are stored, so every viewer reads their own language.
 * 列车长车门控制的回放：每次成功开始的控制记录一个技能事件 {@code sparkdlc:conductor_door_control}，带上是开门还是关门。只保存
 * 键名，因此每位观看者都以自己的语言阅读。
 */
final class ConductorReplay {
    static final String OPENED_KEY = "replay.sparkdlc.conductor_door_control.opened";
    static final String CLOSED_KEY = "replay.sparkdlc.conductor_door_control.closed";
    private static final String OPEN = "open";
    private static boolean registered;

    private ConductorReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(ConductorRules.DOOR_CONTROL_SKILL_ID,
                (event, match, world) -> format(event, match));
    }

    static void record(ServerPlayerEntity conductor, ConductorRules.DoorMode mode) {
        NbtCompound extra = new NbtCompound();
        extra.putBoolean(OPEN, mode == ConductorRules.DoorMode.OPEN);
        GameRecordManager.recordSkillUse(conductor, ConductorRules.DOOR_CONTROL_SKILL_ID, null, extra);
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match) {
        if (!event.data().containsUuid("actor")) {
            return null;
        }
        return Text.translatable(event.data().getBoolean(OPEN) ? OPENED_KEY : CLOSED_KEY,
                ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                        ReplayGenerator.getPlayerInfoCache(match)));
    }
}
