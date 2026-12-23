package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The store behind {@link DeathCause}: the registered resolvers and the cause of each player's last committed death,
 * which the outer kill wrap records ({@link ClassicKills}). A disconnected victim can miss Wathe's reset loop.
 * {@link DeathCause} 背后的存储：已注册的解析器，以及每名玩家最近一次已落定死亡的死因；由最外层击杀包装记录（{@link ClassicKills}）。
 * 已断线的受害者可能不在 Wathe 的重置名单中。
 */
public final class DeathCauses {
    private static final List<DeathCause.Resolver> RESOLVERS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, LastDeath> LAST = new ConcurrentHashMap<>();

    private DeathCauses() {
    }

    /** Called once by the attack core. / 由攻击核心在启动时调用一次。 */
    public static void registerCleanup() {
        ResetPlayer.EVENT.register(DeathCauses::forget);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> forgetWorld(world));
        ServerWorldEvents.UNLOAD.register((server, world) -> forgetWorld(world));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST.clear());
    }

    private static void forgetWorld(World world) {
        LAST.values().removeIf(death -> death.world == world.getRegistryKey());
    }

    /**
     * Keep the same cause while a reader holds it, but never keep an attacker (and its world) alive for the cache.
     * A new login with the same UUID is not the original attacker.
     * 读取方持有死因时复用同一对象，但缓存不能延长攻击者及其世界的寿命。同一 UUID 重新登录后不是原来的实体。
     */
    private static final class LastDeath {
        private final RegistryKey<World> world;
        private final Identifier rawReason;
        private final Identifier weapon;
        private final DeathCause.Kind kind;
        private final WeakReference<ServerPlayerEntity> attacker;
        private WeakReference<DeathCause> view;

        LastDeath(ServerPlayerEntity victim, DeathCause cause) {
            world = victim.getServerWorld().getRegistryKey();
            rawReason = cause.rawReason();
            weapon = cause.weapon();
            kind = cause.kind();
            attacker = new WeakReference<>(cause.attacker());
            view = new WeakReference<>(cause);
        }

        synchronized DeathCause cause() {
            DeathCause cause = view.get();
            if (cause == null) {
                cause = new DeathCause(rawReason, weapon, attacker.get(), kind);
                view = new WeakReference<>(cause);
            }
            return cause;
        }
    }

    public static void registerResolver(DeathCause.Resolver resolver) {
        RESOLVERS.add(resolver);
    }

    /** See {@link DeathCause#of}. / 见 {@link DeathCause#of}。 */
    public static DeathCause resolve(ServerPlayerEntity victim, Identifier reason) {
        Attack attack = AttackScope.current(victim);
        // A classic kill call made for a declared attack (a condition's kill included) is judged by what was declared.
        // 为声明攻击发起的原模式击杀调用（包括伤病状态的击杀）按所声明的攻击评判。
        if (attack instanceof ClassicAttack classic && classic.declared() != null) {
            attack = classic.declared();
        }
        for (DeathCause.Resolver resolver : RESOLVERS) {
            DeathCause cause = resolver.resolve(victim, reason, attack);
            if (cause != null) {
                return cause;
            }
        }
        ServerPlayerEntity attacker = attack != null && reason.equals(attack.deathReason()) ? attack.killer() : null;
        return new DeathCause(reason, reason, attacker, DeathCause.Kind.INSTANT);
    }

    /** See {@link DeathCause#last}. / 见 {@link DeathCause#last}。 */
    public static @Nullable DeathCause last(ServerPlayerEntity victim) {
        LastDeath death = LAST.get(victim.getUuid());
        return death == null ? null : death.cause();
    }

    /**
     * Keeps {@code cause} as {@code victim}'s last death when the kill that just returned committed it: the victim was
     * playing and alive before it and is not any more. / 刚返回的击杀落定了死亡时（受害者此前在局中存活、此后不再存活），把
     * {@code cause} 作为 {@code victim} 最近一次死亡保存。
     */
    static void recordIfCommitted(ServerPlayerEntity victim, boolean wasAlive, DeathCause cause) {
        if (wasAlive && !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            LAST.put(victim.getUuid(), new LastDeath(victim, cause));
        }
    }

    /** Forgets {@code player}'s last death (Wathe's {@code ResetPlayer}). / 遗忘 {@code player} 最近一次死亡（Wathe 的 {@code ResetPlayer}）。 */
    public static void forget(ServerPlayerEntity player) {
        LAST.remove(player.getUuid());
    }
}
