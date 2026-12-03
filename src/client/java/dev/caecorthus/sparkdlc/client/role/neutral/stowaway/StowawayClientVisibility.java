package dev.caecorthus.sparkdlc.client.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkills;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight.HighlightResult;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/** Preserves the baseline wall hide and gives camouflage precedence over instinct outlines.
 * 保留原有隔墙隐藏，变色时拦截本能描边。 */
public final class StowawayClientVisibility {
    private static final int EXPOSED_COLOR = 0xFF9C9C;

    private StowawayClientVisibility() {}

    public static @Nullable Integer override(@Nullable PlayerEntity viewer, Entity entity) {
        if (viewer == null || viewer == entity || !(entity instanceof PlayerEntity target)
                || !StowawaySkills.livingParticipant(viewer) || !StowawaySkills.active(target)) return null;
        var state = StowawayPlayerComponent.KEY.get(target);
        if (state.exposed() && viewer.canSee(target)) return EXPOSED_COLOR;
        return state.camouflage() != null ? -1 : null;
    }

    static @Nullable HighlightResult highlight(@Nullable PlayerEntity viewer, Entity entity) {
        if (viewer == null || viewer == entity || !(entity instanceof PlayerEntity target)
                || !StowawaySkills.livingParticipant(viewer) || !StowawaySkills.active(target)) return null;
        return viewer.canSee(target) ? null : HighlightResult.skip();
    }
}
