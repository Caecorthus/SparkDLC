package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;

import dev.caecorthus.sparkdlc.faction.api.FactionCapabilities;
import dev.caecorthus.sparkdlc.faction.api.FactionDefinition;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionRoleDefinition;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.fruitvendor.FruitVendorRules;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.role.civilian.accountant.AccountantRules;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteRules;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearRules;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerRules;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightRules;
import dev.caecorthus.sparkdlc.role.civilian.magicapprentice.MagicApprenticeRules;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroRules;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaRules;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaRules;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumRules;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerRules;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertRules;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererRules;
import dev.caecorthus.sparkdlc.role.civilian.emma.EmmaRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRole;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistRules;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerRules;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodRules;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRules;
import dev.caecorthus.sparkdlc.role.civilian.recruit.RecruitRules;
import dev.caecorthus.sparkdlc.role.civilian.noa.NoaRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.tarotreader.TarotReaderRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaRole;
import dev.caecorthus.sparkdlc.role.civilian.windspirit.WindSpiritRole;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroRules;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperRules;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianConstants;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRole;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.neutral.cat.SchrodingersCatRules;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanSettlement;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.JiahaoThirdFactionLineup;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRules;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayRules;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithRole;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerRole;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerRules;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedRole;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedRules;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserRole;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerRole;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerRules;
import dev.caecorthus.sparkdlc.faction.witch.WitchWinConditions;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleAppearanceCondition;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.util.Identifier;

import java.util.List;
import dev.caecorthus.sparkdlc.faction.witch.WitchThirdFactionLineup;

/**
 * Internal owner for the registration of the mod's own roles and factions; SparkDlcRoles remains the facade in front
 * of it. / 本模组自有职业与阵营注册的内部归属；SparkDlcRoles 继续作为其门面。
 */
public final class SparkDlcRoleRegistry {
    public static final Identifier EMMA_ID = EmmaRules.ROLE_ID;
    public static final Identifier GRAND_WITCH_ID = SparkDLC.id("grand_witch");
    public static final Identifier ACCOMPLICE_ID = SparkDLC.id("accomplice");
    public static final Identifier APPRENTICE_WITCH_ID = SparkDLC.id("apprentice_witch");
    public static final Identifier MURDEROUS_WITCH_ID = SparkDLC.id("murderous_witch");
    public static final Identifier PIG_GOD_ID = SparkDLC.id("pig_god");
    public static final Identifier PROPHET_ID = ProphetRules.ROLE_ID;
    public static final Identifier SAINT_ID = SaintRules.SAINT_ROLE_ID;
    public static final Identifier PERFUMER_ID = SparkDLC.id("perfumer");
    public static final Identifier NINJA_ID = NinjaRules.ROLE_ID;
    public static final Identifier BLACK_RAVEN_ID = BlackRavenRules.ROLE_ID;
    public static final Identifier HUNTER_ID = HunterRules.ROLE_ID;
    public static final Identifier ORTHOPEDIST_ID = OrthopedistRules.ROLE_ID;
    public static final Identifier KIDNAPPER_ID = KidnapperRules.ROLE_ID;
    public static final Identifier MAGICIAN_ID = SparkDLC.id("magician");
    public static final Identifier TAROT_READER_ID = SparkDLC.id("tarot_reader");
    public static final Identifier WRAITH_ID = SparkDLC.id("wraith");
    public static final Identifier OPERATOR_ID = SparkDLC.id("operator");
    public static final Identifier VENGEFUL_SPIRIT_ID = SparkDLC.id("vengeful_spirit");
    public static final Identifier WIND_SPIRIT_ID = WindSpiritRole.ID;
    public static final Identifier GUARDIAN_ANGEL_ID = GuardianAngelRole.ID;
    public static final Identifier VENDETTA_ID = VendettaRole.ID;
    public static final Identifier SABOTEUR_ID = SaboteurRole.ID;
    public static final Identifier WITCH_MAIDEN_ID = WitchMaidenRules.ROLE_ID;
    public static final Identifier CURSER_ID = CurserRole.ID;
    public static final Identifier BELL_RINGER_ID = BellRingerRules.ROLE_ID;
    public static final Identifier TIME_STEALER_ID = TimeStealerRules.ROLE_ID;
    public static final Identifier JUDGE_ID = JudgeRules.ROLE_ID;
    public static final Identifier CONTROL_EXPERT_ID = ControlExpertRules.ROLE_ID;
    public static final Identifier SEEKER_ID = SeekerRules.ROLE_ID;
    public static final Identifier FISHER_ID = FisherRules.ROLE_ID;
    public static final Identifier BLIND_ID = BlindRules.ROLE_ID;
    public static final Identifier FIEND_ID = FiendRules.ROLE_ID;
    public static final Identifier STOWAWAY_ID = StowawayRules.ROLE_ID;
    public static final Identifier SCHRODINGERS_CAT_ID = SchrodingersCatRules.ROLE_ID;
    public static final Identifier CRIMINAL_REASONER_ID = CriminalReasonerRules.ROLE_ID;
    public static final Identifier INSIDER_ID = InsiderRules.ROLE_ID;
    public static final Identifier SNIPER_ID = SniperRules.ROLE_ID;
    public static final Identifier ABYSS_LISTENER_ID = AbyssListenerRules.ROLE_ID;
    public static final Identifier POTION_GUNNER_ID = PotionGunnerRules.ROLE_ID;
    public static final Identifier RIFTWALKER_ID = RiftwalkerRules.ROLE_ID;
    public static final Identifier BEWITCHED_ID = BewitchedRules.ROLE_ID;
    public static final Identifier USEC_ID = UsecRules.ROLE_ID;
    public static final Identifier KNIGHT_ID = KnightRules.ROLE_ID;
    public static final Identifier SAVIOR_ID = SaviorRules.ROLE_ID;
    public static final Identifier MAGIC_APPRENTICE_ID = MagicApprenticeRules.ROLE_ID;
    public static final Identifier MAID_SAKUYA_ID = MaidSakuyaRules.ROLE_ID;
    public static final Identifier RIVAL_BLADES_ID = RivalBladesRules.ROLE_ID;
    public static final Identifier CAT_NECROMANCER_ID = CatNecromancerRules.ROLE_ID;
    public static final Identifier CAT_KILLER_ID = CatKillerRules.ROLE_ID;
    public static final Identifier REMILIA_ID = RemiliaRules.ROLE_ID;
    public static final Identifier REMILIA_SERVANT_ID = RemiliaServantRules.ROLE_ID;
    public static final Identifier FURANDORU_ID = FurandoruRules.ROLE_ID;
    public static final Identifier SACK_GHOST_ID = SackGhostRules.ROLE_ID;
    public static final Identifier BARBARIAN_ID = BarbarianRules.ROLE_ID;
    public static final Identifier TOMATO_HEAD_ID = TomatoHeadRules.ROLE_ID;
    public static final Identifier JOTARO_ID = JotaroRules.ROLE_ID;
    public static final Identifier DIO_ID = DioRules.ROLE_ID;
    public static final Identifier PRIEST_ID = PriestRules.ROLE_ID;
    public static final Identifier DECREE_MAGE_ID = DecreeMageRules.ROLE_ID;
    public static final Identifier FERRYMAN_ID = FerrymanRules.ROLE_ID;
    public static final Identifier LOST_SOUL_ID = SparkDLC.id("lost_soul");
    public static final Identifier LONE_WALKER_ID =
            dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules.ROLE_ID;
    public static final Identifier RECRUIT_ID = RecruitRules.ROLE_ID;
    public static final Identifier ATHLETE_ID = AthleteRules.ROLE_ID;
    public static final Identifier DISCOVERER_ID = DiscovererRules.ROLE_ID;
    public static final Identifier NOA_ID = NoaRules.ROLE_ID;
    public static final Identifier RAGPICKER_ID = JunkerRules.ROLE_ID;
    public static final Identifier DOMINATOR_ID = DominatorRules.ROLE_ID;
    public static final Identifier ACCOUNTANT_ID = AccountantRules.ROLE_ID;
    public static final Identifier NATSUME_ID =
            dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules.ROLE_ID;
    public static final Identifier BEAR_ID = BearRules.ROLE_ID;
    public static final Identifier SPECTER_ID = SpecterRules.ROLE_ID;
    public static final Identifier MEDIUM_ID = MediumRules.ROLE_ID;
    public static final Identifier HANNA_ID = HannaRules.ROLE_ID;
    public static final Identifier SHERRY_ID = SherryRules.ROLE_ID;
    public static final Identifier NIKAIDO_HIRO_ID = HiroRules.ROLE_ID;
    public static final Identifier KOKO_ID = KokoRules.ROLE_ID;
    public static final Identifier PLANNER_MASTER_ID = PlannerRules.ROLE_ID;
    public static final Identifier SPHINX_HAO_ID = SphinxHaoRules.ROLE_ID;
    public static final Identifier FRUIT_VENDOR_ID = FruitVendorRules.ROLE_ID;

    private static Role emma;
    private static Role grandWitch;
    private static Role accomplice;
    private static Role apprenticeWitch;
    private static Role murderousWitch;
    private static Role pigGod;
    private static Role prophet;
    private static Role saint;
    private static Role perfumer;
    private static Role ninja;
    private static Role blackRaven;
    private static Role hunter;
    private static Role orthopedist;
    private static Role kidnapper;
    private static Role magician;
    private static Role tarotReader;
    private static Role wraith;
    private static Role operator;
    private static Role vengefulSpirit;
    private static Role windSpirit;
    private static Role guardianAngel;
    private static Role vendetta;
    private static Role saboteur;
    private static Role witchMaiden;
    private static Role curser;
    private static Role bellRinger;
    private static Role timeStealer;
    private static Role judge;
    private static Role controlExpert;
    private static Role seeker;
    private static Role fisher;
    private static Role blind;
    private static Role fiend;
    private static Role stowaway;
    private static Role schrodingersCat;
    private static Role insider;
    private static Role sniper;
    private static Role criminalReasoner;
    private static Role abyssListener;
    private static Role potionGunner;
    private static Role riftwalker;
    private static Role bewitched;
    private static Role usec;
    private static Role knight;
    private static Role savior;
    private static Role magicApprentice;
    private static Role maidSakuya;
    private static Role rivalBlades;
    private static Role catNecromancer;
    private static Role catKiller;
    private static Role remilia;
    private static Role remiliaServant;
    private static Role furandoru;
    private static Role sackGhost;
    private static Role barbarian;
    private static Role tomatoHead;
    private static Role jotaro;
    private static Role dio;
    private static Role priest;
    private static Role decreeMage;
    private static Role ferryman;
    private static Role loneWalker;
    private static Role lostSoul;
    private static Role recruit;
    private static Role athlete;
    private static Role discoverer;
    private static Role noa;
    private static Role ragpicker;
    private static Role dominator;
    private static Role accountant;
    private static Role specter;
    private static Role natsumeAnan;
    private static Role dream;
    private static Role commander;
    private static Role bear;
    private static Role medium;
    private static Role hanna;
    private static Role sherry;
    private static Role nikaidoHiro;
    private static Role koko;
    private static Role plannerMaster;
    private static Role fruitVendor;
    private static Role sphinxHao;
    private static boolean registered;

    private SparkDlcRoleRegistry() {
    }

