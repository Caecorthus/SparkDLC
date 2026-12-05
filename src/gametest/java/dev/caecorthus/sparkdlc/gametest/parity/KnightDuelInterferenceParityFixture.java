package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.UUID;

/**
 * The Knight duel's interference, a protection that never voids (owner ruling 3 of 2026-12-03): the victim is made the
 * Knight (call after the round's roles are set) and duels a player who is not there, so the attacker is a third party;
 * the attacker's knife attack is not stopped by it in either mode, and the attacker is punished at once in both, so
 * the protection no longer stands against that attacker ({@link #standing}: the attacker is still unpunished).
 * {@link #close} clears the duel.
 * 骑士决斗干扰，一项从不判无效的保护（所有者 2026-12-03 裁决 3）：受害者被设为骑士（在对局职业设置之后调用），与一名不在场的玩家
 * 决斗，因此攻击者是第三方；攻击者的小刀攻击在两种模式下都不会被它挡下，攻击者在两种模式下都立即受罚，因此这项保护对该攻击者不再
 * 存在（{@link #standing}：攻击者仍未受罚）。{@link #close} 清除决斗。
 */
public final class KnightDuelInterferenceParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity attacker;
    private @Nullable ServerWorld world;

    @Override
    public Identifier protection() {
        return KnightDuelInterference.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        this.attacker = Objects.requireNonNull(attacker, "the interference needs a third party");
        world = victim.getServerWorld();
        GameWorldComponent.KEY.get(world).addRole(victim, SparkDlcRoles.knight());
        UUID absent = UUID.nameUUIDFromBytes(("sparkdlc-gametest-parity-duel-" + victim.getUuid())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        duel("begin", new Class<?>[]{UUID.class, UUID.class, long.class},
                victim.getUuid(), absent, world.getTime() + 200);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return attacker != null && GameFunctions.isPlayerPlayingAndAlive(attacker);
    }

    @Override
    public void close() {
        if (world != null && KnightDuelWorldComponent.KEY.get(world).active()) {
            duel("clearState", new Class<?>[0]);
        }
    }

    private void duel(String method, Class<?>[] types, Object... arguments) {
        try {
            Method call = KnightDuelWorldComponent.class.getDeclaredMethod(method, types);
            call.setAccessible(true);
            call.invoke(KnightDuelWorldComponent.KEY.get(Objects.requireNonNull(world)), arguments);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot " + method + " the duel", failure);
        }
    }
}
