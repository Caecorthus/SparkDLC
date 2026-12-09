package dev.caecorthus.sparkdlc.round.mapreset;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/** Opt-in regression with read-only production inputs and a 1 GiB server heap. */
public final class SlimeMapMemoryGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 14000)
    public void realLargeMapRecoverySaveAndRecycle(TestContext context) throws Exception {
        SlimeMapEditGameTest.verifyRealMapMemory(context);
    }
}
