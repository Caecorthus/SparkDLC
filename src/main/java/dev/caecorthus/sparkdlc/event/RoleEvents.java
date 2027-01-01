package dev.caecorthus.sparkdlc.event;

import dev.caecorthus.sparkdlc.role.civilian.accountant.AccountantFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.fruitvendor.FruitVendorFeatureService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecFeatureService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaGunService;
import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaLifecycle;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.component.PerfumerPlayerComponent;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.economy.WitchEconomyService;
import dev.caecorthus.sparkdlc.item.defense.DefenseVialRuntime;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordCombatService;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordDashService;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerCombatService;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyAttendantKit;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyDoors;
import dev.caecorthus.sparkdlc.item.tofana.TofanaProtectionService;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticeFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceCombatService;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererNightVisionService;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererService;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererShopService;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightKillService;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelService;
import dev.caecorthus.sparkdlc.role.civilian.magicapprentice.MagicApprenticeFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFeatureService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerFeatureService;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerFeatureService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaFeatureService;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantFeatureService;
import dev.caecorthus.sparkdlc.role.killer.dio.DioFeatureService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorBlackoutService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorDomainService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorObservationService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorSanityService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorTimeStopService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeRuntime;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerService;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistShopService;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistSkillService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotLifecycle;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorPsychoGazeService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorSkillService;
import dev.caecorthus.sparkdlc.item.noose.NooseService;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService;
import dev.caecorthus.sparkdlc.role.killer.hiro.shop.HiroShopService;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroKillMana;
import dev.caecorthus.sparkdlc.role.killer.hiro.witchification.HiroWitchificationService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterFeatureService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterPeachwoodService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterReplayService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterShopService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSkillService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaDisconnectService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaReplayService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaTerminalService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerRuntime;
import dev.caecorthus.sparkdlc.role.civilian.recruit.RecruitRuntime;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoFeatureService;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.net.SphinxHaoPayloads;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.civilian.noa.NoaFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerShopService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchActiveSkillService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFeatureService;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionFeatureService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerFeatureService;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedFeatureService;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedPromotionService;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaService;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.feature.MurderousWitchFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFeatureService;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderEconomyService;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderEquipmentService;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperFeatureService;
import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkills;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayLoadoutService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySettlement;
import dev.caecorthus.sparkdlc.role.neutral.cat.SchrodingersCatService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathLedger;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetProphecyService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRuntime;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.tarotreader.TarotReaderFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.windspirit.WindSpiritFeatureService;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerFeatureService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenFeatureService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowFeatureService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowWorldFeatureService;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterFeatureService;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlGuards;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperDragLifecycle;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperKnockoutService;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaFeatureService;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurFeatureService;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerFeatureService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsRuntime;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.PoisonApplePlateService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenShopService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianReplayEvents;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetAttackHandlers;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianDecoyBodies;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianRoster;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.skill.WitchSkillAssignmentService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Registers the mod's own roles in listener order. Shared cleanup stays in {@link PlayerRoundReset} so it can run
 * at distinct points in that order without merging listeners.
 * 按监听顺序注册本模组的自有职业。共用的单人清理由 {@link PlayerRoundReset} 负责，各监听器在原位调用，无需合并。
 */
public final class RoleEvents {
    private static boolean registered;

    private RoleEvents() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        registerFeaturesBeforeAssignment();
        RoleAssigned.EVENT.register(RoleEvents::onRoleAssigned);
        TaskComplete.EVENT.register(WitchManaService::onTaskComplete);
        registerFeaturesAfterAssignment();

