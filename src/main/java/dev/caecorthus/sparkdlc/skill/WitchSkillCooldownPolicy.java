package dev.caecorthus.sparkdlc.skill;

import dev.caecorthus.sparkdlc.skill.api.WitchSkillDefinition;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;

final class WitchSkillCooldownPolicy {
    private WitchSkillCooldownPolicy() {
    }

    /** The registered duration is a floor. Only the accepted use can request a later start.
     * 注册时长是下限。只有施放成功的技能才能要求延后起算。 */
    static void afterUse(WitchPlayerComponent component, WitchSkillDefinition skill, WitchSkillUseResult result) {
        int ticks = Math.max(skill.cooldownTicks(), result.cooldownTicks());
        if (result.deferCooldownUntilActiveWindowEnds()) {
            component.deferCooldownUntilActiveWindowEnds(ticks);
        } else {
            component.setCooldownTicks(ticks);
        }
    }
}