    public static synchronized void register() {
        if (registered) {
            AssassinGuessOrder.appendToTail(assassinGuessRolesInOrder());
            return;
        }
        registered = true;

        SparkFactionApi.bootstrap();
        registerFactions();
        bindCorruptCopToTeamJiahao();
        registerOwnRoles();
        registerNativeWatheRoles();
        registerThirdFactionLineups();
        PoliceRoles.register(JUDGE_ID);
        PoliceRoles.register(PoliceSlotAssignmentService.EMMA_ID);
        // Police classification only: the police tablet is issued at round start from this list; cop slots come
        // from PoliceSlotAssignmentService.
        // 仅作警察分类：开局据此发放警用平板；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(CONTROL_EXPERT_ID);
        // Police classification only, like the Control Expert; cop slots come from PoliceSlotAssignmentService.
        // 与控场专家相同，仅作警察分类；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(SEEKER_ID);
        // Police classification only, so the Insider is issued a tablet at round start on its police channel
        // (D4), as the Corrupt Cop is; the Insider stays on Team Jiahao and never takes a cop slot.
        // 仅作警察分类，使内应开局获发接入警察频道的平板（D4），与黑警的处理相同；
        // 内应仍属嘉豪阵营，从不占用警位。
        PoliceRoles.register(INSIDER_ID);
        // Police classification only, so the Sniper gets the tablet (public and vigilante channels) at
        // round start like the Corrupt Cop and Insider; it stays on Team Jiahao and never takes a cop slot.
        // 仅作警察分类，使狙击手像黑警、内应一样在开局拿到平板（公共与义警频道）；仍属嘉豪阵营，不占警位。
        PoliceRoles.register(SNIPER_ID);
        // Police classification, like the Control Expert and the Seeker (police traits, tablet);
        // cop slots come from PoliceSlotAssignmentService.
        // 与控场专家、搜寻者相同的警察分类（警察词条、平板）；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(USEC_ID);
        // Police classification only, like the other Vigilante variants (police traits, tablet); cop slots come from
        // PoliceSlotAssignmentService.
        // 与其他义警变体相同的警察分类（警察词条、平板）；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(KNIGHT_ID);
        // Police classification, like the other Vigilante variants (police traits, tablet);
        // cop slots come from PoliceSlotAssignmentService.
        // 与其他义警变体相同的警察分类（警察词条、平板）；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(SAVIOR_ID);
        // Police classification, like the other Vigilante variants (police traits, tablet); cop slots come from
        // PoliceSlotAssignmentService.
        // 与其他义警变体相同的警察分类（警察词条、平板）；警位由 PoliceSlotAssignmentService 分配。
        PoliceRoles.register(MAGIC_APPRENTICE_ID);
        // Police classification, like the other Vigilante variants (police traits, tablet); cop slots come from
        // PoliceSlotAssignmentService. She carries a Wathe revolver, so she keeps the gun police traits.
        // 与其他义警变体相同的警察分类（警察词条、平板）；警位由 PoliceSlotAssignmentService 分配。她带 Wathe 左轮，因此保留枪械警类词条。
        PoliceRoles.register(MAID_SAKUYA_ID);
        // Jotaro (owner 2026-12-09): police classification like the Maid Sakuya (tablet, never a Conscience draft or a
        // dual-select seat), but never a cop slot: he is dealt only as Dio's partner (DioJotaroPairingService), so he
        // stays out of PoliceSlotAssignmentService. He starts without a gun, so PoliceRoleCategory keeps the four gun
        // police traits from him.
        // 承太郎（所有者 2026-12-09）：与女仆长咲夜相同的警察分类（平板，不会被善良补偿选中，也不是双选座位），但从不占用警位：
        // 他只作为迪奥的搭档发放（DioJotaroPairingService），因此不进入 PoliceSlotAssignmentService。他开局不带枪，
        // 因此 PoliceRoleCategory 不让他抽到四个枪械警类词条。
        PoliceRoles.register(JOTARO_ID);
        PoliceRoles.register(BLACK_RAVEN_ID);
        // Plan v2 §3.3: the Black Raven never counts as alive in the settlement counts of other features either.
        // 计划 v2 §3.3：黑羽鸦在其他功能的结算计数中同样不算存活。
        SettlementExclusions.registerRole(BLACK_RAVEN_ID);
        // A living Stowaway never counts as alive in the settlement counts of other features either.
        // 活着的偷渡客在其他功能的结算计数中同样不算存活。
        SettlementExclusions.registerRole(STOWAWAY_ID);
        // An untransformed Schrödinger's Cat never counts as alive in the settlement counts of other features either
        // (owner 2026-11-03); a transformed one holds another role id. 未转化的薛定谔之猫在其他功能的结算计数中同样
        // 不算存活（所有者 2026-11-03）；转化后的猫持有其他职业 id。
        SettlementExclusions.registerRole(SCHRODINGERS_CAT_ID);
        registerCharonConditionalSettlementExclusion();
        WatheRoles.SPECIAL_ROLES.add(WraithRole.ROLE);
        wraith = WatheRoles.registerRole(WraithRole.ROLE);
        // The Operator, the team fight mode's one role (2026-12-05): a special role like the Wraith, never drawn, handed
        // out only by the mode. Registered right after the Wraith, so every earlier role keeps its place.
        // 干员，团队战模式的唯一身份（2026-12-05）：与冤魂一样属于特殊身份，不参与任何抽取，只由该模式发放。紧接冤魂之后注册，
        // 更早的身份位置都不变。
        WatheRoles.SPECIAL_ROLES.add(OperatorRole.ROLE);
        operator = WatheRoles.registerRole(OperatorRole.ROLE);
        // The Vengeful Spirit, a role of the Rain-Prayer Village mode only (2026-12-13): a special role like the
        // Operator, never drawn, handed out only by the mode. Registered right after the Operator, so every earlier
        // role keeps its place.
        // 怨灵，仅属于祈雨村模式的身份（2026-12-13）：与干员一样属于特殊身份，不参与任何抽取，只由该模式发放。紧接干员之后注册，
        // 更早的身份位置都不变。
        WatheRoles.SPECIAL_ROLES.add(VengefulSpiritRole.ROLE);
        vengefulSpirit = WatheRoles.registerRole(VengefulSpiritRole.ROLE);

        AssassinGuessOrder.appendToTail(assassinGuessRolesInOrder());
    }

    /**
     * A Charon without a running Soul Moment of his own (at least one soul) does not count as alive in the settlement
     * counts of other features either (PR #232 follow-up): {@code SettlementExclusions} asks
     * {@code FerrymanSettlement.isExcluded(PlayerEntity)} per player, on server worlds only, for holders of the
     * Charon's raw role.
     * 没有自己正在进行且至少有一名灵魂的亡魂时刻的卡戎，在其他功能的结算计数中同样不算存活（PR #232 后续）：
     * {@code SettlementExclusions} 只在服务端世界、只对原始身份为卡戎的玩家逐个询问
     * {@code FerrymanSettlement.isExcluded(PlayerEntity)}。
     */
    private static void registerCharonConditionalSettlementExclusion() {
        SettlementExclusions.registerConditionalRole(FERRYMAN_ID, FerrymanSettlement::isExcluded);
    }

    public static synchronized void refreshAssassinGuessRoleOrder() {
        ensureRegistered();
        AssassinGuessOrder.appendToTail(assassinGuessRolesInOrder());
    }

    public static Role emma() {
        ensureRegistered();
        return emma;
    }

    public static Role grandWitch() {
        ensureRegistered();
        return grandWitch;
    }

    public static Role accomplice() {
        ensureRegistered();
        return accomplice;
    }

    public static Role potionGunner() {
        ensureRegistered();
        return potionGunner;
    }

    public static Role apprenticeWitch() {
        ensureRegistered();
        return apprenticeWitch;
    }

    public static Role murderousWitch() {
        ensureRegistered();
        return murderousWitch;
    }

    public static Role pigGod() {
        ensureRegistered();
        return pigGod;
    }

    public static Role prophet() {
        ensureRegistered();
        return prophet;
    }

    public static Role saint() {
        ensureRegistered();
        return saint;
    }

    public static Role perfumer() {
        ensureRegistered();
        return perfumer;
    }

    public static Role ninja() {
        ensureRegistered();
        return ninja;
    }

    public static Role blackRaven() {
        ensureRegistered();
        return blackRaven;
    }

    public static Role hunter() {
        ensureRegistered();
        return hunter;
    }

    public static Role orthopedist() {
        ensureRegistered();
        return orthopedist;
    }

    public static Role kidnapper() {
        ensureRegistered();
        return kidnapper;
    }

    public static Role magician() { ensureRegistered(); return magician; }

    public static Role tarotReader() {
        ensureRegistered();
        return tarotReader;
    }

    public static Role wraith() {
        ensureRegistered();
        return wraith;
    }

    public static Role operator() {
        ensureRegistered();
        return operator;
    }

    public static Role vengefulSpirit() {
        ensureRegistered();
        return vengefulSpirit;
    }

    public static Role windSpirit() {
        ensureRegistered();
        return windSpirit;
    }

    public static Role guardianAngel() {
        ensureRegistered();
        return guardianAngel;
    }

    public static Role vendetta() {
        ensureRegistered();
        return vendetta;
    }

    public static Role saboteur() {
        ensureRegistered();
        return saboteur;
    }

    public static Role witchMaiden() {
        ensureRegistered();
        return witchMaiden;
    }

    public static Role curser() {
        ensureRegistered();
        return curser;
    }

    public static Role bellRinger() {
        ensureRegistered();
        return bellRinger;
    }

    public static Role timeStealer() {
        ensureRegistered();
        return timeStealer;
    }

    public static Role judge() {
        ensureRegistered();
        return judge;
    }

    public static Role controlExpert() {
        ensureRegistered();
        return controlExpert;
    }

    public static Role seeker() {
        ensureRegistered();
        return seeker;
    }

    public static Role fisher() {
        ensureRegistered();
        return fisher;
    }

    public static Role blind() {
        ensureRegistered();
        return blind;
    }

    public static Role fiend() {
        ensureRegistered();
        return fiend;
    }

    public static Role stowaway() {
        ensureRegistered();
        return stowaway;
    }

    public static Role schrodingersCat() {
        ensureRegistered();
        return schrodingersCat;
    }

    public static Role criminalReasoner() {
        ensureRegistered();
        return criminalReasoner;
    }

    public static Role insider() {
        ensureRegistered();
        return insider;
    }
    public static Role sniper() {
        ensureRegistered();
        return sniper;
    }

    public static Role abyssListener() {
        ensureRegistered();
        return abyssListener;
    }

    public static Role riftwalker() {
        ensureRegistered();
        return riftwalker;
    }

    public static Role bewitched() {
        ensureRegistered();
        return bewitched;
    }

    public static Role usec() {
        ensureRegistered();
        return usec;
    }

    public static Role knight() {
        ensureRegistered();
        return knight;
    }

    public static Role savior() {
        ensureRegistered();
        return savior;
    }

    public static Role magicApprentice() {
        ensureRegistered();
        return magicApprentice;
    }

    public static Role maidSakuya() {
        ensureRegistered();
        return maidSakuya;
    }

    public static Role rivalBlades() {
        ensureRegistered();
        return rivalBlades;
    }

    public static Role loneWalker() {
        ensureRegistered();
        return loneWalker;
    }

    public static Role catNecromancer() {
        ensureRegistered();
        return catNecromancer;
    }

    public static Role catKiller() {
        ensureRegistered();
        return catKiller;
    }

    public static Role remilia() {
        ensureRegistered();
        return remilia;
    }

    public static Role remiliaServant() {
        ensureRegistered();
        return remiliaServant;
    }

    public static Role furandoru() {
        ensureRegistered();
        return furandoru;
    }

    public static Role sackGhost() {
        ensureRegistered();
        return sackGhost;
    }

    public static Role barbarian() {
        ensureRegistered();
        return barbarian;
    }

    public static Role tomatoHead() {
        ensureRegistered();
        return tomatoHead;
    }

    public static Role jotaro() {
        ensureRegistered();
        return jotaro;
    }

    public static Role dio() {
        ensureRegistered();
        return dio;
    }

    public static Role priest() {
        ensureRegistered();
        return priest;
    }

    public static Role decreeMage() {
        ensureRegistered();
        return decreeMage;
    }

    public static Role ferryman() {
        ensureRegistered();
        return ferryman;
    }

    public static Role lostSoul() {
        ensureRegistered();
        return lostSoul;
    }

    public static Role recruit() {
        ensureRegistered();
        return recruit;
    }

    public static Role athlete() {
        ensureRegistered();
        return athlete;
    }

    public static Role discoverer() {
        ensureRegistered();
        return discoverer;
    }

    public static Role noa() {
        ensureRegistered();
        return noa;
    }

    public static Role ragpicker() {
        ensureRegistered();
        return ragpicker;
    }

    public static Role dominator() {
        ensureRegistered();
        return dominator;
    }

    public static Role specter() {
        ensureRegistered();
        return specter;
    }

    public static Role accountant() {
        ensureRegistered();
        return accountant;
    }

    public static Role natsumeAnan() {
        ensureRegistered();
        return natsumeAnan;
    }

    public static Role bear() {
        ensureRegistered();
        return bear;
    }

    public static Role medium() {
        ensureRegistered();
        return medium;
    }

    public static Role hanna() {
        ensureRegistered();
        return hanna;
    }

    public static Role sherry() {
        ensureRegistered();
        return sherry;
    }

    public static Role nikaidoHiro() {
        ensureRegistered();
        return nikaidoHiro;
    }

    public static Role koko() {
        ensureRegistered();
        return koko;
    }

    public static Role plannerMaster() {
        ensureRegistered();
        return plannerMaster;
    }

    public static Role fruitVendor() {
        ensureRegistered();
        return fruitVendor;
    }

    public static Role sphinxHao() {
        ensureRegistered();
        return sphinxHao;
    }

    public static boolean isSkillRole(Role role) {
        ensureRegistered();
        return isRegisteredSkillRole(role);
    }

    public static List<Role> assassinGuessRoles() {
        ensureRegistered();
        return assassinGuessRolesInOrder();
    }

