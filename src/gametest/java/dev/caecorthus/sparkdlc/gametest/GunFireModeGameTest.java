package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.input.gun.GunFireModeRules;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * The trigger switch (owner 2026-12-05): with the setting on the left button fires a covered gun and the right button is
 * kept for doors; with it off neither rule fires, so the guns keep their shipped right-click shot.
 * 扳机开关（所有者 2026-12-05）：设置打开时左键给覆盖的枪开火、右键留给门；设置关闭时两条规则都不成立，枪械保留自带的右键射击。
 */
public final class GunFireModeGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSwitchDecidesWhichButtonFires(TestContext test) {
        test.assertTrue(GunFireModeRules.leftClickFires(true, true),
                "left-click mode fires on the left button with a covered gun");
        test.assertFalse(GunFireModeRules.leftClickFires(true, false),
                "left-click mode leaves every other item alone");
        test.assertFalse(GunFireModeRules.leftClickFires(false, true),
                "right-click mode does not fire on the left button");
        test.assertTrue(GunFireModeRules.suppressesRightClickFire(true, true),
                "left-click mode keeps the right button for doors");
        test.assertFalse(GunFireModeRules.suppressesRightClickFire(true, false),
                "left-click mode never swallows another item's right click");
        test.assertFalse(GunFireModeRules.suppressesRightClickFire(false, true),
                "right-click mode leaves the guns' own shot alone, so opening a door still wins");
        test.complete();
    }
}
