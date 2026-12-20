package dev.caecorthus.sparkdlc.cooldown.provider;

import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.purify.PurifyAbility;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteComponent;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteRules;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindComponent;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedPair;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererComponent;
import dev.caecorthus.sparkdlc.role.civilian.discoverer.DiscovererRules;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaComponent;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaRules;
import dev.caecorthus.sparkdlc.role.civilian.noa.NoaComponent;
import dev.caecorthus.sparkdlc.role.civilian.noa.NoaRules;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindParticipants;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.caecorthus.sparkdlc.role.civilian.blind.kit.BlindLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaComponent;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaRules;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerRules;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.medium.MediumRules;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryComponent;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerComponent;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowRules;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorRules;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianConstants;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroRules;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRules;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.assassin.AssassinPlayerComponent;

import java.util.List;
import java.util.Set;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianComponent;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageComponent;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadComponent;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroComponent;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroRules;
import dev.caecorthus.sparkdlc.role.killer.dio.DioComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerComponent;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;

import static dev.caecorthus.sparkdlc.cooldown.provider.SimpleRoleSkillCooldownStore.anyGameStatus;
import static dev.caecorthus.sparkdlc.cooldown.provider.SimpleRoleSkillCooldownStore.whileActive;

/**
 * Registers the cooldown counters of the mod's own roles and of NoellesRoles with the forced-cooldown contract
 * ({@code cooldown.api}), so features that force cooldowns on other players (penalties, auras) write them through
 * one monotonic API instead of each counter. Called once from {@code SparkDLC#registerOwnRoleGameplay}. The store order is
 * observable (it is the {@code ForcedCooldowns.slots} order) and must stay stable. NoellesRoles is a hard dependency.
 * Stores that override a {@code RoleSkillCooldownStore} default keep their own class; the others are built here from
 * {@link SimpleRoleSkillCooldownStore}, each with its own round gate and write kind.
 * 将本模组职业与 NoellesRoles 的冷却计数注册到强制冷却契约（cooldown.api），使对他人强制冷却的功能
 * （惩罚、光环）经由统一的单调 API 写入，而不是逐个写各计数。由 SparkDLC#registerOwnRoleGameplay 调用一次。存储顺序可观察
 * （即 ForcedCooldowns.slots 的顺序），必须保持稳定。NoellesRoles 是硬依赖。覆盖了 RoleSkillCooldownStore 默认方法的存储
 * 保留各自的类；其余存储在此由 SimpleRoleSkillCooldownStore 构建，各自声明回合门控与写入方式。
 */
public final class RoleForcedCooldowns {
    static final Identifier ORTHOPEDIST_ID = SparkDLC.id("orthopedist");
    static final Identifier SABOTEUR_ID = SparkDLC.id("saboteur");
    static final Identifier NOELLES_ASSASSIN_ID = Identifier.of(NoellesRoleIds.NAMESPACE, "assassin");
    static final Identifier NOELLES_ASSASSIN_ROLE_ID = Identifier.of(NoellesRoleIds.NAMESPACE, "assassin");
    static final Identifier BLIND_ATTUNE_ID = SparkDLC.id("blind_attune");
    static final Identifier FIEND_DASH_ID = SparkDLC.id("fiend_dash");
    static final Identifier ATHLETE_DASH_ID = AthleteRules.DASH_SKILL_ID;
    static final Identifier APPRENTICE_PURIFY_ID = SparkDLC.id("apprentice_purify");
    static final Identifier MAGICIAN_ID = SparkDLC.id("magician");
    static final Identifier MINI_WITHER_TOGGLE_ID = SparkDLC.id("mini_wither_toggle");
    static final Identifier BLACK_RAVEN_CROW_ID = BlackRavenCrowRules.SKILL_ID;
    static final Identifier NOA_PAINT_ID = NoaRules.PAINT_SKILL_ID;
    static final Identifier RAGPICKER_SEARCH_ID = SparkDLC.id("ragpicker_search");
    static final Identifier DOMINATOR_SKILL_ID = SparkDLC.id("dominator_skill");
    static final Identifier NATSUME_HYPNOSIS_ID = NatsumeRules.HYPNOSIS_SKILL_ID;
    static final Identifier SPECTER_SKILL_ID = SparkDLC.id("specter_skill");
    static final Identifier SPECTER_OTHERWORLD_ID = SparkDLC.id("specter_otherworld");
    static final Identifier SAVIOR_DOMAIN_ID = SparkDLC.id("savior_domain");
    static final Identifier MEDIUM_SEANCE_ID = MediumRules.SEANCE_SKILL_ID;
    static final Identifier FERRYMAN_PARDON_ID = SparkDLC.id("ferryman_pardon");
    static final Identifier FERRYMAN_FERRY_ID = SparkDLC.id("ferryman_ferry");
    static final Identifier HANNA_FLOAT_ID = HannaRules.FLOAT_SKILL_ID;
    static final Identifier SHERRY_DEDUCTION_ID = SherryRules.DEDUCTION_SKILL_ID;
    static final Identifier SHERRY_MIGHTY_FORCE_ID = SherryRules.MIGHTY_FORCE_SKILL_ID;
    static final Identifier HIRO_RETURN_ID = HiroRules.RETURN_SKILL_ID;
    static final Identifier MEDIUM_BLESSING_ID = MediumRules.BLESSING_SKILL_ID;
    static final Identifier KOKO_STREAM_ID = KokoRules.STREAM_SKILL_ID;
    static final Identifier CRIMINAL_REASONER_REASONING_ID = CriminalReasonerRules.REASONING_SKILL_ID;
    static final Identifier PLANNER_RECOMMEND_ID = PlannerRules.RECOMMEND_SKILL_ID;
    static final Identifier SPHINX_HAO_INFECT_ID = SphinxHaoRules.INFECT_SKILL_ID;
    static final Identifier SPHINX_HAO_ROAR_ID = SphinxHaoRules.ROAR_SKILL_ID;
    static final Identifier DISCOVERER_NIGHT_VISION_ID = DiscovererRules.NIGHT_VISION_SKILL_ID;
    static final Identifier NATSUME_BOOK_FANGS_ID = NatsumeRules.FANGS_SKILL_ID;
    static final Identifier MAID_SAKUYA_TIME_STOP_ID = MaidSakuyaRules.TIME_STOP_SKILL_ID;

    private static final Set<Identifier> NOELLES_ASSASSIN_ROLES = Set.of(NOELLES_ASSASSIN_ROLE_ID);

    private static boolean registered;

