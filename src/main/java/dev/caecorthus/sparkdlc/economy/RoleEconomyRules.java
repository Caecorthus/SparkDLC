package dev.caecorthus.sparkdlc.economy;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerRules;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerRules;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumRules;
import dev.caecorthus.sparkdlc.role.civilian.toxicologist.ToxicologistCapsuleRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Economy rules shared by the NoellesRoles enhancements.
 * NoellesRoles 增强共享的金币经济规则。
 *
 * <p>金币不是某一个道具或技能的内部状态，所以集中在 economy 包里；
 * 但它只引用各角色自己的规则类，不再把所有角色常量塞回一个 Noelles 总规则类。</p>
 *
 * <p>Roles with no economy code of their own are named by id ({@code TASK_ECONOMY_ROLE_IDS}).
 * 没有自己经济代码的职业按 id 点名（{@code TASK_ECONOMY_ROLE_IDS}）。</p>
 */
public final class RoleEconomyRules {
    public static final int INITIAL_GOOD_ROLE_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;

    /**
     * Owner 2026-12-16 ("所有没有金币的角色都给予经济系统，哪怕没有商店", then "真·全部" and "狮身豪也给金币"): every
     * role that had no coin income of its own has the good-role money, shop or not. These roles earn the +50 here; a
     * role without Wathe tasks among them never completes one, so it only shows its counter. Unlike the roles named in
     * {@link #shouldInitializeGoodMoney}, none of them is reset when the role is assigned: the wallet is already 0 when
     * a round starts (Wathe's player reset), and a role taken in the middle of a round (the Priest's conversion, the
     * Lone Walker, a Dual-Faced form) keeps the coins of that life. The Ragpicker (coins from
     * traded loot) and Schrödinger's Cat (+25 per task, counter hidden) keep their own rules.
     * 所有者 2026-12-16（“所有没有金币的角色都给予经济系统，哪怕没有商店”，随后“真·全部”“狮身豪也给金币”）：凡是原本没有金币收入的
     * 职业，不论有没有商店，都使用好人职业金币。这些职业在这里获得 +50；其中没有 Wathe 任务的职业永远不会完成任务，因此只显示金币
     * 计数。与 {@link #shouldInitializeGoodMoney} 点名的职业不同，它们在分配身份时都不清零：开局时钱包本来就是 0（Wathe 的玩家
     * 重置），而局中获得的身份（神父的转变、孤行者、双面怜人的形态）保留这条命赚到的金币。拾荒者（金币来自交易
     * 战利品）与薛定谔之猫（每个任务 +25，计数隐藏）沿用各自的规则。
     */
    private static final Set<Identifier> TASK_ECONOMY_ROLE_IDS = Set.of(
            // Law roles. / 执法职业。
            wathe("vigilante"), mod("emma"), mod("savior"), noelles("corrupt_cop"), mod("sphinx_hao"),
            // Civilians with real tasks. / 有真实任务的平民。
            wathe("civilian"), noelles("conductor"), noelles("noisemaker"), noelles("attendant"),
            noelles("demon_hunter"), noelles("spiritualist"), noelles("voodoo"), noelles("awesome_binglus"),
            noelles("survival_master"), noelles("mermaid"), mod("athlete"), mod("recruit"), mod("priest"),
            mod("apprentice_witch"), wathe("discovery_civilian"),
            // Neutrals with fake tasks. / 有假任务的中立。
            noelles("jester"), noelles("shadow_jester"), mod("criminal_reasoner"), mod("dual_faced"),
            mod("rival_blades"), mod("lost_soul"),
            // No Wathe tasks: the counter only. / 没有 Wathe 任务：只有金币计数。
            mod("lone_walker"), mod("shadow_gunner"), mod("shadow_blade"), mod("dual_faced_avenger"),
            mod("lone_dancer"));

