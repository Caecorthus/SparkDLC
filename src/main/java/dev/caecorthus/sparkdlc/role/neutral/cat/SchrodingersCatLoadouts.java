package dev.caecorthus.sparkdlc.role.neutral.cat;

import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeRuntime;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightFeatureService;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerLifecycleService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenFeatureService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderEquipmentService;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderParticipation;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The kits a transformed cat would otherwise miss: these roles hand theirs out only at the round start
 * ({@code ON_FINISH_INITIALIZE} or while STARTING), never on a mid-round {@code RoleAssigned}. Each role's own
 * late entry reuses its round-start per-player code. The Savior's own {@code RoleAssigned} listener already grants
 * mid-round; its entry here is the backstop for an earlier listener that threw, kept idempotent by the Savior's
 * per-round grant record. Every other role (Vigilante, Emma, USEC, Bewitched and every killer the
 * {@link SchrodingersCatKillerPool} can give) is fully equipped by {@code RoleAssigned} or its own tick.
 * 转化后的猫原本会缺少的装备：这些职业只在开局（{@code ON_FINISH_INITIALIZE} 或 STARTING 期间）发放装备，从不在对局中途的
 * {@code RoleAssigned} 中发放。每个职业自己的中途入口复用其开局的个人发放代码。救世主自己的 {@code RoleAssigned} 监听器已在
 * 中途发放；此处的条目是前序监听器抛出异常时的兜底，由救世主每回合发放记录保证幂等。其余职业（义警、艾玛、USEC、魔化使，
 * 以及 {@link SchrodingersCatKillerPool} 能给出的每个杀手职业）由 {@code RoleAssigned} 或其自身的每刻逻辑完整发放。
 */
final class SchrodingersCatLoadouts {
    private SchrodingersCatLoadouts() {
    }

    static void grantLateLoadout(ServerPlayerEntity cat, Role role) {
        if (KnightRules.isKnight(role)) {
            KnightFeatureService.grantLateLoadout(cat);
        } else if (ControlExpertRules.isControlExpert(role)) {
            ControlExpertFeatureService.grantLateLoadout(cat);
        } else if (JudgeRules.isJudge(role)) {
            JudgeRuntime.grantLateLoadout(cat);
        } else if (SeekerRules.isSeeker(role)) {
            SeekerLifecycleService.grantLateLoadout(cat);
        } else if (BlackRavenRules.isBlackRaven(role)) {
            BlackRavenFeatureService.beginLateRound(cat);
        } else if (InsiderParticipation.isInsiderRole(role)) {
            InsiderEquipmentService.grantLateMasterKey(cat);
        } else if (SaviorRules.isSavior(role)) {
            SaviorLoadoutService.grantLateLoadout(cat);
        }
    }
}
