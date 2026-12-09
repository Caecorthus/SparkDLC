package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Replay text of Remilia's two global events: each names who did it ({@code actor}) and whose corpse or who was made a
 * servant ({@code target}); Wathe's default formatter passes the actor alone.
 * 蕾米莉亚两个全局事件的回放文本：各自写明是谁做的（{@code actor}）以及是谁的尸体、或谁被变成了仆从（{@code target}）；Wathe 的默认
 * 格式化只传入行为者。
 */
final class RemiliaReplay {
    private RemiliaReplay() {
    }

    /** No line when either player is missing from the record. / 记录中缺少任一玩家时不输出。 */
    static void registerPair(Identifier event, String key) {
        ReplayRegistry.registerGlobalEventFormatter(event, (recorded, match, world) -> {
            NbtCompound data = recorded.data();
            UUID actor = data.containsUuid("actor") ? data.getUuid("actor") : null;
            UUID target = data.containsUuid("target") ? data.getUuid("target") : null;
            if (actor == null || target == null) {
                return null;
            }
            var playerInfoCache = ReplayGenerator.getPlayerInfoCache(match);
            return Text.translatable(key,
                    ReplayGenerator.formatPlayerName(actor, playerInfoCache),
                    ReplayGenerator.formatPlayerName(target, playerInfoCache));
        });
    }
}