    /**
     * The Wraith and its two promotions without a shop. Their own task loop pays the +50 to whoever sees money
     * ({@code WraithProgression}), so they are shown the counter here and never paid here: a second payer would double
     * every task. Wathe records an active Wraith as dead, so its counter follows the Wraith state, not "playing and
     * alive" ({@link RoleEconomyService#isMoneyVisible}).
     * 冤魂及其两个没有商店的晋升身份。它们自己的任务循环会向看得到金币的玩家发放 +50（{@code WraithProgression}），因此这里只让它们
     * 看到金币计数、从不在这里发放：再加一个发放方会让每个任务翻倍。Wathe 把激活的冤魂记为死亡，所以它们的计数跟随冤魂状态，而不是
     * “参与且存活”（{@link RoleEconomyService#isMoneyVisible}）。
     */
    private static final Set<Identifier> WRAITH_ROLE_IDS =
            Set.of(mod("wraith"), mod("guardian_angel"), mod("vendetta"));

    private RoleEconomyRules() {
    }

    /** Sees the coin counter. / 能看到金币计数。 */
    public static boolean isGoodMoneyRole(@Nullable Role role) {
        return shouldInitializeGoodMoney(role) || isTaskEconomyRole(role) || isWraithMoneyRole(role);
    }

    /**
     * The roles whose balance is written to {@link #INITIAL_GOOD_ROLE_MONEY} on every {@code RoleAssigned}.
     * 每次 {@code RoleAssigned} 都把余额写为 {@link #INITIAL_GOOD_ROLE_MONEY} 的职业。
     */
    public static boolean shouldInitializeGoodMoney(@Nullable Role role) {
        return DetectiveRules.isDetective(role)
                || CoronerRules.isCoroner(role)
                || ToxicologistCapsuleRules.isToxicologist(role)
                || ProfessorSerumRules.isProfessor(role)
                || EngineerRules.isEngineer(role)
                || VeteranRules.isVeteran(role)
                || XiaKe.isRole(role)
                || BodyguardRules.isBodyguard(role)
                // Reworked Undercover (2026-10-19): starts at 0, +50 per (fake) task, sees its money.
                // 重做后的卧底（2026-10-19）：开局 0，每个（假）任务 +50，能看到金币。
                || UndercoverRoleRules.isUndercover(role)
                // The Barbarian (owner 2026-12-09, StarRailExpress's 野人): starts at 0, +50 per task, sees its money.
                // 野人（所有者 2026-12-09，残月的野人）：开局 0，每个任务 +50，能看到金币。
                || BarbarianRules.isBarbarian(role)
                // The Tomato Head (owner 2026-12-09, StarRailExpress's 特码头): starts at 0, +50 per task, sees its money.
                // 特码头（所有者 2026-12-09，残月的特码头）：开局 0，每个任务 +50，能看到金币。
                || TomatoHeadRules.isTomatoHead(role)
                // The Decree Mage (owner 2026-12-09, StarRailExpress's 律令法师): starts at 0, +50 per task, sees its
                // money; its decrees are paid from it.
                // 律令法师（所有者 2026-12-09，残月的律令法师）：开局 0，每个任务 +50，能看到金币；律令从中扣费。
                || DecreeMageRules.isDecreeMage(role);
    }

    /** Paid per completed task by {@link RoleEconomyService}. / 由 {@link RoleEconomyService} 按任务发放。 */
    public static boolean earnsTaskMoney(@Nullable Role role) {
        return shouldInitializeGoodMoney(role) || isTaskEconomyRole(role);
    }

    /** See {@link #WRAITH_ROLE_IDS}. / 见 {@link #WRAITH_ROLE_IDS}。 */
    public static boolean isWraithMoneyRole(@Nullable Role role) {
        return role != null && WRAITH_ROLE_IDS.contains(role.identifier());
    }

    private static boolean isTaskEconomyRole(@Nullable Role role) {
        return role != null && TASK_ECONOMY_ROLE_IDS.contains(role.identifier());
    }

    private static Identifier wathe(String path) {
        return Identifier.of("wathe", path);
    }

    private static Identifier noelles(String path) {
        return Identifier.of(NoellesRoleIds.NAMESPACE, path);
    }

    private static Identifier mod(String path) {
        return SparkDLC.id(path);
    }
}
