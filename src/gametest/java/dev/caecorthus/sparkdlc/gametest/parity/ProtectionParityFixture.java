package dev.caecorthus.sparkdlc.gametest.parity;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * One protection's fixture for the two-mode parity test: the runner arms a fresh victim, makes the same attack in
 * classic mode and on the body-health pool, and compares what became of it.
 * 一种保护在双模式对照测试中的夹具：运行器为新的受害者布置保护，在原模式与部位血量池上各发起同一次攻击，并比较结果。
 */
public interface ProtectionParityFixture {
    /** The protection id this fixture covers. / 夹具对应的保护 id。 */
    Identifier protection();

    /** Gives {@code victim} this protection, one layer when it is layered. / 为受害者布置这项保护（分层的给一层）。 */
    void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker);

    /** A death reason this protection answers. / 这项保护会作答的一个死因。 */
    Identifier probeReason();

    /** Whether the probe attack needs an attacking player. / 探测攻击是否需要攻击者。 */
    default boolean needsAttacker() {
        return true;
    }

    /** Whether the protection still stands (a layer left, the window open). / 保护是否仍在（还剩一层、窗口仍开着）。 */
    boolean standing(ServerPlayerEntity victim);
}
