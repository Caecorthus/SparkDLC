package dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class ApprenticeAbilitySupport {
    private ApprenticeAbilitySupport() {
    }

    /**
     * Shared Apprentice Witch activation guard; keeps role and mana checks out of each effect body.
     * 预备魔女能力共用的启用守卫；角色和魔力校验不散落到每个效果体里。
     */
    public static WitchSkillUseResult use(
            WitchSkillUseContext context,
            int manaCost,
            int cooldownTicks,
            String successMessageKey,
            Runnable effect
    ) {
        return activate(context, manaCost, effect,
                () -> WitchSkillUseResult.successAfterActiveWindow(cooldownTicks, successMessageKey));
    }

    /**
     * Charge-based variant (Swift Step, owner D6): the cooldown starts at once and is whatever {@code cooldownAfter}
     * reports after the effect ran, so a remaining charge leaves the skill ready.
     * 充能型变体（滑步，所有者 D6）：冷却立即开始，取效果执行后 {@code cooldownAfter} 给出的值，因此尚有充能时技能保持就绪。
     */
    public static WitchSkillUseResult useCharged(
            WitchSkillUseContext context,
            int manaCost,
            String successMessageKey,
            Runnable effect,
            IntSupplier cooldownAfter
    ) {
        return activate(context, manaCost, effect,
                () -> WitchSkillUseResult.success(cooldownAfter.getAsInt(), successMessageKey));
    }

    private static WitchSkillUseResult activate(WitchSkillUseContext context, int manaCost, Runnable effect,
                                                Supplier<WitchSkillUseResult> afterEffect) {
        if (context.role() != SparkDlcRoles.apprenticeWitch()) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable");
        }
        if (!WitchPlayerComponent.KEY.get(context.player()).spendMana(manaCost)) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.not_enough_mana");
        }
        effect.run();
        return afterEffect.get();
    }
}
