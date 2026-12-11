package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Priest's sequence: one global event when the trait fires (StarRailExpress
 * {@code replay.event.modifier.gods_mission}) and one when the time acceleration starts, each naming the Priest. Only
 * the key is stored, so every viewer reads the line in their own language. The role change itself is recorded by the
 * replay feature under the cause {@link PriestRules#CONVERSION_CAUSE}.
 * 神父流程的回放：词条触发时记录一个全局事件（StarRailExpress {@code replay.event.modifier.gods_mission}），时间加速开始时再记录
 * 一个，都写明神父是谁。只保存键名，因此每位观看者都以自己的语言阅读。身份变化本身由回放功能以原因
 * {@link PriestRules#CONVERSION_CAUSE} 记录。
 */
final class PriestReplay {
    /** {@code sparkdlc:gods_mission_fired}. */
    static final Identifier MISSION_FIRED = SparkDLC.id("gods_mission_fired");
    /** {@code sparkdlc:priest_acceleration_started}. */
    static final Identifier ACCELERATION_STARTED = SparkDLC.id("priest_acceleration_started");
    static final String MISSION_FIRED_KEY = "replay.global.sparkdlc.gods_mission_fired";
    static final String ACCELERATION_STARTED_KEY = "replay.global.sparkdlc.priest_acceleration_started";

    private static boolean registered;

    private PriestReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerGlobalEventFormatter(MISSION_FIRED,
                (event, match, world) -> format(MISSION_FIRED_KEY, event, match));
        ReplayRegistry.registerGlobalEventFormatter(ACCELERATION_STARTED,
                (event, match, world) -> format(ACCELERATION_STARTED_KEY, event, match));
    }

    static void recordMissionFired(ServerPlayerEntity priest) {
        GameRecordManager.recordGlobalEvent(priest.getServerWorld(), MISSION_FIRED, priest, null);
    }

    static void recordAccelerationStarted(ServerWorld world, @Nullable ServerPlayerEntity priest) {
        GameRecordManager.recordGlobalEvent(world, ACCELERATION_STARTED, priest, null);
    }

    private static @Nullable Text format(String key, GameRecordEvent event, GameRecordManager.MatchRecord match) {
        if (!event.data().containsUuid("actor")) {
            return null;
        }
        return Text.translatable(key, ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                ReplayGenerator.getPlayerInfoCache(match)));
    }
}
