package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Tomato Head's transform: one skill event {@code sparkdlc:tomato_head_transform} per transform that
 * happened (a refused request records nothing). The skill has no target, so the line names only the Tomato Head. Only
 * the key is stored, so every viewer reads the line in their own language.
 * 特码头变身的回放：每次成功的变身记录一个技能事件 {@code sparkdlc:tomato_head_transform}（被拒绝的请求什么也不记录）。该技能没有
 * 目标，因此文案只写特码头。只保存键名，因此每位观看者都以自己的语言阅读。
 */
final class TomatoHeadReplay {
    static final String TRANSFORM_KEY = "replay.sparkdlc.tomato_head_transform";
    private static boolean registered;

    private TomatoHeadReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(TomatoHeadRules.TRANSFORM_SKILL_ID,
                (event, match, world) -> format(event, match));
    }

    static void recordTransform(ServerPlayerEntity tomatoHead) {
        GameRecordManager.recordSkillUse(tomatoHead, TomatoHeadRules.TRANSFORM_SKILL_ID, null, null);
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match) {
        if (!event.data().containsUuid("actor")) {
            return null;
        }
        return Text.translatable(TRANSFORM_KEY, ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                ReplayGenerator.getPlayerInfoCache(match)));
    }
}
