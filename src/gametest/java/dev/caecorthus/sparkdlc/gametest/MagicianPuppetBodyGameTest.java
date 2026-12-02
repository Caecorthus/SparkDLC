package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

/**
 * Forum T-0051: a Magician puppet has the body of a real player in every pose (box and eye height), not the entity
 * type's fixed 0.6 x 1.8, and the Childish scale still shrinks it on top.
 * 论坛 T-0051：魔术师皮套在每个姿态下都具有真实玩家的身体（碰撞箱与视线高度），而非实体类型固定的 0.6 x 1.8；幼稚体型缩放
 * 仍叠加其上。
 */
public final class MagicianPuppetBodyGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0E-5F;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPuppetHasAPlayerBodyInEveryPose(TestContext context) {
        FakePlayer player = FakePlayer.get(context.getWorld());
        MagicianPlaybackEntity puppet = new MagicianPlaybackEntity(SparkDlcEntities.magicianPlayback(), context.getWorld());
        for (EntityPose pose : EntityPose.values()) {
            requireSame(pose.name(), player.getDimensions(pose), puppet.getDimensions(pose));
        }
        puppet.setPose(EntityPose.CROUCHING);
        Box crouching = puppet.getBoundingBox();
        if (Math.abs(crouching.getLengthY() - 1.5) > EPSILON || Math.abs(puppet.getStandingEyeHeight() - 1.27F) > EPSILON) {
            throw new GameTestException("a crouching puppet keeps " + crouching.getLengthY() + " / eye "
                    + puppet.getStandingEyeHeight() + " instead of a crouching player's 1.5 / 1.27");
        }
        puppet.getAttributeInstance(EntityAttributes.GENERIC_SCALE).addTemporaryModifier(new EntityAttributeModifier(
                Identifier.of("sparkdlc", "childish_scale"), -0.25, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        puppet.calculateDimensions();
        if (Math.abs(puppet.getBoundingBox().getLengthY() - 1.5 * 0.75) > EPSILON) {
            throw new GameTestException("the Childish scale does not apply to a crouching puppet: "
                    + puppet.getBoundingBox().getLengthY());
        }
        context.complete();
    }

    private static void requireSame(String pose, EntityDimensions player, EntityDimensions puppet) {
        if (Math.abs(player.width() - puppet.width()) > EPSILON || Math.abs(player.height() - puppet.height()) > EPSILON
                || Math.abs(player.eyeHeight() - puppet.eyeHeight()) > EPSILON || player.fixed() != puppet.fixed()) {
            throw new GameTestException("puppet " + pose + " body " + puppet + " differs from a player's " + player);
        }
    }
}
