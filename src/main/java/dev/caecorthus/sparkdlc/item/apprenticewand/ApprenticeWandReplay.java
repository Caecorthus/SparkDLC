package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Replay lines of the Apprentice Wand, registered by item id so every other item's formatter is untouched: a cast at a
 * player ("%s cast %s at %s", recorded before its effect; Wathe records a death itself, so a shielded Fireball never
 * reads as a kill) and a cast at no one (a miss, or a field).
 * 见习法杖的回放文本，按物品 id 注册，不影响其他物品的格式器：对玩家的施法（“%s 对 %s 施放了 %s”，在效果之前记录；死亡由 Wathe
 * 自行记录，因此被护盾挡下的火球术不会显示为击杀），以及没有对着人的施法（未命中，或领域）。
 */
public final class ApprenticeWandReplay {
    static final String RECORD_SPELL = "spell";
    static final String RECORD_HIT = "hit";
    static final String HIT_KEY = "replay.item_use.sparkdlc.apprentice_wand.hit";
    static final String CAST_KEY = "replay.item_use.sparkdlc.apprentice_wand.cast";
    private static boolean registered;

    private ApprenticeWandReplay() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ReplayRegistry.registerItemUseFormatter(SparkDlcItems.APPRENTICE_WAND_ID, ApprenticeWandReplay::format);
    }

    @Nullable
    private static Text format(GameRecordEvent event, GameRecordManager.MatchRecord match, ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor")) {
            return null;
        }
        var players = ReplayGenerator.getPlayerInfoCache(match);
        Text actor = ReplayGenerator.formatPlayerName(data.getUuid("actor"), players);
        Text spell = Text.translatable(ApprenticeWandSpellRules.spellNameKey(spellOf(data.getString(RECORD_SPELL))));
        if (data.getBoolean(RECORD_HIT) && data.containsUuid("target")) {
            return Text.translatable(HIT_KEY, actor, ReplayGenerator.formatPlayerName(data.getUuid("target"), players),
                    spell);
        }
        return Text.translatable(CAST_KEY, actor, spell);
    }

    /** The spell a record names; an unknown key reads as the Fireball. / 记录所指的法术；未知键按火球术处理。 */
    static WandSpell spellOf(String key) {
        for (WandSpell spell : WandSpell.all()) {
            if (spell.key().equals(key)) {
                return spell;
            }
        }
        return WandSpell.FIREBALL;
    }
}
