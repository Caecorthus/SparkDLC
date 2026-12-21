package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Replay lines of the Handcuffs, three global events: {@code sparkdlc:handcuffs_cuffed} (who cuffed whom),
 * {@code sparkdlc:handcuffs_taken_off} (who freed whom) and {@code sparkdlc:handcuffs_broken} (the wearer who picked
 * the lock). The lines exist only in the post-round replay; a malformed record shows nothing.
 * 手铐的回放文本，三条全局事件：{@code sparkdlc:handcuffs_cuffed}（谁铐了谁）、{@code sparkdlc:handcuffs_taken_off}（谁放了谁）与
 * {@code sparkdlc:handcuffs_broken}（撬开锁的佩戴者）。这些文本只出现在局后回放中；数据不完整时不显示。
 */
final class HandcuffsReplay {
    static final Identifier CUFFED_EVENT = SparkDLC.id("handcuffs_cuffed");
    static final Identifier TAKEN_OFF_EVENT = SparkDLC.id("handcuffs_taken_off");
    static final Identifier BROKEN_EVENT = SparkDLC.id("handcuffs_broken");
    static final Identifier SNAPPED_EVENT = SparkDLC.id("handcuffs_snapped");

    private static final String ACTOR = "actor";
    private static final String TARGET = "target";

    private HandcuffsReplay() {
    }

    static void register() {
        ReplayRegistry.registerGlobalEventFormatter(CUFFED_EVENT, (event, match, world) ->
                formatPair(event, match, "replay.global.sparkdlc.handcuffs_cuffed"));
        ReplayRegistry.registerGlobalEventFormatter(TAKEN_OFF_EVENT, (event, match, world) ->
                formatPair(event, match, "replay.global.sparkdlc.handcuffs_taken_off"));
        ReplayRegistry.registerGlobalEventFormatter(BROKEN_EVENT, (event, match, world) ->
                formatWearer(event, match, "replay.global.sparkdlc.handcuffs_broken"));
        ReplayRegistry.registerGlobalEventFormatter(SNAPPED_EVENT, (event, match, world) ->
                formatWearer(event, match, "replay.global.sparkdlc.handcuffs_snapped"));
    }

    static void recordCuffed(ServerPlayerEntity user, ServerPlayerEntity target) {
        recordPair(CUFFED_EVENT, user, target);
    }

    static void recordTakenOff(ServerPlayerEntity officer, ServerPlayerEntity target) {
        recordPair(TAKEN_OFF_EVENT, officer, target);
    }

    static void recordBroken(ServerPlayerEntity wearer) {
        GameRecordManager.recordGlobalEvent(wearer.getServerWorld(), BROKEN_EVENT, wearer, new NbtCompound());
    }

    static void recordSnapped(ServerPlayerEntity wearer) {
        GameRecordManager.recordGlobalEvent(wearer.getServerWorld(), SNAPPED_EVENT, wearer, new NbtCompound());
    }

    private static void recordPair(Identifier event, ServerPlayerEntity actor, ServerPlayerEntity target) {
        NbtCompound data = new NbtCompound();
        data.putUuid(TARGET, target.getUuid());
        GameRecordManager.recordGlobalEvent(actor.getServerWorld(), event, actor, data);
    }

    @Nullable
    private static Text formatPair(GameRecordEvent event, GameRecordManager.MatchRecord match, String key) {
        NbtCompound data = event.data();
        if (!data.containsUuid(ACTOR) || !data.containsUuid(TARGET)) {
            return null;
        }
        var names = ReplayGenerator.getPlayerInfoCache(match);
        return Text.translatable(key, ReplayGenerator.formatPlayerName(data.getUuid(ACTOR), names),
                ReplayGenerator.formatPlayerName(data.getUuid(TARGET), names));
    }

    @Nullable
    private static Text formatWearer(GameRecordEvent event, GameRecordManager.MatchRecord match, String key) {
        NbtCompound data = event.data();
        if (!data.containsUuid(ACTOR)) {
            return null;
        }
        return Text.translatable(key,
                ReplayGenerator.formatPlayerName(data.getUuid(ACTOR), ReplayGenerator.getPlayerInfoCache(match)));
    }
}
