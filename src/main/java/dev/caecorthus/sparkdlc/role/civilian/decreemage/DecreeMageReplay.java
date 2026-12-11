package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay of the Decree Mage's decrees: one skill event {@code sparkdlc:decree_mage_cast} per decree that was issued
 * (a refused request records nothing), with the decree's id in {@code decree}. Only keys are stored, so every viewer
 * reads the line and the word in their own language; an event whose decree this build does not know is left out.
 * 律令法师颁布律令的回放：每条被颁布的律令记录一个技能事件 {@code sparkdlc:decree_mage_cast}（被拒绝的请求什么也不记录），律令 id
 * 存于 {@code decree}。只保存键名，因此每位观看者都以自己的语言阅读文案与词语；律令 id 不为当前版本所知的事件不显示。
 */
final class DecreeMageReplay {
    static final String CAST_KEY = "replay.sparkdlc.decree_mage_cast";
    static final String DECREE = "decree";
    private static boolean registered;

    private DecreeMageReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerSkillFormatter(DecreeMageRules.CAST_SKILL_ID,
                (event, match, world) -> format(event, match));
    }

    static void recordCast(ServerPlayerEntity mage, Decree decree) {
        NbtCompound extra = new NbtCompound();
        extra.putString(DECREE, decree.id());
        GameRecordManager.recordSkillUse(mage, DecreeMageRules.CAST_SKILL_ID, null, extra);
    }

    private static @Nullable Text format(GameRecordEvent event, GameRecordManager.MatchRecord match) {
        NbtCompound data = event.data();
        Decree decree = Decree.byId(data.getString(DECREE));
        if (!data.containsUuid("actor") || decree == null) {
            return null;
        }
        return Text.translatable(CAST_KEY, ReplayGenerator.formatPlayerName(data.getUuid("actor"),
                ReplayGenerator.getPlayerInfoCache(match)), Text.translatable(decree.translationKey()));
    }
}
