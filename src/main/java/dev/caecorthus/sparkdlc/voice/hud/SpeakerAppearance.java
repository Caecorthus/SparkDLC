package dev.caecorthus.sparkdlc.voice.hud;

import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerDisguises;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphMarkPlayerComponent;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;

/**
 * The identity a player currently shows (NoellesRoles Morphling, the Morphling mark, the Coroner disguise), in the
 * order the existing appearance helpers use.
 * 玩家当前显示的身份（NoellesRoles 变形者、变形标记、验尸官伪装），顺序与现有外观辅助类一致。
 */
public final class SpeakerAppearance {
    private SpeakerAppearance() { }

    public static UUID identityOf(PlayerEntity player) {
        var morph = MorphlingPlayerComponent.KEY.get(player);
        if (morph.getMorphTicks() > 0 || morph.corpseMode) return morph.disguise;
        var mark = MorphMarkPlayerComponent.KEY.get(player);
        if (mark.isActive()) return mark.sampleUuid();
        UUID coroner = CoronerDisguises.activeDisguiseUuid(player);
        return coroner == null ? player.getUuid() : coroner;
    }
}
