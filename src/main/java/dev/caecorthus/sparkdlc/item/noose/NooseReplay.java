package dev.caecorthus.sparkdlc.item.noose;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Replay lines of the Noose: the placement ({@code recordItemUse(placer, noose)}, which Wathe drops without a
 * formatter registered for the item id) and three global events, {@code sparkdlc:noose_caught} (victim, placer),
 * {@code sparkdlc:noose_rescued} (victim, rescuer) and {@code sparkdlc:noose_broken} (placer, breaker when attributable,
 * the freed victim when one hung). The lines exist only in the post-round replay; a malformed record shows nothing.
 * 套绳的回放文本：放置（{@code recordItemUse(放置者, 套绳)}，Wathe 会忽略没有为该物品 id 注册格式化器的记录）以及三条全局事件：
 * {@code sparkdlc:noose_caught}（受害者、放置者）、{@code sparkdlc:noose_rescued}（受害者、解救者）与 {@code sparkdlc:noose_broken}
 * （放置者、可归属时的破坏者、被放下的受害者）。这些文本只出现在局后回放中；数据不完整时不显示。
 */
final class NooseReplay {
    static final String PLACED_KEY = "replay.item_use.sparkdlc.noose";
    static final String CAUGHT_KEY = "replay.global.sparkdlc.noose_caught";
    static final String RESCUED_KEY = "replay.global.sparkdlc.noose_rescued";
    static final String BROKEN_KEY = "replay.global.sparkdlc.noose_broken";
    static final String BROKEN_BY_KEY = "replay.global.sparkdlc.noose_broken.by";
    static final String BROKEN_FREED_KEY = "replay.global.sparkdlc.noose_broken.freed";
    static final String BROKEN_BY_FREED_KEY = "replay.global.sparkdlc.noose_broken.by_freed";

    private static final String VICTIM = "victim";
    private static final String OWNER = "owner";
    private static final String RESCUER = "rescuer";
    private static final String BREAKER = "breaker";

    private static boolean registered;

    private NooseReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerItemUseFormatter(NooseRules.ITEM_ID, NooseReplay::formatPlaced);
        ReplayRegistry.registerGlobalEventFormatter(NooseRules.REPLAY_CAUGHT_EVENT, NooseReplay::formatCaught);
        ReplayRegistry.registerGlobalEventFormatter(NooseRules.REPLAY_RESCUED_EVENT, NooseReplay::formatRescued);
        ReplayRegistry.registerGlobalEventFormatter(NooseRules.REPLAY_BROKEN_EVENT, NooseReplay::formatBroken);
    }

    static void recordPlaced(ServerPlayerEntity placer) {
        GameRecordManager.recordItemUse(placer, NooseRules.ITEM_ID, null, null);
    }

    static void recordCaught(ServerWorld world, ServerPlayerEntity victim, @Nullable UUID owner) {
        NbtCompound data = new NbtCompound();
        data.putUuid(VICTIM, victim.getUuid());
        if (owner != null) {
            data.putUuid(OWNER, owner);
        }
        GameRecordManager.recordGlobalEvent(world, NooseRules.REPLAY_CAUGHT_EVENT, victim, data);
    }

    static void recordRescued(ServerWorld world, UUID victim, ServerPlayerEntity rescuer) {
        NbtCompound data = new NbtCompound();
        data.putUuid(VICTIM, victim);
        data.putUuid(RESCUER, rescuer.getUuid());
        GameRecordManager.recordGlobalEvent(world, NooseRules.REPLAY_RESCUED_EVENT, rescuer, data);
    }

    static void recordBroken(ServerWorld world, @Nullable UUID owner, @Nullable ServerPlayerEntity breaker,
                             @Nullable UUID freedVictim) {
        NbtCompound data = new NbtCompound();
        if (owner != null) {
            data.putUuid(OWNER, owner);
        }
        if (breaker != null) {
            data.putUuid(BREAKER, breaker.getUuid());
        }
        if (freedVictim != null) {
            data.putUuid(VICTIM, freedVictim);
        }
        GameRecordManager.recordGlobalEvent(world, NooseRules.REPLAY_BROKEN_EVENT, breaker, data);
    }

    @Nullable
    private static Text formatPlaced(GameRecordEvent event, GameRecordManager.MatchRecord match, ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor")) {
            return null;
        }
        return Text.translatable(PLACED_KEY, name(data.getUuid("actor"), match));
    }

    @Nullable
    private static Text formatCaught(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                     @Nullable ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid(VICTIM) || !data.containsUuid(OWNER)) {
            return null;
        }
        return Text.translatable(CAUGHT_KEY, name(data.getUuid(VICTIM), match), name(data.getUuid(OWNER), match));
    }

    @Nullable
    private static Text formatRescued(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                      @Nullable ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid(VICTIM) || !data.containsUuid(RESCUER)) {
            return null;
        }
        return Text.translatable(RESCUED_KEY, name(data.getUuid(RESCUER), match), name(data.getUuid(VICTIM), match));
    }

    @Nullable
    private static Text formatBroken(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                     @Nullable ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid(OWNER)) {
            return null;
        }
        Text owner = name(data.getUuid(OWNER), match);
        boolean by = data.containsUuid(BREAKER);
        boolean freed = data.containsUuid(VICTIM);
        if (by && freed) {
            return Text.translatable(BROKEN_BY_FREED_KEY, name(data.getUuid(BREAKER), match), owner,
                    name(data.getUuid(VICTIM), match));
        }
        if (by) {
            return Text.translatable(BROKEN_BY_KEY, name(data.getUuid(BREAKER), match), owner);
        }
        if (freed) {
            return Text.translatable(BROKEN_FREED_KEY, owner, name(data.getUuid(VICTIM), match));
        }
        return Text.translatable(BROKEN_KEY, owner);
    }

    private static Text name(UUID player, GameRecordManager.MatchRecord match) {
        return ReplayGenerator.formatPlayerName(player, ReplayGenerator.getPlayerInfoCache(match));
    }
}