        registerTaskProgressAndIncome();
        KillPlayer.AFTER.register(WraithConversion::afterKill);
        KillPlayer.AFTER.register(WitchManaService::afterKill);
        KillPlayer.AFTER.register(WitchEconomyService::afterKill);
        KillPlayer.AFTER.register(RoleEvents::updateDominatorAfterKill);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> PlayerRoundReset.afterDeath(victim));

        ResetPlayer.EVENT.register(PlayerRoundReset::resetOwnRoles);
        ServerRoundStart.registerDefault(RoleEvents::onRoundInitialized);
        GameEvents.ON_FINISH_FINALIZE.register(RoleEvents::onRoundFinalized);

        registerFeaturesAfterRoundListeners();
    }

    private static void registerFeaturesBeforeAssignment() {
        JudgeRuntime.register();
        CeremonialSwordCombatService.register();
        CeremonialSwordDashService.register();
        GrandWitchFeatureService.register();
        EmmaLifecycle.register();
        EmmaGunService.register();
        MightyForceCombatService.register();
        FirePokerCombatService.register();
        TofanaProtectionService.register();
        WitchFactionFeatureService.register();
        MurderousWitchFeatureService.register();
        PigGodFeatureService.register();
        PigGodEconomyService.register();
        ProphetRuntime.register();
        ProphetDeathLedger.register();
        ProphetProphecyService.register();
        ProphetEconomyService.register();
        SaintFeatureService.register();
        PerfumerShopService.register();
        PerfumerFeatureService.register();
        PerfumerRuntime.register();
        PerfumerEconomyService.register();
        RecruitRuntime.register();
        AthleteFeatureService.register();
        NoaFeatureService.register();
        NinjaFeatureService.register();
        HunterFeatureService.register();
        OrthopedistSkillService.registerReplayFormatter();
        // The Orthopedist's economy and Exoskeleton shop (owner 2026-11-28): money visibility, then the shop entry.
        // 骨科大夫的经济与外骨骼商店（所有者 2026-11-28）：先是金币可见性，然后是商店条目。
        OrthopedistEconomyService.register();
        OrthopedistShopService.register();
        GuardianAngelFeatureService.register();
        VendettaInteractionService.register();
        VendettaDisconnectService.register();
        VendettaReplayService.register();
        VendettaTerminalService.register();
        KidnapperKnockoutService.register();
        KidnapperDragLifecycle.register();
        // Knockout Drug attack / use lock, server-enforced (both sides). / 迷药的攻击与使用锁，由服务端强制（两端）。
        KidnapperControlGuards.register();
        TarotReaderFeatureService.register();
        BlackRavenFeatureService.register();
        BlackRavenCrowFeatureService.register();
        BlackRavenCrowWorldFeatureService.register();
        BellRingerFeatureService.register();
        TimeStealerFeatureService.register();
        WindSpiritFeatureService.register();
        SaboteurFeatureService.register();
        FocusedFootstepsRuntime.register();
        WitchMaidenShopService.register();
        MiniWitherFeatureService.register();
        WraithLifecycle.register();
        ControlExpertFeatureService.register();
        KnightEconomyService.register();
        KnightFeatureService.register();
        KnightKillService.register();
        KnightDuelService.register();
        DominatorPsychoGazeService.register();
        DominatorForcedShotLifecycle.register();
        SpecterFeatureService.register();
        SpecterSkillService.register();
        SpecterPeachwoodService.register();
        SpecterOtherworldService.register();
        SpecterShopService.register();
        SpecterReplayService.register();
        // The Charon (PR #202): one hub line right after the Specter's services, following role registration order
        // (Specter, Charon, Insider) and leaving the Seeker, Angler, Fiend, Insider run below contiguous.
        // 卡戎（PR #202）：紧随幽魂各服务之后的一行注册中心，与职业注册顺序（幽魂、卡戎、内应）一致，并保持下方搜寻者、钓鱼佬、
        // 魔人、内应这一段连续。
        FerrymanFeatureService.register();
        // 二阶堂希罗 (2026-11-11), right after the Charon's hub line (role registration order): shop, 死亡回归, 魔女化 and the Rope strangle; each service registers its own
        // listeners (role assignment, reset), so this hub needs no further lines for the role.
        // 二阶堂希罗（2026-11-11），紧随卡戎的注册行（与职业注册顺序一致）：商店、死亡回归、魔女化与绳索勒杀；各服务自行注册监听（职业分配、重置），本注册中心无需为该职业
        // 再添加其他行。
        HiroShopService.register();
        HiroReturnService.register();
        HiroWitchificationService.register();
        // Her kill mana (owner 2026-12-14), one KillPlayer.AFTER listener. / 她的击杀魔力（所有者 2026-12-14），一个 AFTER 监听。
        HiroKillMana.register();
        RopeStrangleService.register();
        // Her Noose (owner 2026-12-04), appended after the Rope: placement, catch, strangle, rescue, break, replay lines
        // and its lifecycle listeners. / 她的套绳（所有者 2026-12-04），追加在绳索之后：放置、套住、勒杀、解救、破坏、回放文本及其生命周期监听。
        NooseService.register();
        // 夏目安安 (PR #194): runtime listeners, then its replay formatter (the fork kept it in a shared
        // SparkWitchReplayFormatters class that main does not have). 夏目安安（PR #194）：运行期监听器，然后是回放格式化器
        // （fork 中位于 main 没有的共享 SparkWitchReplayFormatters 类）。
        dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService.register();
        dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeReplay.register();
        // Item lock after a timed-out hypnosis task (both sides). / 催眠任务超时后的物品锁（两端）。
        dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeHypnosisGuards.register();
        SaviorLoadoutService.register();
        SaviorSanityService.register();
        SaviorObservationService.register();
        SaviorBlackoutService.register();
        // The Savior's time-stop mover rule (owner 2026-12-09); it only joins the core's rule list, so no listener
        // order moves. / 救世主的时停可行动规则（所有者 2026-12-09）；只加入核心的规则列表，不改变任何监听器顺序。
        SaviorTimeStopService.register();
        // The Magic Apprentice (owner 2026-12-08), right after the Savior (role registration order); the hub registers
        // its starter wand, coins, spell shop and listRoles category. / 魔法学徒（所有者 2026-12-08），紧随救世主（与职业
        // 注册顺序一致）；注册中心登记其开局法杖、金币、法术商店与 listRoles 分类。
        MagicApprenticeFeatureService.register();
        // The Maid Sakuya (owner 2026-12-08), right after the Magic Apprentice (role registration order); the hub
        // registers her listRoles category, starter revolver, coins, shop and time stop. / 女仆长咲夜（所有者 2026-12-08），
        // 紧随魔法学徒（与职业注册顺序一致）；注册中心登记其 listRoles 分类、开局左轮、金币、商店与时停。
        MaidSakuyaFeatureService.register();
        SeekerFeatureService.register();
        FisherFeatureService.register();
        FiendFeatureService.register();
        InsiderEquipmentService.register();
        InsiderEconomyService.register();
        BlindFeatureService.register();
        AbyssListenerFeatureService.register();
        PotionGunnerFeatureService.register();
        RiftwalkerFeatureService.register();
        BewitchedFeatureService.register();
        ApprenticeFeatureService.register();
        StowawayLoadoutService.register();
        StowawaySkills.register();
        StowawaySettlement.register();
        SchrodingersCatService.register();
        JunkerService.register();
        // BEAR smoke (spike): round-edge clears, expiry and player resyncs. / BEAR 烟雾（原型）：回合节点清除、过期与玩家重新同步。
        dev.caecorthus.sparkdlc.role.civilian.bear.smoke.SmokeCloudLifecycle.register();
        MagicianPlaybackManager.init();
        MagicianReplayEvents.register();
        MagicianPuppetAttackHandlers.register();
    }

    private static void registerFeaturesAfterAssignment() {
        DiscovererService.register();
        // Night Vision key (PR #12): its payload and its cooldown lifecycle, right after the passives.
        // 夜视键（PR #12）：数据包与冷却生命周期，紧随被动之后。
        DiscovererNightVisionService.register();
        DiscovererShopService.register();
        AccountantFeatureService.register();
        // Tono Hanna (PR #212): after the shared RoleAssigned listener above, whose WitchManaService.assignForRole
        // grants her opening mana; her own listener only resets the float component.
        // 远野汉娜（PR #212）：排在上方共享 RoleAssigned 监听器之后，其开局魔力由其中的 WitchManaService.assignForRole
        // 发放；她自己的监听器只重置浮游组件。
        HannaFeatureService.register();
        SpareKeyDoors.register();
        SpareKeyAttendantKit.register();
        // 泽渡可可 (neutral, PR #223): its hub fixes the order of her services. It sits after the shared RoleAssigned
        // listener above, whose WitchManaService.assignForRole turns her mana on; her own listener only resets her
        // component.
        // 泽渡可可（中立，PR #223）：各服务的顺序由其注册中心固定。它排在上方共享 RoleAssigned 监听器之后，其魔力由其中的
        // WitchManaService.assignForRole 开启；她自己的监听器只重置组件。
        KokoFeatureService.register();
        // 犯罪推理学家 (neutral, PR #228): right after 泽渡可可; its win phase is ordered after hers.
        // 犯罪推理学家（中立，PR #228）：紧随泽渡可可；其胜负阶段排在她之后。
        CriminalReasonerRuntime.register();
        // 狮身豪 (Team Jiahao): both C2S payload types, once (idempotent); the server receivers live in its skill services.
        // 狮身豪（嘉豪阵营）：两个 C2S 数据包类型，只注册一次（幂等）；服务端接收器位于其技能服务中。
        SphinxHaoPayloads.registerTypes();
        // Defense Vial (PR #240): its replay lines and the round-edge reset of poured trays.
        // 防御药剂（PR #240）：回放文本，以及回合两端对已倒药托盘的清理。
        DefenseVialRuntime.register();
    }

    private static void registerTaskProgressAndIncome() {
        TaskComplete.EVENT.register((player, taskType) -> GrandWitchActiveSkillService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> WitchEconomyService.onTaskComplete(player));
        // Bewitched promotion progress (C3): counts and enqueues only; the role changes at END_SERVER_TICK.
        // 魔化使晋升进度（C3）：只计数与入队；身份在 END_SERVER_TICK 变更。
        TaskComplete.EVENT.register((player, taskType) -> BewitchedPromotionService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> PigGodEconomyService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> ProphetEconomyService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> SaintEconomyService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> PerfumerEconomyService.onTaskComplete(player));
        TaskComplete.EVENT.register((player, taskType) -> OrthopedistEconomyService.onTaskComplete(player));
    }

    private static void registerFeaturesAfterRoundListeners() {
        // Headset slot round edges (BEAR earplugs, Blind ComTac). / 耳机槽回合节点（BEAR 耳塞、盲人 ComTac）。
        dev.caecorthus.sparkdlc.headset.HeadsetLifecycle.register();
        // BEAR (civilian): its hub fixes the order of the BEAR services; registered before USEC, which stays last.
        // BEAR（平民）：BEAR 各服务的顺序由其注册中心固定；注册在 USEC 之前，USEC 保持最后。
        dev.caecorthus.sparkdlc.role.civilian.bear.BearFeatureService.register();
        // Medium (civilian): its hub fixes the order of the Medium services; registered after BEAR and before USEC,
        // which stays last. / 通灵师（平民）：通灵师各服务的顺序由其注册中心固定；注册在 BEAR 之后、USEC 之前，USEC 保持最后。
        dev.caecorthus.sparkdlc.role.civilian.medium.MediumFeatureService.register();
        // 橘雪莉 (civilian, PR #206): its hub fixes the order of her services; registered after the Medium and before
        // USEC, which stays last. / 橘雪莉（平民，PR #206）：各服务的顺序由其注册中心固定；注册在通灵师之后、USEC 之前，
        // USEC 保持最后。
        dev.caecorthus.sparkdlc.role.civilian.sherry.SherryFeatureService.register();
        // 规划大师 (civilian, PR #219): its hub fixes the order of its services; registered after 橘雪莉 and before USEC,
        // which stays last. / 规划大师（平民，PR #219）：各服务的顺序由其注册中心固定；注册在橘雪莉之后、USEC 之前，USEC
        // 保持最后。
        dev.caecorthus.sparkdlc.role.civilian.planner.PlannerFeatureService.register();
        // 狮身豪 Sphinx Hao (Team Jiahao): its hub fixes the order of its server services (kit, doors, shop, skills);
        // registered after 规划大师 and before USEC, which stays last. / 狮身豪（嘉豪阵营）：各服务端服务（开局物品、门、
        // 商店、技能）的顺序由其注册中心固定；注册在规划大师之后、USEC 之前，USEC 保持最后。
        dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoFeatureService.register();
        // The Sniper (Team Jiahao): its hub fixes the order of its server services (kit, money and shop, the M1903A4's
        // sounds and replay lines, the gun-punishment exemption); registered after 狮身豪 and before USEC, which stays
        // last. / 狙击手（嘉豪阵营）：各服务端服务（开局物品、金钱与商店、M1903A4 音效与回放文本、开枪惩罚豁免）的顺序由其
        // 注册中心固定；注册在狮身豪之后、USEC 之前，USEC 保持最后。
        SniperFeatureService.register();
        // The Fruit Vendor (PR #16): her hub fixes the order of her services (shop and coins, then the banana peel);
        // registered after the Sniper and before USEC, which stays last, so every existing listener keeps its order.
        // 水果贩（PR #16）：各服务（商店与金币，然后是香蕉皮）的顺序由其注册中心固定；注册在狙击手之后、USEC 之前，USEC
        // 保持最后，所有既有监听器的顺序不变。
        FruitVendorFeatureService.register();
        // 巨幕 Dream and the Commander (killers, PR #21): each registers its own listeners; registered after the Fruit
        // Vendor and before USEC, which stays last, so every existing listener keeps its order.
        // 巨幕与指挥官（杀手，PR #21）：各自注册自己的监听器；注册在水果贩之后、USEC 之前，USEC 保持最后，所有既有监听器的
        // 顺序不变。
        dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.register();
        dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole.register();
        // 对立双刃 Rival Blades (neutral, owner 2026-12-08): its hub fixes the order of its services (listRoles category,
        // payloads, pairing and duel state); registered before USEC, which stays last, so every existing listener keeps
        // its order. / 对立双刃（中立，所有者 2026-12-08）：各服务（listRoles 分类、数据包、配对与决斗状态）的顺序由其注册中心
        // 固定；注册在 USEC 之前，USEC 保持最后，所有既有监听器的顺序不变。
        RivalBladesFeatureService.register();
        // 猫娘召唤师 / 猫娘杀手 (killers, owner 2026-12-09): each hub fixes the order of its services (listRoles category,
        // revival, psycho, shop, protection); registered after the Rival Blades and before USEC, which stays last.
        // 猫娘召唤师 / 猫娘杀手（杀手，所有者 2026-12-09）：各服务（listRoles 分类、复活、狂暴、商店、保护）的顺序由各自的注册
        // 中心固定；注册在对立双刃之后、USEC 之前，USEC 保持最后。
        CatNecromancerFeatureService.register();
        CatKillerFeatureService.register();
        // 蕾米莉亚 / 大小姐的仆从 / 恶魔之妹 (owner 2026-12-09, StarRailExpress's Scarlet Devil Mansion roles): each hub fixes
        // the order of its services; registered after the Cat Killer and before USEC, which stays last. The servant's
        // and the sister's hubs end with their protection's classic hook, in that order.
        // 蕾米莉亚 / 大小姐的仆从 / 恶魔之妹（所有者 2026-12-09，残月的红魔馆身份）：各服务的顺序由各自的注册中心固定；注册在猫娘
        // 杀手之后、USEC 之前，USEC 保持最后。仆从与恶魔之妹的注册中心都以各自保护的原模式钩子结尾，顺序如此。
        RemiliaFeatureService.register();
        RemiliaServantFeatureService.register();
        FurandoruFeatureService.register();
        // 布袋鬼 the Sack Ghost (owner 2026-12-09, StarRailExpress's ma_chen_xu): its hub fixes the order of its
        // services; registered after the Devil's Sister and before USEC, which stays last.
        // 布袋鬼（所有者 2026-12-09，残月的 ma_chen_xu）：各服务的顺序由其注册中心固定；注册在恶魔之妹之后、USEC 之前，USEC 保持最后。
        SackGhostFeatureService.register();
        // 野人 (owner 2026-12-09, StarRailExpress's Barbarian): after the Sack Ghost and before USEC,
        // which stays last; the hub ends with its protection's classic hook.
        // 野人（所有者 2026-12-09，残月的野人）：位于布袋鬼之后、USEC 之前，USEC 保持最后；注册中心以其保护的原模式钩子结尾。
        BarbarianFeatureService.register();
        // 特码头 (owner 2026-12-09, StarRailExpress's Tomato Head): after the Barbarian and before USEC, which stays
        // last; its hub fixes the order of its services (the knockback's attack listener comes after every weapon's).
        // 特码头（所有者 2026-12-09，残月的特码头）：位于野人之后、USEC 之前，USEC 保持最后；各服务的顺序由其注册中心固定
        // （击退的攻击监听器排在所有武器之后）。
        TomatoHeadFeatureService.register();
        // 承太郎 Jotaro and 迪奥 Dio (owner 2026-12-09, StarRailExpress's jojo and dio, dealt as a pair by
        // role.DioJotaroPairingService): after the Tomato Head and before USEC, which stays last; Jotaro first, as in
        // the role registration. Each hub fixes the order of its own services.
        // 承太郎与迪奥（所有者 2026-12-09，残月的 jojo 与 dio，由 role.DioJotaroPairingService 成对发放）：位于特码头之后、
        // USEC 之前，USEC 保持最后；与职业注册顺序一致，承太郎在前。各服务的顺序由各自的注册中心固定。
        JotaroFeatureService.register();
        DioFeatureService.register();
        // 神父 (owner 2026-12-09, StarRailExpress's Priest): after Jotaro and Dio and before USEC, which stays last.
        // Its win-check listener has its own phase ahead of every other one, so this place does not order it.
        // 神父（所有者 2026-12-09，残月的神父）：位于承太郎与迪奥之后、USEC 之前，USEC 保持最后。它的胜负判定监听器有自己的阶段并排在
        // 所有其他阶段之前，因此这里的位置并不决定其顺序。
        PriestFeatureService.register();
        // 律令法师 (owner 2026-12-09, StarRailExpress's Decree Mage): after the Priest and before USEC, which
        // stays last; its hub fixes the order of its steps (the marker effect, the cast payload, the domains, the
        // role-skill block of 禁止释放技能).
        // 律令法师（所有者 2026-12-09，残月的律令法师）：位于神父之后、USEC 之前，USEC 保持最后；各步骤的顺序由其注册中心固定
        // （标记效果、施放数据包、领域、“禁止释放技能”的职业技能封锁）。
        DecreeMageFeatureService.register();
        NewYearPigService.register();
        // USEC (police variant): appended last so every existing listener keeps its order; the hub fixes the order of
        // the USEC services. / USEC（警察变体）：追加在最后，使所有既有监听器保持顺序；USEC 各服务的顺序由注册中心固定。
        UsecFeatureService.register();
    }

    private static void onRoleAssigned(PlayerEntity player, @Nullable Role role) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            DominatorForcedShotService.onRoleAssigned(serverPlayer);
            dev.caecorthus.sparkdlc.role.civilian.medium.MediumPlayerComponent.KEY.get(serverPlayer)
                    .assignForRole(role);
            dev.caecorthus.sparkdlc.role.civilian.sherry.SherryComponent.KEY.get(serverPlayer)
                    .assignForRole(role);
            SpecterFeatureService.assignForRole(serverPlayer, role);
            PerfumerPlayerComponent.KEY.get(serverPlayer).clear();
            MagicianPlayerComponent.assignForRole(serverPlayer, role);
            ProphetRuntime.assignForRole(serverPlayer, role);
            ProphetEconomyService.assignForRole(serverPlayer, role);
            WitchSkillAssignmentService.assignForRole(serverPlayer, role);
            WitchManaService.assignForRole(serverPlayer, role);
            WitchFactionFeatureService.assignForRole(serverPlayer, role);
            MurderousWitchFeatureService.assignForRole(serverPlayer, role);
            PigGodEconomyService.assignForRole(serverPlayer, role);
            PigGodFeatureService.grantLateRevolver(serverPlayer, role);
            SaintFeatureService.assignForRole(serverPlayer, role);
            PerfumerEconomyService.assignForRole(serverPlayer, role);
            NinjaFeatureService.assignForRole(serverPlayer, role);
            OrthopedistSkillService.assignForRole(serverPlayer, role);
            OrthopedistEconomyService.assignForRole(serverPlayer, role);
            DominatorSkillService.assignForRole(serverPlayer, role);
            SaviorDomainService.assignForRole(serverPlayer, role);
            if (!GuardianAngelRules.isGuardianAngel(role)) {
                GuardianAngelFeatureService.detachPlayer(serverPlayer);
            }
        }
    }

    private static void updateDominatorAfterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
            Identifier deathReason) {
        // A death the Last Stand trait intercepted is not a death: no use for the killer, and a revived Dominator
        // keeps uses and mark (Time Stealer / Seeker precedent). / 被背水一战词条拦截的死亡不算死亡：击杀者不加次数，
        // 复活的支配者保留次数与标记（窃时者、搜寻者先例）。
        if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            DominatorSkillService.afterKill(victim, killer, deathReason);
        }
    }

    private static void onRoundInitialized(ServerWorld serverWorld, GameWorldComponent gameComponent) {
        WraithConversion.beginRound(serverWorld, gameComponent.getAllPlayers().size());
        PigGodFeatureService.grantStarterRevolvers(serverWorld, gameComponent);
        MagicianRoster.captureAll(serverWorld);
        clearRoundWindows(serverWorld);
    }

    private static void onRoundFinalized(World world, GameWorldComponent gameComponent) {
        if (world instanceof ServerWorld serverWorld) {
            // Round end clears only the own roles' runtime state; role maps and other mods remain owned by wathe.
            // 回合结束只清理本模组职业的运行态，身份表和其他模组状态仍由 wathe 自己管理。
            WitchWorldComponent.KEY.get(serverWorld).clearRoundState();
            FirePokerFallAttributionService.clearAll();
            clearRoundWindows(serverWorld);
            WraithLifecycle.clearRoundState(serverWorld);
            PoisonApplePlateService.clearLoadedPlates();
            MagicianPlaybackManager.clearAll();
            MagicianDecoyBodies.clear();
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                PlayerRoundReset.onRoundFinalized(player);
            }
        }
    }

    // Neither the Otherworld nor the vote may carry over if a round skipped finalization.
    // 即使上局跳过收尾，里世界和投票窗口也不能带入新一局。
    private static void clearRoundWindows(ServerWorld world) {
        SpecterOtherworldComponent.KEY.get(world).clear();
        dev.caecorthus.sparkdlc.role.civilian.medium.MediumSeanceComponent.KEY.get(world).clear();
    }
}
