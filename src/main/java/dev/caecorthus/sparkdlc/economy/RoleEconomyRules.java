package dev.caecorthus.sparkdlc.economy;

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
import org.jetbrains.annotations.Nullable;

/**
 * Economy rules shared by the NoellesRoles enhancements.
 * NoellesRoles 增强共享的金币经济规则。
 *
 * <p>金币不是某一个道具或技能的内部状态，所以集中在 economy 包里；
 * 但它只引用各角色自己的规则类，不再把所有角色常量塞回一个 Noelles 总规则类。</p>
 */
public final class RoleEconomyRules {
    public static final int INITIAL_GOOD_ROLE_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;

    private RoleEconomyRules() {
    }

    public static boolean isGoodMoneyRole(@Nullable Role role) {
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

    public static boolean shouldInitializeGoodMoney(@Nullable Role role) {
        return isGoodMoneyRole(role);
    }

    public static boolean earnsTaskMoney(@Nullable Role role) {
        return isGoodMoneyRole(role);
    }
}
