package dev.caecorthus.sparkdlc.item.throwingaxe;

import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * NoellesRoles' throwing axe on the body-health pool (owner, 2026-11-30). The axe pierces players: its server tick
 * hands every player its flight enters to its own {@code onEntityHit}, whose one Wathe kill call
 * ({@code mixin.item.throwingaxe.ThrowingAxeBodyHitMixin}, the innermost wrap of that call) becomes {@link #strike},
 * one attack of the attack core: where the pool covers the player, {@link ThrowingAxeRules#DAMAGE} on the part the
 * flight enters, one hit per player, and the axe flies on whatever became of it, as it does after a kill. Elsewhere
 * (health mode off, a player outside the round), and for a Raven Form crow's owner the axe reaches only through the crow
 * ({@link #asStandIn}, an outright kill: {@code item.blade.BladeStrike}), it lands as the kill call it was. The wraps around it (the Rys-T origin scope, the Judge's attribution scope, the S14 hit record)
 * enclose the whole hit, so the shields are asked inside those scopes and the record reads the outcome.
 * NoellesRoles 飞斧作用于部位血量池（所有者，2026-11-30）。飞斧贯穿玩家：其服务端 tick 把飞行轨迹进入的每名玩家交给它自己的
 * {@code onEntityHit}，其中唯一的 Wathe 击杀调用（{@code mixin.item.throwingaxe.ThrowingAxeBodyHitMixin}，该调用最内层的包装）
 * 变为攻击核心的一次攻击 {@link #strike}：血量池覆盖该玩家时，飞行轨迹进入的部位承受 {@link ThrowingAxeRules#DAMAGE}，每名
 * 玩家一次受击；无论结局如何，飞斧都与击杀之后一样继续飞行。其余情况（血量模式关闭、玩家不在对局中），以及飞斧只是经由乌鸦才触及
 * 的化鸦乌鸦主人（{@link #asStandIn}，直接击杀：{@code item.blade.BladeStrike}），作为原有的击杀调用落下。外层的包装（Rys-T 来源作用域、法官归因作用域、S14 命中记录）包住整次受击，因此护盾
 * 在这些作用域之内被询问，记录读到的是结局。
 */
public final class ThrowingAxeBlow {
    /** How many stand-in hits are running on this thread. / 本线程上正在进行的替身命中数。 */
    private static final ThreadLocal<int[]> STAND_IN = ThreadLocal.withInitial(() -> new int[1]);

    private ThrowingAxeBlow() {
    }

    /**
     * Runs {@code hit}, a call of the axe's {@code onEntityHit} for a player the axe did not strike but reaches
     * through a stand-in (a Raven Form crow's owner): its kill stays the old kill, as a crow hit always killed its
     * owner outright. Server thread.
     * 执行 {@code hit}：对飞斧并未直接命中、而是经由替身（化鸦乌鸦的主人）触及的玩家调用飞斧的 {@code onEntityHit}；其击杀保持
     * 原有的击杀，与乌鸦被命中时一向直接处死其主人一致。服务端线程。
     */
    public static void asStandIn(Runnable hit) {
        int[] depth = STAND_IN.get();
        depth[0]++;
        try {
            hit.run();
        } finally {
            depth[0]--;
        }
    }

    /**
     * The axe's blow on {@code victim}: {@code kill} is the axe's own kill call for this victim, with {@code killer}
     * and {@code deathReason} the very objects it passes. {@code flight} is the step the sweep tested this tick, the
     * velocity the axe had at the top of its tick: every earlier hit of the same tick has already slowed the axe
     * itself by 0.9. One attack through the attack core: where the pool does not take it, or inside {@link #asStandIn},
     * it lands as {@code kill}.
     * Otherwise the part the flight enters (the ray {@code flight} long on either side of the axe's position, before
     * this tick's move; the victim's current pose) takes {@link ThrowingAxeRules#DAMAGE} through the armour over it,
     * from one step back, and {@code kill} runs only if that leaves the pool lethal.
     * 飞斧对 {@code victim} 的一击：{@code kill} 是飞斧针对这名受害者自己的击杀调用，{@code killer} 与 {@code deathReason} 即它
     * 传入的那两个对象本身。{@code flight} 是本刻扫掠所检测的一步，即飞斧在其 tick 开头时的速度：同一刻中更早的每次命中都已让
     * 飞斧本身减速为 0.9 倍。血量池不适用时，或位于 {@link #asStandIn} 之内时，只执行 {@code kill}。否则飞行轨迹进入的部位
     * （以飞斧本刻移动之前的位置为中心、前后各 {@code flight} 长的射线；受害者的当前姿态）经其上护甲承受
     * {@link ThrowingAxeRules#DAMAGE}，来源为回退一步处，只有血量池因此致死才执行 {@code kill}。
     */
    public static void strike(Entity axe, Vec3d flight, ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                              Identifier deathReason, Runnable kill) {
        ServerWorld world = victim.getServerWorld();
        BladeStrike.strike(BodyHit
                .of(victim, world.getDamageSources().thrown(axe, killer), killer, deathReason)
                .onProjectile(axe.getPos(), flight, ThrowingAxeRules.DAMAGE)
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                .build(), STAND_IN.get()[0] > 0, kill);
    }
}
