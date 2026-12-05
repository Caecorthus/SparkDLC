package dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.ApprenticeAbilitySupport;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.util.Identifier;

public final class MightyForceAbility {
    public static final Identifier ID = SparkDLC.id("mighty_force");
    public static final int COLOR = 0x75EDFA;
    public static final int MANA_COST = 60;
    public static final int WINDOW_TICKS = GameConstants.getInTicks(0, 10);
    public static final int COOLDOWN_TICKS = GameConstants.getInTicks(0, 45);
    public static final double KNOCKBACK_STRENGTH = 10.0;
    /**
     * A Mighty Force strike on the body-health pool, vanilla points (owner's damage sheet, 2026-11-30:
     * {@code mighty_force.hit = 30}, 300 body points, on the part the look strikes). / 部位血量池上的一次巨力出拳，原版点数
     * （所有者伤害表，2026-11-30：{@code mighty_force.hit = 30}，即 300 部位点，落在视线所击部位）。
     */
    public static final float HIT_DAMAGE = 30.0F;

    private MightyForceAbility() {
    }

    public static WitchSkillUseResult use(WitchSkillUseContext context) {
        // A misfire under Wathe's PREVENT_GUN_PICKUP setting takes Mighty Force away for the round (owner D5).
        // 在 Wathe 的禁止拾枪设置下误杀好人，会让巨力本局失效（所有者 D5）。
        if (ApprenticePlayerComponent.KEY.get(context.player()).isMightyForceForfeited()) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.mighty_force.forfeited");
        }
        // Inside a Taotie she can never strike (MightyForceCombatService), so refuse before mana is spent.
        // 在饕餮肚子里永远无法出拳（见 MightyForceCombatService），因此在扣魔力之前拒绝。
        if (NoellesTaotieSeekerBridge.isSwallowed(context.player())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable");
        }
        return ApprenticeAbilitySupport.use(
                context,
                MANA_COST,
                COOLDOWN_TICKS,
                "message.sparkdlc.skill.mighty_force.activated",
                () -> WitchPlayerComponent.KEY.get(context.player()).beginMightyForceWindow(WINDOW_TICKS)
        );
    }
}
