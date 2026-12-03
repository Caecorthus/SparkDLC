package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The Rope's interrupt, a protection that never voids: the victim is strangling the attacker (a session registered as
 * the Rope's start leaves it, nobody joined); the attacker's knife attack is not stopped by it in either mode and
 * interrupts the strangle in both, so the protection no longer stands. Arm and probe in the same tick: the Rope's tick
 * ends a session whose players are not on the server. {@link #close} forgets what is left of it.
 * 绳索打断，一项从不判无效的保护：受害者正在勒杀攻击者（会话按绳索开始时留下的样子登记，无人加入服务器）；攻击者的小刀攻击在两种
 * 模式下都不会被它挡下，并在两种模式下都打断勒杀，因此这项保护不再存在。须在同一刻内布置与探测：绳索的每刻步骤会结束玩家不在服务器上的
 * 会话。{@link #close} 遗忘其残余。
 */
public final class RopeInterruptParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable UUID user;
    private @Nullable UUID strangled;

    @Override
    public Identifier protection() {
        return RopeStrangleService.INTERRUPT_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the strangle is interrupted by another player");
        ServerWorld world = victim.getServerWorld();
        try {
            Class<?> anchorType = Class.forName(RopeStrangleService.class.getName() + "$Anchor");
            Constructor<?> anchor = anchorType.getDeclaredConstructor(ServerPlayerEntity.class, boolean.class);
            anchor.setAccessible(true);
            Class<?> sessionType = Class.forName(RopeStrangleService.class.getName() + "$Session");
            Constructor<?> constructor = sessionType.getDeclaredConstructor(UUID.class, UUID.class, ServerWorld.class,
                    int.class, anchorType, anchorType);
            constructor.setAccessible(true);
            Object session = constructor.newInstance(victim.getUuid(), attacker.getUuid(), world,
                    world.getServer().getTicks(), anchor.newInstance(victim, true), anchor.newInstance(attacker, false));
            sessions("BY_USER").put(victim.getUuid(), session);
            sessions("BY_VICTIM").put(attacker.getUuid(), session);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot start a strangle", failure);
        }
        user = victim.getUuid();
        strangled = attacker.getUuid();
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return RopeStrangleService.isStrangling(victim);
    }

    @Override
    public void close() {
        if (user != null) {
            sessions("BY_USER").remove(user);
        }
        if (strangled != null) {
            sessions("BY_VICTIM").remove(strangled);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> sessions(String name) {
        try {
            Field field = RopeStrangleService.class.getDeclaredField(name);
            field.setAccessible(true);
            return (Map<UUID, Object>) field.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot read the Rope's sessions", failure);
        }
    }
}
