package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Replay for 夏目安安: the skill events recorded under her role id, a landed hypnosis ({@code action = hypnosis}, by
 * {@link NatsumeService}, with its target) and a Book Fangs cast ({@code action = book_fangs}, by
 * {@link NatsumeFangsService}, no target); any other action renders nothing.
 * 夏目安安的回放：以其职业 id 记录的技能事件——催眠生效（{@code action = hypnosis}，由 {@link NatsumeService} 记录，带目标）与
 * 书页尖牙施放（{@code action = book_fangs}，由 {@link NatsumeFangsService} 记录，无目标）；其他行为不渲染。
 */
public final class NatsumeReplay {
    private static boolean registered;

    private NatsumeReplay() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(NatsumeRules.ROLE_ID, NatsumeReplay::format);
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                         ServerWorld world) {
        NbtCompound data = event.data();
        String action = data.getString("action");
        UUID actor = data.containsUuid("actor") ? data.getUuid("actor") : null;
        if (actor == null) {
            return null;
        }
        Map<UUID, ReplayGenerator.PlayerInfo> cache = ReplayGenerator.getPlayerInfoCache(match);
        if ("book_fangs".equals(action)) {
            // Book Fangs is recorded once at the cast, with no target. / 书页尖牙在施放时记录一次，不带目标。
            return Text.translatable("replay.skill.sparkdlc.natsume.book_fangs",
                    ReplayGenerator.formatPlayerName(actor, cache));
        }
        if (!"hypnosis".equals(action)) {
            return null;
        }
        UUID target = data.containsUuid("target") ? data.getUuid("target") : null;
        if (target == null) {
            return null;
        }
        Text actorText = ReplayGenerator.formatPlayerName(actor, cache);
        Text targetText = ReplayGenerator.formatPlayerName(target, cache);
        return Text.translatable("replay.skill.sparkdlc.natsume.effect", actorText, targetText);
    }
}
