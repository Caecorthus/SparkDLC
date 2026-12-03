package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The store behind {@link DeathCause}: the registered resolvers and the cause of each player's last committed death,
 * which the outer kill wrap records ({@link ClassicKills}) and Wathe's {@code ResetPlayer} forgets.
 * {@link DeathCause} 背后的存储：已注册的解析器，以及每名玩家最近一次已落定死亡的死因；由最外层击杀包装记录（{@link ClassicKills}），
 * 在 Wathe 的 {@code ResetPlayer} 时遗忘。
 */
public final class DeathCauses {
    private static final List<DeathCause.Resolver> RESOLVERS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, DeathCause> LAST = new ConcurrentHashMap<>();

    private DeathCauses() {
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
        return LAST.get(victim.getUuid());
    }

    /**
     * Keeps {@code cause} as {@code victim}'s last death when the kill that just returned committed it: the victim was
     * playing and alive before it and is not any more. / 刚返回的击杀落定了死亡时（受害者此前在局中存活、此后不再存活），把
     * {@code cause} 作为 {@code victim} 最近一次死亡保存。
     */
    static void recordIfCommitted(ServerPlayerEntity victim, boolean wasAlive, DeathCause cause) {
        if (wasAlive && !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            LAST.put(victim.getUuid(), cause);
        }
    }

    /** Forgets {@code player}'s last death (Wathe's {@code ResetPlayer}). / 遗忘 {@code player} 最近一次死亡（Wathe 的 {@code ResetPlayer}）。 */
    public static void forget(ServerPlayerEntity player) {
        LAST.remove(player.getUuid());
    }
}