    private static void registerFactions() {
        SparkFactionApi.registerFaction(FactionDefinition.builder(SparkDlcFactions.WITCH)
                .color(0xE9D5F0)
                .translationKeyPrefix("faction.sparkdlc.witch")
                .capabilities(FactionCapabilities.builder()
                        // Witch members get only explicit bridges; they stay out of Wathe's native killer bucket.
                        // 魔女成员只获得显式桥接能力，不进入 wathe 原生杀手阵营桶。
                        .receivesKillerPassiveMoney(true)
                        .receivesKillRewards(true)
                        // Witch shooters opt into Wathe-style innocent-shot punishment.
                        // 魔女阵营开枪者接入 wathe 风格的射击无辜惩罚。
                        .isPunishableInnocentGunShooter(true)
                        .hasBlackoutImmunity(true)
                        .sharesCohort(true)
                        .canUseInstinct(true)
                        .instinctColor(0x36E51B)
                        .build())
                .winCondition(WitchWinConditions::checkWin)
                // Native Wathe constant WITCH (fabric.mod.json sparkdlc:native_wathe_factions): witch roles keep
                // the neutral perks other features grant through SparkFactionApi.isNeutralAligned (D3) but are drawn by
                // no Wathe pass and take no neutral slot; the third-faction draw (ThirdFactionDraw) deals them from
                // WitchThirdFactionLineup (owner 2026-11-16, replacing the D1 quota pass).
                // 原生 Wathe 常量 WITCH（fabric.mod.json 的 sparkdlc:native_wathe_factions）：魔女职业通过
                // SparkFactionApi.isNeutralAligned 保留其他功能给予中立的特权（D3），但不参与任何 Wathe 抽取、不占中立名额，
                // 由第三阵营抽取（ThirdFactionDraw）按 WitchThirdFactionLineup 发放（所有者 2026-11-16，取代 D1 名额分配）。
                .neutralAligned(true)
                .dealtInWatheNeutralPool(false)
                .build());
        SparkFactionApi.registerFaction(FactionDefinition.builder(SparkDlcFactions.MURDEROUS_WITCH)
                .color(0x7A3857)
                .translationKeyPrefix("faction.sparkdlc.murderous_witch")
                .capabilities(FactionCapabilities.builder()
                        // Murderous Witch stays a native neutral role; these switches only bridge explicit powers.
                        // 杀意魔女保持 wathe 原生中立职业，这里只桥接显式能力。
                        .receivesKillerPassiveMoney(true)
                        .receivesKillRewards(true)
                        .hasBlackoutImmunity(true)
                        .canUseInstinct(true)
                        .instinctColor(0xC13838)
                        .build())
                .build());
        // Team Jiahao (嘉豪阵营): the Insider plus NoellesRoles' Corrupt Cop, the native Wathe constant JIAHAO.
        // Capabilities are copied from the built-in wathe:neutral faction so no gameplay switch changes; no win
        // condition, since Jiahao wins stay on NoellesRoles' Corrupt Cop neutralWin branch
        // (NoellesRolesJiahaoTeamWinMixin). Neutral perks are kept (D3), but Wathe's neutral pass no longer deals the
        // Corrupt Cop: owner 2026-11-16 overturned D6, and Team Jiahao is now a third faction dealt only by the
        // third-faction draw from JiahaoThirdFactionLineup (ThirdFactionLineups refuses a third-faction lineup on a
        // faction still dealt in the neutral pool).
        // 嘉豪阵营：内应与 NoellesRoles 黑警，原生 Wathe 常量 JIAHAO。能力复制自内置的 wathe:neutral 阵营，不改变任何玩
        // 法开关；没有胜利条件，嘉豪胜利仍走 NoellesRoles 黑警 neutralWin 分支（NoellesRolesJiahaoTeamWinMixin）。保留
        // 中立特权（D3），但 Wathe 中立分配不再发放黑警：所有者 2026-11-16 推翻 D6，嘉豪阵营改为第三阵营，只由第三阵营
        // 抽取按 JiahaoThirdFactionLineup 发放（ThirdFactionLineups 拒绝为仍进入中立池的阵营注册第三阵营阵容）。
        SparkFactionApi.registerFaction(FactionDefinition.builder(SparkDlcFactions.JIAHAO)
                .color(InsiderRules.TEAM_JIAHAO_COLOR)
                .translationKeyPrefix("faction.sparkdlc.jiahao")
                .capabilities(SparkFactionApi.getFaction(FactionIds.NEUTRAL)
                        .map(FactionDefinition::capabilities)
                        .orElseGet(FactionCapabilities::none))
                .neutralAligned(true)
                .dealtInWatheNeutralPool(false)
                .build());
    }

    /**
     * Seam toward NoellesRoles ({@code SparkFactionApi.bindRoleFaction}, owner D2): NoellesRoles' Corrupt Cop joins
     * Team Jiahao in every round, with or without an Insider. Bound by literal id during common init on both sides,
     * after the faction exists; the binding is resolved lazily, so NoellesRoles' load order does not matter.
     * 面向 NoellesRoles 的接缝（{@code SparkFactionApi.bindRoleFaction}，所有者 D2）：NoellesRoles 黑警在每一局都属于嘉豪阵
     * 营，不论有无内应。在双端通用初始化中、阵营注册之后按字面 id 绑定；绑定惰性解析，与 NoellesRoles 加载顺序无关。
     */
    private static void bindCorruptCopToTeamJiahao() {
        SparkFactionApi.bindRoleFaction(InsiderRules.CORRUPT_COP_ID, SparkDlcFactions.JIAHAO);
    }

    /**
     * Third-faction lineups ({@code SparkFactionApi.registerThirdFactionLineup}, owner 2026-11-16): the witch faction
     * and Team Jiahao form the {@code third_faction} category. The third-faction draw deals at most one of them per
     * round, before Wathe's neutral pass (50/50 between the drawable ones, a player minimum and a member cap it owns),
     * and deals the roles these pure lineups return; forced members are passed in as present and always kept.
     * Registered in common init after the factions, the Corrupt Cop binding and the roles exist.
     * 第三阵营阵容（{@code SparkFactionApi.registerThirdFactionLineup}，所有者 2026-11-16）：魔女阵营与嘉豪阵营组成
     * {@code third_faction} 类别。第三阵营抽取在 Wathe 中立分配之前每局至多抽取其中一个（在可抽取的阵营间 50/50，最低人
     * 数与成员上限由其负责），并发放这些纯阵容返回的职业；强制指定的成员作为已在场成员传入，始终保留。在双端通用初始化
     * 中、阵营、黑警绑定与职业都已存在之后注册。
     */
    private static void registerThirdFactionLineups() {
        SparkFactionApi.registerThirdFactionLineup(SparkDlcFactions.WITCH, WitchThirdFactionLineup::rolesToDeal);
        SparkFactionApi.registerThirdFactionLineup(SparkDlcFactions.JIAHAO, JiahaoThirdFactionLineup::rolesToDeal);
    }

