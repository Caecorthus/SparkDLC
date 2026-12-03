package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * One hitscan gun shot on the body-health pool, for a gun whose own receiver has already decided that a player was
 * hit (Wathe's revolver and derringer, the Niko burst, NoellesRoles' Demon Hunter pistol). Server only; the one role
 * it names is the Saint, whose shot stays off the pool ({@link #poolApplies}). The gun keeps its targeting, its
 * vetoes, its ammo, sound and cooldown; where it used to call {@code GameFunctions.killPlayer} it asks
 * {@link #poolApplies} and, where the pool applies, lands a hit built here with that very call as the kill
 * ({@link #land}). Where the pool does not apply (health mode off, a victim outside the round, a stand-in target, a
 * Saint's shot) the gun runs its kill call unchanged.
 *
 * <p>A shot is the shooter's: the hit's killer is the shooter, its death reason is the gun's own object, the source
 * is a player attack of the shooter (armour applies), the origin is the shooter's eyes (the Democracy Shield's front
 * and the Rys-T read it), and a shot that lands shows the vanilla hurt with an attacker-less source, as a stab does.
 * No pierce, no shield is ignored: every immunity and shield of the pool answers a shot as it answers any hit.</p>
 *
 * 部位血量池上的一次即时射线枪击，用于自身接收器已经判定击中了某名玩家的枪（Wathe 的左轮与德林加、Niko 连射、NoellesRoles 的
 * 猎魔枪）。仅服务端；唯一涉及的职业是圣徒，她的一枪不进入血量池（{@link #poolApplies}）。枪保留自己的选目标、否决、弹药、
 * 音效与冷却；原先调用 {@code GameFunctions.killPlayer} 的地方先询问 {@link #poolApplies}，血量池适用时改为落下在此构造的一击，
 * 并把那次调用本身作为击杀传入（{@link #land}）。血量池不适用时（血量模式关闭、受害者不在对局中、替身目标、圣徒的一枪），枪原样
 * 执行自己的击杀调用。
 *
 * <p>一枪归射手：这一击的凶手是射手，死因是枪自己的那个对象，来源是射手的玩家攻击（计入护甲），来源位置是射手的眼睛（民主盾牌
 * 的正面判定与 Rys-T 都会读取），落下的一枪以无攻击者的来源表现原版受击，与刺击相同。不穿透、不无视任何护盾：血量池的每项免疫与
 * 护盾都像对待任何受击一样回答一枪。</p>
 */
public final class GunBodyShot {
    private GunBodyShot() {
    }

    /**
     * Whether a shot of {@code shooter} at {@code victim}, whose kill call would name {@code deathReason}, is settled
     * on the pool: the pool applies to the victim, the shot did not reach the victim through a stand-in
     * ({@code standIn}: a Raven Form crow resolved to its owner), whose outcome stays the outright kill it always was
     * (the knife's precedent), and it is not a Saint's shot. A Saint's gun never kills and every hit of it roots and
     * makes the victim glow (owner 2026-11-28); that lives in the kill call itself
     * ({@code SaintGunShotService.isNonLethalShot}, {@code GameFunctionsSaintGunShotMixin}), after every veto and
     * protection, so her shot keeps that kill call as it was and never damages the pool.
     * Every gun on the pool whose kill names a reason that rule covers ({@code SaintRules.isGunDeathReason}) asks
     * this, with {@code standIn} false where it settles stand-ins itself: besides the guns above, the M1903A4 and
     * M16A4, the AXMC, the double-barrel, the Bandit's revolver and the Serial Killer's pistols.
     * {@code shooter} 射向 {@code victim}、其击杀调用会给出 {@code deathReason} 的一枪是否在血量池上结算：血量池适用于受害者；
     * 这一枪不是经由替身命中（{@code standIn}：被解析为其主人的化鸦乌鸦）——经由替身的一枪保持一直以来的直接击杀（沿用小刀的
     * 先例）；且不是圣徒的一枪。圣徒的枪永不杀人，每次命中都让受害者被禁锢并发光（所有者 2026-11-28）；这一效果位于击杀调用
     * 本身之中（{@code SaintGunShotService.isNonLethalShot}、{@code GameFunctionsSaintGunShotMixin}），在所有否决与保护之后，
     * 因此她的一枪保持原有的击杀调用，从不伤及血量池。
     * 凡是在血量池上、击杀所给死因属于该规则（{@code SaintRules.isGunDeathReason}）的枪都询问本方法，自行处理替身的地方传入
     * {@code standIn} 为 false：除上述枪械外，还有 M1903A4 与 M16A4、AXMC、双管猎枪、劫匪的左轮与连环杀手的手枪。
     */
    public static boolean poolApplies(ServerPlayerEntity victim, ServerPlayerEntity shooter, Identifier deathReason,
                                      boolean standIn) {
        // The one gate of the attack core; the Saint's shot is one of its registered pool exclusions (2026-12-03).
        // Kept for its callers until they strike through Attacks.strike. / 攻击核心唯一的关口；圣徒的一枪是其已注册的血量池
        // 排除规则之一（2026-12-03）。在调用方改为经 Attacks.strike 出手之前保留。
        return !standIn && Attacks.landsOnPool(victim, shooter, deathReason);
    }

    /**
     * Whether the entity behind a shot payload's raw target id is a stand-in for {@code victim}: the receiver's
     * target lookup resolved it to another entity (today a Raven Form crow resolved to its owner).
     * 枪击数据包原始目标 id 对应的实体是否是 {@code victim} 的替身：接收器的目标查找把它解析成了另一个实体（目前为被解析为其主人的
     * 化鸦乌鸦）。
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
     * part is resolved along that same look, never along a turn made since.
     * 击杀处只知道射手与受害者的一枪（目标由客户端选定并发送其 id）：射手视线击中的部位；{@code rewind} 时按射手做延迟补偿
     * （{@link BodyHit.Builder#onLook}）；不 {@code rewind} 时（并非由客户端瞄准的一枪，例如支配者的强制开枪，由服务端按当前
     * 姿态瞄准）以服务端选靶所投射的视线对受害者的当前姿态求解：{@code ProjectileUtil.getCollision} 读取 tick 插值 0 处（上一刻）
     * 的视线，因此部位也沿这同一视线求解，绝不沿此后的转向求解。
     */
    public static BodyHit onLook(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason,
                                 float amount, boolean rewind) {
        if (rewind) {
            return builder(shooter, victim, deathReason).onLook(shooter, amount).build();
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
    public static BodyHit along(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier deathReason,
                                float amount, Vec3d start, Vec3d end) {
        return builder(shooter, victim, deathReason).onRay(null, start, end, amount).build();
    }

    /**
     * Lands {@code hit} ({@code BodyDamageService.land}) with the gun's own kill call as {@code kill}, and tells the
     * Wathe receiver's deferred punishment what became of it ({@link WatheGunPunishments}). Not gated: the caller
     * asks {@link #poolApplies} first.
     * 以枪自己的击杀调用作为 {@code kill} 落下 {@code hit}（{@code BodyDamageService.land}），并把结局告知 Wathe 接收器被推迟的
     * 惩罚（{@link WatheGunPunishments}）。不做开关判断：调用方先询问 {@link #poolApplies}。
     */
    public static AttackOutcome land(BodyHit hit, Runnable kill) {
        AttackOutcome outcome = BodyDamageService.land(hit, kill);
        WatheGunPunishments.landed(hit.victim(), outcome);
        return outcome;
    }

    private static BodyHit.Builder builder(ServerPlayerEntity shooter, ServerPlayerEntity victim,
                                           Identifier deathReason) {
        ServerWorld world = victim.getServerWorld();
        return BodyHit.of(victim, world.getDamageSources().playerAttack(shooter), shooter, deathReason)
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()));
    }
}
