package dev.caecorthus.sparkdlc.voice.hud;

import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerDisguises;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphMarkPlayerComponent;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;

/** Shared apparent identity ordering, matching the existing player appearance helpers. */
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
