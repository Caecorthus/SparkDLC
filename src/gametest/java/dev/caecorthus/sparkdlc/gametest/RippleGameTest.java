package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.check;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.cooldownTicks;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.count;

/**
 * The Ripple (波纹之力, owner 2026-12-09) used by a player who is NOT Jotaro (iron rule: an item works for whoever
 * holds it): everyone else within 5 blocks, a teammate included, is pulled towards the user, slowed for 5 s and gains
 * 30 points of sanity, capped at full; the item is used up and cools down 60 s; players further away and the user
 * himself are untouched.
 * 波纹之力（所有者 2026-12-09）由“不是”承太郎的玩家使用（铁令：物品谁拿着谁就能用）：5 格内的其他所有人（包括队友）被拉向使用者、
 * 缓慢 5 秒并提高 30% 理智（封顶为满）；物品被消耗并冷却 60 秒；更远的玩家与使用者自己不受影响。
 */
public final class RippleGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherRolePullsSlowsAndCalmsEveryoneNear(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "rp", false)) {
            ServerPlayerEntity user = stage.join("user", WatheRoles.CIVILIAN, 1.5, 1.5, 0.0F, null);
            // East of the user, standing; south of him, in the air; a teammate counts like anyone.
            // 一个在使用者东侧、站在地上；一个在南侧、在空中；队友与其他人一样。
            ServerPlayerEntity east = stage.join("east", WatheRoles.CIVILIAN, 4.5, 1.5, 0.0F, null);
            ServerPlayerEntity south = stage.join("south", SparkDlcRoles.maidSakuya(), 1.5, 4.5, 0.0F, null);
            ServerPlayerEntity far = stage.join("far", WatheRoles.CIVILIAN, 6.5, 6.5, 0.0F, null);
            east.setOnGround(true);
            south.setOnGround(false);
            south.setVelocity(0.0, -0.4, 0.0);
            PlayerMoodComponent.KEY.get(east).setMood(0.5F);
            PlayerMoodComponent.KEY.get(south).setMood(0.9F);
            PlayerMoodComponent.KEY.get(far).setMood(0.5F);
            PlayerMoodComponent.KEY.get(user).setMood(0.5F);
            float healthBefore = east.getHealth();

            user.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.ripple()));
            user.getMainHandStack().getItem().use(stage.world, user, Hand.MAIN_HAND);

            Vec3d pulledEast = east.getVelocity();
            check(Math.abs(pulledEast.x + 1.15) < 1.0E-6 && Math.abs(pulledEast.z) < 1.0E-6
                    && Math.abs(pulledEast.y - 0.28) < 1.0E-6, "pulled west towards the user, with a hop: "
                    + pulledEast);
            Vec3d pulledSouth = south.getVelocity();
            check(Math.abs(pulledSouth.z + 1.15) < 1.0E-6 && Math.abs(pulledSouth.x) < 1.0E-6
                    && Math.abs(pulledSouth.y + 0.4) < 1.0E-6, "in the air the vertical speed is kept: "
                    + pulledSouth);
            for (ServerPlayerEntity pulled : new ServerPlayerEntity[]{east, south}) {
                StatusEffectInstance slow = pulled.getStatusEffect(StatusEffects.SLOWNESS);
                check(slow != null && slow.getAmplifier() == 0 && slow.getDuration() == 100,
                        "Slowness I for 5 s: " + slow);
            }
            check(Math.abs(PlayerMoodComponent.KEY.get(east).getMood() - 0.8F) < 1.0E-5, "sanity up by 30 points: "
                    + PlayerMoodComponent.KEY.get(east).getMood());
            check(PlayerMoodComponent.KEY.get(south).getMood() == 1.0F, "capped at full");
            check(east.getHealth() == healthBefore, "nobody is hurt");

            check(far.getVelocity().lengthSquared() == 0.0 && far.getStatusEffect(StatusEffects.SLOWNESS) == null
                            && Math.abs(PlayerMoodComponent.KEY.get(far).getMood() - 0.5F) < 1.0E-5,
                    "a player more than 5 blocks away is untouched");
            check(user.getStatusEffect(StatusEffects.SLOWNESS) == null
                            && Math.abs(PlayerMoodComponent.KEY.get(user).getMood() - 0.5F) < 1.0E-5
                            && user.getVelocity().horizontalLengthSquared() == 0.0,
                    "the user is untouched");
            check(count(user, SparkDlcItems.ripple()) == 0, "the Ripple is used up");
            check(cooldownTicks(user, SparkDlcItems.ripple()) == 60 * 20, "60 s on the item: "
                    + cooldownTicks(user, SparkDlcItems.ripple()));

            // A second one does nothing while the item cools down. / 物品冷却中第二个不起作用。
            east.setVelocity(Vec3d.ZERO);
            user.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.ripple()));
            user.getMainHandStack().getItem().use(stage.world, user, Hand.MAIN_HAND);
            check(count(user, SparkDlcItems.ripple()) == 1 && east.getVelocity().lengthSquared() == 0.0,
                    "nothing happens while it cools down");
        }
        context.complete();
    }
}
