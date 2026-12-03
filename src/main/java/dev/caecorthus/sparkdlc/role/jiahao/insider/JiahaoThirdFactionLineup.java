package dev.caecorthus.sparkdlc.role.jiahao.insider;

import dev.caecorthus.sparkdlc.faction.api.ThirdFactionDrawContext;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/**
 * Thin adapter for Team Jiahao's third-faction lineup (registered in {@code SparkDlcRoleRegistry} as a method
 * reference): reads the draw context and maps {@link JiahaoThirdFactionLineupRules} seats to roles. The Corrupt Cop is
 * found by its exact id among Wathe's registered roles; a list without it would just make Team Jiahao undrawable, which
 * cannot happen now that NoellesRoles is a required dependency. It never writes a role or any state; the third-faction
 * draw deals the returned roles. Each of the three partner candidates follows the server's role-enabled setting. Its
 * only RNG read is the second seat's pick among the enabled Insider, Sphinx Hao and Sniper (uniform; the Sniper since
 * PR #24, before that a 50/50 coin between the other two), one {@code nextInt(n)} of the draw world's random source
 * made only when a partner seat is actually dealt with at least two of them enabled, so the draw's own RNG sequence is
 * otherwise unchanged. A forced (pre-round) Sniper, which the draw counts toward the faction cap, fills the partner
 * seat like a forced Insider or Sphinx Hao.
 * 嘉豪阵营“第三阵营”阵容的薄适配层（在 {@code SparkDlcRoleRegistry} 中以方法引用注册）：读取抽取上下文，把
 * {@link JiahaoThirdFactionLineupRules} 的席位映射为职业。黑警按精确 id 在 Wathe 已注册职业中查找；列表中没有它时嘉豪阵
 * 营只是不可抽取，而 NoellesRoles 现为必需依赖，这种情况不会出现。从不写入职业或任何状态；由第三阵营抽取发放返回的职
 * 业。三个同伴候选都遵循服务器的职业启用设置。唯一的随机数读取是第二个席位在已启用的内应、狮身豪与狙击手之间的等概率选取
 * （狙击手自 PR #24 起加入，此前是另外两者之间的 50/50 硬币），即抽取世界随机源的一次 {@code nextInt(n)}，且只在确实发放
 * 同伴席位并至少启用其中两个时进行，因此抽取自身的随机序列在其他情况下不变。开局前强制指定的狙击手（抽取将其计入阵营上限）
 * 与强制的内应或狮身豪一样占用同伴席位。
 */
public final class JiahaoThirdFactionLineup {
    private JiahaoThirdFactionLineup() {
    }

    public static List<Role> rolesToDeal(ThirdFactionDrawContext context) {
        return rolesFor(
                context.presentMembers(),
                context.remainingSlots(),
                context.gameComponent()::isRoleEnabled,
                registeredCorruptCop(WatheRoles.ROLES),
                SparkDlcRoles.insider(),
                SparkDlcRoles.sphinxHao(),
                SparkDlcRoles.sniper(),
                context.world().getRandom()::nextInt
        );
    }

    static List<Role> rolesFor(
            List<Role> presentMembers,
            int remainingSlots,
            Predicate<Role> enabled,
            @Nullable Role corruptCop,
            Role insider,
            Role sphinxHao,
            Role sniper,
            IntUnaryOperator randomIndex
    ) {
        int corruptCops = 0;
        int partners = 0;
        for (Role member : presentMembers) {
            if (InsiderParticipation.isCorruptCopRole(member)) {
                corruptCops++;
            } else if (InsiderParticipation.isPartnerRole(member) || InsiderParticipation.isSniperRole(member)) {
                // A forced Sniper fills the partner seat like a forced Insider or Sphinx Hao, so the team stays the
                // Corrupt Cop plus one of the three and no second partner is dealt beside it.
                // 强制指定的狙击手与强制的内应或狮身豪一样占用同伴席位，因此队伍仍为黑警加三者之一，其旁不再发放第二名同伴。
                partners++;
            }
        }
        List<Role> roles = new ArrayList<>();
        for (JiahaoThirdFactionLineupRules.Seat seat : JiahaoThirdFactionLineupRules.seats(
                corruptCops,
                partners,
                corruptCop != null && enabled.test(corruptCop),
                enabled.test(insider),
                enabled.test(sphinxHao),
                enabled.test(sniper),
                randomIndex,
                remainingSlots
        )) {
            roles.add(switch (seat) {
                case CORRUPT_COP -> corruptCop;
                case INSIDER -> insider;
                case SPHINX_HAO -> sphinxHao;
                case SNIPER -> sniper;
            });
        }
        return List.copyOf(roles);
    }

    /** NoellesRoles' Corrupt Cop by exact id; null only if it is not registered. / 按精确 id 查找黑警；仅在未注册时为 null。 */
    static @Nullable Role registeredCorruptCop(List<Role> registeredRoles) {
        for (Role role : registeredRoles) {
            if (InsiderParticipation.isCorruptCopRole(role)) {
                return role;
            }
        }
        return null;
    }
}
