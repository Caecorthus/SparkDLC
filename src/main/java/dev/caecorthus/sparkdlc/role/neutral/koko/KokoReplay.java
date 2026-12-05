package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveEndS2CPayload;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay for Koko: skill events under her role id, one action name each plus plain data (a game kind's wire id, a
 * result byte, a traffic amount, a player UUID), never a server-resolved string, so every viewer reads the line in
 * their own language.
 * <ul>
 *   <li>{@code stream_start}: the minigame and whether it was hard (cheered).</li>
 *   <li>{@code stream_end}: the result ({@code KokoLiveEndS2CPayload.RESULT_*}) and the traffic it paid; an event with
 *   no result (recorded before the rework) reads as the plain "stream ended" line.</li>
 *   <li>{@code corpse_stream}: the dead player's UUID itself (the body's owner may be offline, so Wathe's
 *   {@code target} player cannot carry it).</li>
 *   <li>{@code lightstick}: she used it and is cheered.</li>
 *   <li>{@code split_screen}: a holder (anyone, recorded under her role id because it is her item) slipped one to the
 *   player in Wathe's {@code target}.</li>
 * </ul>
 * 可可的回放：以其职业 id 记录的技能事件，每条只保存一个动作名与纯数据（小游戏的线上 id、结果字节、流量数值、玩家 UUID），
 * 从不保存服务端解析好的字符串，因此每位观看者都以自己的语言阅读。{@code stream_start}：小游戏种类与是否困难（应援）。
 * {@code stream_end}：结果（{@code KokoLiveEndS2CPayload.RESULT_*}）与获得的流量；没有结果的事件（重做之前记录的）显示为普通的
 * “直播结束”。{@code corpse_stream}：自行保存死者的 UUID（尸体的主人可能已离线，Wathe 的 {@code target} 玩家参数带不了它）。
 * {@code lightstick}：她用了应援棒，获得应援标记。{@code split_screen}：某位持有者（任何人；因为是她的物品，所以记在她的职业
 * id 下）把小分屏塞给了 Wathe {@code target} 中的玩家。
 */
final class KokoReplay {
    private static final String ACTION = "action";
    private static final String CORPSE = "corpse";
    private static final String GAME = "game";
    private static final String HARD = "hard";
    private static final String RESULT = "result";
    private static final String TRAFFIC = "traffic";
    private static final String TARGET = "target";
    private static final String STREAM_START = "stream_start";
    private static final String STREAM_END = "stream_end";
    private static final String CORPSE_STREAM = "corpse_stream";
    private static final String LIGHTSTICK = "lightstick";
    private static final String SPLIT_SCREEN = "split_screen";
    private static final String KEY_PREFIX = "replay.skill.sparkdlc.koko.";
    private static boolean registered;

    private KokoReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(KokoRules.ROLE_ID, KokoReplay::format);
    }

    static void recordStreamStart(ServerPlayerEntity koko, KokoLiveGameKind kind, boolean hard) {
        NbtCompound data = action(STREAM_START);
        data.putInt(GAME, kind.wire());
        data.putBoolean(HARD, hard);
        GameRecordManager.recordSkillUse(koko, KokoRules.ROLE_ID, null, data);
    }

    static void recordStreamEnd(ServerPlayerEntity koko, byte result, int traffic) {
        NbtCompound data = action(STREAM_END);
        data.putByte(RESULT, result);
        data.putInt(TRAFFIC, traffic);
        GameRecordManager.recordSkillUse(koko, KokoRules.ROLE_ID, null, data);
    }

    static void recordCorpseStream(ServerPlayerEntity koko, @Nullable UUID corpseOwner) {
        NbtCompound data = action(CORPSE_STREAM);
        if (corpseOwner != null) {
            data.putUuid(CORPSE, corpseOwner);
        }
        GameRecordManager.recordSkillUse(koko, KokoRules.ROLE_ID, null, data);
    }

    static void recordLightstick(ServerPlayerEntity koko) {
        GameRecordManager.recordSkillUse(koko, KokoRules.ROLE_ID, null, action(LIGHTSTICK));
    }

    static void recordSplitScreen(ServerPlayerEntity giver, ServerPlayerEntity target) {
        GameRecordManager.recordSkillUse(giver, KokoRules.ROLE_ID, target, action(SPLIT_SCREEN));
    }

    private static NbtCompound action(String action) {
        NbtCompound data = new NbtCompound();
        data.putString(ACTION, action);
        return data;
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                         ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor")) {
            return null;
        }
        var players = ReplayGenerator.getPlayerInfoCache(match);
        Text actor = ReplayGenerator.formatPlayerName(data.getUuid("actor"), players);
        String action = data.getString(ACTION);
        return switch (action) {
            case CORPSE_STREAM -> data.containsUuid(CORPSE)
                    ? Text.translatable(KEY_PREFIX + "corpse_stream", actor,
                    ReplayGenerator.formatPlayerName(data.getUuid(CORPSE), players))
                    : Text.translatable(KEY_PREFIX + "corpse_stream_unknown", actor);
            case STREAM_START -> {
                KokoLiveGameKind kind = data.contains(GAME) ? kindOf(data.getInt(GAME)) : null;
                if (kind == null) {
                    yield Text.translatable(KEY_PREFIX + "stream_start_unknown", actor);
                }
                yield Text.translatable(KEY_PREFIX + (data.getBoolean(HARD) ? "stream_start_hard" : "stream_start"),
                        actor, Text.translatable(kind.translationKey()));
            }
            case STREAM_END -> formatEnd(data, actor);
            case SPLIT_SCREEN -> data.containsUuid(TARGET)
                    ? Text.translatable(KEY_PREFIX + "split_screen", actor,
                    ReplayGenerator.formatPlayerName(data.getUuid(TARGET), players))
                    : Text.translatable(KEY_PREFIX + "split_screen_unknown", actor);
            case LIGHTSTICK -> Text.translatable(KEY_PREFIX + action, actor);
            default -> null;
        };
    }

    private static Text formatEnd(NbtCompound data, Text actor) {
        if (!data.contains(RESULT)) {
            return Text.translatable(KEY_PREFIX + "stream_end", actor);
        }
        int traffic = data.getInt(TRAFFIC);
        return switch (data.getByte(RESULT)) {
            case KokoLiveEndS2CPayload.RESULT_SUCCESS ->
                    Text.translatable(KEY_PREFIX + "stream_success", actor, traffic);
            case KokoLiveEndS2CPayload.RESULT_FAILURE ->
                    Text.translatable(KEY_PREFIX + "stream_failure", actor, traffic);
            case KokoLiveEndS2CPayload.RESULT_CLOSED -> Text.translatable(KEY_PREFIX + "stream_closed", actor);
            case KokoLiveEndS2CPayload.RESULT_ABORTED -> Text.translatable(KEY_PREFIX + "stream_aborted", actor);
            default -> Text.translatable(KEY_PREFIX + "stream_end", actor);
        };
    }

    /** By explicit wire id, never by ordinal; null for an unknown one. / 按显式线上 id 查找，从不用序号；未知时为 null。 */
    private static @Nullable KokoLiveGameKind kindOf(int wire) {
        for (KokoLiveGameKind kind : KokoLiveGameKind.values()) {
            if (kind.wire() == wire) {
                return kind;
            }
        }
        return null;
    }
}
