package dev.caecorthus.sparkdlc.trait.assignment;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The killer role of a Conscience compensation civilian never is Dio (owner 2026-12-09: Dio is only dealt together with
 * a Jotaro, and the compensation pick runs after that pairing): with Dio the only special killer switched on the pick
 * is the plain killer, and with the Ninja beside him it is always the Ninja. The role switches are put back afterwards.
 * 善良补偿平民得到的杀手职业永远不是迪奥（所有者 2026-12-09：迪奥只会与承太郎一同发放，而补偿的选取在配对之后执行）：只开启迪奥
 * 这一个特殊杀手时选中的是普通杀手，同时开启忍者时选中的总是忍者。结束后恢复职业开关。
 */
public final class ConscienceCompensationKillerGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCompensationKillerIsNeverDio(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Set<Identifier> disabledBefore = new HashSet<>(game.getDisabledRoles());
        try {
            Role dio = SparkDlcRoles.dio();
            Role ninja = SparkDlcRoles.ninja();
            game.setRoleEnabled(SparkDlcRoles.jotaro(), true);
            RoleSelectionContext round = new RoleSelectionContext(world, game, List.of(), 24, 4, 1, 1);

            only(game, dio);
            check(dio.shouldAppear(round) && game.getAllWithRole(dio).isEmpty(),
                    "Dio is enabled, can appear and is held by nobody");
            Random random = new Random(20261209L);
            for (int pick = 0; pick < 50; pick++) {
                Role role = TraitAssignmentService.chooseConscienceCompensationKillerRole(game, round, random);
                check(role == WatheRoles.KILLER, "with only Dio switched on the pick is the plain killer: "
                        + (role == null ? "nothing" : role.identifier()));
            }

            only(game, dio, ninja);
            for (int pick = 0; pick < 50; pick++) {
                Role role = TraitAssignmentService.chooseConscienceCompensationKillerRole(game, round, random);
                check(role == ninja, "with Dio and the Ninja switched on the pick is the Ninja: "
                        + (role == null ? "nothing" : role.identifier()));
            }
        } finally {
            for (Role role : WatheRoles.ROLES) {
                boolean enabledBefore = !disabledBefore.contains(role.identifier());
                if (game.isRoleEnabled(role) != enabledBefore) {
                    game.setRoleEnabled(role, enabledBefore);
                }
            }
        }
        test.complete();
    }

    /** Switches every special killer-team role off except these. / 关闭除这些以外的所有特殊杀手方职业。 */
    private static void only(GameWorldComponent game, Role... kept) {
        Set<Role> keep = Set.of(kept);
        for (Role role : WatheRoles.ROLES) {
            if (role.canUseKiller() && role != WatheRoles.KILLER && !WatheRoles.VANILLA_ROLES.contains(role)) {
                game.setRoleEnabled(role, keep.contains(role));
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
