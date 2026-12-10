package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Barbarian's Smoke Breath: one skill event {@code sparkdlc:barbarian_smoke_breath} per breath that
 * happened (a refused request records nothing). The skill has no target, so the line names only the Barbarian. Only
 * the key is stored, so every viewer reads the line in their own language.
 * 野人烟雾吐息的回放：每次成功的吐息记录一个技能事件 {@code sparkdlc:barbarian_smoke_breath}（被拒绝的请求什么也不记录）。该技能
 * 没有目标，因此文案只写野人。只保存键名，因此每位观看者都以自己的语言阅读。
 */
final class BarbarianReplay {
    static final String SMOKE_BREATH_KEY = "replay.sparkdlc.barbarian_smoke_breath";
    private static boolean registered;

    private BarbarianReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(BarbarianRules.SMOKE_SKILL_ID,
                (event, match, world) -> format(event, match));
    }

    static void recordSmokeBreath(ServerPlayerEntity barbarian) {
        GameRecordManager.recordSkillUse(barbarian, BarbarianRules.SMOKE_SKILL_ID, null, null);
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match) {
        if (!event.data().containsUuid("actor")) {
            return null;
        }
        return Text.translatable(SMOKE_BREATH_KEY, ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                ReplayGenerator.getPlayerInfoCache(match)));
    }
}
