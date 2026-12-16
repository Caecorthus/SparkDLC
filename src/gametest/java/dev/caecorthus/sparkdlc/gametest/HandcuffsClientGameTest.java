package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.item.handcuffs.CuffedPoseRules;
import dev.caecorthus.sparkdlc.client.item.handcuffs.CuffedPoseRules.ArmPose;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsInputRules;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsInputRules.Key;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsInputRules.UsePress;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 手铐 Handcuffs, the client part as pure rules (no client class is loaded: this runs on the test server): where the
 * tied arms put the wrists, which is the contract with the worn model, and what the wearer's hand lock does with the
 * keys.
 * 手铐的客户端部分，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：反绑的双臂把手腕放在哪里（与佩戴模型的约定），以及
 * 佩戴者的双手锁如何处理按键。
 */
public final class HandcuffsClientGameTest implements FabricGameTest {
    /**
     * Vanilla's wide arm: the wrist is 8 pixels down the arm from its pivot, on a centre line 1 pixel outside it.
     * 原版宽手臂：手腕沿手臂距枢轴 8 像素，位于枢轴外侧 1 像素的中线上。
     */
    private static final float WRIST_DROP = 8.0F;
    private static final float WIDE_ARM_CENTRE = 1.0F;
    /** The torso's back is the plane z = 2 and an arm is 4 deep. / 躯干背面是 z = 2 的平面，手臂厚 4。 */
    private static final float BACK = 2.0F;
    private static final float ARM_HALF_DEPTH = 2.0F;
    /** The worn model's rings: centres 4 either side of the spine, holes 4.35 wide. / 佩戴模型的环：中心在脊柱两侧 4 处，孔宽 4.35。 */
    private static final float RING_CENTRE = 4.0F;
    private static final float RING_HOLE = 4.35F;
    private static final float SLIM_ARM_WIDTH = 3.0F;

    /**
     * The worn model's contract: the wide wrists are 8 pixels apart, level, either side of the spine and clear of the
     * back; a slim arm still passes through its ring.
     * 佩戴模型的约定：宽手臂的两只手腕相距 8 像素、等高、分居脊柱两侧并离开后背；纤细手臂仍从各自的环中穿过。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWristsMeetBehindTheBackEightPixelsApart(TestContext context) {
        Vector3f right = CuffedPoseRules.wrist(true, false);
        Vector3f left = CuffedPoseRules.wrist(false, false);
        check(near(left.x - right.x, 8.0F, 0.02F), "the wrists are 8 apart, not " + (left.x - right.x));
        check(near(left.x, -right.x, 1.0E-4F) && near(left.y, right.y, 1.0E-4F) && near(left.z, right.z, 1.0E-4F),
                "the wrists are level and mirror each other");
        check(right.z - ARM_HALF_DEPTH >= BACK, "the wrists are clear of the back, not at z = " + right.z);
        check(right.y > 6.0F && right.y < 12.0F, "the wrists are at the lower back, not at y = " + right.y);
        float slim = CuffedPoseRules.wrist(false, true).x;
        check(Math.abs(slim - RING_CENTRE) <= (RING_HOLE - SLIM_ARM_WIDTH) / 2.0F,
                "a slim wrist stays inside its ring, not at x = " + slim);
        context.complete();
    }

    /**
     * The arms are tied to the torso: upright they hang from vanilla's shoulders, and when the body leans (sneaking)
     * the wrists stay where they were in the body's own frame, so the cuffs hung from the body stay on them.
     * 双臂绑在躯干上：直立时挂在原版的肩关节上；身体前倾（潜行）时，手腕在身体自身坐标系中的位置不变，挂在身体上的手铐因此仍套在
     * 手腕上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTiedArmsLeanWithTheBody(TestContext context) {
        ArmPose upright = CuffedPoseRules.arm(true, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        check(near(upright.pivotX(), -5.0F, 1.0E-4F) && near(upright.pivotY(), 2.0F, 1.0E-4F)
                && near(upright.pivotZ(), 0.0F, 1.0E-4F), "an upright body keeps vanilla's right shoulder");
        check(near(upright.pitch(), CuffedPoseRules.ARM_PITCH, 1.0E-4F)
                && near(upright.yaw(), CuffedPoseRules.ARM_YAW, 1.0E-4F)
                && near(upright.roll(), -CuffedPoseRules.ARM_ROLL, 1.0E-4F), "an upright body keeps the three angles");
        // Vanilla's sneak: the body bone at (0, 3.2, 0), pitched 0.5. / 原版潜行：身体骨骼位于 (0, 3.2, 0)，俯仰 0.5。
        float bodyY = 3.2F;
        float bodyPitch = 0.5F;
        for (boolean right : new boolean[]{true, false}) {
            ArmPose leaning = CuffedPoseRules.arm(right, 0.0F, bodyY, 0.0F, bodyPitch, 0.0F, 0.0F);
            Vector3f drawn = new Quaternionf().rotationZYX(leaning.roll(), leaning.yaw(), leaning.pitch())
                    .transform(new Vector3f(right ? -WIDE_ARM_CENTRE : WIDE_ARM_CENTRE, WRIST_DROP, 0.0F))
                    .add(leaning.pivotX(), leaning.pivotY(), leaning.pivotZ());
            Vector3f expected = new Quaternionf().rotationX(bodyPitch).transform(CuffedPoseRules.wrist(right, false))
                    .add(0.0F, bodyY, 0.0F);
            check(drawn.distance(expected) < 1.0E-3F,
                    "a leaning body carries the " + (right ? "right" : "left") + " wrist along: " + drawn + " is not "
                            + expected);
        }
        context.complete();
    }

    /**
     * The lock releases the two hands and every key that changes what they hold, and nothing else; a use press asks
     * for a lock-picking attempt when sneaking and shows the hint when standing, once per press.
     * 双手锁松开双手以及一切改变手中物品的按键，其余不动；按下使用键时，潜行则请求一次开锁尝试，站立则显示提示，每次按下只一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLockReleasesTheHandsAndAUsePressPicksTheLock(TestContext context) {
        for (Key key : Key.values()) {
            check(HandcuffsInputRules.releases(key) == (key != Key.OTHER), key + " is released unless it is no hand key");
        }
        check(HandcuffsInputRules.usePress(false, false, true, false) == UsePress.PICK_LOCK,
                "sneak + use asks for a lock-picking attempt");
        check(HandcuffsInputRules.usePress(false, false, true, true) == UsePress.PICK_LOCK,
                "a hint shown a moment ago does not delay the attempt");
        check(HandcuffsInputRules.usePress(true, false, true, false) == UsePress.NOTHING,
                "a held key asks once");
        check(HandcuffsInputRules.usePress(false, true, true, false) == UsePress.NOTHING,
                "nothing is asked behind an open screen");
        check(HandcuffsInputRules.usePress(false, false, false, false) == UsePress.HINT,
                "use without sneaking shows how to get free");
        check(HandcuffsInputRules.usePress(false, false, false, true) == UsePress.NOTHING,
                "the hint returns at most once a second");
        context.complete();
    }

    private static boolean near(float value, float expected, float tolerance) {
        return Math.abs(value - expected) <= tolerance;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
