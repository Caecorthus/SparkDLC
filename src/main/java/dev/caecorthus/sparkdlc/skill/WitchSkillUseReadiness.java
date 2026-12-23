package dev.caecorthus.sparkdlc.skill;

import dev.caecorthus.sparkdlc.skill.api.WitchSkillDefinition;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchActiveSkillService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

final class WitchSkillUseReadiness {
    private WitchSkillUseReadiness() {
    }

    /** Only an unknown skill clears state, and only after all higher-priority refusals have passed.
     * 只有未注册的技能会清理状态，且必须先通过优先级更高的检查。 */
    static @Nullable Refusal refusal(@Nullable Role role, WitchPlayerComponent component,
                                     @Nullable Identifier skillId, @Nullable WitchSkillDefinition skill) {
        if (skillId == null) {
            return new Refusal("message.sparkdlc.skill.no_skill", false);
        }
        if (GrandWitchActiveSkillService.CEREMONIAL_SWORD_SKILL_ID.equals(skillId)
                && WitchFactionRules.isGrandWitch(role)
                && !component.hasUnlockedGrandWitchCeremonialSword()) {
            return new Refusal("message.sparkdlc.skill.ceremonial_sword.locked", false,
                    component.getGrandWitchCeremonialSwordTasks(), GrandWitchRules.CEREMONIAL_SWORD_UNLOCK_TASKS);
        }
        int cooldown = component.getCooldownTicks();
        if (cooldown > 0) {
            return cooldownRefusal(cooldown);
        }
        if (component.hasDeferredCooldown()) {
            return cooldownRefusal(component.getActiveSkillWindowTicks());
        }
        if (skill == null) {
            return new Refusal("message.sparkdlc.skill.unknown", true);
        }
        return null;
    }

    private static Refusal cooldownRefusal(int ticks) {
        return new Refusal("message.sparkdlc.skill.cooldown", false, Math.ceil(Math.max(0, ticks) / 20.0));
    }

    record Refusal(String messageKey, boolean clearComponent, Object... messageArgs) {}
}
