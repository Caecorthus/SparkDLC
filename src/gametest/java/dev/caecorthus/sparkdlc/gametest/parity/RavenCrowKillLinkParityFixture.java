package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEndReason;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntities;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntity;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSessions;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The Raven Form kill link, a protection that never voids, both of its halves: the victim flies a crow (a session begun
 * as the skill begins it, without its streaming and cues) that a weapon substituted for him this tick, and a blast scope
 * is open (as the Wathe grenade opens one). The attacker's knife attack is not stopped by it in either mode; in both it
 * ends the session and is recorded by the blast scope (classic: at the link's HEAD hook; the pool: when the hit is
 * asked, though it only wounds), so the link no longer stands: it stands while either half is still pending. Arm and
 * probe in the same tick: a substitution lasts one tick, and the crow's tick would end a session of a player who is no
 * Black Raven. {@link #close} ends what is left of it.
 * 化鸦击杀链接，一项从不判无效的保护，两半都测：受害者正在操控一只本刻被武器替身的乌鸦（按技能开始会话的方式开始，但不含视野流式加载
 * 与提示音），并且打开了一个爆炸作用域（与 Wathe 手雷打开的相同）。攻击者的小刀攻击在两种模式下都不会被它挡下；在两种模式下都会结束
 * 会话并被爆炸作用域记录（原模式：在链接的 HEAD 钩子处；血量池：询问这一击时，尽管它只造成伤势），因此链接不再存在：任一半仍待生效时
 * 它就仍在。须在同一刻内布置与探测：替身只持续一刻，而乌鸦的刻会结束并非黑羽鸦的玩家的会话。{@link #close} 结束其残余。
 */
public final class RavenCrowKillLinkParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity owner;
    private @Nullable BlackRavenCrowEntity crow;

    @Override
    public Identifier protection() {
        return BlackRavenCrowTargets.KILL_LINK_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the crow is struck by another player");
        ServerWorld world = victim.getServerWorld();
        BlackRavenCrowEntity spawned = Objects.requireNonNull(BlackRavenCrowEntities.crow().create(world), "a crow");
        try {
            Method setOwner = BlackRavenCrowEntity.class.getDeclaredMethod("setOwner", UUID.class);
            setOwner.setAccessible(true);
            setOwner.invoke(spawned, victim.getUuid());
            spawned.refreshPositionAndAngles(victim.getX(), victim.getY() + 2.0, victim.getZ(), 0.0F, 0.0F);
            if (!world.spawnEntity(spawned)) {
                throw new IllegalStateException("cannot spawn the crow");
            }
            crow = spawned;
            long now = world.getTime();
            Method begin = BlackRavenCrowPlayerComponent.class.getDeclaredMethod("beginSession", int.class, long.class,
                    long.class, Vec3d.class, long.class, boolean.class);
            begin.setAccessible(true);
            begin.invoke(BlackRavenCrowPlayerComponent.KEY.get(victim), spawned.getId(), now, now + 600L,
                    victim.getPos(), now, false);
            blastAttempts().set(null, new HashSet<UUID>());
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot start a Raven Form session", failure);
        }
        owner = victim;
        if (BlackRavenCrowSessions.crowOf(victim) != spawned) {
            throw new IllegalStateException("the victim flies the crow");
        }
        BlackRavenCrowTargets.substitute(new BlackRavenCrowTargets.Target(spawned, victim));
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return BlackRavenCrowPlayerComponent.KEY.get(victim).isActive() || !recorded().contains(victim.getUuid());
    }

    @Override
    public void close() {
        if (owner != null) {
            BlackRavenCrowSessions.end(owner, BlackRavenCrowEndReason.ROUND_END);
            BlackRavenCrowTargets.forget(owner);
        }
        if (crow != null && !crow.isRemoved()) {
            crow.discard();
        }
        try {
            blastAttempts().set(null, null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot close the blast scope", failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<UUID> recorded() {
        try {
            Set<UUID> attempts = (Set<UUID>) blastAttempts().get(null);
            return attempts == null ? Set.of() : attempts;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot read the blast scope", failure);
        }
    }

    private static Field blastAttempts() throws NoSuchFieldException {
        Field field = BlackRavenCrowTargets.class.getDeclaredField("blastAttempts");
        field.setAccessible(true);
        return field;
    }
}