    private RoleForcedCooldowns() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        for (RoleSkillCooldownStore store : roleSkillStores()) {
            ForcedCooldowns.registerRoleSkillStore(store);
        }
        ForcedCooldowns.registerItemNominalProvider(new RoleItemCooldownNominals());
        ForcedCooldowns.registerItemExemption(item -> isExemptItem(Registries.ITEM.getId(item)));
        // After the item locks released by AdminClearedItemLocks, which registers earlier: the order the two former
        // mixins into the admin command ran in. / 排在更早注册的 AdminClearedItemLocks 所释放的物品锁之后：与原先针对管理员
        // 命令的两个 mixin 的运行顺序一致。
        AdminCooldownClear.registerAfterRemove(RoleItemCooldownReleases::afterAdminRemove);
    }

    /** Registration order of the role-skill stores. / 职业技能存储的注册顺序。 */
    static List<RoleSkillCooldownStore> roleSkillStores() {
        return List.of(
                new WitchSkillCooldownStore(),
                orthopedist(),
                saboteur(),
                new NoellesAbilityCooldownStore(),
                new NoellesTaotieSwallowCooldownStore(),
                noellesAssassin(),
                // Appended last: earlier slots keep their positions. / 追加在末尾：之前各槽位置不变。
                blindAttune(),
                // Fiend Dash (owner decision 2026-10-04), appended after the Blind.
                // 魔人疾驰（所有者 2026-10-04 决定），追加在盲人之后。
                fiendDash(),
                // Apprentice Purify (owner decision 2026-10-06), appended after the Fiend Dash.
                // 预备魔女净化（所有者 2026-10-06 决定），追加在魔人疾驰之后。
                apprenticePurify(),
                // Magician (audit fix 2026-10-07), appended after the Apprentice Purify.
                // 魔术师（2026-10-07 审计修复），追加在预备魔女净化之后。
                magician(),
                // Witch Maiden Mini Wither toggle (owner 2026-10-20), appended after the Magician.
                // 巫女小凋灵切换（所有者 2026-10-20），追加在魔术师之后。
                miniWitherToggle(),
                // Black Raven Raven Form (plan 2026-10-21), appended after the Mini Wither.
                // 黑羽鸦化鸦（2026-10-21 计划），追加在小凋灵之后。
                blackRavenCrow(),
                // Athlete dash (PR #191), appended after the Raven Form. / 运动员冲刺（PR #191），追加在化鸦之后。
                athleteDash(),
                // Noa painting (PR #186), appended after the Athlete dash. / 诺亚作画（PR #186），追加在运动员冲刺之后。
                noaPaint(),
                // Ragpicker Search (owner decision 2026-11-04), appended after the Noa painting.
                // 拾荒者搜刮（所有者 2026-11-04 决定），追加在诺亚作画之后。
                ragpickerSearch(),
                // Dominator mark/release key (PR #192), appended after the Ragpicker Search.
                // 支配者标记/释放键（PR #192），追加在拾荒者搜刮之后。
                dominatorSkill(),
                // 夏目安安 hypnosis (PR #194), appended after the Dominator key.
                // 夏目安安催眠（PR #194），追加在支配者按键之后。
                natsumeHypnosis(),
                // Specter skill one mark/shriek key (PR #207), appended after 夏目安安's hypnosis.
                // 幽魂技能一标记/尖啸键（PR #207），追加在夏目安安催眠之后。
                specterSkill(),
                // Specter Otherworld (PR #207), store 20, appended after the Specter's skill-one store.
                // 幽魂里世界（PR #207），第 20 个存储，追加在幽魂技能一存储之后。
                specterOtherworld(),
                // Savior G domain (PR #200), store 21, appended after the Specter Otherworld.
                // 救世主 G 领域（PR #200），第 21 个存储，追加在幽魂里世界之后。
                saviorDomain(),
                // Medium 通灵 (PR #209), store 22, appended after the Savior domain.
                // 通灵师通灵（PR #209），第 22 个存储，追加在救世主领域之后。
                mediumSeance(),
                // Charon pardon (shared key G, PR #202), store 23, appended after the Medium's 通灵.
                // 卡戎宽恕（共享 G 键，PR #202），第 23 个存储，追加在通灵师通灵之后。
                ferrymanPardon(),
                // Charon ferry (Role Skill 2, PR #202), store 24, appended after the Charon's pardon.
                // 卡戎摆渡（职业技能 2，PR #202），第 24 个存储，追加在卡戎宽恕之后。
                ferrymanFerry(),
                // Tono Hanna's float (PR #212), store 25, appended after the Charon's ferry.
                // 远野汉娜浮游（PR #212），第 25 个存储，追加在卡戎摆渡之后。
                hannaFloat(),
                // 橘雪莉 推演 (shared key G, PR #206), store 26, appended after Tono Hanna's float.
                // 橘雪莉推演（共享 G 键，PR #206），第 26 个存储，追加在远野汉娜浮游之后。
                sherryDeduction(),
                // 橘雪莉 巨力魔法 (Role Skill 2, PR #206), store 27, appended after her 推演.
                // 橘雪莉巨力魔法（职业技能 2，PR #206），第 27 个存储，追加在她的推演之后。
                sherryMightyForce(),
                // 二阶堂希罗 死亡回归 (shared key G, 2026-11-11), store 28, appended after 橘雪莉's 巨力魔法.
                // 二阶堂希罗的死亡回归（共享 G 键，2026-11-11），第 28 个存储，追加在橘雪莉巨力魔法之后。
                hiroReturn(),
                // Medium 幽灵的加护 Ghost's Blessing (Role Skill 2, 2026-11 rework), store 29, appended after
                // 二阶堂希罗's 死亡回归: the list is append-only, so it does not sit next to the Medium's 通灵 (store 22).
                // 通灵师幽灵的加护（职业技能 2，2026-11 重做），第 29 个存储，追加在二阶堂希罗的死亡回归之后：
                // 本列表只追加，因此它不与通灵师通灵（第 22 个存储）相邻。
                mediumBlessing(),
                // 泽渡可可's streams (shared key G and the corpse stream, PR #223), store 30, appended after the Medium's
                // 幽灵的加护. / 泽渡可可的直播（共享 G 键与尸体直播，PR #223），第 30 个存储，追加在通灵师幽灵的加护之后。
                kokoStream(),
                // 犯罪推理学家 推理 (shared key G, PR #228), store 31, appended after 泽渡可可's streams.
                // 犯罪推理学家的推理（共享 G 键，PR #228），第 31 个存储，追加在泽渡可可的直播之后。
                criminalReasonerReasoning(),
                // 规划大师's recommendation (shared key G, PR #219), store 32, appended after 犯罪推理学家's 推理.
                // 规划大师的推荐（共享 G 键，PR #219），第 32 个存储，追加在犯罪推理学家的推理之后。
                plannerRecommend(),
                // 狮身豪 嘉豪病毒 (shared key G, 2026-11-17), store 33, appended after 规划大师's recommendation.
                // 狮身豪嘉豪病毒（共享 G 键，2026-11-17），第 33 个存储，追加在规划大师的推荐之后。
                sphinxHaoInfect(),
                // 狮身豪 豪气冲天 (Role Skill 2, 2026-11-17), store 34, appended after its 嘉豪病毒.
                // 狮身豪豪气冲天（职业技能 2，2026-11-17），第 34 个存储，追加在其嘉豪病毒之后。
                sphinxHaoRoar(),
                // Discoverer Night Vision (shared key G, PR #12), store 35, appended after 狮身豪's 豪气冲天.
                // 探索者夜视（共享 G 键，PR #12），第 35 个存储，追加在狮身豪豪气冲天之后。
                discovererNightVision(),
                SimpleRoleSkillCooldownStore.raisedReadyTick(
                        DualFacedRoles.AVENGER,
                        whileActive((game, player) -> DualFacedRoles.is(game.getRole(player), DualFacedRoles.AVENGER)),
                        player -> (int) Math.clamp(DualFacedPair.KEY.get(player).revealReady() - player.getWorld().getTime(), 0L, Integer.MAX_VALUE),
                        () -> DualFacedPair.REVEAL_COOLDOWN, DualFacedPair.KEY::get,
                        DualFacedPair::revealReady, DualFacedPair::setRevealReady),
                // 夏目安安 Book Fangs (Role Skill 2, 2026-12-04), store 37, appended after the Dual-Faced Avenger reveal.
                // 夏目安安书页尖牙（职业技能 2，2026-12-04），第 37 个存储，追加在双面人复仇者揭示之后。
                natsumeBookFangs(),
                // Maid Sakuya time stop (shared key G, 2026-12-08), store 38, appended after 夏目安安's Book Fangs.
                // 女仆长咲夜时停（共享 G 键，2026-12-08），第 38 个存储，追加在夏目安安书页尖牙之后。
                maidSakuyaTimeStop(),
                // Rival Blades dodge (shared key G), heavy blow (Role Skill 2) and 「角争」 (shared key G after the win),
                // stores 39-41, appended after the Maid Sakuya's time stop.
                // 对立双刃闪避（共享 G 键）、重击（职业技能 2）与「角争」（胜出后的共享 G 键），第 39-41 个存储，追加在女仆长
                // 咲夜时停之后。
                rivalBladesDodge(),
                rivalBladesHeavy(),
                rivalBladesJiaoZheng(),
                // Cat Necromancer revival (right-click on a corpse, 2026-12-09), store 42, appended after 「角争」.
                // 猫娘召唤师复活（右键尸体，2026-12-09），第 42 个存储，追加在「角争」之后。
                catNecromancerRevive(),
                // Remilia's conversion (her kill makes a servant, 2026-12-09), store 43, appended after the Cat
                // Necromancer's revival.
                // 蕾米莉亚的转换（她的击杀产生仆从，2026-12-09），第 43 个存储，追加在猫娘召唤师复活之后。
                remiliaConvert(),
                // The Sack Ghost's draw (shared ability key) and realm (Role Skill 2), 2026-12-09, stores 44-45,
                // appended after Remilia's conversion.
                // 布袋鬼的抽取（共享技能键）与里世界（职业技能 2），2026-12-09，第 44-45 个存储，追加在蕾米莉亚的转换之后。
                sackGhostDraw(),
                sackGhostRealm(),
                // The Barbarian's Smoke Breath (shared key G, 2026-12-09), store 46, appended after the Sack
                // Ghost's realm.
                // 野人的烟雾吐息（共享 G 键，2026-12-09），第 46 个存储，追加在布袋鬼的里世界之后。
                barbarianSmokeBreath(),
                // The Tomato Head's transform (shared key G, 2026-12-09), store 47, appended after the Barbarian's
                // Smoke Breath.
                // 特码头的变身（共享 G 键，2026-12-09），第 47 个存储，追加在野人的烟雾吐息之后。
                tomatoHeadTransform(),
                // Jotaro's time stop (shared key G, 2026-12-09), store 48, appended after the Tomato Head's transform.
                // 承太郎的时停（共享 G 键，2026-12-09），第 48 个存储，追加在特码头的变身之后。
                jotaroTimeStop(),
                // Dio's time stop (shared key G, 2026-12-09), store 49, appended after Jotaro's.
                // 迪奥的时停（共享 G 键，2026-12-09），第 49 个存储，追加在承太郎的之后。
                dioTimeStop(),
                // The Conductor's door control (shared key G to open, Role Skill 2 to close, owner 2026-12-09),
                // store 50, appended after Dio's time stop.
                // 列车长的车门控制（共享 G 键开门，职业技能 2 关门，所有者 2026-12-09），第 50 个存储，追加在迪奥的时停之后。
                conductorDoorControl(),
                // The Decree Mage's cast (shared key G opens the list, 2026-12-09), store 51, appended after the
                // Conductor's door control.
                // 律令法师的施放（共享 G 键打开词库，2026-12-09），第 51 个存储，追加在列车长的车门控制之后。
                decreeMageCast(),
                SimpleRoleSkillCooldownStore.exact(
                        SparkDLC.id("saint_pardon"),
                        whileActive((game, player) -> SaintRules.isSaint(game.getRole(player))
                                && !FerrymanPlayerComponent.KEY.get(player).isPardoning()),
                        player -> FerrymanPlayerComponent.KEY.get(player).cooldownTicks(),
                        () -> SaintRules.PARDON_COOLDOWN_TICKS,
                        (player, ticks) -> FerrymanPlayerComponent.KEY.get(player).setCooldown(ticks))
        );
    }

    /**
     * The Conductor's door-control cooldown (owner 2026-12-09, store 50), kept as an absolute ready tick in the
     * owner-synced {@code sparkdlc:conductor_player} component. An ACTIVE round and the raw role (the
     * {@code ConductorDoorControlService} role and round gates). No opening cooldown; nominal 120 s, counted from the
     * cast. Writes only raise the ready tick.
     * 列车长车门控制的冷却（所有者 2026-12-09，存储 50），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:conductor_player}
     * 组件中。ACTIVE 回合且为真实职业（与 ConductorDoorControlService 的职业与回合门控一致）。没有开局冷却；标准冷却 120 秒，
     * 自施放起算。写入只会推后就绪刻。
     */
    static SimpleRoleSkillCooldownStore conductorDoorControl() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules.DOOR_CONTROL_SKILL_ID,
                whileActive((game, player) -> dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules
                        .isConductor(game.getRole(player))),
                player -> dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent.KEY.get(player)
                        .cooldownRemaining(player.getServerWorld().getTime()),
                () -> dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules.DOOR_CONTROL_COOLDOWN_TICKS,
                player -> dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent.KEY.get(player),
                dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent::readyTick,
                dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent::setReadyTick);
    }

    /**
     * The Decree Mage's cast cooldown (2026-12-09, store 51), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:decree_mage_player} component. An ACTIVE round and the raw role (the
     * {@code DecreeMageCastService} role and round gates). Remaining time counts to the ready tick, so it includes
     * the 80 s opening cooldown; the nominal is the 65 s after an issued decree. Writes only raise the ready tick.
     * 律令法师施放的冷却（2026-12-09，存储 51），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:decree_mage_player} 组件中。
     * ACTIVE 回合且为真实职业（与 DecreeMageCastService 的职业与回合门控一致）。剩余时间计到就绪刻，因此包含 80 秒开局冷却；
     * 标准冷却为每次颁布律令之后的 65 秒。写入只会推后就绪刻。
     */
    static SimpleRoleSkillCooldownStore decreeMageCast() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                DecreeMageRules.CAST_SKILL_ID,
                whileActive((game, player) -> DecreeMageRules.isDecreeMage(game.getRole(player))),
                player -> DecreeMageComponent.KEY.get(player).cooldownRemaining(player.getServerWorld().getTime()),
                () -> DecreeMageRules.CAST_COOLDOWN_TICKS,
                player -> DecreeMageComponent.KEY.get(player),
                DecreeMageComponent::readyTick,
                DecreeMageComponent::setReadyTick);
    }

    /**
     * The Tomato Head's transform cooldown (2026-12-09, store 47), kept as an absolute ready tick in the
     * {@code sparkdlc:tomato_head_player} component (the ready tick goes to the owner only). An ACTIVE round and the
     * raw role (the {@code TomatoHeadTransformService} role and round gates). No opening cooldown; nominal 90 s after
     * a transform, counted from the cast. Writes only raise the ready tick.
     * 特码头变身的冷却（2026-12-09，存储 47），以绝对就绪刻保存在 {@code sparkdlc:tomato_head_player} 组件中（就绪刻只发给本人）。
     * ACTIVE 回合且为真实职业（与 TomatoHeadTransformService 的职业与回合门控一致）。没有开局冷却；标准冷却为一次变身之后的 90 秒，
     * 自施放起算。写入只会推后就绪刻。
     */
    static SimpleRoleSkillCooldownStore tomatoHeadTransform() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                TomatoHeadRules.TRANSFORM_SKILL_ID,
                whileActive((game, player) -> TomatoHeadRules.isTomatoHead(game.getRole(player))),
                player -> TomatoHeadComponent.KEY.get(player).cooldownRemaining(player.getServerWorld().getTime()),
                () -> TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS,
                player -> TomatoHeadComponent.KEY.get(player),
                TomatoHeadComponent::readyTick,
                TomatoHeadComponent::setReadyTick);
    }

    /**
     * Jotaro's time-stop cooldown (2026-12-09, store 48), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:jotaro_player} component. An ACTIVE round and the raw role (the {@code JotaroTimeStopService} role
     * and round gates). There is no opening cooldown; the nominal is the 240 s after a time stop that started. Writes
     * only move the ready tick later. The skill has no item, so the admin {@code clearCooldown} (held item only) does
     * not reach it.
     * 承太郎时停的冷却（2026-12-09，存储 48），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:jotaro_player} 组件中。ACTIVE 回合
     * 且为真实职业（与 JotaroTimeStopService 的职业与回合门控一致）。没有开局冷却；标准冷却为一次成功开始的时停之后的 240 秒。
     * 写入只把就绪刻推后。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore jotaroTimeStop() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                JotaroRules.TIME_STOP_SKILL_ID,
                whileActive((game, player) -> JotaroRules.isJotaro(game.getRole(player))),
                player -> JotaroComponent.KEY.get(player).timeStopCooldownRemaining(player.getServerWorld().getTime()),
                () -> JotaroRules.TIME_STOP_COOLDOWN_TICKS,
                player -> JotaroComponent.KEY.get(player),
                JotaroComponent::timeStopReadyTick,
                JotaroComponent::setTimeStopReadyTick);
    }

    /**
     * Dio's time-stop cooldown (2026-12-09, store 49), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:dio_player} component. An ACTIVE round and the raw role decide; a forced cooldown only ever
     * raises the ready tick, and never touches the charges.
     * 迪奥时停的冷却（2026-12-09，存储 49），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:dio_player} 组件中。由 ACTIVE
     * 回合与真实职业决定；强制冷却只会把就绪刻推后，从不改动充能。
     */
    static SimpleRoleSkillCooldownStore dioTimeStop() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                DioRules.TIME_STOP_SKILL_ID,
                whileActive((game, player) -> DioRules.isDio(game.getRole(player))),
                player -> DioComponent.KEY.get(player).timeStopCooldownRemaining(player.getServerWorld().getTime()),
                () -> DioRules.TIME_STOP_COOLDOWN_TICKS,
                player -> DioComponent.KEY.get(player),
                DioComponent::timeStopReadyTick,
                DioComponent::setTimeStopReadyTick);
    }

    /**
     * The Barbarian's Smoke Breath cooldown (2026-12-09, store 46), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:barbarian_player} component. An ACTIVE round and the raw role (the {@code BarbarianSmokeService}
     * role and round gates). There is no opening cooldown; the nominal is the 60 s after a breath that happened.
     * Writes only move the ready tick later. The skill has no item, so the admin {@code clearCooldown} (held item only)
     * does not reach it.
     * 野人烟雾吐息的冷却（2026-12-09，存储 46），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:barbarian_player} 组件中。ACTIVE
     * 回合且为真实职业（与 BarbarianSmokeService 的职业与回合门控一致）。没有开局冷却；标准冷却为一次成功吐息之后的 60 秒。写入只把
     * 就绪刻推后。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore barbarianSmokeBreath() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                BarbarianRules.SMOKE_SKILL_ID,
                whileActive((game, player) -> BarbarianRules.isBarbarian(game.getRole(player))),
                player -> BarbarianComponent.KEY.get(player).smokeCooldownRemaining(player.getServerWorld().getTime()),
                () -> BarbarianRules.SMOKE_COOLDOWN_TICKS,
                player -> BarbarianComponent.KEY.get(player),
                BarbarianComponent::smokeReadyTick,
                BarbarianComponent::setSmokeReadyTick);
    }

    /**
     * The Cat Necromancer's revival cooldown (2026-12-09), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:cat_necromancer_player} component. An ACTIVE round and the raw role (the
     * {@code CatNecromancerReviveService} role and round gates). There is no opening cooldown; the nominal is the 120 s
     * after a revival that happened. Writes only move the ready tick later. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it.
     * 猫娘召唤师复活的冷却（2026-12-09），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:cat_necromancer_player} 组件中。ACTIVE
     * 回合且为真实职业（与 CatNecromancerReviveService 的职业与回合门控一致）。没有开局冷却；标准冷却为一次成功复活之后的 120 秒。
     * 写入只把就绪刻推后。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore catNecromancerRevive() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                CatNecromancerRules.REVIVE_SKILL_ID,
                whileActive((game, player) -> CatNecromancerRules.isCatNecromancer(game.getRole(player))),
                player -> CatNecromancerComponent.KEY.get(player)
                        .reviveCooldownRemaining(player.getServerWorld().getTime()),
                () -> CatNecromancerRules.REVIVE_COOLDOWN_TICKS,
                player -> CatNecromancerComponent.KEY.get(player),
                CatNecromancerComponent::reviveReadyTick,
                CatNecromancerComponent::setReviveReadyTick
        );
    }

    /**
     * Remilia's conversion: the 120 s between two players she turns into servants (store 43). The clock is her own
     * {@code RemiliaComponent}; a forced value never shortens it (raised ready tick, as the Cat Necromancer's).
     * 蕾米莉亚的转换：两次把玩家变成仆从之间的 120 秒（存储 43）。时钟是她自己的 {@code RemiliaComponent}；强制值从不缩短它
     * （抬高就绪时刻，与猫娘召唤师的相同）。
     */
    static SimpleRoleSkillCooldownStore remiliaConvert() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                RemiliaRules.CONVERT_SKILL_ID,
                whileActive((game, player) -> RemiliaRules.isRemilia(game.getRole(player))),
                player -> RemiliaComponent.KEY.get(player).convertCooldownRemaining(player.getServerWorld().getTime()),
                () -> RemiliaRules.CONVERT_COOLDOWN_TICKS,
                player -> RemiliaComponent.KEY.get(player),
                RemiliaComponent::convertReadyTick,
                RemiliaComponent::setConvertReadyTick);
    }

    /**
     * The Sack Ghost's draw (store 44): the time until its ability key hands out the next ghost art, kept as
     * counting-down ticks in the owner-synced {@code sparkdlc:sack_ghost_player} component on the role's own clock. An
     * ACTIVE round, the raw role and a component the round started. Remaining time includes the full cooldown the
     * round starts with. The real cooldown is {@code max(20, 50 - N)} s for N starting players; the store has no
     * player to ask for its nominal, so the nominal is that formula at 20 players (30 s). The setter is exact
     * (floored at 0) and syncs the owner. The skill has no item, so the admin {@code clearCooldown} (held item only)
     * does not reach it.
     * 布袋鬼的抽取（存储 44）：距技能键发放下一件诡物的时间，以倒计时刻数保存在只同步给本人的 {@code sparkdlc:sack_ghost_player}
     * 组件中，走职业自己的时钟。ACTIVE 回合、真实职业且组件已被本局启动。剩余时间包含开局时的完整冷却。实际冷却为
     * {@code max(20, 50 - N)} 秒（N 为开局人数）；存储取标准冷却时没有玩家可问，因此标准冷却按 20 人代入公式（30 秒）。setter 为
     * 精确写入（下限为 0）并同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore sackGhostDraw() {
        return SimpleRoleSkillCooldownStore.exact(
                SackGhostRules.DRAW_SKILL_ID,
                whileActive((game, player) -> SackGhostRules.isSackGhost(game.getRole(player))
                        && SackGhostComponent.KEY.get(player).started()),
                player -> SackGhostComponent.KEY.get(player).drawCooldown(),
                () -> SackGhostRules.DRAW_COOLDOWN_NOMINAL_TICKS,
                (player, ticks) -> SackGhostComponent.KEY.get(player).setDrawCooldown(ticks)
        );
    }

    /**
     * The Sack Ghost's realm (store 45), kept as counting-down ticks in the same component and counted from the end
     * of a realm. An ACTIVE round, the raw role, a started component and no open realm: a running realm is never
     * forced (the Dominator's running mark precedent) and its cooldown is written when it ends. The nominal is the
     * 120 s after a realm. The setter is exact (floored at 0) and syncs the owner. The stage gate (3 or more) is
     * not part of the store: below it the counter is 0 and a forced value simply waits for the unlock.
     * 布袋鬼的里世界（存储 45），以倒计时刻数保存在同一组件中，从里世界结束时起算。ACTIVE 回合、真实职业、组件已启动且没有开启中的
     * 里世界：进行中的里世界绝不强制（支配者进行中标记的先例），其冷却在结束时写入。标准冷却为里世界之后的 120 秒。setter 为精确
     * 写入（下限为 0）并同步给本人。阶段门槛（不低于 3）不属于存储：未达阶段时计数为 0，被强制的值只是等到解锁。
     */
    static SimpleRoleSkillCooldownStore sackGhostRealm() {
        return SimpleRoleSkillCooldownStore.exact(
                SackGhostRules.REALM_SKILL_ID,
                whileActive((game, player) -> SackGhostRules.isSackGhost(game.getRole(player))
                        && SackGhostComponent.KEY.get(player).started()
                        && !SackGhostComponent.KEY.get(player).realmOpen()),
                player -> SackGhostComponent.KEY.get(player).realmCooldown(),
                () -> SackGhostRules.REALM_COOLDOWN_TICKS,
                (player, ticks) -> SackGhostComponent.KEY.get(player).setRealmCooldown(ticks)
        );
    }

    /**
     * The Rival Blades' dodge cooldown, an absolute ready tick in the owner-synced {@code sparkdlc:rival_blades_player}
     * component. An ACTIVE round and a running duel (the duel row, not the role: the dodge is a duel skill). The nominal
     * is the base dodge cooldown (the peak tier's is shorter). Writes only move the ready tick later, and sync.
     * 对立双刃闪避的冷却，以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:rival_blades_player} 组件中。ACTIVE 回合且处于进行中
     * 的决斗（按决斗行而非职业：闪避是决斗技能）。标准冷却为基础闪避冷却（巅峰阶位更短）。写入只把就绪刻推后，并同步。
     */
    static SimpleRoleSkillCooldownStore rivalBladesDodge() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                RivalBladesRules.DODGE_SKILL_ID,
                whileActive((game, player) -> RivalDuelWorldComponent.isDueling(player)),
                player -> RivalBladesPlayerComponent.KEY.get(player)
                        .dodgeCooldownRemaining(player.getServerWorld().getTime()),
                () -> RivalBladesRules.DODGE_COOLDOWN_TICKS,
                player -> RivalBladesPlayerComponent.KEY.get(player),
                RivalBladesPlayerComponent::dodgeReadyTick,
                (state, tick) -> {
                    state.setDodgeReadyTick(tick);
                    state.sync();
                }
        );
    }

    /** The heavy blow's cooldown, as the dodge's. / 重击的冷却，同闪避。 */
    static SimpleRoleSkillCooldownStore rivalBladesHeavy() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                RivalBladesRules.HEAVY_SKILL_ID,
                whileActive((game, player) -> RivalDuelWorldComponent.isDueling(player)),
                player -> RivalBladesPlayerComponent.KEY.get(player)
                        .heavyCooldownRemaining(player.getServerWorld().getTime()),
                () -> RivalBladesRules.HEAVY_COOLDOWN_TICKS,
                player -> RivalBladesPlayerComponent.KEY.get(player),
                RivalBladesPlayerComponent::heavyReadyTick,
                (state, tick) -> {
                    state.setHeavyReadyTick(tick);
                    state.sync();
                }
        );
    }

    /**
     * 「角争」's 45 s cooldown: an ACTIVE round and a duel winner (a row past DUELING, whatever its side, a Killer now
     * included). / 「角争」的 45 秒冷却：ACTIVE 回合且为决斗胜者（阶段已过 DUELING 的行，不论阵营，包括已成为杀手者）。
     */
    static SimpleRoleSkillCooldownStore rivalBladesJiaoZheng() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                RivalBladesRules.JIAO_ZHENG_SKILL_ID,
                whileActive((game, player) -> {
                    RivalDuelWorldComponent.Duellist row = RivalDuelWorldComponent.entry(player);
                    return row != null && !row.dueling();
                }),
                player -> RivalBladesPlayerComponent.KEY.get(player)
                        .jiaoZhengCooldownRemaining(player.getServerWorld().getTime()),
                () -> RivalBladesRules.JIAO_ZHENG_COOLDOWN_TICKS,
                player -> RivalBladesPlayerComponent.KEY.get(player),
                RivalBladesPlayerComponent::jiaoZhengReadyTick,
                (state, tick) -> {
                    state.setJiaoZhengReadyTick(tick);
                    state.sync();
                }
        );
    }

    /**
     * The Discoverer's Night Vision cooldown (PR #12), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:discoverer_player} component. An ACTIVE round and the raw role (the
     * {@code DiscovererNightVisionService} role and round gates). There is no opening cooldown; the nominal is the
     * 75 s cooldown after every activation but the first of a round (which takes 60 s). Writes only move the ready
     * tick later through {@code setNightVisionReadyTick} and leave the used-this-round flag alone, so a forced
     * cooldown never turns the first activation into a later one. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it.
     * 探索者夜视的冷却（PR #12），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:discoverer_player} 组件中。ACTIVE 回合且为
     * 真实职业（与 DiscovererNightVisionService 的职业与回合门控一致）。没有开局冷却；标准冷却为除本局第一次（60 秒）之外每次
     * 激活后的 75 秒。写入只经 {@code setNightVisionReadyTick} 把就绪刻推后，不改动“本局已使用”标记，因此强制冷却不会把第一次
     * 激活变成后续激活。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore discovererNightVision() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                DISCOVERER_NIGHT_VISION_ID,
                whileActive((game, player) -> DiscovererRules.isDiscoverer(game.getRole(player))),
                player -> DiscovererComponent.KEY.get(player)
                        .nightVisionCooldownRemaining(player.getServerWorld().getTime()),
                () -> DiscovererRules.NIGHT_VISION_COOLDOWN_TICKS,
                player -> DiscovererComponent.KEY.get(player),
                DiscovererComponent::nightVisionReadyTick,
                DiscovererComponent::setNightVisionReadyTick
        );
    }

    /**
     * 狮身豪's 嘉豪病毒 cooldown (2026-11-17), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:sphinx_hao_player} component. An ACTIVE round and the raw role (the
     * {@code SphinxHaoSkillService.mayCast} role and round gates). Remaining time counts to the ready tick, so it
     * includes the 60 s opening cooldown; the nominal is the 10 s after an infection. Writes only move the ready tick
     * later through {@code setInfectReadyTick}. The skill has no item, so the admin {@code clearCooldown}
     * (held item only) does not reach it.
     * 狮身豪嘉豪病毒的冷却（2026-11-17），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:sphinx_hao_player} 组件中。ACTIVE
     * 回合且为真实职业（与 {@code SphinxHaoSkillService.mayCast} 的职业与回合门控一致）。剩余时间计到就绪刻，因此包含 60 秒开局
     * 冷却；标准冷却为每次感染后的 10 秒。写入只经 {@code setInfectReadyTick} 把就绪刻推后。该技能没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore sphinxHaoInfect() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                SPHINX_HAO_INFECT_ID,
                whileActive((game, player) -> SphinxHaoRules.isSphinxHao(game.getRole(player))),
                player -> SphinxHaoPlayerComponent.KEY.get(player)
                        .infectCooldownRemaining(player.getServerWorld().getTime()),
                () -> SphinxHaoRules.INFECT_COOLDOWN_TICKS,
                player -> SphinxHaoPlayerComponent.KEY.get(player),
                SphinxHaoPlayerComponent::infectReadyTick,
                SphinxHaoPlayerComponent::setInfectReadyTick
        );
    }

    /**
     * 狮身豪's 豪气冲天 cooldown (2026-11-17), an absolute ready tick in the same component. An ACTIVE round, the raw role
     * and no window of its own still open: the cooldown is re-set from the window's real end, so a running window is
     * never forced (Dominator / Specter / Charon / 二阶堂希罗 precedent). Remaining time includes the 90 s opening
     * cooldown; the nominal is the 30 s after a window ends. Writes only move the ready tick later through
     * {@code setRoarReadyTick}. No item, so the admin {@code clearCooldown} does not reach it.
     * 狮身豪豪气冲天的冷却（2026-11-17），以绝对就绪刻保存在同一组件中。ACTIVE 回合、真实职业，且自己的窗口未处于开启状态：冷却在
     * 窗口实际结束时重新设定，因此进行中的窗口绝不强制（支配者、幽魂、卡戎、二阶堂希罗先例）。剩余时间包含 90 秒开局冷却；标准
     * 冷却为窗口结束后的 30 秒。写入只经 {@code setRoarReadyTick} 把就绪刻推后。没有物品，因此管理员 {@code clearCooldown}
     * 触及不到它。
     */
    static SimpleRoleSkillCooldownStore sphinxHaoRoar() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                SPHINX_HAO_ROAR_ID,
                whileActive((game, player) -> SphinxHaoRules.isSphinxHao(game.getRole(player))
                        && !player.getUuid().equals(SphinxHaoWorldComponent.KEY.get(player.getWorld()).roarCaster())),
                player -> SphinxHaoPlayerComponent.KEY.get(player)
                        .roarCooldownRemaining(player.getServerWorld().getTime()),
                () -> SphinxHaoRules.ROAR_COOLDOWN_TICKS,
                player -> SphinxHaoPlayerComponent.KEY.get(player),
                SphinxHaoPlayerComponent::roarReadyTick,
                SphinxHaoPlayerComponent::setRoarReadyTick
        );
    }

    /**
     * 规划大师's recommendation cooldown (PR #219), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:planner_master_player} component. An ACTIVE round and the raw role (the
     * {@code PlannerRecommendService} role and round gates). Remaining time counts to the ready tick, so it includes
     * the 45 s opening cooldown; the nominal is the 70 s cooldown after a recommendation. Writes only move the ready
     * tick later through {@code setSkillReadyTick}. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it; the task slip writes no item cooldown.
     * 规划大师的推荐冷却（PR #219），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:planner_master_player} 组件中。
     * ACTIVE 回合且为真实职业（与 PlannerRecommendService 的职业与回合门控一致）。剩余时间计到就绪刻，因此包含 45 秒开局
     * 冷却；标准冷却为每次推荐后的 70 秒。写入只经 {@code setSkillReadyTick} 把就绪刻推后。该技能没有物品，因此
     * 管理员 {@code clearCooldown}（只清手持物品）触及不到它；任务单不写物品冷却。
     */
    static SimpleRoleSkillCooldownStore plannerRecommend() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                PLANNER_RECOMMEND_ID,
                whileActive((game, player) -> PlannerRules.isPlanner(game.getRole(player))),
                player -> PlannerComponent.KEY.get(player).skillCooldownRemaining(player.getServerWorld().getTime()),
                () -> PlannerRules.COOLDOWN_TICKS,
                player -> PlannerComponent.KEY.get(player),
                PlannerComponent::skillReadyTick,
                PlannerComponent::setSkillReadyTick
        );
    }

    /**
     * 二阶堂希罗's 死亡回归 cooldown (2026-11-11), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:nikaido_hiro_return} component. An ACTIVE round, the raw role and no running window: the
     * cooldown is written when the window ends, so a running window is never forced (Dominator / Specter / Charon
     * precedent). Remaining time includes the 90 s opening cooldown; the nominal is the 45 s cooldown after the skill
     * ends. The setter is exact (floored at 0) and syncs the owner. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it. The Rope's interrupt cooldown is an item cooldown and
     * goes through the item nominal table instead.
     * 二阶堂希罗的死亡回归冷却（2026-11-11），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:nikaido_hiro_return} 组件中。
     * ACTIVE 回合、真实职业且没有进行中的窗口：冷却在窗口结束时写入，因此进行中的窗口绝不强制（支配者、幽魂、卡戎先例）。剩余
     * 时间包含 90 秒开局冷却；标准冷却为技能结束后的 45 秒。setter 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此
     * 管理员 {@code clearCooldown}（只清手持物品）触及不到它。绳索的打断冷却属于物品冷却，改由物品标准冷却表处理。
     */
    static SimpleRoleSkillCooldownStore hiroReturn() {
        return SimpleRoleSkillCooldownStore.exact(
                HIRO_RETURN_ID,
                whileActive((game, player) -> HiroRules.isHiro(game.getRole(player))
                        && !HiroReturnComponent.KEY.get(player).isWindowActive(player.getWorld().getTime())),
                player -> HiroReturnComponent.KEY.get(player).getCooldownTicks(),
                () -> HiroRules.RETURN_COOLDOWN_TICKS,
                (player, ticks) -> HiroReturnComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * 泽渡可可's stream cooldown (PR #223, reworked 2026-12-04), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:koko_player} component. An ACTIVE round and the raw role (the {@code KokoLiveService} role and
     * round gates). Remaining time counts to the ready tick, so it includes the 60 s opening cooldown; while she is live
     * it reads 0, because the cooldown starts when the stream ends. The nominal is the 30 s after every end of a stream;
     * writes only move the ready tick later through {@code setReadyTick}, and the end of a stream keeps a later ready
     * tick, so a running stream is never cut short. The corpse stream has its own cooldown, which is not a store. The
     * skill has no item, so the admin {@code clearCooldown} (held item only) does not reach it; the lightstick has no
     * cooldown any more (single use).
     * 泽渡可可的直播冷却（PR #223，2026-12-04 重做），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:koko_player} 组件中。
     * ACTIVE 回合且为真实职业（与 KokoLiveService 的职业与回合门控一致）。剩余时间计到就绪刻，因此包含 60 秒开局冷却；直播期间
     * 读数为 0，因为冷却从直播结束起算。标准冷却为每次直播结束之后的 30 秒；写入只经 {@code setReadyTick} 把就绪刻推后，直播结束
     * 时也会保留更晚的就绪刻，因此绝不打断进行中的直播。尸体直播有自己的冷却，不属于此存储。该技能没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它；应援棒已没有冷却（一次性）。
     */
    static SimpleRoleSkillCooldownStore kokoStream() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                KOKO_STREAM_ID,
                whileActive((game, player) -> KokoRules.isKoko(game.getRole(player))),
                player -> KokoComponent.KEY.get(player).cooldownRemaining(player.getServerWorld().getTime()),
                () -> KokoRules.COOLDOWN_TICKS,
                player -> KokoComponent.KEY.get(player),
                KokoComponent::readyTick,
                KokoComponent::setReadyTick
        );
    }

    /**
     * 犯罪推理学家's reasoning cooldown (PR #228), kept server-side by {@code CriminalReasonerRuntime} as a server-tick
     * deadline per player and mirrored to the owner's HUD in whole seconds. An ACTIVE round and the raw role (the
     * runtime's role and round gates). Remaining time includes the 45 s opening cooldown; the nominal is the 60 s
     * cooldown after a wrong reasoning (a correct one earns the short 5 s). The setter is exact (0 clears). The skill has
     * no item, so the admin {@code clearCooldown} (held item only) does not reach it; the neutral master
     * key's door cooldown is an item cooldown in the item nominal table.
     * 犯罪推理学家的推理冷却（PR #228），由 {@code CriminalReasonerRuntime} 在服务端按玩家保存为服务器刻截止时间，并以整秒同步给
     * 本人 HUD。ACTIVE 回合且为真实职业（与运行期的职业与回合门控一致）。剩余时间包含 45 秒开局冷却；标准冷却为推理错误后的
     * 60 秒（推理正确只有 5 秒的短冷却）。setter 为精确写入（0 即清除）。该技能没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它；中立万能钥匙的开门冷却属于物品冷却，由物品标准冷却表处理。
     */
    static SimpleRoleSkillCooldownStore criminalReasonerReasoning() {
        return SimpleRoleSkillCooldownStore.exact(
                CRIMINAL_REASONER_REASONING_ID,
                whileActive((game, player) -> CriminalReasonerRules.isReasoner(game.getRole(player))),
                CriminalReasonerRuntime::reasoningCooldownTicks,
                () -> CriminalReasonerRules.FAIL_COOLDOWN_TICKS,
                CriminalReasonerRuntime::setReasoningCooldownTicks
        );
    }

    /**
     * The Medium's 通灵 cooldown (PR #209), kept as counting-down ticks in the owner-synced {@code sparkdlc:medium}
     * component. An ACTIVE round and the raw role (the {@code MediumSkillService.mayUse} role and round gates).
     * Remaining time includes the 180 s round-start cooldown; the nominal is the untiered 60 s 通灵 cooldown a paid
     * 通灵 or 幽灵的加护 starts (either paid use starts both cooldowns; the death tier only shortens the cooldown a real
     * use starts). The cooldown starts at the paid act, so a running vote window is unaffected by a forced write. The
     * setter is exact (floored at 0), writes the 通灵 cooldown alone and syncs the owner. 幽灵的加护 has its own
     * cooldown and store ({@link #mediumBlessing()}, store 29); 招魂 has no cooldown and no store. The skill has no
     * item, so the admin {@code clearCooldown} (held item only) does not reach it.
     * 通灵师通灵冷却（PR #209），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:medium} 组件中。ACTIVE 回合且为真实职业
     * （与 MediumSkillService.mayUse 的职业与回合门控一致）。剩余时间包含 180 秒开局冷却；标准冷却为付费通灵或幽灵的加护后
     * 进入的、未按档位缩短的 60 秒通灵冷却（任一技能付费使用都会同时开始两个冷却；死亡档位只缩短真实使用进入的冷却）。冷却在
     * 付费动作时开始，因此强制写入不影响进行中的投票窗口。setter 为精确写入（下限为 0），只写通灵冷却并同步给本人。幽灵的加护
     * 有自己的冷却与存储（{@link #mediumBlessing()}，第 29 个存储）；招魂没有冷却，也没有存储。该技能没有物品，因此
     * 管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore mediumSeance() {
        return SimpleRoleSkillCooldownStore.exact(
                MEDIUM_SEANCE_ID,
                whileActive((game, player) -> MediumRules.isMedium(game.getRole(player))),
                player -> MediumPlayerComponent.KEY.get(player).getSeanceCooldownTicks(),
                () -> MediumRules.CD_AFTER_USE_TICKS,
                (player, ticks) -> MediumPlayerComponent.KEY.get(player).startSeanceCooldown(ticks)
        );
    }

    /**
     * The Medium's 幽灵的加护 Ghost's Blessing cooldown (Role Skill 2, 2026-11 rework), the second counting-down tick
     * total of the owner-synced {@code sparkdlc:medium} component. Same gate as {@link #mediumSeance()}: an ACTIVE
     * round and the raw role (the {@code MediumSkillService.mayUse} role and round gates the blessing shares).
     * Remaining time includes the 300 s round-start cooldown; the nominal is the untiered 180 s 加护 cooldown a paid
     * 通灵 or 幽灵的加护 starts ({@code MediumRules.blessingCooldownAfterUse(0)}: 通灵's 60 s plus 120 s; the death
     * tier only shortens the cooldown a real use starts). The cooldown starts at the paid act (the empty
     * {@code UseMediumBlessingC2SPacket}), so a running vote window is unaffected by a forced write. The setter is
     * exact (floored at 0), writes the 加护 cooldown alone and syncs the owner. The skill has no item, so
     * the admin {@code clearCooldown} (held item only) does not reach it.
     * 通灵师幽灵的加护冷却（职业技能 2，2026-11 重做），即只同步给本人的 {@code sparkdlc:medium} 组件中的第二个倒计时刻数。
     * 门控与 {@link #mediumSeance()} 相同：ACTIVE 回合且为真实职业（加护共用的 MediumSkillService.mayUse 职业与回合门控）。
     * 剩余时间包含 300 秒开局冷却；标准冷却为付费通灵或幽灵的加护后进入的、未按档位缩短的 180 秒加护冷却
     * （{@code MediumRules.blessingCooldownAfterUse(0)}：通灵的 60 秒 + 120 秒；死亡档位只缩短真实使用进入的冷却）。冷却在
     * 付费动作（空的 {@code UseMediumBlessingC2SPacket}）时开始，因此强制写入不影响进行中的投票窗口。setter 为精确写入
     * （下限为 0），只写加护冷却并同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore mediumBlessing() {
        return SimpleRoleSkillCooldownStore.exact(
                MEDIUM_BLESSING_ID,
                whileActive((game, player) -> MediumRules.isMedium(game.getRole(player))),
                player -> MediumPlayerComponent.KEY.get(player).getBlessingCooldownTicks(),
                () -> MediumRules.blessingCooldownAfterUse(0),
                (player, ticks) -> MediumPlayerComponent.KEY.get(player).startBlessingCooldown(ticks)
        );
    }

    /**
     * The Orthopedist's Bone Setting cooldown, in any game status; its public setter is exact (floored at 0) and syncs
     * to the owner. Same self gate as {@code OrthopedistSkillService.use}, so a disguised Black Raven acting as
     * Orthopedist counts.
     * 骨科大夫正骨冷却，不限游戏状态；其公开 setter 为精确写入（下限为 0）并同步给本人。与 OrthopedistSkillService.use
     * 相同的自身门控，扮演骨科大夫的黑羽鸦同样计入。
     */
    static SimpleRoleSkillCooldownStore orthopedist() {
        return SimpleRoleSkillCooldownStore.exact(
                ORTHOPEDIST_ID,
                // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
                anyGameStatus(player -> GameWorldComponent.KEY.get(player.getWorld())
                        .isRole(player, SparkDlcRoles.orthopedist())),
                player -> OrthopedistPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> OrthopedistRules.POST_USE_COOLDOWN_TICKS,
                (player, ticks) -> OrthopedistPlayerComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * The promoted Saboteur's Sabotage cooldown, in any game status, with the same gate as
     * {@code SaboteurAbilityService}; its public setter is exact and syncs to the owner.
     * 晋升破坏者的破坏技能冷却，不限游戏状态，门控与 SaboteurAbilityService 相同；其公开 setter 为精确写入并同步给本人。
     */
    static SimpleRoleSkillCooldownStore saboteur() {
        return SimpleRoleSkillCooldownStore.exact(
                SABOTEUR_ID,
                anyGameStatus(SaboteurRules::isActivePromotedSaboteur),
                player -> SaboteurPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> SaboteurRules.COOLDOWN_TICKS,
                (player, ticks) -> SaboteurPlayerComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * NoellesRoles Assassin cooldown (pinned 1.7.6: {@code AssassinPlayerComponent.getCooldownTicks}, and
     * {@code setCooldown}, which writes exactly and syncs, so the store floors at 0), in any game status, for the raw
     * role or a disguised Black Raven's acting role ({@code ForcedCooldownRoles}).
     * NoellesRoles 刺客冷却（锁定 1.7.6：getCooldownTicks 与精确写入并同步的 setCooldown，因此由存储取下限 0），不限游戏状态，
     * 适用于真实职业或伪装中黑羽鸦的扮演职业（ForcedCooldownRoles）。
     */
    static SimpleRoleSkillCooldownStore noellesAssassin() {
        return SimpleRoleSkillCooldownStore.clampedAtZero(
                NOELLES_ASSASSIN_ID,
                anyGameStatus(player -> ForcedCooldownRoles.selfRoleIn(player, NOELLES_ASSASSIN_ROLES) != null),
                player -> AssassinPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> AssassinPlayerComponent.COOLDOWN_TICKS,
                (player, ticks) -> AssassinPlayerComponent.KEY.get(player).setCooldown(ticks)
        );
    }

    /**
     * The Blind's Attune cooldown (owner decision 2026-10-03), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:blind} component. Same gate as {@code BlindAttuneService}: an ACTIVE round, the real role (the
     * Blind is never a disguise target) and a granted kit. Remaining time includes a running 10 s window, as the HUD
     * shows; the nominal is the 45 s cooldown after it. Every write only moves the ready tick later through
     * {@code setAttune}, which syncs the owner, so the window is never touched and nothing is shortened.
     * 盲人凝神冷却（所有者 2026-10-03 决定），以绝对就绪刻保存在仅同步本人的 {@code sparkdlc:blind} 组件中。门控与
     * BlindAttuneService 相同：ACTIVE 回合、真实职业（盲人不能被伪装）且道具已发放。剩余时间包含进行中的 10 秒窗口（与 HUD
     * 显示一致）；标准冷却为窗口之后的 45 秒。每次写入都只经 {@code setAttune} 把就绪刻推后（并同步本人），因此不改动窗口，
     * 也绝不缩短。
     */
    static SimpleRoleSkillCooldownStore blindAttune() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                BLIND_ATTUNE_ID,
                whileActive((game, player) ->
                        BlindParticipants.isActiveBlind(player) && BlindLoadoutService.isGranted(player)),
                player -> BlindComponent.KEY.get(player).attuneCooldownRemaining(player.getServerWorld().getTime()),
                () -> BlindRules.ATTUNE_COOLDOWN_TICKS,
                player -> BlindComponent.KEY.get(player),
                BlindComponent::attuneReadyTick,
                (state, ready) -> state.setAttune(state.attuneActiveUntilTick(), ready)
        );
    }

    /**
     * The Fiend's Dash cooldown (owner decision 2026-10-04), kept as an absolute ready tick in the
     * {@code sparkdlc:fiend_moment} world component, whose sync sends it only to the moment Fiend. It exists only while
     * the moment runs and dies with it. {@code FiendDashService}'s role and round gates: an ACTIVE round and the
     * role-gated moment Fiend. The nominal is the 30 s cooldown after each use. Every write only moves the ready tick
     * later through {@code setDashReadyTick}, which resyncs, so nothing is shortened and a running Speed IV is never
     * touched.
     * 魔人疾驰冷却（所有者 2026-10-04 决定），以绝对就绪刻保存在 {@code sparkdlc:fiend_moment} 世界组件中，其同步只发给
     * 时刻中的魔人。它只在时刻进行中存在，并随时刻一同结束。与 FiendDashService 的职业与回合门控一致：ACTIVE 回合且按职业
     * 判断的时刻中魔人。标准冷却为每次使用后的 30 秒。每次写入都只经 {@code setDashReadyTick} 把就绪刻推后（并重新同步），
     * 因此绝不缩短，也不改动进行中的速度 IV。
     */
    static SimpleRoleSkillCooldownStore fiendDash() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                FIEND_DASH_ID,
                whileActive((game, player) -> FiendParticipation.isMomentFiend(player)),
                player -> FiendMomentWorldComponent.get(player.getServerWorld()).dashCooldownTicks(),
                () -> FiendRules.DASH_COOLDOWN_TICKS,
                player -> FiendMomentWorldComponent.get(player.getServerWorld()),
                FiendMomentWorldComponent::dashReadyTick,
                FiendMomentWorldComponent::setDashReadyTick
        );
    }

    /**
     * The Athlete's dash cooldown, kept as an absolute ready tick in the owner-synced {@code sparkdlc:athlete} player
     * component. Same role and round gates as {@code AthleteDashService}: an ACTIVE round and the real Athlete. The
     * nominal is the 15 s cooldown after each dash; writes only move the ready tick later.
     * 运动员冲刺冷却，以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:athlete} 玩家组件中。与 AthleteDashService 的
     * 职业与回合门控一致：ACTIVE 回合且为真实运动员。标准冷却为每次冲刺后的 15 秒；写入只会把就绪刻推后。
     */
    static SimpleRoleSkillCooldownStore athleteDash() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                ATHLETE_DASH_ID,
                whileActive((game, player) -> AthleteRules.isAthlete(game.getRole(player))),
                player -> AthleteComponent.KEY.get(player).dashCooldownRemaining(player.getServerWorld().getTime()),
                () -> AthleteRules.COOLDOWN_TICKS,
                player -> AthleteComponent.KEY.get(player),
                AthleteComponent::dashReadyTick,
                AthleteComponent::setDashReadyTick
        );
    }

    /**
     * The graduated Apprentice's Purify cooldown (owner decision 2026-10-06 D3), kept in the owner-synced
     * {@code sparkdlc:apprentice_player} component and separate from her shared witch skill cooldown. An ACTIVE
     * round, {@code PurifyAbility}'s raw role gate, and graduation: Purify exists only once she has graduated. The
     * nominal is the 20 s cooldown after each use. Every write goes through {@code raisePurifyCooldown}, which only
     * lengthens and resyncs.
     * 出师后预备魔女的净化冷却（所有者 2026-10-06 决定 D3），保存在只同步给本人的 {@code sparkdlc:apprentice_player} 组件中，
     * 与她共享的魔女技能冷却分开。ACTIVE 回合、与 PurifyAbility 一致的真实职业门控，并要求已出师：净化只在出师后存在。
     * 标准冷却为每次使用后的 20 秒。每次写入都经 {@code raisePurifyCooldown}，只会延长并重新同步。
     */
    static SimpleRoleSkillCooldownStore apprenticePurify() {
        return SimpleRoleSkillCooldownStore.clampedAtZero(
                APPRENTICE_PURIFY_ID,
                whileActive((game, player) -> game.getRole(player) == SparkDlcRoles.apprenticeWitch()
                        && ApprenticePlayerComponent.KEY.get(player).isGraduated()),
                player -> ApprenticePlayerComponent.KEY.get(player).getPurifyCooldownTicks(),
                () -> PurifyAbility.COOLDOWN_TICKS,
                (player, ticks) -> ApprenticePlayerComponent.KEY.get(player).raisePurifyCooldown(ticks)
        );
    }

    /**
     * The Magician's ability cooldown, kept as a counting-down tick total in the owner-synced {@code sparkdlc:magician}
     * component. An ACTIVE round and {@code MagicianAbility}'s raw role gate (by id, like the ability handler). It gates
     * starting a recording and starting a playback; a recording or playback already running is never interrupted. The
     * nominal is the 15 s playback cooldown after each use. Every write goes through {@code raiseCooldownTicks}, which
     * only lengthens and resyncs, and the playback cooldown never shortens a raised value.
     * 魔术师技能冷却，以倒计时刻数保存在只同步给本人的 {@code sparkdlc:magician} 组件中。ACTIVE 回合，且与 MagicianAbility
     * 一致按 id 判断真实职业。它阻止开始录制与开始播放；进行中的录制或播放不会被打断。标准冷却为每次使用后的 15 秒播放冷却。
     * 每次写入都经 {@code raiseCooldownTicks}，只会延长并重新同步，播放冷却也绝不缩短已抬高的值。
     */
    static SimpleRoleSkillCooldownStore magician() {
        return SimpleRoleSkillCooldownStore.clampedAtZero(
                MAGICIAN_ID,
                whileActive((game, player) -> {
                    Role role = game.getRole(player);
                    return role != null && SparkDlcRoles.MAGICIAN_ID.equals(role.identifier());
                }),
                player -> MagicianPlayerComponent.KEY.get(player).cooldownTicks(),
                () -> MagicianConstants.PLAYBACK_COOLDOWN_TICKS,
                (player, ticks) -> MagicianPlayerComponent.KEY.get(player).raiseCooldownTicks(ticks)
        );
    }

    /**
     * The Witch Maiden's Mini Wither toggle cooldown (owner 2026-10-20), kept in the owner-synced
     * {@code sparkdlc:mini_wither} component and separate from Focused Footsteps. An ACTIVE round, the exact raw
     * role, and the unlock: the toggle exists only after two tasks. The nominal is the 10 s cooldown after each summon
     * or dismiss. The setter is exact (floored at 0). The crimson skull is an item cooldown and goes through the item
     * nominal table instead.
     * 巫女小凋灵的切换冷却（所有者 2026-10-20），保存在只同步给本人的 {@code sparkdlc:mini_wither} 组件中，与聚焦步伐分开。
     * ACTIVE 回合、精确的真实职业并要求已解锁：切换只在完成两个任务后存在。标准冷却为每次召唤或收回后的 10 秒。setter 为
     * 精确写入（下限为 0）。赤首属于物品冷却，改由物品标准冷却表处理。
     */
    static SimpleRoleSkillCooldownStore miniWitherToggle() {
        return SimpleRoleSkillCooldownStore.exact(
                MINI_WITHER_TOGGLE_ID,
                whileActive((game, player) -> WitchMaidenRules.isWitchMaiden(game.getRole(player))
                        && MiniWitherPlayerComponent.KEY.get(player).isUnlocked()),
                player -> MiniWitherPlayerComponent.KEY.get(player).getToggleCooldownTicks(),
                () -> MiniWitherRules.TOGGLE_COOLDOWN_TICKS,
                (player, ticks) -> MiniWitherPlayerComponent.KEY.get(player).setToggleCooldown(ticks)
        );
    }

    /**
     * The Black Raven's Raven Form cooldown (plan 2026-10-21 §3.6), kept in the owner-synced
     * {@code sparkdlc:black_raven_crow} component. An ACTIVE round, the RAW role (never the disguise overlay) and
     * the two-task unlock. The nominal is the 45 s cooldown that starts when a session ends. The setter is exact
     * (floored at 0). A forced raise during a session keeps running and the session end only ever lengthens it. Raven
     * Form has no item, so the admin {@code clearCooldown} (held-item only) does not reach it, like the
     * Mini Wither toggle.
     * 黑羽鸦化鸦冷却（2026-10-21 计划 §3.6），保存在只同步给本人的 {@code sparkdlc:black_raven_crow} 组件中。ACTIVE 回合、
     * 原始职业（绝不使用伪装覆盖层）并要求已完成两个任务解锁。标准冷却为会话结束后开始的 45 秒。setter 为精确写入（下限为 0）。
     * 会话期间被强制提高的冷却照常倒数，会话结束只会延长它。化鸦没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它，与小凋灵切换相同。
     */
    static SimpleRoleSkillCooldownStore blackRavenCrow() {
        return SimpleRoleSkillCooldownStore.exact(
                BLACK_RAVEN_CROW_ID,
                whileActive((game, player) -> BlackRavenRules.isBlackRaven(game.getRole(player))
                        && BlackRavenCrowPlayerComponent.KEY.get(player).isUnlocked()),
                player -> BlackRavenCrowPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> BlackRavenCrowRules.COOLDOWN_TICKS,
                (player, ticks) -> BlackRavenCrowPlayerComponent.KEY.get(player).setCooldown(ticks)
        );
    }

    /**
     * Noa's painting cooldown, kept as an absolute ready tick in the owner-synced {@code sparkdlc:noa_player}
     * component. Same role and round gates as {@code NoaPaintService}: an ACTIVE round and the real Noa. The nominal is
     * the 60 s cooldown after each painting; writes only move the ready tick later.
     * 诺亚作画冷却，以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:noa_player} 组件中。与 NoaPaintService 的职业与回合
     * 门控一致：ACTIVE 回合且为真实诺亚。标准冷却为每次作画后的 60 秒；写入只会把就绪刻推后。
     */
    static SimpleRoleSkillCooldownStore noaPaint() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                NOA_PAINT_ID,
                whileActive((game, player) -> NoaRules.isNoa(game.getRole(player))),
                player -> NoaComponent.KEY.get(player).paintCooldownRemaining(player.getServerWorld().getTime()),
                () -> NoaRules.COOLDOWN_TICKS,
                player -> NoaComponent.KEY.get(player),
                NoaComponent::paintReadyTick,
                NoaComponent::setPaintReadyTick
        );
    }

    /**
     * The Ragpicker's Search cooldown (owner decision 2026-11-04), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:ragpicker_player} component. {@code JunkerService}'s role and round gates: an ACTIVE round and
     * the real role (the overlay is never read). Remaining time counts to the ready tick, so it includes the 45 s
     * round-start cooldown; the nominal is the 60 s cooldown after each successful search. Every write only moves the
     * ready tick later through {@code setSearchReadyTick}, which syncs the owner, so nothing is shortened and a running
     * search is never interrupted.
     * 拾荒者搜刮冷却（所有者 2026-11-04 决定），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:ragpicker_player}
     * 组件中。与 JunkerService 的职业与回合门控一致：ACTIVE 回合且为真实职业（从不读取覆盖层）。剩余时间计到就绪刻，
     * 因此包含 45 秒回合初始冷却；标准冷却为每次成功搜刮后的 60 秒。每次写入都只经 {@code setSearchReadyTick} 把就绪刻
     * 推后（并同步本人），因此绝不缩短，也不会打断进行中的搜刮。
     */
    static SimpleRoleSkillCooldownStore ragpickerSearch() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                RAGPICKER_SEARCH_ID,
                whileActive((game, player) -> JunkerRules.isRagpicker(game.getRole(player))),
                player -> JunkerPlayerComponent.KEY.get(player)
                        .searchCooldownRemainingTicks(player.getServerWorld().getTime()),
                () -> JunkerRules.SEARCH_COOLDOWN_TICKS,
                player -> JunkerPlayerComponent.KEY.get(player),
                JunkerPlayerComponent::getSearchReadyTick,
                JunkerPlayerComponent::setSearchReadyTick
        );
    }

    /**
     * The Dominator's G cooldown (PR #192), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:dominator} component; it gates both marking and releasing. An ACTIVE round, the raw role (the
     * Dominator is never a Black Raven disguise target, so {@code DominatorSkillService}'s {@code isRole} gate reads
     * the same) and no active mark: the same counter gates the release press, and the mark's end writes the post-mark
     * cooldown, so a running mark is never forced (like the Kidnapper's carried body).
     * {@code SimpleRoleSkillCooldownStore} has no {@code mayForce}, so that clause sits in the gate; the registry
     * leaves out a store for which either is false. Remaining time includes the 45 s round-start cooldown; the nominal
     * is the 10 s cooldown after each mark ends. The setter is exact (floored at 0) and syncs the owner. The skill has
     * no item, so the admin {@code clearCooldown} (held item only) does not reach it, like Raven Form.
     * 支配者 G 键冷却（PR #192），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:dominator} 组件中；它同时拦住标记与
     * 释放。ACTIVE 回合、真实职业（支配者不可能是黑羽鸦的伪装目标，因此 DominatorSkillService 的 isRole 门控读到的相同）
     * 且没有进行中的标记：同一计数也拦着释放键，且标记结束时会写入标记后冷却，因此进行中的标记绝不强制（与绑架者携尸
     * 相同）。SimpleRoleSkillCooldownStore 没有 mayForce，因此该条件放在门控中；二者任一为假时注册表
     * 都会略过该存储。剩余时间包含 45 秒回合初始冷却；标准冷却为每次标记结束后的 10 秒。setter 为精确写入（下限为 0）并
     * 同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）触及不到它，与化鸦相同。
     */
    static SimpleRoleSkillCooldownStore dominatorSkill() {
        return SimpleRoleSkillCooldownStore.exact(
                DOMINATOR_SKILL_ID,
                whileActive((game, player) -> DominatorRules.isDominator(game.getRole(player))
                        && !DominatorPlayerComponent.KEY.get(player).hasActiveMark()),
                player -> DominatorPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> DominatorRules.MARK_END_COOLDOWN_TICKS,
                (player, ticks) -> DominatorPlayerComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * 夏目安安's hypnosis cooldown (PR #194, reworked 2026-12-04), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:natsume_anan_player} component. {@code NatsumeService}'s role and round gates: an ACTIVE round
     * and the raw role (she is never a Black Raven disguise target). Remaining time counts to the ready tick and
     * includes the 60 s opening cooldown set at role assignment; the nominal is the 90 s cooldown after each cast (the
     * cast also needs a hypnosis charge, which a forced cooldown does not touch). Every write only moves the ready tick later through
     * {@code setCooldownReadyTick}, which syncs the shown second to the owner. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it.
     * 夏目安安催眠冷却（PR #194），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:natsume_anan_player} 组件中。与
     * NatsumeService 的职业与回合门控一致：ACTIVE 回合且为真实职业（她不可能是黑羽鸦的伪装目标）。剩余时间计到就绪刻，包含分配
     * 职业时设定的 60 秒开局冷却；标准冷却为每次施放后的 90 秒（施放还需要一次催眠次数，强制冷却不改动它）。每次写入都只经
     * {@code setCooldownReadyTick} 把就绪刻推后（并把显示秒数同步给本人）。该技能没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore natsumeHypnosis() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                NATSUME_HYPNOSIS_ID,
                whileActive((game, player) -> NatsumeRules.isNatsume(game.getRole(player))),
                player -> NatsumeComponent.KEY.get(player).cooldownRemainingTicks(player.getServerWorld().getTime()),
                () -> NatsumeRules.COOLDOWN_TICKS,
                player -> NatsumeComponent.KEY.get(player),
                NatsumeComponent::cooldownReadyTick,
                NatsumeComponent::setCooldownReadyTick
        );
    }

    /**
     * 夏目安安's Book Fangs cooldown (2026-12-04), an absolute ready tick next to her hypnosis one in the owner-synced
     * {@code sparkdlc:natsume_anan_player} component, with the same gates (ACTIVE round, raw role). Remaining time
     * includes the 90 s opening cooldown set at role assignment; the nominal is the 30 s cooldown after each cast. Writes
     * only move the ready tick later through {@code setFangsCooldownReadyTick}, which syncs the shown second. No item, so
     * the admin {@code clearCooldown} (held item only) does not reach it.
     * 夏目安安书页尖牙的冷却（2026-12-04），与催眠冷却一样以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:natsume_anan_player}
     * 组件中，门控相同（ACTIVE 回合、真实职业）。剩余时间包含分配职业时设定的 90 秒开局冷却；标准冷却为每次施放后的 30 秒。写入
     * 只经 {@code setFangsCooldownReadyTick} 把就绪刻推后（并同步显示秒数）。没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore natsumeBookFangs() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                NATSUME_BOOK_FANGS_ID,
                whileActive((game, player) -> NatsumeRules.isNatsume(game.getRole(player))),
                player -> NatsumeComponent.KEY.get(player)
                        .fangsCooldownRemainingTicks(player.getServerWorld().getTime()),
                () -> NatsumeRules.FANGS_COOLDOWN_TICKS,
                player -> NatsumeComponent.KEY.get(player),
                NatsumeComponent::fangsCooldownReadyTick,
                NatsumeComponent::setFangsCooldownReadyTick
        );
    }

    /**
     * The Maid Sakuya's time-stop cooldown (2026-12-08), kept as an absolute ready tick in the owner-synced
     * {@code sparkdlc:maid_sakuya_player} component. An ACTIVE round and the raw role (the
     * {@code MaidSakuyaTimeStopService} role and round gates). There is no opening cooldown; the nominal is the 240 s
     * after a time stop that started. Writes only move the ready tick later through {@code setTimeStopReadyTick}. The
     * skill has no item, so the admin {@code clearCooldown} (held item only) does not reach it.
     * 女仆长咲夜时停的冷却（2026-12-08），以绝对就绪刻保存在只同步给本人的 {@code sparkdlc:maid_sakuya_player} 组件中。ACTIVE 回合
     * 且为真实职业（与 MaidSakuyaTimeStopService 的职业与回合门控一致）。没有开局冷却；标准冷却为一次成功开始的时停之后的 240 秒。
     * 写入只经 {@code setTimeStopReadyTick} 把就绪刻推后。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）
     * 触及不到它。
     */
    static SimpleRoleSkillCooldownStore maidSakuyaTimeStop() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                MAID_SAKUYA_TIME_STOP_ID,
                whileActive((game, player) -> MaidSakuyaRules.isMaidSakuya(game.getRole(player))),
                player -> MaidSakuyaComponent.KEY.get(player)
                        .timeStopCooldownRemaining(player.getServerWorld().getTime()),
                () -> MaidSakuyaRules.TIME_STOP_COOLDOWN_TICKS,
                player -> MaidSakuyaComponent.KEY.get(player),
                MaidSakuyaComponent::timeStopReadyTick,
                MaidSakuyaComponent::setTimeStopReadyTick
        );
    }

    /**
     * The Specter's skill-one cooldown (PR #207), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:specter} component; it gates both marking and the shriek. An ACTIVE round, the raw role (the
     * Specter is never a Black Raven disguise target, as for {@code SpecterRules.mayCast}) and no active mark: the same
     * counter gates the shriek press and an expired mark costs nothing, so a running mark is never forced (Dominator
     * precedent). Remaining time includes the 45 s round-start cooldown; the nominal is the 45 s cooldown after each
     * shriek. The setter is exact (floored at 0) and syncs the owner. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it.
     * 幽魂技能一冷却（PR #207），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:specter} 组件中；它同时拦住标记与尖啸。
     * ACTIVE 回合、真实职业（幽魂不可能是黑羽鸦的伪装目标，与 SpecterRules.mayCast 一致）且没有进行中的标记：同一计数也拦着
     * 尖啸键，且标记自然过期不进冷却，因此进行中的标记绝不强制（支配者先例）。剩余时间包含 45 秒回合初始冷却；标准冷却为每次
     * 尖啸后的 45 秒。setter 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore specterSkill() {
        return SimpleRoleSkillCooldownStore.exact(
                SPECTER_SKILL_ID,
                whileActive((game, player) -> SpecterRules.isSpecter(game.getRole(player))
                        && !SpecterPlayerComponent.KEY.get(player).hasActiveMark()),
                player -> SpecterPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> SpecterRules.SHRIEK_COOLDOWN_TICKS,
                (player, ticks) -> SpecterPlayerComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * The Specter's Otherworld (skill two, PR #207), kept as counting-down ticks in the owner-synced
     * {@code sparkdlc:specter_second_skill} component. An ACTIVE round and the raw role (the Specter is never a Black
     * Raven disguise target). Remaining time includes the 120 s unlock; during the 30 s window it is the rest of the
     * window plus the cooldown that starts when it ends. The nominal is that 120 s post-window cooldown. The setter
     * only ever lengthens and syncs the owner; during a window the forced time is held as the pending post-window
     * cooldown, so a running Otherworld is never cut short and the penalty still lands when it ends (as the witch-skill
     * deferred cooldown). The skill has no item, so the admin {@code clearCooldown} (held item only)
     * does not reach it.
     * 幽魂里世界（技能二，PR #207），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:specter_second_skill} 组件中。ACTIVE
     * 回合且为真实职业（幽魂不可能是黑羽鸦的伪装目标）。剩余时间包含 120 秒解锁；在 30 秒窗口期间为剩余窗口加上窗口结束时开始的
     * 冷却。标准冷却即该 120 秒窗口后冷却。setter 只会延长并同步本人；窗口期间被强制的时间作为挂起的窗口后冷却保存，因此进行中的
     * 里世界绝不会被提前结束，惩罚仍在窗口结束时生效（与魔女技能的延后冷却相同）。该技能没有物品，因此管理员
     * {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore specterOtherworld() {
        return SimpleRoleSkillCooldownStore.exact(
                SPECTER_OTHERWORLD_ID,
                whileActive((game, player) -> SpecterRules.isSpecter(game.getRole(player))),
                player -> SpecterSecondSkillComponent.KEY.get(player).forcedCooldownRemainingTicks(),
                () -> SpecterRules.SECOND_SKILL_COOLDOWN_TICKS,
                (player, ticks) -> SpecterSecondSkillComponent.KEY.get(player).setForcedCooldownRemainingTicks(ticks)
        );
    }

    /**
     * The Savior's G domain cooldown (PR #200), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:savior} component. {@code SaviorDomainService}'s role and round gates: an ACTIVE round and the
     * raw role; and no running domain, because the cast already wrote the post-cast cooldown and a running domain is
     * never forced (the Dominator's running mark precedent). Remaining time includes the 60 s round-start cooldown; the
     * nominal is the 60 s cooldown after each cast. The setter is exact (floored at 0) and syncs the owner. The skill
     * has no item, so the admin {@code clearCooldown} (held item only) does not reach it.
     * 救世主 G 领域冷却（PR #200），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:savior} 组件中。与
     * SaviorDomainService 的职业与回合门控一致：ACTIVE 回合且为真实职业；并且没有进行中的领域，因为施放时已写入施放后冷却，
     * 进行中的领域绝不强制（沿用支配者进行中标记的先例）。剩余时间包含 60 秒开局冷却；标准冷却为每次施放后的 60 秒。setter
     * 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}（只清手持物品）
     * 触及不到它。
     */
    static SimpleRoleSkillCooldownStore saviorDomain() {
        return SimpleRoleSkillCooldownStore.exact(
                SAVIOR_DOMAIN_ID,
                whileActive((game, player) -> SaviorRules.isSavior(game.getRole(player))
                        && !SaviorPlayerComponent.KEY.get(player).isDomainActive()),
                player -> SaviorPlayerComponent.KEY.get(player).getCooldownTicks(),
                () -> SaviorRules.DOMAIN_COOLDOWN_TICKS,
                (player, ticks) -> SaviorPlayerComponent.KEY.get(player).setCooldownTicks(ticks)
        );
    }

    /**
     * The Charon's pardon cooldown (PR #202), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:ferryman} component; it gates whether a lethal hit opens a pardon window at all. An ACTIVE
     * round, the raw role (as {@code FerrymanParticipation} reads it; a disguise overlay never widens it) and no open
     * window: a press inside the window writes the post-pardon cooldown, so a running window is never forced
     * (Dominator / Specter precedent). Remaining time includes the 60 s round-start cooldown; the nominal is the 5 s
     * cooldown after each successful block (not the 15 s whiff). The setter is exact (floored at 0) and syncs the owner. The skill has no item, so
     * the admin {@code clearCooldown} (held item only) does not reach it; forced raises and extends
     * on role skills (the Abyss Listener's suppression, the Potion Gunner's AC shell) do.
     * 卡戎宽恕冷却（PR #202），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:ferryman} 组件中；它决定致命一击能否开启
     * 宽恕窗口。ACTIVE 回合、真实职业（与 FerrymanParticipation 的读取方式一致，伪装覆盖层绝不放宽）且没有开启的窗口：窗口内
     * 按键会写入宽恕后冷却，因此进行中的窗口绝不强制（支配者、幽魂先例）。剩余时间包含 60 秒开局冷却；标准冷却为每次成功格挡后的
     * 5 秒（不是空放的 15 秒）。setter 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它；作用于职业技能的强制抬高与延长（聆渊者压制、药炮手 AC 弹）可以。
     */
    static SimpleRoleSkillCooldownStore ferrymanPardon() {
        return SimpleRoleSkillCooldownStore.exact(
                FERRYMAN_PARDON_ID,
                whileActive((game, player) -> FerrymanRules.isFerryman(game.getRole(player))
                        && !FerrymanPlayerComponent.KEY.get(player).isPardoning()),
                player -> FerrymanPlayerComponent.KEY.get(player).cooldownTicks(),
                () -> FerrymanRules.PARDON_COOLDOWN_TICKS,
                (player, ticks) -> FerrymanPlayerComponent.KEY.get(player).setCooldown(ticks)
        );
    }

    /**
     * The Charon's ferry cooldown (Role Skill 2, PR #202), kept as a counting-down tick total in the owner-synced
     * {@code sparkdlc:ferryman} component. An ACTIVE round and the raw role. It starts at 0 each round; the nominal
     * is the 5 s cooldown after each successful ferry. The setter is exact (floored at 0) and syncs the owner. The skill
     * has no item, so the admin {@code clearCooldown} (held item only) does not reach it.
     * 卡戎摆渡冷却（职业技能 2，PR #202），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:ferryman} 组件中。ACTIVE 回合且为
     * 真实职业。每局从 0 开始；标准冷却为每次成功摆渡后的 5 秒。setter 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此
     * 管理员 {@code clearCooldown}（只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore ferrymanFerry() {
        return SimpleRoleSkillCooldownStore.exact(
                FERRYMAN_FERRY_ID,
                whileActive((game, player) -> FerrymanRules.isFerryman(game.getRole(player))),
                player -> FerrymanPlayerComponent.KEY.get(player).ferryCooldownTicks(),
                () -> FerrymanRules.FERRY_COOLDOWN_TICKS,
                (player, ticks) -> FerrymanPlayerComponent.KEY.get(player).setFerryCooldown(ticks)
        );
    }

    /**
     * Tono Hanna's float cooldown (PR #212), kept as an absolute ready tick in the {@code sparkdlc:hanna_player}
     * component (the ready tick syncs to its owner only). Same role and round gates as {@code HannaFloatService}: an
     * ACTIVE round and the real Hanna. Remaining time counts to the ready tick, so it includes the 40 s round-start
     * cooldown and, while she floats, the rest of the float (the cooldown starts when the float ends). The nominal is
     * the 45 s cooldown after a float; writes only move the ready tick later through {@code setFloatReadyTick}, so a
     * running float is never cut short. The skill has no item, so the admin {@code clearCooldown} (held
     * item only) does not reach it.
     * 远野汉娜浮游冷却（PR #212），以绝对就绪刻保存在 {@code sparkdlc:hanna_player} 组件中（就绪刻只同步给本人）。与
     * HannaFloatService 的职业与回合门控一致：ACTIVE 回合且为真实汉娜。剩余时间计到就绪刻，因此包含 40 秒开局冷却，以及
     * 浮游期间尚未走完的浮游时间（冷却从浮游结束起算）。标准冷却为浮游结束后的 45 秒；写入只经 {@code setFloatReadyTick}
     * 把就绪刻推后，因此绝不打断进行中的浮游。该技能没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore hannaFloat() {
        return SimpleRoleSkillCooldownStore.raisedReadyTick(
                HANNA_FLOAT_ID,
                whileActive((game, player) -> HannaRules.isHanna(game.getRole(player))),
                player -> HannaComponent.KEY.get(player).floatCooldownRemaining(player.getServerWorld().getTime()),
                () -> HannaRules.COOLDOWN_TICKS,
                player -> HannaComponent.KEY.get(player),
                HannaComponent::floatReadyTick,
                HannaComponent::setFloatReadyTick
        );
    }

    /**
     * 橘雪莉's 推演 cooldown (PR #206), kept as counting-down ticks in the owner-synced {@code sparkdlc:sherry}
     * component. An ACTIVE round and the raw role (the {@code SherryDeductionService.mayUse} role and round gates). The
     * remaining time includes the 45 s opening cooldown; the nominal is the 30 s cooldown after a paid deduction. The
     * setter is exact (floored at 0) and syncs the owner. The skill has no item, so the admin
     * {@code clearCooldown} (held item only) does not reach it.
     * 橘雪莉推演冷却（PR #206），以倒计时刻数保存在只同步给本人的 {@code sparkdlc:sherry} 组件中。ACTIVE 回合且为真实职业
     * （与 SherryDeductionService.mayUse 的职业与回合门控一致）。剩余时间包含 45 秒开局冷却；标准冷却为付费推演后的 30 秒。
     * setter 为精确写入（下限为 0）并同步给本人。该技能没有物品，因此管理员 {@code clearCooldown}
     * （只清手持物品）触及不到它。
     */
    static SimpleRoleSkillCooldownStore sherryDeduction() {
        return SimpleRoleSkillCooldownStore.exact(
                SHERRY_DEDUCTION_ID,
                whileActive((game, player) -> SherryRules.isSherry(game.getRole(player))),
                player -> SherryComponent.KEY.get(player).getDeductionCooldownTicks(),
                () -> SherryRules.DEDUCTION_COOLDOWN_TICKS,
                (player, ticks) -> SherryComponent.KEY.get(player).startDeductionCooldown(ticks)
        );
    }

    /**
     * 橘雪莉's own 巨力魔法 cooldown (Role Skill 2, PR #206), in the same component. It only counts down once her
     * window has ended, so a raise during a live window lands when the window closes (the component keeps the larger
     * value). The nominal is the Apprentice's 45 s Mighty Force cooldown. Exact setter, owner sync, no item.
     * 橘雪莉自己的巨力魔法冷却（职业技能 2，PR #206），保存在同一组件中。只有窗口结束后才开始倒数，因此窗口期间被抬高的冷却
     * 在窗口结束时生效（组件保留较大值）。标准冷却为预备魔女巨力的 45 秒。精确写入、同步给本人、没有物品。
     */
    static SimpleRoleSkillCooldownStore sherryMightyForce() {
        return SimpleRoleSkillCooldownStore.exact(
                SHERRY_MIGHTY_FORCE_ID,
                whileActive((game, player) -> SherryRules.isSherry(game.getRole(player))),
                player -> SherryComponent.KEY.get(player).getMightyCooldownTicks(),
                () -> dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceAbility
                        .COOLDOWN_TICKS,
                (player, ticks) -> SherryComponent.KEY.get(player).setMightyCooldownTicks(ticks)
        );
    }

    /**
     * The Seeker car is exempt: {@code SeekerCooldowns} is its frozen sole "max + exact" writer, driven only by the
     * Seeker state machine (and shortened only by the Seeker's own shop), and offers no write path to other features.
     * The Seeker camera is not exempt: its cooldown is a plain per-item gate with no state behind it, and a carried
     * camera was a forced-cooldown slot before it had a cooldown of its own.
     * 搜寻者小车豁免：SeekerCooldowns 是其冻结的唯一“取最大 + 精确”写入方，只由搜寻者状态机驱动（且只由搜寻者自己的商店缩短），
     * 不向其他功能开放写入。搜寻者摄像头不豁免：它的冷却只是按物品的普通门槛、背后没有状态，而且携带的摄像头在拥有自己的冷却之前
     * 就已经是强制冷却槽位。
     * The cross sword is exempt too: it has no cooldown at all, so forced raises must not lock it.
     * 十字剑同样豁免：它完全没有冷却，强制抬高不得将其锁住。
     */
    static boolean isExemptItem(Identifier itemId) {
        // The cross sword never cools down (spec 无cd). / 十字剑永不冷却（规格“无cd”）。
        return SparkDlcItems.SEEKER_CAR_ID.equals(itemId) || SparkDlcItems.CROSS_SWORD_ID.equals(itemId);
    }
}
