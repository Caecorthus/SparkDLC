package dev.caecorthus.sparkdlc.skill;

import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaRules;
import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaSkillService;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillDefinition;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.ApprenticeAbilityCatalog;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.clairvoyance.ClairvoyanceAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.healing.HealingAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.murdersense.MurderSenseAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.swiftstep.SwiftStepAbility;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayRules;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayService;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodSkillService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRules;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperDragService;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperRules;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaSkillService;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoService;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenPerceptionPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenSkillService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsSkillService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerRules;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.shriek.WardensShriekService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.sabbath.WitchesSabbathService;

public final class BuiltInWitchSkills {
    private static boolean registered;

    private BuiltInWitchSkills() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WitchSkillRegistry.register(new WitchSkillDefinition(
                WitchFactorService.SKILL_ID,
                0xEADEF6,
                1,
                0,
                WitchFactorService.COOLDOWN_TICKS,
                WitchFactorService.MANA_COST,
                context -> WitchFactionRules.isGrandWitch(context.role()),
                WitchFactorService::use
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                EmmaRules.SKILL_ID, EmmaRules.COLOR, 1, 0, EmmaRules.COOLDOWN_TICKS,
                EmmaRules.MANA_COST, context -> EmmaRules.isEmma(context.role()), EmmaSkillService::useSkill
        ));
        registerApprenticeAbility(
                MightyForceAbility.ID,
                MightyForceAbility.COLOR,
                MightyForceAbility.COOLDOWN_TICKS,
                MightyForceAbility.MANA_COST,
                MightyForceAbility::use
        );
        registerApprenticeAbility(
                SwiftStepAbility.ID,
                SwiftStepAbility.COLOR,
                SwiftStepAbility.COOLDOWN_TICKS,
                SwiftStepAbility.MANA_COST,
                SwiftStepAbility::use
        );
        registerApprenticeAbility(
                MurderSenseAbility.ID,
                MurderSenseAbility.COLOR,
                MurderSenseAbility.COOLDOWN_TICKS,
                MurderSenseAbility.MANA_COST,
                MurderSenseAbility::use
        );
        registerApprenticeAbility(
                HealingAbility.ID,
                HealingAbility.COLOR,
                HealingAbility.COOLDOWN_TICKS,
                HealingAbility.MANA_COST,
                HealingAbility::use
        );
        registerApprenticeAbility(
                ClairvoyanceAbility.ID,
                ClairvoyanceAbility.SELF_COLOR,
                ClairvoyanceAbility.COOLDOWN_TICKS,
                ClairvoyanceAbility.MANA_COST,
                ClairvoyanceAbility::use
        );
        WitchSkillRegistry.register(new WitchSkillDefinition(
                PigGodRules.PIG_CHASE_ID,
                PigGodRules.COLOR,
                1,
                0,
                PigGodRules.COOLDOWN_TICKS,
                0,
                context -> context.role() == dev.caecorthus.sparkdlc.SparkDlcRoles.pigGod(),
                PigGodSkillService::use
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                ProphetRules.PROPHECY_ID,
                ProphetRules.ROLE_COLOR,
                1,
                ProphetRules.PROPHECY_INITIAL_COOLDOWN_TICKS,
                ProphetRules.PROPHECY_COOLDOWN_TICKS,
                0,
                context -> ProphetRules.isProphet(context.role()),
                // Prophecy runs only through its own request/session packets; the generic skill packet is refused.
                // 预言只走自己的请求/会话数据包；通用技能包一律拒绝。
                context -> WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable")
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                MurderousWitchDeathRayRules.DEATH_RAY_ID,
                MurderousWitchDeathRayRules.COLOR,
                1,
                MurderousWitchDeathRayRules.INITIAL_COOLDOWN_TICKS,
                MurderousWitchDeathRayRules.COOLDOWN_TICKS,
                MurderousWitchDeathRayRules.MANA_COST,
                context -> MurderousWitchDeathRayRules.canSelect(context.role()),
                MurderousWitchDeathRayService::use
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                NinjaRules.PARRY_SKILL_ID,
                NinjaRules.COLOR,
                1,
                NinjaRules.PARRY_INITIAL_COOLDOWN_TICKS,
                NinjaRules.PARRY_COOLDOWN_TICKS,
                0,
                context -> NinjaRules.isNinja(context.role()),
                NinjaSkillService::use
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                KidnapperRules.DRAG_BODY_SKILL_ID,
                KidnapperRules.COLOR,
                1,
                0,
                0,
                0,
                context -> KidnapperRules.isKidnapper(context.role()),
                KidnapperDragService::use
        ));
        WitchSkillRegistry.register(new WitchSkillDefinition(
                BlackRavenRules.PERCEPTION_SKILL_ID,
                BlackRavenRules.COLOR,
                1,
                BlackRavenRules.PERCEPTION_INITIAL_COOLDOWN_TICKS,
                BlackRavenRules.PERCEPTION_COOLDOWN_TICKS,
                0,
                context -> BlackRavenRules.isBlackRaven(context.role()),
                BlackRavenSkillService::use
        ), player -> BlackRavenPerceptionPlayerComponent.KEY.get(player).activeTicks());
        WitchSkillRegistry.register(new WitchSkillDefinition(
                FocusedFootstepsRules.SKILL_ID,
                WitchMaidenRules.COLOR,
                1,
                FocusedFootstepsRules.INITIAL_COOLDOWN_TICKS,
                FocusedFootstepsRules.COOLDOWN_TICKS,
                0,
                context -> WitchMaidenRules.isWitchMaiden(context.role()),
                FocusedFootstepsSkillService::use
        ));
        // Exact-role selector: the Bell Ringer is on the shared-skill whitelist, so any looser selector would
        // leak other skills onto it. Presented only by the bottom-right skill HUD, never the witch panel.
        // 精确职业选择器：敲钟人位于共享技能白名单中，更宽松的选择器会把其他技能漏给它；
        // 仅由右下角技能 HUD 展示，绝不进入魔女技能面板。
        WitchSkillRegistry.register(new WitchSkillDefinition(
                BellRingerRules.ECHO_SKILL_ID,
                BellRingerRules.COLOR,
                1,
                BellRingerRules.ECHO_INITIAL_COOLDOWN_TICKS,
                BellRingerRules.ECHO_COOLDOWN_TICKS,
                0,
                context -> BellRingerRules.isBellRinger(context.role()),
                BellRingerEchoService::use
        ));
        // Exact-role selector, like the Bell Ringer: the Abyss Listener is on the shared-skill whitelist, so a looser
        // selector would leak other skills onto it. Presented by the bottom-right skill HUD and, as the role's own
        // skill (D13, via its accomplice-variant hooks), by the witch skills panel.
        // 与敲钟人相同的精确职业选择器：聆渊者位于共享技能白名单中，更宽松的选择器会把其他技能漏给它；
        // 由右下角技能 HUD 展示，并作为本职业自有技能（D13，经由其特殊共犯回调）进入魔女技能面板。
        WitchSkillRegistry.register(new WitchSkillDefinition(
                AbyssListenerRules.SHRIEK_SKILL_ID,
                AbyssListenerRules.COLOR,
                1,
                AbyssListenerRules.SHRIEK_INITIAL_COOLDOWN_TICKS,
                AbyssListenerRules.SHRIEK_COOLDOWN_TICKS,
                AbyssListenerRules.SHRIEK_MANA_COST,
                context -> AbyssListenerRules.isAbyssListener(context.role()),
                WardensShriekService::use
        ));
        // Exact-role selector, like the Bell Ringer: the Riftwalker is on the shared-skill whitelist, so a looser
        // selector would leak other skills onto it. 150 mana and a 30 s cooldown (owner 2026-10-05). Presented by the
        // bottom-right skill HUD and, as the role's own skill (AGENTS.md panel rule, via its variant hooks), by the panel.
        // 与敲钟人相同的精确职业选择器：隙行者位于共享技能白名单中，更宽松的选择器会把其他技能漏给它。消耗 150 魔力，
        // 冷却 30 秒（所有者 2026-10-05）。由右下角技能 HUD 展示，并作为本职业自有技能（AGENTS.md 面板规则，经由其特殊共犯回调）进入魔女技能面板。
        WitchSkillRegistry.register(new WitchSkillDefinition(
                RiftwalkerRules.SABBATH_SKILL_ID,
                RiftwalkerRules.COLOR,
                1,
                RiftwalkerRules.SABBATH_INITIAL_COOLDOWN_TICKS,
                RiftwalkerRules.SABBATH_COOLDOWN_TICKS,
                RiftwalkerRules.SABBATH_MANA_COST,
                context -> RiftwalkerRules.isRiftwalker(context.role()),
                WitchesSabbathService::use
        ));
        // 巨幕 Dream's brew (PR #21): appended last, since the registry iterates in insertion order.
        // 巨幕的酿造（PR #21）：追加在最后，因为注册表按插入顺序遍历。
        WitchSkillRegistry.register(new WitchSkillDefinition(
                dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.BREW,
                0x4EBA12, 1, 0, 1200, 0,
                context -> dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.ID.equals(context.role().identifier()),
                context -> dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.brew(context.player())
                        ? dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult.success(1200, "message.sparkdlc.dream.brewed")
                        : dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult.fail("message.sparkdlc.dream.brew_failed")
        ));
    }

    private static void registerApprenticeAbility(
            net.minecraft.util.Identifier id,
            int color,
            int cooldownTicks,
            int manaCost,
            java.util.function.Function<dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext, dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult> useHandler
    ) {
        WitchSkillRegistry.register(new WitchSkillDefinition(
                id,
                color,
                1,
                ApprenticeAbilityCatalog.INITIAL_COOLDOWN_TICKS,
                cooldownTicks,
                manaCost,
                context -> context.role() == dev.caecorthus.sparkdlc.SparkDlcRoles.apprenticeWitch(),
                useHandler
        ));
    }
}
