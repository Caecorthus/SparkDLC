package dev.caecorthus.sparkdlc.attack.api;

import dev.caecorthus.sparkdlc.attack.DeathCauses;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * What a death resolves to, the same in both damage modes: the reason the kill passed to Wathe ({@code rawReason}), the
 * weapon that is the cause of it ({@code weapon}: the raw reason itself for a kill at once, the death reason of the
 * wounding hit for a bleed-out), the player who answers for it ({@code attacker}, nullable) and how the victim died
 * ({@link Kind}). A consumer that judges a death by weapon reads {@link #weapon()}; only a consumer that means "bled
 * out" (the Prophet's groups) reads the raw reason.
 *
 * <p>{@link #of} is valid inside the kill (at its HEAD, in {@code KillPlayer.BEFORE} and {@code AFTER}); {@link #last}
 * keeps the cause of the victim's last committed death for later readers in the same round (records, achievements),
 * until Wathe resets the player. The core names no feature: the body-health feature registers the resolver that turns
 * a bleed-out into the weapon that wounded ({@link #registerResolver}).</p>
 *
 * 一次死亡解析出的死因，两种伤害模式相同：击杀传给 Wathe 的死因（{@code rawReason}）、造成它的武器（{@code weapon}：当场死亡即
 * 原始死因本身，流血致死则为造成伤口那一击的死因）、为之负责的玩家（{@code attacker}，可为 null）以及受害者如何死去（{@link Kind}）。
 * 按武器评判死亡的消费方读取 {@link #weapon()}；只有确实指“流血而死”的消费方（先知分组）读取原始死因。
 *
 * <p>{@link #of} 在击杀之内有效（其 HEAD、{@code KillPlayer.BEFORE} 与 {@code AFTER}）；{@link #last} 为同一局里之后的读取方
 * （记录、成就）保存受害者最近一次已落定死亡的死因，直到 Wathe 重置该玩家。核心不点名任何功能：把流血致死解析为造成伤口的武器的
 * 解析器由部位血量功能注册（{@link #registerResolver}）。</p>
 */
public record DeathCause(Identifier rawReason, Identifier weapon, @Nullable ServerPlayerEntity attacker, Kind kind) {
    /** How the victim died. / 受害者如何死去。 */
    public enum Kind {
        /** At once, by the attack whose kill it is. / 当场死亡，死于其击杀所属的那次攻击。 */
        INSTANT,
        /** Of the bleeding a wound caused. / 死于伤口引发的出血。 */
        BLED_OUT,
        /** Of another condition (a broken limb's strain). / 死于其他伤病状态（骨折肢体的劳损）。 */
        CONDITION
    }

    /**
     * Turns a death into its cause when it knows it, else null. Asked in registration order, inside the kill; the
     * innermost attack open for the victim ({@link AttackScope#current}) is handed in.
     * 在认得一次死亡时把它解析为死因，否则返回 null。在击杀之内按注册顺序询问；传入为受害者打开的最内层攻击
     * （{@link AttackScope#current}）。
     */
    @FunctionalInterface
    public interface Resolver {
        @Nullable DeathCause resolve(ServerPlayerEntity victim, Identifier reason, @Nullable Attack attack);
    }

    public DeathCause {
        Objects.requireNonNull(rawReason, "rawReason");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(kind, "kind");
    }

    /** Adds a resolver; called at start-up by the feature that knows such deaths. / 添加解析器；由认得这类死亡的功能在启动时调用。 */
    public static void registerResolver(Resolver resolver) {
        DeathCauses.registerResolver(resolver);
    }

    /**
     * The cause of the death of {@code victim} by {@code reason} whose kill runs now: the first registered resolver
     * that knows it, else a death at once by {@code reason}, credited to the killer of the attack open for the victim
     * when that attack carries this reason.
     * 此刻正在执行其击杀、因 {@code reason} 而死的 {@code victim} 的死因：第一个认得它的已注册解析器给出的结果；否则为因
     * {@code reason} 当场死亡，当为受害者打开的攻击带着这一死因时记在该攻击的凶手名下。
     */
    public static DeathCause of(ServerPlayerEntity victim, Identifier reason) {
        return DeathCauses.resolve(victim, reason);
    }

    /**
     * The cause of {@code victim}'s last committed death, until Wathe resets the player; null when there is none.
     * {@code victim} 最近一次已落定死亡的死因，直到 Wathe 重置该玩家；没有时为 null。
     */
    public static @Nullable DeathCause last(ServerPlayerEntity victim) {
        return DeathCauses.last(victim);
    }

    /** Whether the victim died of a condition, bleeding included. / 受害者是否死于伤病状态（含出血）。 */
    public boolean ofCondition() {
        return kind != Kind.INSTANT;
    }
}
