package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Last Escape's window (victim side): the victim's window is open; a knife attack on it is voided in both modes and the
 * window stays open. {@link #close} shuts every window it opened.
 * 脱险窗口（受害方）：受害者的窗口已打开；对其的小刀攻击在两种模式下都被判无效，窗口保持打开。{@link #close} 关闭它打开的每个窗口。
 */
public final class LastEscapeParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return LastEscapeService.WINDOW_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        ServerWorld world = victim.getServerWorld();
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        if (!traits.lastEscape().activate(victim.getUuid(), world.getTime())) {
            throw new IllegalStateException("cannot open a Last Escape window for " + victim.getNameForScoreboard());
        }
        traits.sync();
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return LastEscapeService.isActive(victim);
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            TraitWorldComponent traits = TraitWorldComponent.KEY.get(victim.getServerWorld());
            traits.lastEscape().onDeath(victim.getUuid());
            traits.sync();
        }
        armed.clear();
    }
}
