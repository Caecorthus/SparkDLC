package dev.caecorthus.sparkdlc.trait.assignment;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.civilian.godsmission.GodsMissionTrait;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The round-start roll of 神的使命: once per round, 30 %, only with twelve starting players, only onto a Time Keeper,
 * only while the Priest is switched on, and without a random draw when it cannot land.
 * “神的使命”的开局抽取：每局一次、30%、仅在开局十二人及以上、只落在计时员身上、仅在神父开启时，并且无法落地时不消耗随机数。
 */
public final class GodsMissionRollGameTest implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRollIsThirtyPercentOntoATimeKeeper(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        NbtCompound previous = new NbtCompound();
        game.writeToNbt(previous, world.getRegistryManager());
        try {
            game.setRoleEnabled(SparkDlcRoles.priest(), true);
            FakePlayer keeper = player(world, game, "Keeper", WatheRoles.getRole(NoellesRoleIds.TIMEKEEPER));
            FakePlayer civilian = player(world, game, "Civ", WatheRoles.CIVILIAN);
            FakePlayer killer = player(world, game, "Killer", WatheRoles.KILLER);

            for (Identifier conflict : List.of(LastStandTrait.ID, TraitIds.IMPOSTOR)) {
                Fixed blocked = new Fixed(0.0F);
                TraitAssignmentService.PlayerPlan plan = new TraitAssignmentService.PlayerPlan(
                        keeper, List.of(), List.of(conflict));
                TraitAssignmentService.rollGodsMission(world, game, traits, List.of(plan), blocked, 12);
                test.assertEquals(plan.traits(), List.of(conflict), "keep the original trait: " + conflict);
                test.assertEquals(blocked.draws, 0, "no eligible Time Keeper: no draw");
            }

            Fixed below = new Fixed(0.2999F);
            List<TraitAssignmentService.PlayerPlan> plans = plans(civilian, keeper, killer);
            plans.get(1).replaceRandomTraits(List.of(TraitIds.STANDS_FIRM));
            TraitAssignmentService.rollGodsMission(world, game, traits, plans, below, 12);
            test.assertEquals(plans.get(1).traits(), List.of(TraitIds.STANDS_FIRM, TraitIds.GODS_MISSION),
                    "below 30 %: the Time Keeper gains God's Mission alongside a compatible trait");
            test.assertFalse(plans.get(0).traits().contains(TraitIds.GODS_MISSION)
                    || plans.get(2).traits().contains(TraitIds.GODS_MISSION), "nobody else");
            test.assertEquals(below.draws, 2, "one chance draw and one holder draw");

            Fixed again = new Fixed(0.0F);
            TraitAssignmentService.rollGodsMission(world, game, traits, plans, again, 12);
            test.assertEquals(again.draws, 0, "a plan that already has it: no second roll");

            Fixed at = new Fixed(GodsMissionTrait.ROLL_CHANCE);
            plans = plans(civilian, keeper, killer);
            TraitAssignmentService.rollGodsMission(world, game, traits, plans, at, 12);
            test.assertFalse(plans.get(1).traits().contains(TraitIds.GODS_MISSION), "at 30 %: no trait");
            test.assertEquals(at.draws, 1, "only the chance draw");

            Fixed small = new Fixed(0.0F);
            TraitAssignmentService.rollGodsMission(world, game, traits, plans, small, 11);
            test.assertFalse(plans.get(1).traits().contains(TraitIds.GODS_MISSION), "eleven players: never");
            test.assertEquals(small.draws, 0, "and no draw");

            Fixed nobody = new Fixed(0.0F);
            List<TraitAssignmentService.PlayerPlan> withoutKeeper = plans(civilian, killer);
            TraitAssignmentService.rollGodsMission(world, game, traits, withoutKeeper, nobody, 12);
            test.assertFalse(withoutKeeper.get(0).traits().contains(TraitIds.GODS_MISSION)
                    || withoutKeeper.get(1).traits().contains(TraitIds.GODS_MISSION), "no Time Keeper: nobody");
            test.assertEquals(nobody.draws, 0, "and no draw");

            game.setRoleEnabled(SparkDlcRoles.priest(), false);
            Fixed off = new Fixed(0.0F);
            TraitAssignmentService.rollGodsMission(world, game, traits, plans, off, 12);
            test.assertFalse(plans.get(1).traits().contains(TraitIds.GODS_MISSION), "the Priest switched off: never");
            test.assertEquals(off.draws, 0, "and no draw");
        } finally {
            game.readFromNbt(previous, world.getRegistryManager());
        }
        test.complete();
    }

    private static List<TraitAssignmentService.PlayerPlan> plans(FakePlayer... players) {
        List<TraitAssignmentService.PlayerPlan> plans = new ArrayList<>();
        for (FakePlayer player : players) {
            plans.add(new TraitAssignmentService.PlayerPlan(player, List.of(), List.of()));
        }
        return plans;
    }

    private static FakePlayer player(ServerWorld world, GameWorldComponent game, String name, Role role) {
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
        game.addRole(player, role);
        return player;
    }

    /** Always the same float; the first index for an int. / 浮点数恒为同一值；整数取第一个下标。 */
    private static final class Fixed implements RandomGenerator {
        private final float value;
        int draws;

        Fixed(float value) {
            this.value = value;
        }

        @Override
        public float nextFloat() {
            draws++;
            return value;
        }

        @Override
        public int nextInt(int bound) {
            draws++;
            return 0;
        }

        @Override
        public long nextLong() {
            throw new UnsupportedOperationException("the roll draws one float and one bounded int");
        }
    }
}