    private static void registerOwnRoles() {
        emma = SparkFactionApi.registerRole(FactionRoleDefinition.builder(EMMA_ID, FactionIds.CIVILIAN)
                .color(EmmaRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        grandWitch = SparkFactionApi.registerRole(FactionRoleDefinition.builder(GRAND_WITCH_ID, SparkDlcFactions.WITCH)
                .color(0xEADEF6)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                // Never drawn by a Wathe pass: only the third-faction draw deals her (WitchThirdFactionLineup),
                // and its own admin-tunable player minimum replaces the old 18-player condition (owner 2026-11-16).
                // 从不由 Wathe 分配抽取：只由第三阵营抽取发放（WitchThirdFactionLineup），抽取自身可由管理员
                // 调整的最低人数取代旧的 18 人条件（所有者 2026-11-16）。
                .appearanceCondition(context -> false)
                .build());
        accomplice = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ACCOMPLICE_ID, SparkDlcFactions.WITCH)
                .color(0x6B338A)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                // Exclude natural selection; a Bewitched promotion (or an admin force) assigns this registered role.
                // 排除自然抽选；魔化使晋升（或管理员强制指定）直接赋予这个已注册职业。
                .appearanceCondition(context -> false)
                .build());
        // Special accomplice (accomplice-variant pool), registered right after the Accomplice rather than appended:
        // nothing may be registered after the Insider (InsiderRegistrationContractTest), so, like the Curser, it sits
        // mid-list. The assassin-guess tail is re-sorted, so the shifted Wathe role index is harmless.
        // 特殊共犯（共犯变体池），紧接在共犯之后注册而非追加到末尾：内应之后禁止再注册职业
        // （InsiderRegistrationContractTest），因此与诅咒者一样插在中间。刺客猜测尾部会重新排序，
        // 因此 Wathe 职业下标的偏移无害。
        abyssListener = SparkFactionApi.registerRole(AbyssListenerRole.DEFINITION);
        // Special accomplice: never drawn naturally; only the Bewitched promotion pool (or an admin force) assigns it.
        // 特殊共犯：从不自然抽选；只由魔化使晋升池（或管理员强制指定）赋予。
        potionGunner = SparkFactionApi.registerRole(FactionRoleDefinition.builder(POTION_GUNNER_ID, SparkDlcFactions.WITCH)
                .color(PotionGunnerRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .appearanceCondition(context -> false)
                .build());
        riftwalker = SparkFactionApi.registerRole(RiftwalkerRole.DEFINITION);
        // Bewitched (魔化使): dealt at round start by the third-faction draw in a Grand Witch round and promoted after two
        // tasks; it closes the witch block before the Wind Spirit (nothing may follow the Insider). Never a Witch-skill
        // role: kept out of isRegisteredSkillRole.
        // 魔化使：在有大魔女的对局开局时由第三阵营抽取发放，完成两个任务后晋升；排在魔女职业块末尾、风灵之前（内应之后
        // 不得再注册）。不是魔女技能职业：不加入 isRegisteredSkillRole。
        bewitched = SparkFactionApi.registerRole(BewitchedRole.DEFINITION);
        windSpirit = SparkFactionApi.registerRole(WindSpiritRole.DEFINITION);
        guardianAngel = SparkFactionApi.registerRole(GuardianAngelRole.DEFINITION);
        vendetta = SparkFactionApi.registerRole(VendettaRole.DEFINITION);
        saboteur = SparkFactionApi.registerRole(SaboteurRole.DEFINITION);
        curser = SparkFactionApi.registerRole(CurserRole.DEFINITION);
        pigGod = SparkFactionApi.registerRole(FactionRoleDefinition.builder(PIG_GOD_ID, FactionIds.CIVILIAN)
                .color(PigGodRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        saint = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SAINT_ID, FactionIds.CIVILIAN)
                .color(SaintRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        orthopedist = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ORTHOPEDIST_ID, FactionIds.CIVILIAN)
                .color(OrthopedistRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        perfumer = SparkFactionApi.registerRole(FactionRoleDefinition.builder(PERFUMER_ID, FactionIds.CIVILIAN)
                .color(PerfumerRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        prophet = SparkFactionApi.registerRole(FactionRoleDefinition.builder(PROPHET_ID, FactionIds.CIVILIAN)
                .color(ProphetRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        tarotReader = SparkFactionApi.registerRole(FactionRoleDefinition.builder(TAROT_READER_ID, FactionIds.CIVILIAN)
                .color(TarotReaderRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .appearanceCondition(RoleAppearanceCondition.ALWAYS)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        judge = SparkFactionApi.registerRole(FactionRoleDefinition.builder(JUDGE_ID, FactionIds.CIVILIAN)
                .color(JudgeRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Wathe's special-killer selector consumes each registered non-vanilla role candidate once,
        // so the default spawn group of one is also Ninja's one-per-round maximum.
        // Wathe 的特殊杀手分配器每局只消费一次非原版职业候选，默认单人组即为忍者每局至多一人。
        ninja = SparkFactionApi.registerRole(FactionRoleDefinition.builder(NINJA_ID, FactionIds.KILLER)
                .color(NinjaRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // Police variant since 2026-10-21 (plan v2 §3.1), changed in place so the registration order stays unchanged:
        // the Judge/Control Expert/Seeker civilian police profile with no appearance condition, so it is drawn only
        // through the shared Vigilante slots (PoliceSlotAssignmentService). It stays in isRegisteredSkillRole for
        // its Perception skill dispatch only; the witch skill panel never shows it (WitchSkillPresentationRules).
        // 自 2026-10-21 起为警察变体（计划 v2 §3.1），原地修改以保持注册顺序不变：与法官、控场专家、搜寻者相同的
        // 平民警察参数，无出现条件，只通过共享义警槽位抽取（PoliceSlotAssignmentService）。仍保留在
        // isRegisteredSkillRole 中，仅用于感知技能分发；魔女技能面板从不显示它（WitchSkillPresentationRules）。
        blackRaven = SparkFactionApi.registerRole(FactionRoleDefinition.builder(BLACK_RAVEN_ID, FactionIds.CIVILIAN)
                .color(BlackRavenRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        witchMaiden = SparkFactionApi.registerRole(FactionRoleDefinition.builder(WITCH_MAIDEN_ID, FactionIds.KILLER)
                .color(WitchMaidenRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        hunter = SparkFactionApi.registerRole(FactionRoleDefinition.builder(HUNTER_ID, FactionIds.KILLER)
                .color(HunterRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> HunterOrthopedistPairingRules.canRandomHunterAppear(
                        context.gameComponent().isRoleEnabled(orthopedist),
                        context.totalPlayerCount()
                ))
                .build());
        // Like Ninja, the default one-player spawn group makes this a one-per-round killer candidate.
        // 与忍者相同，默认单人分配组保证绑架者每局至多一人。
        kidnapper = SparkFactionApi.registerRole(FactionRoleDefinition.builder(KIDNAPPER_ID, FactionIds.KILLER)
                .color(KidnapperRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // Appended last so existing role registration order stays unchanged; the default one-player spawn
        // group keeps the Bell Ringer to at most one per round, like Ninja and Kidnapper.
        // 追加在最后以保持既有职业注册顺序不变；与忍者、绑架者相同，默认单人分配组保证敲钟人每局至多一人。
        // Never drawn while a Sack Ghost is already in the round (owner 2026-12-12; the sackGhost field is read at draw
        // time, it registers later).
        // 本局已有布袋鬼时不抽取（所有者 2026-12-12；sackGhost 字段在抽取时才读取，它注册得更晚）。
        bellRinger = SparkFactionApi.registerRole(FactionRoleDefinition.builder(BELL_RINGER_ID, FactionIds.KILLER)
                .color(BellRingerRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> !context.isRoleAssigned(sackGhost))
                .build());
        // Appended last so existing registration order stays unchanged; Vigilante-equivalent civilian parameters.
        // 追加在最后以保持既有注册顺序不变；参数与义警等同的平民职业。
        controlExpert = SparkFactionApi.registerRole(FactionRoleDefinition.builder(CONTROL_EXPERT_ID, FactionIds.CIVILIAN)
                .color(ControlExpertRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Appended last so existing registration order stays unchanged; Vigilante-equivalent civilian parameters.
        // It used to be drawn only when the tablet item existed (Q7); this mod registers the tablet itself, so that
        // condition was constant true and the role keeps Wathe's default (always).
        // 追加在最后以保持既有注册顺序不变；参数与义警等同的平民职业。它原先仅在平板物品存在时才会被抽到（Q7）；如今平板由本模组
        // 自己注册，该条件恒为真，职业沿用 Wathe 的默认条件（始终）。
        seeker = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SEEKER_ID, FactionIds.CIVILIAN)
                .color(SeekerRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Appended last so existing registration order stays unchanged; the default one-player spawn group
        // keeps the Time Stealer to one killer slot and at most one per round, like the Bell Ringer.
        // 追加在最后以保持既有注册顺序不变；与敲钟人相同，默认单人分配组使窃时者只占一个杀手位且每局至多一人。
        timeStealer = SparkFactionApi.registerRole(FactionRoleDefinition.builder(TIME_STEALER_ID, FactionIds.KILLER)
                .color(TimeStealerRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // Merged from main (Huankings): registered after the Time Stealer so the Fisher, Blind, Fiend and Insider keep
        // their relative order (nothing may follow the Insider). An ordinary killer with the default one-player spawn group.
        // 合并自 main（Huankings）：注册在窃时者之后，使钓鱼佬、盲人、魔人与内应的相对顺序不变（内应之后不得再注册）。
        // 普通杀手职业，默认单人分配组。
        magician = SparkFactionApi.registerRole(FactionRoleDefinition.builder(MAGICIAN_ID, FactionIds.KILLER)
                .color(MagicianConstants.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // Appended last so existing registration order stays unchanged; an ordinary task-funded civilian.
        // 追加在最后以保持既有注册顺序不变；依靠任务赚钱的普通平民职业。
        fisher = SparkFactionApi.registerRole(FactionRoleDefinition.builder(FISHER_ID, FactionIds.CIVILIAN)
                .color(FisherRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Registered between the Angler and the Fiend (nothing may follow the Insider); an ordinary task-funded
        // civilian drawn like the Angler, with no appearance condition (D7). Not police, never a Witch-skill role.
        // 注册在钓鱼佬与魔人之间（内应之后不得再注册）；与钓鱼佬一样按普通平民抽取、依靠任务赚钱，无出现条件（D7）。
        // 不是警察，也不是魔女技能职业。
        blind = SparkFactionApi.registerRole(FactionRoleDefinition.builder(BLIND_ID, FactionIds.CIVILIAN)
                .color(BlindRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Appended last so existing registration order stays unchanged; a Wathe-native neutral (FAKE mood, no tasks),
        // drawn only in rounds with 18+ players (the same population test as Wathe's own player-count condition).
        // Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 追加在最后以保持既有注册顺序不变；Wathe 原生中立（伪装情绪、无任务），仅在 18 人及以上对局中抽取
        // （与 Wathe 自带人数条件的判断相同）。不是魔女技能职业：不加入 isRegisteredSkillRole。
        fiend = SparkFactionApi.registerRole(FactionRoleDefinition.builder(FIEND_ID, FactionIds.NEUTRAL)
                .color(FiendRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= FiendRules.MIN_PLAYERS)
                .build());
        // USEC (fifth police variant): registered right before the Insider, because nothing may follow the Insider
        // (InsiderRegistrationContractTest), so only the Insider's own index shifts; the assassin-guess tail is re-sorted.
        // Civilian police profile with a 20 s sprint cap (twice the Vigilante's) and no appearance condition (Q11): it is
        // drawn only through the shared Vigilante slots. Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // USEC（第五个警察变体）：注册在内应之前，因为内应之后不得再注册职业（InsiderRegistrationContractTest），
        // 因此只有内应自身的下标偏移；刺客猜测尾部会重新排序。平民警察参数，冲刺上限 20 秒（义警的两倍），
        // 无出现条件（Q11）：只通过共享的义警槽位抽取。不是魔女技能职业：不加入 isRegisteredSkillRole。
        usec = SparkFactionApi.registerRole(FactionRoleDefinition.builder(USEC_ID, FactionIds.CIVILIAN)
                .color(UsecRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(UsecRules.MAX_SPRINT_TICKS)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Registered after USEC, before the Recruit and the Insider (nothing may follow the Insider): the Judge/Emma
        // parameter set with no appearance condition, so it is drawn only through the shared Vigilante slots.
        // Loadout, economy and the duel live in roles/civilian/knight.
        // 注册在 USEC 之后、新兵与内应之前（内应之后不得再注册）：与法官、艾玛相同的参数且无出现条件，只通过共享义警警位抽取。
        // 开局装备、经济与决斗位于 roles/civilian/knight。
        knight = SparkFactionApi.registerRole(FactionRoleDefinition.builder(KNIGHT_ID, FactionIds.CIVILIAN)
                .color(KnightRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Vigilante-equivalent police variant; loadout and full sanity live in roles/civilian/savior.
        // 与义警等同的警察变体；开局装备与恒满理智位于 roles/civilian/savior。
        savior = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SAVIOR_ID, FactionIds.CIVILIAN)
                .color(SaviorRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Magic Apprentice (owner 2026-12-08, a StarRailExpress crossover): registered right after the Savior and
        // before the Stowaway, the Recruit and the Insider (nothing may follow the Insider). The Savior's civilian police
        // profile with no appearance condition, so it is drawn only through the shared Vigilante slots. Never a
        // Witch-skill role: kept out of isRegisteredSkillRole. Starter wand, coins and spell shop live in
        // roles/civilian/magicapprentice.
        // 魔法学徒（所有者 2026-12-08，StarRailExpress 联动）：紧随救世主注册，在偷渡客、新兵与内应之前（内应之后不得再注册）。
        // 与救世主相同的平民警察参数且无出现条件，只通过共享义警警位抽取。不是魔女技能职业：不加入 isRegisteredSkillRole。
        // 开局法杖、金币与法术商店位于 roles/civilian/magicapprentice。
        magicApprentice = SparkFactionApi.registerRole(FactionRoleDefinition.builder(MAGIC_APPRENTICE_ID,
                        FactionIds.CIVILIAN)
                .color(MagicApprenticeRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Maid Sakuya (owner 2026-12-08, the second StarRailExpress crossover): registered right after the Magic
        // Apprentice and before the Stowaway, the Recruit and the Insider (nothing may follow the Insider). A civilian
        // police profile with no appearance condition, so it is drawn only through the shared Vigilante slots;
        // StarRailExpress's numbers: REAL mood, twice the civilian sprint (20 s), sees the time. Never a Witch-skill
        // role: kept out of isRegisteredSkillRole. Revolver, coins, shop and the time stop live in
        // roles/civilian/maidsakuya.
        // 女仆长咲夜（所有者 2026-12-08，第二个 StarRailExpress 联动）：紧随魔法学徒注册，在偷渡客、新兵与内应之前（内应之后不得再
        // 注册）。平民警察参数且无出现条件，只通过共享义警警位抽取；沿用 StarRailExpress 的数值：真实情绪、两倍平民体力（20 秒）、
        // 能看到时间。不是魔女技能职业：不加入 isRegisteredSkillRole。左轮、金币、商店与时停位于 roles/civilian/maidsakuya。
        maidSakuya = SparkFactionApi.registerRole(FactionRoleDefinition.builder(MAID_SAKUYA_ID, FactionIds.CIVILIAN)
                .color(MaidSakuyaRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 20))
                .canSeeTime(true)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // 对立双刃 Rival Blades (owner 2026-12-08, the third StarRailExpress crossover): registered right after the Maid
        // Sakuya and before the Stowaway, the Recruit and the Insider (nothing may follow the Insider). A Wathe-native
        // neutral with StarRailExpress's numbers: FAKE mood, unlimited sprint, sees the time, drawn only with at least
        // MIN_PLAYERS players. Wathe deals it as a group of two in one neutral slot (like 双面怜人); the pair, the duel
        // and the win live in roles/neutral/rivalblades. Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 对立双刃（所有者 2026-12-08，第三个 StarRailExpress 联动）：紧随女仆长咲夜注册，在偷渡客、新兵与内应之前（内应之后不得
        // 再注册）。Wathe 原生中立，沿用 StarRailExpress 的数值：伪装情绪、无限体力、能看到时间，至少 MIN_PLAYERS 人时才抽取。
        // Wathe 以一个中立名额发放两人一组（与双面怜人相同）；配对、决斗与胜利位于 roles/neutral/rivalblades。不是魔女技能职业：
        // 不加入 isRegisteredSkillRole。
        rivalBlades = SparkFactionApi.registerRole(FactionRoleDefinition.builder(RIVAL_BLADES_ID, FactionIds.NEUTRAL)
                .color(RivalBladesRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= RivalBladesRules.MIN_PLAYERS)
                .build());
        rivalBlades.setSpawnGroupSize(RivalBladesRules.SPAWN_GROUP_SIZE);
        // 孤行者 Lone Walker (PR #53, owner 2026-12-08, the fourth StarRailExpress crossover, StarRail's 亡命徒 renamed
        // so it does not clash with Wathe's Loose End): registered right after the Rival Blades and before the Stowaway,
        // the Recruit and the Insider (nothing may follow the Insider). StarRailExpress's numbers: no mood, unlimited
        // sprint, sees the time. Never drawn: only the 难民 Refugee trait turns a dead player into it; its 【联动-残月】 toggle
        // switches the trait off. / 孤行者（PR #53，所有者 2026-12-08，第四个 StarRailExpress 联动，即 StarRail 的亡命徒，
        // 改名以免与 Wathe 的亡命徒重名）：紧随对立双刃注册，在偷渡客、新兵与内应之前（内应之后不得再注册）。沿用
        // StarRailExpress 的数值：没有理智、无限体力、能看到时间。从不被抽取：只有难民词条会把一名死去的玩家变成它；它在【联动-残月】
        // 中的开关同时关闭该词条。
        loneWalker = SparkFactionApi.registerRole(FactionRoleDefinition.builder(LONE_WALKER_ID, FactionIds.NEUTRAL)
                .color(dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules.COLOR)
                .moodType(Role.MoodType.NONE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> false)
                .build());
        // 猫娘召唤师 Cat Necromancer and 猫娘杀手 Cat Killer (owner 2026-12-09, the fifth StarRailExpress crossover):
        // registered right after the Lone Walker and before the Stowaway, the Recruit and the Insider (nothing may
        // follow the Insider). Wathe-native killers with StarRailExpress's numbers: FAKE mood, unlimited sprint, sees the
        // time. The Necromancer is drawn only with at least MIN_PLAYERS players; the Cat Killer is never dealt (only a
        // Necromancer's revival gives it). Revival, psycho, shops and protection live in roles/killer/catnecromancer and
        // roles/killer/catkiller. Never Witch-skill roles: kept out of isRegisteredSkillRole.
        // 猫娘召唤师与猫娘杀手（所有者 2026-12-09，第五个 StarRailExpress 联动）：紧随孤行者注册，在偷渡客、新兵与内应之前（内应
        // 之后不得再注册）。Wathe 原生杀手，沿用 StarRailExpress 的数值：伪装情绪、无限体力、能看到时间。召唤师至少 MIN_PLAYERS
        // 人时才抽取；猫娘杀手从不发放（只能由召唤师复活得到）。复活、狂暴、商店与保护位于 roles/killer/catnecromancer 与
        // roles/killer/catkiller。不是魔女技能职业：不加入 isRegisteredSkillRole。
        catNecromancer = SparkFactionApi.registerRole(FactionRoleDefinition.builder(CAT_NECROMANCER_ID,
                        FactionIds.KILLER)
                .color(CatNecromancerRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= CatNecromancerRules.MIN_PLAYERS)
                .build());
        catKiller = SparkFactionApi.registerRole(FactionRoleDefinition.builder(CAT_KILLER_ID, FactionIds.KILLER)
                .color(CatKillerRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> false)
                .build());
        // 蕾米莉亚 Remilia, 大小姐的仆从 Remilia's Servant and 恶魔之妹 the Devil's Sister (owner 2026-12-09, the sixth
        // StarRailExpress crossover, its Scarlet Devil Mansion roles): registered right after the Cat Killer and before
        // the Stowaway, the Recruit and the Insider (nothing may follow the Insider). StarRailExpress's numbers: FAKE
        // mood, unlimited sprint, sees the time. Remilia and the servant are Wathe-native killers (StarRailExpress's
        // "neutral for the killers" servant is a killer here, owner); Remilia is drawn only with at least MIN_PLAYERS
        // players and the servant is never dealt (only Remilia's kill makes one). The Devil's Sister is a Wathe-native
        // neutral that wins alone, drawn only with at least MIN_PLAYERS players. Their services live in
        // role/killer/remilia, role/killer/remiliaservant and role/neutral/furandoru. Never Witch-skill roles: kept out
        // of isRegisteredSkillRole.
        // 蕾米莉亚、大小姐的仆从与恶魔之妹（所有者 2026-12-09，第六个 StarRailExpress 联动，即其红魔馆身份）：紧随猫娘杀手注册，在
        // 偷渡客、新兵与内应之前（内应之后不得再注册）。沿用 StarRailExpress 的数值：伪装情绪、无限体力、能看到时间。蕾米莉亚与仆从
        // 是 Wathe 原生杀手（残月的“中立偏狼”仆从在这里是杀手，所有者）；蕾米莉亚至少 MIN_PLAYERS 人时才抽取，仆从从不发放（只能由
        // 蕾米莉亚的击杀产生）。恶魔之妹是独自获胜的 Wathe 原生中立，至少 MIN_PLAYERS 人时才抽取。各自的服务位于
        // role/killer/remilia、role/killer/remiliaservant 与 role/neutral/furandoru。不是魔女技能职业：不加入
        // isRegisteredSkillRole。
        remilia = SparkFactionApi.registerRole(FactionRoleDefinition.builder(REMILIA_ID, FactionIds.KILLER)
                .color(RemiliaRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= RemiliaRules.MIN_PLAYERS)
                .build());
        remiliaServant = SparkFactionApi.registerRole(FactionRoleDefinition.builder(REMILIA_SERVANT_ID,
                        FactionIds.KILLER)
                .color(RemiliaServantRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> false)
                .build());
        furandoru = SparkFactionApi.registerRole(FactionRoleDefinition.builder(FURANDORU_ID, FactionIds.NEUTRAL)
                .color(FurandoruRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= FurandoruRules.MIN_PLAYERS)
                .build());
        // 布袋鬼 the Sack Ghost (owner 2026-12-09, a StarRailExpress crossover role: StarRailExpress's
        // noellesroles:ma_chen_xu): registered after the Devil's Sister and before the Stowaway, so every earlier
        // role keeps its place in WatheRoles.ROLES. A Wathe-native killer with fake mood, unlimited sprint, sees the
        // time, drawn from 24 players (owner 2026-12-12) and never with a Specter or a Bell Ringer (the mutual
        // exclusions are wired after the Specter registers; the condition reads the specter field at draw time, as
        // Dio's reads jotaro). Its rules and services are in role/killer/sackghost. Never a Witch-skill role: kept out
        // of isRegisteredSkillRole.
        // 布袋鬼（所有者 2026-12-09，StarRailExpress 联动职业，即残月的 noellesroles:ma_chen_xu）：注册在恶魔之妹之后、
        // 偷渡客之前，此前的职业在 WatheRoles.ROLES 中的位置都不变。伪装情绪、无限冲刺、可见时间的 Wathe 原生杀手，24 人起
        // 才抽取（所有者 2026-12-12），且绝不与幽魂或敲钟人同局（互斥在幽魂注册之后接上；出现条件在抽取时才读取 specter 字段，
        // 与迪奥读取 jotaro 相同）。规则与服务位于 role/killer/sackghost。不是魔女技能职业：不加入 isRegisteredSkillRole。
        sackGhost = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SACK_GHOST_ID, FactionIds.KILLER)
                .color(SackGhostRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> SackGhostRules.canRandomSackGhostAppear(
                        context.totalPlayerCount(),
                        context.isRoleAssigned(specter),
                        context.isRoleAssigned(bellRinger)
                ))
                .build());
        // 承太郎 Jotaro and 迪奥 Dio (owner 2026-12-09, StarRailExpress crossover roles: StarRailExpress's
        // noellesroles:jojo and noellesroles:dio): registered after the Sack Ghost and before the Stowaway, so every
        // earlier role keeps its place in WatheRoles.ROLES. Jotaro first, because Dio's appearance condition reads
        // the jotaro field (the Orthopedist precedes the Hunter for the same reason).
        // Jotaro is a civilian of the police side who is never drawn (appearance condition false, like the Cat
        // Killer): the only thing that deals him is DioJotaroPairingService, in the deal that dealt a Dio.
        // StarRailExpress's numbers: REAL mood, the civilian sprint, does not see the time.
        // Dio is an ordinary special killer taking ONE killer slot (owner: "不再占用两个杀手位") at every player count
        // that leaves a seat for his partner, drawn only while Jotaro is enabled; fake mood, unlimited sprint, sees
        // the time. Neither is a Witch-skill role: both stay out of isRegisteredSkillRole. Their rules and services
        // are in role/civilian/jotaro and role/killer/dio.
        // 承太郎与迪奥（所有者 2026-12-09，StarRailExpress 联动职业，即残月的 noellesroles:jojo 与 noellesroles:dio）：注册在
        // 布袋鬼之后、偷渡客之前，此前的职业在 WatheRoles.ROLES 中的位置都不变。承太郎在前，因为迪奥的出现条件读取 jotaro 字段
        // （骨科大夫排在猎人之前也是同样的原因）。
        // 承太郎是警察一侧的平民，从不被抽取（出现条件恒为 false，与猫娘杀手相同）：只有 DioJotaroPairingService 会在发出迪奥的
        // 同一次发牌中发放他。残月数值：真实情绪、平民冲刺、看不到时间。
        // 迪奥是只占一个杀手位的普通特殊杀手（所有者：“不再占用两个杀手位”），只要人数还能给搭档留一个座位就可抽到，且仅在
        // 承太郎启用时抽取；伪装情绪、无限冲刺、可见时间。两者都不是魔女技能职业：不加入 isRegisteredSkillRole。规则与服务位于
        // role/civilian/jotaro 与 role/killer/dio。
        jotaro = SparkFactionApi.registerRole(FactionRoleDefinition.builder(JOTARO_ID, FactionIds.CIVILIAN)
                .color(JotaroRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .appearanceCondition(context -> false)
                .build());
        dio = SparkFactionApi.registerRole(FactionRoleDefinition.builder(DIO_ID, FactionIds.KILLER)
                .color(DioRules.ROLE_COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> DioJotaroPairingRules.canRandomDioAppear(
                        context.gameComponent().isRoleEnabled(jotaro),
                        context.totalPlayerCount()
                ))
                .build());
        // Registered before the Recruit and the Insider (nothing may follow the Insider). A Wathe-native neutral with
        // tasks and fake mood, available at every player count. It never blocks any win; at round end a living Stowaway
        // joins the winning team, and a dead one loses.
        // 注册在新兵与内应之前（内应之后不得再注册）。有任务、伪装情绪的 Wathe 原生中立职业，任何人数都可出现。它不阻止
        // 任何胜利；回合结束时活着的偷渡客加入获胜阵营，死亡的偷渡客判负。
        stowaway = SparkFactionApi.registerRole(FactionRoleDefinition.builder(STOWAWAY_ID, FactionIds.NEUTRAL)
                .color(StowawayRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .build());
        // Registered after the Stowaway and before the Recruit, so before every later civilian and the Insider
        // (nothing may follow the Insider). A Wathe-native neutral with tasks, real mood and passenger stamina,
        // available at every player count (PR #182 profile). It never wins and never blocks a win; its first committed
        // death turns it into the killer's side (roles/neutral/cat).
        // 注册在偷渡客之后、新兵之前，因而也在其后所有平民与内应之前（内应之后不得再注册）。有任务、真实情绪与乘客体力的
        // Wathe 原生中立职业，任何人数都可出现（PR #182 参数）。它永不获胜、也不阻挡任何胜利；第一次落定的死亡让它倒向凶手的
        // 阵营（roles/neutral/cat）。
        schrodingersCat = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SCHRODINGERS_CAT_ID,
                        FactionIds.NEUTRAL)
                .color(SchrodingersCatRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .build());
        // Registered before the Athlete, the Discoverer, Noa and the Insider (nothing may follow the Insider): an
        // ordinary task civilian (no coins or shop) drawn by Wathe's civilian assignment like the Fisher and the
        // Blind, never through a police slot. Its knife, gun and penalty rules live in roles/civilian/recruit.
        // 注册在运动员、探索者、诺亚与内应之前（内应之后不得再注册）：只做任务的普通平民（没有金币与商店），与钓鱼佬、盲人一样
        // 由 Wathe 平民分配抽取，从不占用警位。刀、枪与惩罚规则位于 roles/civilian/recruit。
        recruit = SparkFactionApi.registerRole(FactionRoleDefinition.builder(RECRUIT_ID, FactionIds.CIVILIAN)
                .color(RecruitRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Registered after the Recruit, before the Discoverer, Noa and the Insider (nothing may follow the Insider): an
        // ordinary task civilian drawn by Wathe's civilian assignment, never through a police slot, with unlimited
        // stamina (-1). Its dash lives in roles/civilian/athlete. Never a Witch-skill role: kept out of
        // isRegisteredSkillRole.
        // 注册在新兵之后、探索者、诺亚与内应之前（内应之后不得再注册）：由 Wathe 平民分配抽取、从不占用警位的普通任务平民，体力无限
        // （-1）。冲刺位于 roles/civilian/athlete。不是魔女技能职业：不加入 isRegisteredSkillRole。
        athlete = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ATHLETE_ID, FactionIds.CIVILIAN)
                .color(AthleteRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(-1)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Registered after the Athlete, before Noa and the Insider (nothing may follow the Insider): an ordinary task
        // civilian drawn by Wathe's civilian assignment, never through a police slot. The plain civilian 10 s cap: the
        // 25% slower sprint drain is DiscovererSprintDrainMixin, not a bigger cap. Passives and shop live in
        // roles/civilian/discoverer.
        // 注册在运动员之后、诺亚与内应之前（内应之后不得再注册）：由 Wathe 平民分配抽取的普通任务平民，从不占用警位。
        // 冲刺上限为普通平民的 10 秒：疾跑消耗慢 25% 由 DiscovererSprintDrainMixin 实现，而不是加大上限。
        // 被动与商店位于 roles/civilian/discoverer。
        discoverer = SparkFactionApi.registerRole(FactionRoleDefinition.builder(DISCOVERER_ID, FactionIds.CIVILIAN)
                .color(DiscovererRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Registered after the Discoverer, before the Ragpicker and the Insider (nothing may follow the Insider):
        // 城崎诺亚, a task civilian drawn by Wathe's civilian assignment, never through a police slot. REAL mood is
        // required: her sanity picks the painting table and a -100% breakdown still kills her. Her painting, coins, shop
        // and kill rules live in roles/civilian/noa. Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 注册在探索者之后、拾荒者与内应之前（内应之后不得再注册）：城崎诺亚，由 Wathe 平民分配抽取、从不占用警位的任务平民。
        // 必须是真实理智：她的理智决定作画结果表，-100% 的精神崩溃照样会杀死她。作画、金币、商店与击杀规则位于
        // roles/civilian/noa。不是魔女技能职业：不加入 isRegisteredSkillRole。
        noa = SparkFactionApi.registerRole(FactionRoleDefinition.builder(NOA_ID, FactionIds.CIVILIAN)
                .color(NoaRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Ragpicker (拾荒者, PR #184): registered after Noa and before the Dominator and the Insider, since nothing may
        // follow the Insider (InsiderRegistrationContractTest). An ordinary civilian (REAL mood, passenger stamina, no
        // appearance condition) drawn by Wathe's civilian pass; never a police variant and never a Witch-skill role.
        // 拾荒者（PR #184）：注册在诺亚之后、支配者与内应之前，因为内应之后不得再注册（InsiderRegistrationContractTest）。
        // 普通平民（真实情绪、乘客体力、无出现条件），由 Wathe 平民分配抽取；既不是警察变体，也不是魔女技能职业。
        ragpicker = SparkFactionApi.registerRole(FactionRoleDefinition.builder(RAGPICKER_ID, FactionIds.CIVILIAN)
                .color(JunkerRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Dominator (支配者, PR #192): a killer with Wathe's Killer profile (FAKE mood, unlimited sprint, round clock)
        // whose shared ability key (G) marks a player through walls and then forces that player to fire one shot;
        // the runtime lives in roles/killer/dominator, mixin/dominator and client/dominator (CONTEXT.md). Registered
        // after the Ragpicker, before the Accountant and the Insider (nothing may follow the Insider). The default
        // one-player spawn group keeps it to one killer slot, at most one per round, like the Ninja. Never a
        // Witch-skill role and never in the gui.sparkdlc.skills panel.
        // 支配者（PR #192）：沿用 Wathe 杀手参数（伪装情绪、无限冲刺、可见回合时间）的杀手，共享技能键（G）可穿墙标记一名
        // 玩家，随后强制该玩家开一枪；运行时位于 roles/killer/dominator、mixin/dominator 与 client/dominator（见 CONTEXT.md）。
        // 注册在拾荒者之后、会计与内应之前（内应之后不得再注册）。默认单人分配组使它只占一个杀手位、每局至多一人，与忍者
        // 相同。不是魔女技能职业，也不进入 gui.sparkdlc.skills 面板。
        dominator = SparkFactionApi.registerRole(FactionRoleDefinition.builder(DOMINATOR_ID, FactionIds.KILLER)
                .color(DominatorRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // Accountant (会计, PR #195): registered after the Dominator, right before the Insider (nothing may follow the
        // Insider, InsiderRegistrationContractTest), so only the Insider's own index shifts. An ordinary task civilian
        // (REAL mood, passenger stamina, no clock, no appearance condition) drawn by Wathe's civilian pass; never a
        // police variant, never a Witch-skill role (kept out of isRegisteredSkillRole) and never in the
        // gui.sparkdlc.skills panel. Its coins, shop and passbook live in roles/civilian/accountant.
        // 会计（PR #195）：注册在支配者之后、紧挨内应之前（内应之后不得再注册，InsiderRegistrationContractTest），因此只有
        // 内应自身的下标改变。普通任务平民（真实情绪、乘客体力、不可见回合时间、无出现条件），由 Wathe 平民分配抽取；
        // 不是警察变体，不是魔女技能职业（不加入 isRegisteredSkillRole），也不进入 gui.sparkdlc.skills 面板。
        // 金币、商店与存折位于 roles/civilian/accountant。
        accountant = SparkFactionApi.registerRole(FactionRoleDefinition.builder(ACCOUNTANT_ID, FactionIds.CIVILIAN)
                .color(AccountantRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // 夏目安安 Natsume Anan (PR #194): killer hypnotist, registered with the author's fork parameters (KILLER,
        // REAL mood, round clock) except stamina, unlimited since PR #30 (it was the fork's 8 s sprint cap). It follows
        // the Accountant (as in the fork) and sits right before the Insider, since nothing may follow the Insider, so
        // only the Insider's own index shifts.
        // 夏目安安（PR #194）：杀手催眠师，沿用作者 fork 中的参数（杀手、真实理智、可见回合时间），体力除外：自 PR #30 起为
        // 无限（此前为 fork 的 8 秒冲刺上限）。fork 中同样排在会计之后；此处紧挨内应之前（内应之后不得再注册），因此只有内应
        // 自身的下标改变。
        natsumeAnan = SparkFactionApi.registerRole(FactionRoleDefinition.builder(NATSUME_ID, FactionIds.KILLER)
                .color(dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // BEAR (2026-11-05): registered after 夏目安安, right before the Insider (nothing may follow the Insider,
        // InsiderRegistrationContractTest), so only the Insider's own index shifts. An ordinary task civilian with the
        // USEC stamina cap (REAL mood, UsecRules.MAX_SPRINT_TICKS, no round clock, no appearance condition) drawn by
        // Wathe's civilian pass; never a police variant (not in PoliceRoles or the police VARIANT_IDS pool), never a
        // Witch-skill role (kept out of isRegisteredSkillRole) and never in the gui.sparkdlc.skills panel. Its
        // coins, shop, kit and smoke live in roles/civilian/bear.
        // BEAR（2026-11-05）：注册在夏目安安之后、紧挨内应之前（内应之后不得再注册，InsiderRegistrationContractTest），因此
        // 只有内应自身的下标改变。普通任务平民，体力上限与 USEC 相同（真实情绪、UsecRules.MAX_SPRINT_TICKS、不可见回合时间、
        // 无出现条件），由 Wathe 平民分配抽取；不是警察变体（不在 PoliceRoles 与警察 VARIANT_IDS 池中），不是魔女技能职业
        // （不加入 isRegisteredSkillRole），也不进入 gui.sparkdlc.skills 面板。金币、商店、装备与烟雾位于
        // roles/civilian/bear。
        bear = SparkFactionApi.registerRole(FactionRoleDefinition.builder(BEAR_ID, FactionIds.CIVILIAN)
                .color(BearRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(UsecRules.MAX_SPRINT_TICKS)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Specter (PR #207): a killer (native Wathe KILLER, FAKE mood, unlimited sprint, round clock),
        // registered after BEAR and right before the Insider, which stays last; skills and state live in
        // roles/killer/specter (CONTEXT.md). Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 幽魂（PR #207）：杀手（原生 Wathe KILLER、虚假理智、无限体力、可见回合时间），注册在 BEAR 之后、
        // 内应之前，内应仍为最后一个；技能与状态位于 roles/killer/specter（见 CONTEXT.md）。不是魔女技能职业：不加入
        // isRegisteredSkillRole。
        specter = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SPECTER_ID, FactionIds.KILLER)
                .color(SpecterRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .appearanceCondition(context -> !context.isRoleAssigned(sackGhost))
                .build());
        // 布袋鬼 the Sack Ghost is mutually exclusive with the Specter and the Bell Ringer (owner 2026-12-12); the
        // Specter and the Bell Ringer stay compatible with each other. Wathe's draw drops every role a dealt role
        // excludes (both directions), and DualSelectOffers reads the same set; the appearance conditions cover a role
        // forced before the draw.
        // 布袋鬼与幽魂、敲钟人互斥（所有者 2026-12-12）；幽魂与敲钟人彼此仍可同局。Wathe 的抽取会去掉已发职业所排斥的每个职业
        // （双向），双选模式 DualSelectOffers 读取同一集合；出现条件覆盖抽取前被强制指定的职业。
        sackGhost.addMutualExclusion(specter);
        sackGhost.addMutualExclusion(bellRinger);
        // Medium (通灵师, 2026-11-10): registered after the Specter, before the Charon and the Insider (nothing may follow
        // the Insider, InsiderRegistrationContractTest), so only the Insider's own index shifts. An ordinary task
        // civilian (REAL mood, passenger stamina, no round clock, no appearance condition) drawn by Wathe's civilian
        // pass; never a police variant, never a Witch-skill role (kept out of isRegisteredSkillRole). Its skills
        // (通灵 on the shared ability key, 幽灵的加护 on Role Skill 2, 招魂 from the inventory screen) and task coins live in roles/civilian/medium; the
        // letter/title text still falls back to the Wathe civilian wording.
        // 通灵师（2026-11-10）：注册在幽魂之后、卡戎与内应之前（内应之后不得再注册，InsiderRegistrationContractTest），
        // 因此只有内应自身的下标改变。普通任务平民（真实情绪、乘客体力、不可见回合时间、无出现条件），由 Wathe 平民
        // 分配抽取；不是警察变体，不是魔女技能职业（不加入 isRegisteredSkillRole）。技能（共享技能键上的通灵、
        // 职业技能 2 上的幽灵的加护、背包界面里的招魂）与任务金币位于 roles/civilian/medium；信件/标题文本仍沿用 Wathe 平民措辞。
        medium = SparkFactionApi.registerRole(FactionRoleDefinition.builder(MEDIUM_ID, FactionIds.CIVILIAN)
                .color(MediumRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Charon (PR #202) and its Lost Soul: registered after the Medium and right before the Insider, which stays
        // last (InsiderRegistrationContractTest), so only the Insider's own index shifts. A Wathe-native neutral with
        // the Fiend's stance (FAKE mood, no tasks, no round clock), drawn from MIN_PLAYERS up. The pardon, the ferry,
        // the marks, the feign death and the Soul Moment live in roles/neutral/ferryman. Never Witch-skill roles: kept
        // out of isRegisteredSkillRole.
        // 卡戎（PR #202）与迷失的灵魂：注册在通灵师之后、紧挨内应之前（内应仍为最后一个，InsiderRegistrationContractTest），
        // 因此只有内应自身的下标改变。原生 Wathe 中立，参数与魔人相同（虚假情绪、无任务、不可见回合时间），人数达到
        // MIN_PLAYERS 起才抽取。宽恕、摆渡、标记、假死与亡魂时刻位于 roles/neutral/ferryman。均不是魔女技能职业：不加入
        // isRegisteredSkillRole。
        ferryman = SparkFactionApi.registerRole(FactionRoleDefinition.builder(FERRYMAN_ID, FactionIds.NEUTRAL)
                .color(FerrymanRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> context.getTotalPlayerCount() >= FerrymanRules.MIN_PLAYERS)
                .build());
        // Lost Soul: never drawn on its own; the Soul Moment assigns it to the players whose bodies the Charon ferried.
        // 迷失的灵魂：从不单独抽取；亡魂时刻把它分配给卡戎摆渡过其遗体的玩家。
        lostSoul = SparkFactionApi.registerRole(FactionRoleDefinition.builder(LOST_SOUL_ID, FactionIds.NEUTRAL)
                .color(0x7FB2C9)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .appearanceCondition(context -> false)
                .build());
        // 远野汉娜 Tono Hanna (PR #212, reworked in review 2026-11-11): registered after the Lost Soul and before
        // 橘雪莉 (PR #206), 二阶堂希罗 and the Insider, which stays last (nothing may follow the Insider,
        // InsiderRegistrationContractTest), so only the later indices shift. An ordinary task civilian (REAL mood: the
        // float penalty drains real sanity; passenger stamina, no round clock, no appearance condition) drawn by
        // Wathe's civilian pass; never a police variant. Her float, coins, shop and items live in
        // roles/civilian/hanna. She uses the shared mana pool (WitchManaRules) but is never a Witch-skill role: kept
        // out of isRegisteredSkillRole, so she never gets a witch skill or the witch skill panel.
        // 远野汉娜（PR #212，2026-11-11 审核中重写）：注册在迷失的灵魂之后，橘雪莉（PR #206）、二阶堂希罗与内应之前（内应仍为
        // 最后一个，内应之后不得再注册，InsiderRegistrationContractTest），因此只有其后的下标改变。普通任务平民（真实理智：
        // 浮游惩罚扣的是真实理智；乘客体力、不可见回合时间、无出现条件），由 Wathe 平民分配抽取；不是警察变体。浮游、金币、
        // 商店与物品位于 roles/civilian/hanna。她使用共享魔力池（WitchManaRules），但不是魔女技能职业：不加入
        // isRegisteredSkillRole，因此既不会获得魔女技能，也不会出现魔女技能面板。
        hanna = SparkFactionApi.registerRole(FactionRoleDefinition.builder(HANNA_ID, FactionIds.CIVILIAN)
                .color(HannaRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // 橘雪莉 Tachibana Sherry (PR #206): registered after Tono Hanna and before 二阶堂希罗 and the Insider, which
        // stays last (InsiderRegistrationContractTest), so only the later indices shift. An ordinary task civilian
        // (REAL mood, 1.5x passenger stamina, no round clock, no appearance condition) drawn by Wathe's civilian pass;
        // never a police variant. A mana role (WitchManaRules) with her own 巨力魔法, but never a Witch-skill role: kept
        // out of isRegisteredSkillRole and out of the witch skill panel (AGENTS.md panel rule). Her skills, coins,
        // badge and reveals live in roles/civilian/sherry; the letter/title text falls back to the Wathe civilian wording.
        // 橘雪莉（PR #206）：注册在远野汉娜之后、二阶堂希罗与内应之前（内应仍为最后一个，InsiderRegistrationContractTest），
        // 因此只有其后的下标改变。普通任务平民（真实情绪、1.5 倍乘客体力、不可见回合时间、无出现条件），由 Wathe 平民分配
        // 抽取；不是警察变体。属于魔力职业（WitchManaRules）并拥有自己的巨力魔法，但不是魔女技能职业：不加入
        // isRegisteredSkillRole，也不进入魔女技能面板（AGENTS.md 面板规则）。技能、金币、徽章与揭示位于
        // roles/civilian/sherry；信件/标题文本沿用 Wathe 平民措辞。
        sherry = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SHERRY_ID, FactionIds.CIVILIAN)
                .color(SherryRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(SherryRules.MAX_SPRINT_TICKS)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // 二阶堂希罗 Nikaido Hiro (2026-11-11): a killer with the Specter's profile (native Wathe KILLER,
        // FAKE mood, unlimited sprint, round clock), one killer slot, no appearance condition (drawn at any player
        // count). Registered after 橘雪莉 (main's PR #206) and right before the Insider, which stays last
        // (InsiderRegistrationContractTest), so only the Insider's own index shifts. Skills, shop and state live in
        // roles/killer/hiro, the Rope in item/rope (CONTEXT.md). A mana role on the Witch Maiden's numbers
        // (mana/WitchManaRules) but never a Witch-skill role: kept out of isRegisteredSkillRole and out of the
        // gui.sparkdlc.skills panel.
        // 二阶堂希罗（2026-11-11）：杀手，参数与幽魂相同（原生 Wathe KILLER、伪装情绪、无限冲刺、可见回合
        // 时间），占 1 个杀手名额，无出现条件（任何人数都可抽取）。注册在橘雪莉（PR #206）之后、紧挨内应之前（内应仍为最后一个，
        // InsiderRegistrationContractTest），因此只有内应自身的下标改变。技能、商店与状态位于 roles/killer/hiro，绳索位于
        // item/rope（见 CONTEXT.md）。魔力沿用巫女的数值（mana/WitchManaRules），但不是魔女技能职业：不加入
        // isRegisteredSkillRole，也不进入 gui.sparkdlc.skills 面板。
        nikaidoHiro = SparkFactionApi.registerRole(FactionRoleDefinition.builder(NIKAIDO_HIRO_ID, FactionIds.KILLER)
                .color(HiroRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER)
                .build());
        // 泽渡可可 Sawatari Koko (PR #223, rebuilt in review 2026-11-13): a Wathe-native neutral with fake tasks (FAKE
        // mood), passenger stamina and no round clock, drawn at any player count. Registered after 二阶堂希罗 and right
        // before the Insider, which stays last (InsiderRegistrationContractTest), so only the Insider's own index
        // shifts. Streams, shop, key and win live in roles/neutral/koko (CONTEXT.md). A mana role on the Murderous
        // Witch's regeneration (mana/WitchManaRules) but never a Witch-skill role: kept out of
        // isRegisteredSkillRole and out of the gui.sparkdlc.skills panel.
        // 泽渡可可（PR #223，2026-11-13 审核时重建）：Wathe 原生中立职业，有假任务（伪装情绪）、乘客体力、不可见回合时间，
        // 任何人数都可抽取。注册在二阶堂希罗之后、紧挨内应之前（内应仍为最后一个，InsiderRegistrationContractTest），因此
        // 只有内应自身的下标改变。直播、商店、钥匙与胜利条件位于 roles/neutral/koko（见 CONTEXT.md）。魔力恢复与杀意魔女
        // 相同（mana/WitchManaRules），但不是魔女技能职业：不加入 isRegisteredSkillRole，也不进入
        // gui.sparkdlc.skills 面板。
        koko = SparkFactionApi.registerRole(FactionRoleDefinition.builder(KOKO_ID, FactionIds.NEUTRAL)
                .color(KokoRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(KokoRules.MAX_SPRINT_TICKS)
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .build());
        // 犯罪推理学家 Criminal Reasoner (PR #228): a Wathe-native neutral with fake tasks (FAKE mood), passenger
        // stamina and no round clock. Registered after 泽渡可可 and before the Insider, which stays last
        // (InsiderRegistrationContractTest). Menu, invisibility, key and win live in roles/neutral/criminalreasoner
        // (CONTEXT.md). Never a Witch-skill role: kept out of isRegisteredSkillRole and out of the
        // gui.sparkdlc.skills panel.
        // 犯罪推理学家（PR #228）：Wathe 原生中立职业，有假任务（伪装情绪）、乘客体力、不可见回合时间。注册在泽渡可可之后、
        // 内应之前（内应仍为最后一个，InsiderRegistrationContractTest）。菜单、隐身、钥匙与胜利条件位于
        // roles/neutral/criminalreasoner（见 CONTEXT.md）。不是魔女技能职业：不加入 isRegisteredSkillRole，也不进入
        // gui.sparkdlc.skills 面板。
        criminalReasoner = SparkFactionApi.registerRole(FactionRoleDefinition.builder(CRIMINAL_REASONER_ID,
                        FactionIds.NEUTRAL)
                .color(CriminalReasonerRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.NEUTRAL)
                .build());
        // 规划大师 Master Planner (PR #219, rebuilt in review 2026-11-16): registered after 犯罪推理学家 (PR #228) and
        // right before the Insider, which stays last (InsiderRegistrationContractTest), so only the Insider's own index shifts. An
        // ordinary task civilian (REAL mood, passenger stamina, no round clock, no appearance condition) drawn by
        // Wathe's civilian pass; never a police variant, never a Witch-skill role (kept out of
        // isRegisteredSkillRole) and never in the gui.sparkdlc.skills panel. Recommendations, task income, the
        // task slip and the next-task passive live in roles/civilian/planner.
        // 规划大师（PR #219，2026-11-16 审核时重建）：注册在犯罪推理学家（PR #228）之后、紧挨内应之前（内应仍为最后一个，
        // InsiderRegistrationContractTest），因此只有内应自身的下标改变。普通任务平民（真实理智、乘客体力、不可见回合时间、
        // 无出现条件），由 Wathe 平民分配抽取；不是警察变体，不是魔女技能职业（不加入 isRegisteredSkillRole），也不
        // 进入 gui.sparkdlc.skills 面板。推荐、任务收入、任务单与下一任务被动位于 roles/civilian/planner。
        plannerMaster = SparkFactionApi.registerRole(FactionRoleDefinition.builder(PLANNER_MASTER_ID,
                        FactionIds.CIVILIAN)
                .color(PlannerRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // 狮身豪 Sphinx Hao (2026-11-17): the second Team Jiahao member (native Wathe JIAHAO) with the Insider's profile
        // (FAKE mood with fake tasks, civilian stamina, round clock). Registered right before the Insider, which stays last
        // (InsiderRegistrationContractTest), so only the Insider's own index shifts. Never drawn by a Wathe pass: the
        // Team Jiahao third-faction lineup draws its second seat from the enabled Insider, Sphinx Hao or Sniper
        // (JiahaoThirdFactionLineup). Not in PoliceRoles (the public tablet channel only, no police
        // channel); never a Witch-skill role (kept out of isRegisteredSkillRole and the gui.sparkdlc.skills
        // panel). Skills, hao, shop and key live in roles/neutral/sphinxhao.
        // 狮身豪（2026-11-17）：嘉豪阵营第二名成员（原生 Wathe JIAHAO），参数与内应相同（伪装情绪带假任务、平民体力、可见回合
        // 时间）。注册在内应之前、紧挨内应（内应仍为最后一个，InsiderRegistrationContractTest），因此只有内应自身的下标改变。
        // 从不由 Wathe 分配抽取：嘉豪阵营先抽黑警，再从启用的内应、狮身豪、狙击手中等概率抽取同伴
        // （JiahaoThirdFactionLineup）。不加入 PoliceRoles（只有公共频道平板，没有警用频道）；不是魔女技能职业（不加入 isRegisteredSkillRole，
        // 也不进入 gui.sparkdlc.skills 面板）。技能、豪度值、商店与钥匙位于 roles/neutral/sphinxhao。
        sphinxHao = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SPHINX_HAO_ID, SparkDlcFactions.JIAHAO)
                .color(SphinxHaoRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(true)
                .appearanceCondition(context -> false)
                .build());
        // The Sniper (owner 2026-11-17) is another Team Jiahao member (native Wathe JIAHAO) with the Corrupt Cop's
        // profile, registered right after 狮身豪 and right before the Insider, so the Insider stays the last entry
        // (InsiderRegistrationContractTest). Team Jiahao's third-faction draw can fill the partner seat with a Sniper;
        // a forced Sniper fills the same seat beside the Corrupt Cop
        // (JiahaoThirdFactionLineup). Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 狙击手（所有者 2026-11-17）是另一名嘉豪阵营成员（原生 Wathe JIAHAO），参数与黑警相同，注册在狮身豪之后、紧挨内应之前，
        // 使内应仍是最后一项（InsiderRegistrationContractTest）。嘉豪阵营可随机抽到狙击手；强制指定的狙击手也占用黑警旁的同伴席位（JiahaoThirdFactionLineup）。不是魔女技能职业：不加入
        // isRegisteredSkillRole。
        sniper = SparkFactionApi.registerRole(FactionRoleDefinition.builder(SNIPER_ID, SparkDlcFactions.JIAHAO)
                .color(SniperRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(true)
                .appearanceCondition(context -> false)
                .build());
        // 水果贩 Fruit Vendor (owner 2026-11-28, PR #16): registered right after the Sniper and right before the Insider,
        // which stays last (InsiderRegistrationContractTest), so only the Insider's own index shifts. An ordinary task
        // civilian with the Master Planner's profile (native Wathe CIVILIAN, so she counts as an innocent for Wathe's
        // win check; REAL mood, passenger stamina, no round clock, no appearance condition) drawn by Wathe's civilian
        // pass; never a police variant, never a Witch-skill role (kept out of isRegisteredSkillRole). Shop, coins and
        // the banana peel live in role/civilian/fruitvendor.
        // 水果贩（所有者 2026-11-28，PR #16）：注册在狙击手之后、紧挨内应之前（内应仍为最后一个，
        // InsiderRegistrationContractTest），因此只有内应自身的下标改变。普通任务平民，参数与规划大师相同（原生 Wathe
        // CIVILIAN，因此在 Wathe 的胜负判定中算作好人；真实理智、乘客体力、不可见回合时间、无出现条件），由 Wathe 平民分配
        // 抽取；不是警察变体，不是魔女技能职业（不加入 isRegisteredSkillRole）。商店、金币与香蕉皮位于
        // role/civilian/fruitvendor。
        fruitVendor = SparkFactionApi.registerRole(FactionRoleDefinition.builder(FRUIT_VENDOR_ID, FactionIds.CIVILIAN)
                .color(FruitVendorRules.COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        DualFacedRoles.register();
        XiaKe.registerRole();
        // 巨幕 Dream (PR #21): an ordinary killer (FAKE mood, round clock), registered after XiaKe and before the Commander
        // and the Insider, which stays last (InsiderRegistrationContractTest), so only the Insider's own index shifts.
        // 巨幕（PR #21）：普通杀手（伪装情绪、可见回合时间），注册在侠客之后、指挥官与内应之前（内应仍为最后一个，
        // InsiderRegistrationContractTest），因此只有内应自身的下标改变。
        dream = SparkFactionApi.registerRole(FactionRoleDefinition.builder(DreamRole.ID, FactionIds.KILLER)
                .color(0x4EBA12).moodType(Role.MoodType.FAKE).canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER).build());
        // The Commander (PR #21): a killer (FAKE mood, round clock) registered after XiaKe and the Dream, right before the
        // Insider (nothing may follow the Insider), so only the Insider's own index shifts.
        // 指挥官（PR #21）：杀手职业（伪装情绪、可见回合时间），注册在侠客与巨幕之后、紧挨内应之前（内应之后不得再注册），
        // 因此只有内应自身的下标改变。
        commander = SparkFactionApi.registerRole(FactionRoleDefinition.builder(CommanderRole.ID, FactionIds.KILLER)
                .color(CommanderRole.COLOR).moodType(Role.MoodType.FAKE).canSeeTime(true)
                .nativeWatheFaction(Faction.KILLER).build());
        // The Barbarian (owner 2026-12-09, StarRailExpress's 野人): an ordinary task civilian with the Fruit Vendor's
        // profile (native Wathe CIVILIAN, real mood, passenger stamina, no round clock, no appearance condition), drawn
        // by Wathe's civilian pass; registered after the Commander and right before the Insider, which stays last, so
        // only the Insider's own index shifts. Not a police variant, never a Witch-skill role. The berserk form, the
        // gun rule and Smoke Breath are in role/civilian/barbarian.
        // 野人（所有者 2026-12-09，残月的野人）：普通任务平民，参数与水果商相同（原生 Wathe CIVILIAN、真实理智、乘客体力、不可见
        // 回合时间、无出现条件），由 Wathe 平民分配抽取；注册在指挥官之后、紧挨内应之前（内应仍为最后一个），因此只有内应自身的下标
        // 改变。不是警察变体，不是魔女技能职业。魔了形态、捡枪规则与烟雾吐息位于 role/civilian/barbarian。
        barbarian = SparkFactionApi.registerRole(FactionRoleDefinition.builder(BARBARIAN_ID, FactionIds.CIVILIAN)
                .color(BarbarianRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Tomato Head (owner 2026-12-09, StarRailExpress's 特码头): an ordinary task civilian with the Barbarian's
        // profile, drawn by Wathe's civilian pass; registered after the Barbarian and right before the Insider, which
        // stays last, so only the Insider's own index shifts. Not a police variant, never a Witch-skill role. The
        // knockback, the transform and the tomato form are in role/civilian/tomatohead; the Tomato is an item of no
        // role (item/tomato).
        // 特码头（所有者 2026-12-09，残月的特码头）：普通任务平民，参数与野人相同，由 Wathe 平民分配抽取；注册在野人之后、紧挨内应
        // 之前（内应仍为最后一个），因此只有内应自身的下标改变。不是警察变体，不是魔女技能职业。击退、变身与西红柿形态位于
        // role/civilian/tomatohead；西红柿是不属于任何职业的物品（item/tomato）。
        tomatoHead = SparkFactionApi.registerRole(FactionRoleDefinition.builder(TOMATO_HEAD_ID, FactionIds.CIVILIAN)
                .color(TomatoHeadRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Priest (owner 2026-12-09, StarRailExpress's 神父): a civilian no pass ever deals (the appearance condition
        // is always false). The only way in is the conversion of a living Time Keeper who holds the hidden trait
        // 神的使命 (role/civilian/priest/PriestConversion). StarRailExpress's numbers: REAL mood, unlimited sprint, sees
        // the round clock. Registered after the Tomato Head and right before the Insider, which stays last, so only
        // the Insider's own index shifts. Not a police variant, never a Witch-skill role.
        // 神父（所有者 2026-12-09，残月的神父）：任何分配都不会发放的平民（出场条件恒为 false）。唯一的途径是持有隐藏词条
        // “神的使命”的存活计时员的转变（role/civilian/priest/PriestConversion）。数值与残月相同：真实理智、无限体力、可见对局
        // 时钟。注册在特码头之后、紧挨内应之前（内应仍为最后一个），因此只有内应自身的下标改变。不是警察变体，不是魔女技能职业。
        priest = SparkFactionApi.registerRole(FactionRoleDefinition.builder(PRIEST_ID, FactionIds.CIVILIAN)
                .color(PriestRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(-1)
                .canSeeTime(true)
                .appearanceCondition(context -> false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // The Decree Mage (owner 2026-12-09, StarRailExpress's 律令法师): an ordinary task civilian with the Tomato
        // Head's profile, drawn by Wathe's civilian pass; registered after the Priest and right before the
        // Insider, which stays last, so only the Insider's own index shifts. Not a police variant, never a Witch-skill
        // role. The decrees, their domains and the cast are in role/civilian/decreemage.
        // 律令法师（所有者 2026-12-09，残月的律令法师）：普通任务平民，参数与特码头相同，由 Wathe 平民分配抽取；注册在神父之后、
        // 紧挨内应之前（内应仍为最后一个），因此只有内应自身的下标改变。不是警察变体，不是魔女技能职业。律令、领域与施放位于
        // role/civilian/decreemage。
        decreeMage = SparkFactionApi.registerRole(FactionRoleDefinition.builder(DECREE_MAGE_ID, FactionIds.CIVILIAN)
                .color(DecreeMageRules.ROLE_COLOR)
                .moodType(Role.MoodType.REAL)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(false)
                .nativeWatheFaction(Faction.CIVILIAN)
                .build());
        // Appended last so existing registration order stays unchanged; a Team Jiahao member (native Wathe JIAHAO) with
        // the Corrupt Cop's profile (FAKE mood with tasks, civilian stamina, round clock). Never drawn by a Wathe pass:
        // the third-faction draw deals it beside the Corrupt Cop when Team Jiahao has a second slot
        // (JiahaoThirdFactionLineup, owner 2026-11-16). Never a Witch-skill role: kept out of isRegisteredSkillRole.
        // 追加在最后以保持既有注册顺序不变；嘉豪阵营成员（原生 Wathe JIAHAO），参数与黑警相同（伪装情绪但有任务、平民体力、
        // 可见回合时间）。从不由 Wathe 分配抽取：嘉豪阵营有第二个名额时，由第三阵营抽取与黑警一起发放
        //（JiahaoThirdFactionLineup，所有者 2026-11-16）。不是魔女技能职业：不加入 isRegisteredSkillRole。
        insider = SparkFactionApi.registerRole(FactionRoleDefinition.builder(INSIDER_ID, SparkDlcFactions.JIAHAO)
                .color(InsiderRules.COLOR)
                .moodType(Role.MoodType.FAKE)
                .maxSprintTime(GameConstants.getInTicks(0, 10))
                .canSeeTime(true)
                .appearanceCondition(context -> false)
                .build());
    }

    private static void registerNativeWatheRoles() {
        apprenticeWitch = WatheRoles.registerRole(new Role(
                APPRENTICE_WITCH_ID,
                0x00BAFC,
                true,
                false,
                Role.MoodType.REAL,
                GameConstants.getInTicks(0, 10),
                false,
                // Never one of Wathe's once-each special civilian picks: she only fills plain-civilian fallback seats
                // (ApprenticeCivilianPool, owner 2026-11-11; no 24-player minimum, no quota).
                // 不参与 Wathe 每职业一次的特殊平民抽取：只填普通平民兜底席位（ApprenticeCivilianPool，
                // 所有者 2026-11-11；无 24 人门槛、无名额）。
                context -> false
        ));
        murderousWitch = WatheRoles.registerRole(new Role(
                MURDEROUS_WITCH_ID,
                0x7A3857,
                false,
                false,
                Role.MoodType.FAKE,
                -1,
                false,
                RoleAppearanceCondition.minPlayers(24)
        ));
    }

    private static void ensureRegistered() {
        if (!registered) {
            register();
        }
    }

    private static List<Role> assassinGuessRolesInOrder() {
        return List.of(
                apprenticeWitch,
                prophet,
                orthopedist,
                saint,
                // The Ragpicker joins the civilian block too, before the Perfumer so the run from the Perfumer to the
                // Tarot Reader stays adjacent. 拾荒者同样加入平民段，排在调香师之前，使调香师至塔罗师一段保持相邻。
                ragpicker,
                perfumer,
                // The Recruit, the Athlete, the Discoverer, Noa, the Accountant (PR #195), then BEAR (2026-11-05),
                // the Medium (2026-11-10) and Tono Hanna (PR #212, 2026-11-11) join the civilian block; the promotion
                // identities stay the tail.
                // 新兵、运动员、探索者、诺亚、会计（PR #195）、BEAR（2026-11-05）、其后的通灵师（2026-11-10）与远野汉娜
                // （PR #212，2026-11-11）加入平民段；晋升身份始终位于末尾。
                recruit,
                athlete,
                discoverer,
                noa,
                accountant,
                bear,
                medium,
                hanna,
                // 橘雪莉 (PR #206) closes the newer civilian run, after Tono Hanna. / 橘雪莉（PR #206）排在远野汉娜之后。
                sherry,
                // 规划大师 (PR #219) follows 橘雪莉, before the Pig God; the promotion identities stay the tail.
                // 规划大师（PR #219）排在橘雪莉之后、猪神之前；晋升身份仍位于末尾。
                plannerMaster,
                // 水果贩 (PR #16) follows 规划大师, before the Pig God; the promotion identities stay the tail.
                // 水果贩（PR #16）排在规划大师之后、猪神之前；晋升身份仍位于末尾。
                fruitVendor,
                // The Barbarian (2026-12-09) follows the Fruit Vendor in the civilian block; presentation only.
                // 野人（2026-12-09）在平民段中排在水果商之后；仅影响展示顺序。
                barbarian,
                // The Tomato Head (2026-12-09) follows the Barbarian; presentation only.
                // 特码头（2026-12-09）排在野人之后；仅影响展示顺序。
                tomatoHead,
                // The Priest (2026-12-09) follows the Tomato Head; presentation only.
                // 神父（2026-12-09）排在特码头之后；仅影响展示顺序。
                priest,
                // The Decree Mage (2026-12-09) follows the Priest; presentation only.
                // 律令法师（2026-12-09）排在神父之后；仅影响展示顺序。
                decreeMage,
                pigGod,
                tarotReader,
                fisher,
                judge,
                blind,
                ninja,
                witchMaiden,
                hunter,
                kidnapper,
                bellRinger,
                timeStealer,
                magician,
                // The Dominator (PR #192) joins the killer block right after the Magician; NoellesRoles sends role
                // identifiers, so this order is presentation only and the promotion identities stay the tail.
                // 支配者（PR #192）加入杀手段，紧随魔术师；NoellesRoles 发送的是职业标识符，此顺序仅影响展示，晋升身份
                // 仍位于末尾。
                dominator,
                // 夏目安安 (PR #194) joins the killer block after the Dominator (the fork listed it after Noa, outside
                // the killer block). 夏目安安（PR #194）加入杀手段，排在支配者之后（fork 中排在诺亚之后、杀手段之外）。
                natsumeAnan,
                dream,
                commander,
                // The Specter (PR #207) joins the killer block after 夏目安安; the promotion identities stay the tail.
                // 幽魂（PR #207）加入杀手段，排在夏目安安之后；晋升身份仍位于末尾。
                specter,
                // 二阶堂希罗 (2026-11-11) joins the killer block after the Specter; the promotion identities stay the tail.
                // 二阶堂希罗（2026-11-11）加入杀手段，排在幽魂之后；晋升身份仍位于末尾。
                nikaidoHiro,
                // 猫娘召唤师 and 猫娘杀手 (2026-12-09) join the killer block after 二阶堂希罗; presentation only.
                // 猫娘召唤师与猫娘杀手（2026-12-09）加入杀手段，排在二阶堂希罗之后；仅影响展示。
                catNecromancer,
                catKiller,
                // 蕾米莉亚 and 大小姐的仆从 (2026-12-09) join the killer block after 猫娘杀手; presentation only.
                // 蕾米莉亚与大小姐的仆从（2026-12-09）加入杀手段，排在猫娘杀手之后；仅影响展示。
                remilia,
                remiliaServant,
                // 布袋鬼 (2026-12-09) joins the killer block after 大小姐的仆从; presentation only.
                // 布袋鬼（2026-12-09）加入杀手段，排在大小姐的仆从之后；仅影响展示。
                sackGhost,
                // 迪奥 Dio (2026-12-09) joins the killer block after 布袋鬼; presentation only.
                // 迪奥（2026-12-09）加入杀手段，排在布袋鬼之后；仅影响展示。
                dio,
                murderousWitch,
                accomplice,
                abyssListener,
                potionGunner,
                riftwalker,
                bewitched,
                grandWitch,
                // The police block: the Black Raven (police since 2026-10-21) leads it, so every other police
                // variant keeps its index. 警察段：黑羽鸦（2026-10-21 起为警察）排在段首，其他警察变体的下标不变。
                blackRaven,
                emma,
                controlExpert,
                seeker,
                usec,
                knight,
                // The Savior (PR #200) closes the police block; NoellesRoles sends role identifiers, so this order is
                // presentation only (its panel entry is hidden anyway) and the promotion identities stay the tail.
                // 救世主（PR #200）排在警察段末尾；NoellesRoles 发送的是职业标识符，此顺序仅影响展示（其面板条目本就隐藏），
                // 晋升身份仍位于末尾。
                savior,
                // The Magic Apprentice (2026-12-08) follows the Savior at the end of the police block; NoellesRoles
                // sends role identifiers, so this order is presentation only. / 魔法学徒（2026-12-08）紧随救世主、
                // 位于警察段末尾；NoellesRoles 发送的是职业标识符，此顺序仅影响展示。
                magicApprentice,
                // The Maid Sakuya (2026-12-08) follows the Magic Apprentice; presentation only, as above.
                // 女仆长咲夜（2026-12-08）紧随魔法学徒；与上面相同，仅影响展示。
                maidSakuya,
                // 承太郎 Jotaro (2026-12-09) follows the Maid Sakuya at the end of the police block; presentation only.
                // 承太郎（2026-12-09）紧随女仆长咲夜、位于警察段末尾；仅影响展示。
                jotaro,
                fiend,
                insider,
                // 狮身豪 (2026-11-17) follows its Team Jiahao partner, the Insider. / 狮身豪（2026-11-17）紧随嘉豪阵营同伴内应。
                sphinxHao,
                // The Sniper (2026-11-17) follows its Team Jiahao partners. / 狙击手（2026-11-17）紧随嘉豪阵营同伴。
                sniper,
                stowaway,
                schrodingersCat,
                // The Charon (PR #202) and then its Lost Soul (owner 2026-11-09) close the neutral block after
                // Schrödinger's Cat; the promotion identities stay the tail.
                // 卡戎（PR #202）及其后的迷失的灵魂（所有者 2026-11-09）排在薛定谔之猫之后、结束中立段；晋升身份仍位于末尾。
                ferryman,
                lostSoul,
                DualFacedRoles.resolve(DualFacedRoles.INITIAL),
                DualFacedRoles.resolve(DualFacedRoles.GUN),
                DualFacedRoles.resolve(DualFacedRoles.BLADE),
                DualFacedRoles.resolve(DualFacedRoles.AVENGER),
                DualFacedRoles.resolve(DualFacedRoles.DANCER),
                // 泽渡可可 (PR #223) joins the neutral block after the Lost Soul; the promotion identities stay the tail.
                // 泽渡可可（PR #223）加入中立段，排在迷失的灵魂之后；晋升身份仍位于末尾。
                koko,
                // 犯罪推理学家 (PR #228) follows 泽渡可可 in the neutral block. / 犯罪推理学家（PR #228）在中立段紧随泽渡可可。
                criminalReasoner,
                // 对立双刃 (2026-12-08) follows 犯罪推理学家 in the neutral block; presentation only.
                // 对立双刃（2026-12-08）在中立段紧随犯罪推理学家；仅影响展示。
                rivalBlades,
                // 孤行者 (PR #53, 2026-12-08) follows 对立双刃 in the neutral block; presentation only.
                // 孤行者（PR #53，2026-12-08）在中立段紧随对立双刃；仅影响展示。
                loneWalker,
                // 恶魔之妹 (2026-12-09) follows 孤行者 in the neutral block; presentation only.
                // 恶魔之妹（2026-12-09）在中立段紧随孤行者；仅影响展示。
                furandoru,
                windSpirit,
                guardianAngel,
                vendetta,
                saboteur,
                curser
        );
    }

    private static boolean isRegisteredSkillRole(Role role) {
        return role == emma
                || role == grandWitch
                || role == accomplice
                || role == apprenticeWitch
                || role == prophet
                || role == murderousWitch
                || role == pigGod
                // The Saint left this list with her active Hellfire (owner 2026-11-28): the passive needs no key, so
                // the shared skill packet answers her like any other role without a skill.
                // 圣徒随主动业火一同移出此列表（所有者 2026-11-28）：被动无需按键，共享技能数据包对她的应答与其他无技能职业相同。
                || role == perfumer
                || role == tarotReader
                || role == ninja
                || role == dream
                || role == kidnapper
                // Perception skill dispatch only (a police variant since 2026-10-21); grants no witch skill panel
                // access (WitchSkillPresentationRules lists the panel roles explicitly, AGENTS.md panel rule).
                // 仅用于感知技能分发（自 2026-10-21 起为警察变体）；不授予魔女技能面板资格
                // （WitchSkillPresentationRules 显式列出面板职业，AGENTS.md 面板规则）。
                || role == blackRaven
                || role == witchMaiden
                || role == bellRinger
                // Shared skill path (Warden's Shriek) only; grants no witch skill panel access (the panel reads the
                // role's accomplice-variant hooks, D13). 仅用于共享技能路径（监守之啸）；不授予魔女技能面板资格
                // （面板读取本职业的特殊共犯回调，D13）。
                || role == abyssListener
                // Shared skill path (Witches' Sabbath) only; grants no witch skill panel access (the panel reads the
                // role's accomplice-variant hooks, AGENTS.md panel rule). 仅用于共享技能路径（魔女集会）；不授予魔女技能
                // 面板资格（面板读取本职业的特殊共犯回调，AGENTS.md 面板规则）。
                || role == riftwalker;
    }
}
