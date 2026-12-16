package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Operators' objectives: one global event for each dead one released and each keepsake offered, naming
 * the Operator, and one for the finale. Only ids are stored, so every viewer reads the lines in their own language.
 * 干员目标的回放：每超度一名亡魂、每供上一件信物各记录一个全局事件并写明是哪名干员，终幕再记录一个。只保存 id，因此每位观看者都以
 * 自己的语言阅读。
 */
final class RainVillageReplay {
    private static final Identifier RELEASED = SparkDLC.id("rain_village_released");
    private static final Identifier OFFERED = SparkDLC.id("rain_village_offered");
    private static final Identifier FINALE = SparkDLC.id("rain_village_finale");
    private static final String RELIC_KEY = "relic";

    private RainVillageReplay() {
    }

    static void register() {
        ReplayRegistry.registerGlobalEventFormatter(RELEASED, (event, match, world) -> {
            RainVillageRelic relic = RainVillageRelic.byId(event.data().getString(RELIC_KEY));
            return relic == null ? null : Text.translatable("replay.global.sparkdlc.rain_village_released",
                    actor(event, match), Text.translatable(relic.deadKey()), Text.translatable(relic.nameKey()));
        });
        ReplayRegistry.registerGlobalEventFormatter(OFFERED, (event, match, world) -> {
            RainVillageRelic relic = RainVillageRelic.byId(event.data().getString(RELIC_KEY));
            return relic == null ? null : Text.translatable("replay.global.sparkdlc.rain_village_offered",
                    actor(event, match), Text.translatable(relic.nameKey()));
        });
        ReplayRegistry.registerGlobalEventFormatter(FINALE,
                (event, match, world) -> Text.translatable("replay.global.sparkdlc.rain_village_finale"));
    }

    static void recordReleased(ServerPlayerEntity operator, RainVillageRelic relic) {
        record(operator.getServerWorld(), RELEASED, operator, relic);
    }

    static void recordOffered(ServerPlayerEntity operator, RainVillageRelic relic) {
        record(operator.getServerWorld(), OFFERED, operator, relic);
    }

    static void recordFinale(ServerWorld world) {
        record(world, FINALE, null, null);
    }

    private static void record(ServerWorld world, Identifier event, @Nullable ServerPlayerEntity actor,
                               @Nullable RainVillageRelic relic) {
        NbtCompound data = new NbtCompound();
        if (relic != null) {
            data.putString(RELIC_KEY, relic.id());
        }
        GameRecordManager.recordGlobalEvent(world, event, actor, data);
    }

    private static Text actor(GameRecordEvent event, GameRecordManager.MatchRecord match) {
        return ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                ReplayGenerator.getPlayerInfoCache(match));
    }
}
