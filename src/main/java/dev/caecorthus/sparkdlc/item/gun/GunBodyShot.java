package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.health.BodyHit;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * One hitscan gun shot as an attack, for a gun whose own receiver has already decided that a player was hit (Wathe's
 * revolver and derringer, the Niko burst, NoellesRoles' Demon Hunter pistol, the Savior's, the Bandit's and the Serial
 * Killer's pistols). Server only; it names no role. The gun keeps its targeting, its vetoes, its ammo, sound and
 * cooldown; where it used to call {@code GameFunctions.killPlayer} it builds its shot here, declares on it what the
 * shot costs or earns, and strikes it through {@code attack.api.Attacks.strike} with that very call as the kill: the
 * one entry point picks the landing (the body-health pool where it covers the victim, the classic kill elsewhere), so
 * no gun branches on the mode (2026-12-03, mode parity). A shot that reached its victim through a stand-in (a Raven
 * Form crow resolved to its owner, {@link #isStandIn}) is built {@code outright}, which keeps it the kill it always
 * was in both modes.
 *
 * <p>A shot is the shooter's: the hit's killer is the shooter, its death reason is the gun's own object, the source
 * is a player attack of the shooter (armour applies), the origin is the shooter's eyes (the Democracy Shield's front
 * and the Rys-T read it), and a shot that lands on the pool shows the hit's default vanilla hurt as a stab does: the hurt
 * packet with an attacker-less source, the camera tilt towards the shooter's eyes, the hurt sound for everybody
 * around ({@code health.BodyHurt}). No pierce unless the gun declares one.</p>
 *
 * 作为一次攻击的即时射线枪击，用于自身接收器已经判定击中了某名玩家的枪（Wathe 的左轮与德林加、Niko 连射、NoellesRoles 的猎魔枪、
 * 救世主、强盗与连环杀手的手枪）。仅服务端；不涉及任何职业。枪保留自己的选目标、否决、弹药、音效与冷却；原先调用
 * {@code GameFunctions.killPlayer} 的地方改为在此构造它的一枪，在其上声明这一枪的代价或收益，并以那次调用本身作为击杀、经
 * {@code attack.api.Attacks.strike} 出手：由唯一的入口选择落地方式（血量池覆盖受害者时落在血量池上，其余情况为原模式击杀），因此没有
 * 任何枪按模式分支（2026-12-03，模式互通）。经由替身命中受害者的一枪（被解析为其主人的化鸦乌鸦，{@link #isStandIn}）以
 * {@code outright} 构造，使它在两种模式下都保持一贯的击杀。
 *
 * <p>一枪归射手：这一击的凶手是射手，死因是枪自己的那个对象，来源是射手的玩家攻击（计入护甲），来源位置是射手的眼睛（民主盾牌
 * 的正面判定与 Rys-T 都会读取），落到血量池上的一枪与刺击一样表现受击默认的原版受击：使用无攻击者来源的受击数据包，镜头朝射手的眼睛倾斜，给周围每个人的
 * 受击音（{@code health.BodyHurt}）。除非枪自己声明，否则不穿透。</p>
 */
public final class GunBodyShot {
    private GunBodyShot() {
    }

    /**
     * Whether the entity behind a shot payload's raw target id is a stand-in for {@code victim}: the receiver's
     * target lookup resolved it to another entity (today a Raven Form crow resolved to its owner). Such a shot is
     * built {@code outright}.
     * 枪击数据包原始目标 id 对应的实体是否是 {@code victim} 的替身：接收器的目标查找把它解析成了另一个实体（目前为被解析为其主人的
     * 化鸦乌鸦）。这样的一枪以 {@code outright} 构造。
     */
    public static boolean isStandIn(ServerPlayerEntity shooter, int targetId, ServerPlayerEntity victim) {
        return shooter.getServerWorld().getEntityById(targetId) != victim;
    }

    /**
     * A shot whose kill site knows only shooter and victim (the client picked the target and sent its id): the part
     * the shooter's look strikes, lag-compensated for the shooter when {@code rewind}
     * ({@link BodyHit.Builder#onLook}); without {@code rewind} (a shot no client aimed, e.g. the Dominator's forced
     * shot, aimed by the server on the current poses) the look the server's pick cast against the victim's current
     * pose: {@code ProjectileUtil.getCollision} reads the look at tick delta 0 (the previous tick's rotation), so the
     * part is resolved along that same look, never along a turn made since. The caller adds what the shot declares
     * and builds it.
     * 击杀处只知道射手与受害者的一枪（目标由客户端选定并发送其 id）：射手视线击中的部位；{@code rewind} 时按射手做延迟补偿
     * （{@link BodyHit.Builder#onLook}）；不 {@code rewind} 时（并非由客户端瞄准的一枪，例如支配者的强制开枪，由服务端按当前
     * 姿态瞄准）以服务端选靶所投射的视线对受害者的当前姿态求解：{@code ProjectileUtil.getCollision} 读取 tick 插值 0 处（上一刻）
     * 的视线，因此部位也沿这同一视线求解，绝不沿此后的转向求解。调用方加上这一枪声明的内容后自行构造。
     */
    public static BodyHit.Builder onLook(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason,
                                         float amount, boolean rewind) {
        if (rewind) {
            return shot(shooter, victim, deathReason).onLook(shooter, amount);
        }
        Vec3d eyes = shooter.getEyePos();
        double reach = eyes.distanceTo(victim.getBoundingBox().getCenter())
                + victim.getBoundingBox().getAverageSideLength() * 2.0 + 2.0;
        return along(shooter, victim, deathReason, amount, eyes,
                eyes.add(shooter.getRotationVec(0.0F).multiply(reach)));
    }

    /**
     * A shot along a ray the server itself cast ({@code start → end}, e.g. the Niko burst's own collision), against
     * the victim's current pose: nothing is rewound, as nothing was for the targeting.
     * 沿服务端自己投射的射线（{@code start → end}，例如 Niko 连射自己的碰撞检测）的一枪，对受害者的当前姿态求解：瞄准时没有回溯，
     * 这里也不回溯。
     */
    public static BodyHit.Builder along(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason,
                                        float amount, Vec3d start, Vec3d end) {
        return shot(shooter, victim, deathReason).onRay(null, start, end, amount);
    }

    /**
     * The shot of {@code shooter} at {@code victim} that kills with {@code deathReason}, its damage not set yet
     * ({@link BodyHit.Builder#onLook}, {@link BodyHit.Builder#onRay}, {@link BodyHit.Builder#onEachPart}): the
     * shooter's player attack as its source, the shooter as its killer. / {@code shooter} 射向 {@code victim}、以
     * {@code deathReason} 击杀的一枪，尚未设定伤害（{@link BodyHit.Builder#onLook}、{@link BodyHit.Builder#onRay}、
     * {@link BodyHit.Builder#onEachPart}）：来源为射手的玩家攻击，凶手为射手。
     */
    public static BodyHit.Builder shot(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason) {
        ServerWorld world = victim.getServerWorld();
        return BodyHit.of(victim, world.getDamageSources().playerAttack(shooter), shooter, deathReason);
    }
}
