package dev.caecorthus.sparkdlc.health;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Which players the body-health pool covers, both sides. The pool covers a player who is playing and alive in Wathe
 * while health mode is on for that player: the server-wide switch ({@link HealthModeComponent}) is on, or a registered
 * {@link Rule} says the pool covers that player in any case (a feature that puts some players of a classic round on
 * the pool registers one; this class names none). {@link BodyDamageService#applies} is {@link #covers}, so the attack
 * core's pool gate ({@code Attacks.landsOnPool}), vanilla damage, the medical layer and the body conditions follow it;
 * the readers that only ask "is the body-health system on for this player" (the blade mechanic of a holder, the HUD
 * figure, the spectator HUD, the damage tooltips) ask {@link #healthModeFor}. A rule reads state that both sides know
 * (a synced component), so a client answers exactly as the server does.
 *
 * 部位血量池覆盖哪些玩家，两端通用。血量模式对某玩家开启时，血量池覆盖在 Wathe 中参与且存活的该玩家：全服开关
 * （{@link HealthModeComponent}）开启，或某条已注册的 {@link Rule} 表示血量池无论如何都覆盖该玩家（让原模式对局中某些玩家
 * 使用血量池的功能注册一条规则；本类不点名任何功能）。{@link BodyDamageService#applies} 就是 {@link #covers}，因此攻击核心的
 * 血量池关口（{@code Attacks.landsOnPool}）、原版伤害、医疗层与伤病状态都随之而定；只问“部位血量系统对该玩家是否开启”的读取方
 * （持有者的刀刃机制、HUD 示意图、旁观者 HUD、伤害提示）询问 {@link #healthModeFor}。规则只读取两端都知道的状态（已同步的组件），
 * 因此客户端的回答与服务端完全一致。
 */
public final class BodyPoolCoverage {
    private static final List<Entry> RULES = new CopyOnWriteArrayList<>();

    private BodyPoolCoverage() {
    }

    /**
     * One reason the pool covers a player whatever the server-wide switch says. Read on both sides and often (every
     * hit, every vanilla damage, every HUD frame): it must be cheap, must not throw, and must read only synced state.
     * 血量池无论全服开关如何都覆盖某玩家的一个理由。两端都会频繁读取（每次受击、每次原版伤害、每帧 HUD）：必须开销小、不抛出
     * 异常，且只读取已同步的状态。
     */
    @FunctionalInterface
    public interface Rule {
        boolean covers(PlayerEntity player);
    }

    /**
     * Adds {@code rule} under {@code id}, once, at start-up on both sides (common initialisation). The order does not
     * matter: any rule that says yes covers. A second registration of the same id throws.
     * 以 {@code id} 添加 {@code rule}，只注册一次，在启动时两端都执行（通用初始化）。顺序无关：任何一条规则回答“是”即覆盖。
     * 同一 id 第二次注册会抛出异常。
     */
    public static synchronized void register(Identifier id, Rule rule) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(rule, "rule");
        for (Entry entry : RULES) {
            if (entry.id().equals(id)) {
                throw new IllegalStateException("body pool coverage rule registered twice: " + id);
            }
        }
        RULES.add(new Entry(id, rule));
    }

    /**
     * Whether a registered rule covers {@code player}, whatever the server-wide switch says. Not gated by the round:
     * see {@link #covers}. / 是否有已注册的规则覆盖 {@code player}，与全服开关无关。不判断对局：见 {@link #covers}。
     */
    public static boolean extraCovered(PlayerEntity player) {
        for (Entry entry : RULES) {
            if (entry.rule().covers(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Both sides: whether the body-health system is on for {@code player}: the server-wide switch is on, or a
     * registered rule covers the player ({@link #extraCovered}). What the world-wide switch used to answer for the
     * readers that look at one player (the holder of a blade, the local player of a HUD). Not gated by the round.
     * 两端通用：部位血量系统对 {@code player} 是否开启：全服开关开启，或有已注册的规则覆盖该玩家（{@link #extraCovered}）。
     * 即只关注某一名玩家的读取方（刀的持有者、HUD 的本地玩家）原先向全局开关询问的问题。不判断对局。
     */
    public static boolean healthModeFor(PlayerEntity player) {
        return player != null && player.getWorld() != null
                && (HealthModeComponent.isEnabled(player.getWorld()) || extraCovered(player));
    }

    /**
     * Both sides: whether damage to {@code player} goes to the body-health pool: health mode is on for the player
     * ({@link #healthModeFor}) and Wathe counts the player as playing and alive. {@link BodyDamageService#applies}.
     * 两端通用：对 {@code player} 的伤害是否计入部位血量池：血量模式对该玩家开启（{@link #healthModeFor}），且 Wathe 认定该
     * 玩家在局中存活。即 {@link BodyDamageService#applies}。
     */
    public static boolean covers(PlayerEntity player) {
        return healthModeFor(player) && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    private record Entry(Identifier id, Rule rule) {
    }
}
