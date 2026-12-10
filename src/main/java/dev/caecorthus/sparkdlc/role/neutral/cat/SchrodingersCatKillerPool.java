package dev.caecorthus.sparkdlc.role.neutral.cat;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.DioJotaroPairingService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * The killer role of a cat killed by the killer faction (owner 2026-12-09: "被转换后优先成为凶手阵营的特殊职业，没有再变成
 * 白板"): a random special killer first, the plain {@code wathe:killer} only when none is left. The pool is the one
 * Wathe's {@code assignKillers} draws from at the round start, read live: killer faction, neither a vanilla nor a
 * special-list role, enabled, its appearance condition met (so the never-dealt Cat Killer, Remilia's Servant and
 * Saboteur and a role below its player minimum stay out) and held by nobody this round, dead holders included, like the
 * police pool. Three kinds are left out because a mid-round {@code RoleAssigned} cannot complete them: the Hunter, who
 * is only ever dealt together with an Orthopedist ({@code HunterOrthopedistPairingService}), Dio, who is only ever
 * dealt together with a Jotaro ({@code DioJotaroPairingService}; a cat must never become a Dio without one), and every
 * role with a role-required trait (the Commander's Master Saboteur, Natsume Anan's Close Quarters), which only the
 * round's trait planning hands out.
 * 被杀手阵营杀死的猫所得的杀手职业（所有者 2026-12-09：“被转换后优先成为凶手阵营的特殊职业，没有再变成白板”）：优先随机
 * 特殊杀手，一个都不剩时才给普通 {@code wathe:killer}。职业池即开局时 Wathe {@code assignKillers} 抽取的那一个，实时读取：
 * 杀手阵营、既非原版也不在特殊列表中、已启用、满足出现条件（因此从不发放的猫娘杀手、大小姐的仆从与破坏者，以及人数不足的
 * 职业都不在其中），且本局无人担任（含已死亡的持有者），与警位池一致。有三类被排除，因为对局中途的 {@code RoleAssigned} 无法补全
 * 它们：只会与骨科大夫一同发放的猎人（{@code HunterOrthopedistPairingService}），只会与承太郎一同发放的迪奥
 * （{@code DioJotaroPairingService}；猫绝不能变成没有承太郎的迪奥），以及带有职业必带词条的职业（指挥官的破坏
 * 大师、夏目安安的狭路相逢），这些词条只在开局的词条规划中发放。
 */
final class SchrodingersCatKillerPool {
    private SchrodingersCatKillerPool() {
    }

    static Role choose(RoleSelectionContext context) {
        GameWorldComponent game = context.gameComponent();
        List<Role> specials = new ArrayList<>();
        for (Role role : WatheRoles.ROLES) {
            if (isSpecialKiller(role) && completesMidRound(role) && available(game.isRoleEnabled(role),
                    role.shouldAppear(context), !game.getAllWithRole(role).isEmpty())) {
                specials.add(role);
            }
        }
        return pick(specials, context.world().getRandom().nextInt(Math.max(1, specials.size())));
    }

    /**
     * A killer-faction role outside Wathe's vanilla and special lists: what the round start deals as a special killer.
     * The Witch and Team Jiahao factions have their own base faction, so they never match.
     * 不在 Wathe 原版与特殊列表中的杀手阵营职业：即开局作为特殊杀手发放的职业。魔女阵营与嘉豪阵营有各自的基础阵营，
     * 因此不会匹配。
     */
    static boolean isSpecialKiller(Role role) {
        return role != null
                && role.canUseKiller()
                && !WatheRoles.VANILLA_ROLES.contains(role)
                && !WatheRoles.SPECIAL_ROLES.contains(role)
                && FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(role));
    }

    /**
     * Whether a mid-round assignment leaves the role whole: no partner dealt with it and no role-required trait.
     * 对局中途获得该职业后是否完整：没有随它一同发放的搭档，也没有职业必带词条。
     */
    static boolean completesMidRound(Role role) {
        return role != SparkDlcRoles.hunter()
                && !DioJotaroPairingService.bringsPartnerAtDeal(role)
                && !SparkTraitsApi.hasRoleRequiredTrait(role);
    }

    /** The round start's own gates, read now. / 开局抽取自身的门槛，此刻读取。 */
    static boolean available(boolean enabled, boolean shouldAppear, boolean heldThisRound) {
        return enabled && shouldAppear && !heldThisRound;
    }

    /** Special killers first; the plain killer only when there is none. / 特殊杀手优先；一个都没有时才给普通杀手。 */
    static Role pick(List<Role> specials, int roll) {
        return specials.isEmpty() ? WatheRoles.KILLER : specials.get(Math.floorMod(roll, specials.size()));
    }
}
