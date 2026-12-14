package dev.caecorthus.sparkdlc.trait.assignment;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The killer role of a Conscience compensation civilian.
 * <ul>
 * <li>It never is Dio (owner 2026-12-09: Dio is only dealt together with a Jotaro, and the compensation pick runs after
 * that pairing): with Dio the only special killer switched on the pick is the plain killer, and with the Ninja beside
 * him it is always the Ninja.</li>
 * <li>It may repeat the role of the Conscience killer (owner 2026-12-14: "善良可以变成任何支持善良的杀手而不受本局已出现杀手的
 * 限制"): a special killer role held only by Conscience holders is still free, one a real killer holds is not; and the
 * round's trait plan really turns a civilian into a second Ninja beside a Conscience Ninja.</li>
 * </ul>
 * The role switches and the world's roles are put back afterwards.
 * 善良补偿平民得到的杀手职业。它永远不是迪奥（所有者 2026-12-09：迪奥只会与承太郎一同发放，而补偿的选取在配对之后执行）：只开启迪奥
 * 这一个特殊杀手时选中的是普通杀手，同时开启忍者时选中的总是忍者。它可以与善良杀手的职业相同（所有者 2026-12-14）：只被善良持有者
 * 担任的特殊杀手职业仍算空缺，被真杀手担任的则不算；本局的词条方案确实会在善良忍者之外把一名平民变成第二个忍者。结束后恢复职业开关
 * 与世界中的身份。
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
                Role role = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(), random);
                check(role == WatheRoles.KILLER, "with only Dio switched on the pick is the plain killer: "
                        + (role == null ? "nothing" : role.identifier()));
            }

            only(game, dio, ninja);
            for (int pick = 0; pick < 50; pick++) {
                Role role = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(), random);
                check(role == ninja, "with Dio and the Ninja switched on the pick is the Ninja: "
                        + (role == null ? "nothing" : role.identifier()));
            }
        } finally {
            restoreSwitches(game, disabledBefore);
        }
        test.complete();
    }

    /**
     * The pick itself: the Ninja held by one player. Blocked when that player is no Conscience holder (also when no
     * holder is known at all), free when the player is one, and blocked again once a second, real Ninja exists.
     * 选取本身：忍者由一名玩家担任。该玩家不是善良持有者时被占用（完全不知道任何持有者时同样如此），是善良持有者时空缺；一旦再有
     * 第二个真忍者，又被占用。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRoleHeldOnlyByAConscienceKillerIsStillFree(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Set<Identifier> disabledBefore = new HashSet<>(game.getDisabledRoles());
        UUID holder = uuid("conscience-ninja");
        UUID realNinja = uuid("real-ninja");
        try {
            Role ninja = SparkDlcRoles.ninja();
            RoleSelectionContext round = new RoleSelectionContext(world, game, List.of(), 24, 4, 1, 1);
            only(game, ninja);
            check(game.getAllWithRole(ninja).isEmpty(), "nobody holds the Ninja when the test starts");
            game.addRole(holder, ninja);
            Random random = new Random(20261214L);
            for (int pick = 0; pick < 50; pick++) {
                Role unknown = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(), random);
                Role other = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(realNinja), random);
                check(unknown == WatheRoles.KILLER && other == WatheRoles.KILLER,
                        "a Ninja who has no Conscience blocks the role: " + name(unknown) + ", " + name(other));
                Role free = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(holder), random);
                check(free == ninja, "a Ninja held only by the Conscience killer can be dealt again: " + name(free));
            }
            game.addRole(realNinja, ninja);
            for (int pick = 0; pick < 50; pick++) {
                Role taken = TraitAssignmentService.chooseConscienceCompensationKillerRole(
                        game, round, Set.of(holder), random);
                check(taken == WatheRoles.KILLER,
                        "a real Ninja beside the Conscience one blocks the role: " + name(taken));
            }
            check(TraitAssignmentService.isHeldOutside(List.of(holder, realNinja), Set.of(holder))
                            && !TraitAssignmentService.isHeldOutside(List.of(holder), Set.of(holder, realNinja))
                            && !TraitAssignmentService.isHeldOutside(List.of(), Set.of()),
                    "held outside the Conscience holders: only by somebody who is none of them");
        } finally {
            game.getRoles().remove(holder);
            game.getRoles().remove(realNinja);
            restoreSwitches(game, disabledBefore);
        }
        test.complete();
    }

    /**
     * The whole plan of a round start (two killers, three civilians, the Ninja the only special killer switched on): the
     * Ninja is locked to Conscience, so one civilian is made a killer to make up for them, and that killer is a Ninja
     * too. Before 2026-12-14 it was the plain killer, the Ninja being "taken".
     * 开局的完整方案（两名杀手、三名平民，只开启忍者这一个特殊杀手）：忍者被锁定为善良，于是一名平民被补为杀手，而这名杀手也是忍者。
     * 2026-12-14 之前它是普通杀手，因为忍者“已被占用”。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoundPlanDealsTheConscienceKillersRoleAgain(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        Set<Identifier> disabledBefore = new HashSet<>(game.getDisabledRoles());
        NbtCompound savedGame = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        boolean conscienceEnabledBefore = traits.isTraitEnabled(ConscienceTrait.ID);
        List<ServerPlayerEntity> cast = new ArrayList<>();
        try {
            Role ninja = SparkDlcRoles.ninja();
            check(game.getRoles().isEmpty(), "no roles are dealt when the test starts: " + game.getRoles());
            traits.setTraitEnabled(ConscienceTrait.ID, true);
            only(game, ninja);
            ServerPlayerEntity conscienceNinja = join(world, game, cast, "plan-ninja", ninja);
            ServerPlayerEntity killer = join(world, game, cast, "plan-killer", WatheRoles.KILLER);
            List<ServerPlayerEntity> civilians = List.of(
                    join(world, game, cast, "plan-civ-1", WatheRoles.CIVILIAN),
                    join(world, game, cast, "plan-civ-2", WatheRoles.CIVILIAN),
                    join(world, game, cast, "plan-civ-3", WatheRoles.CIVILIAN));
            check(TraitPlayerComponent.KEY.get(conscienceNinja).addPendingTrait(ConscienceTrait.ID),
                    "the Ninja is locked to Conscience");

            TraitAssignmentService.RoundPlan plan = TraitAssignmentService.planBeforeRoleAssigned(
                    world, game, List.copyOf(cast), 2, Set.of());

            List<UUID> conscienceHolders = plan.plans().stream()
                    .filter(playerPlan -> playerPlan.traits().contains(ConscienceTrait.ID))
                    .map(playerPlan -> playerPlan.player().getUuid())
                    .toList();
            check(conscienceHolders.contains(conscienceNinja.getUuid()),
                    "the plan keeps Conscience on the Ninja: " + conscienceHolders);
            check(game.getRole(conscienceNinja) == ninja && game.getRole(killer) == WatheRoles.KILLER,
                    "the two dealt killers keep their roles");
            long newNinjas = civilians.stream().filter(civilian -> game.getRole(civilian) == ninja).count();
            long stillCivilians = civilians.stream()
                    .filter(civilian -> game.getRole(civilian) == WatheRoles.CIVILIAN).count();
            check(newNinjas == 1 && stillCivilians == civilians.size() - conscienceHolders.size(),
                    "one civilian was made a Ninja beside the Conscience Ninja: " + newNinjas + " new Ninjas, "
                            + stillCivilians + " civilians left, Conscience on " + conscienceHolders.size());
            for (ServerPlayerEntity civilian : civilians) {
                if (game.getRole(civilian) == ninja) {
                    check(!conscienceHolders.contains(civilian.getUuid()), "the new Ninja has no Conscience");
                }
            }
        } finally {
            for (ServerPlayerEntity player : cast) {
                TraitPlayerComponent.KEY.get(player).clearPendingTraits();
            }
            traits.clearRoundState();
            traits.setTraitEnabled(ConscienceTrait.ID, conscienceEnabledBefore);
            game.readFromNbt(savedGame, world.getRegistryManager());
            restoreSwitches(game, disabledBefore);
        }
        test.complete();
    }

    private static ServerPlayerEntity join(
            ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> cast, String name, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(uuid(name), name));
        game.addRole(player, role);
        cast.add(player);
        return player;
    }

    private static UUID uuid(String name) {
        return UUID.nameUUIDFromBytes(("sparkdlc-gametest-conscience-compensation-" + name)
                .getBytes(StandardCharsets.UTF_8));
    }

    private static String name(Role role) {
        return role == null ? "nothing" : role.identifier().toString();
    }

    private static void restoreSwitches(GameWorldComponent game, Set<Identifier> disabledBefore) {
        for (Role role : WatheRoles.ROLES) {
            boolean enabledBefore = !disabledBefore.contains(role.identifier());
            if (game.isRoleEnabled(role) != enabledBefore) {
                game.setRoleEnabled(role, enabledBefore);
            }
        }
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
