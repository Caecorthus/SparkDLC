package dev.caecorthus.sparkdlc.item.m1903a4;

import dev.caecorthus.sparkdlc.net.M1903A4FireC2SPayload;
import dev.doctor4t.wathe.index.WatheParticles;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Server-authoritative M1903A4 fire (owner 2026-12-05: the left click fires, the right click only raises the scope).
 * The client sends only {@code sparkdlc:fire_m1903a4} with its press-time aim, trusted for direction only (the AXMC's
 * and the Death Ray's rule); this service re-checks everything through the rifle's one gate
 * ({@link M1903A4Combat#decide}) and then runs the accepted shot the bow release used to run, in the same order. The
 * rifle does not have to be raised: a shot from the hip is a shot. Fabric runs play-payload receivers on the server
 * thread, behind the payload guards of {@code config/payload-policy/actions.tsv} (safe time, stun, daze, Seeker and
 * Rift sessions, Knight duel seal), so no extra hand-off is needed.
 * 服务端权威的 M1903A4 开火（所有者 2026-12-05：左键开火，右键只负责举镜）。客户端只发送带按下瞬间朝向的
 * {@code sparkdlc:fire_m1903a4}，朝向只被信任于方向（与 AXMC、死光同一规则）；本服务经步枪唯一的门槛
 * （{@link M1903A4Combat#decide}）复核一切，然后按原顺序执行从前由松手执行的那套被接受射击流程。不要求步枪已举起：腰射
 * 也是一次射击。Fabric 在服务端线程上执行游戏数据包接收器，位于 {@code config/payload-policy/actions.tsv} 的数据包拦截
 * （安全时间、眩晕、饕餮眩晕、搜寻者与裂隙会话、骑士决斗封印）之后，因此无需额外切换线程。
 */
public final class M1903A4FireService {
    private static boolean registered;

    private M1903A4FireService() {
    }

    /**
     * Registers the C2S payload type and its server receiver, once. Called from the Sniper's hub
     * ({@code SniperFeatureService#register()}), which the common initializer runs on both sides: the client needs the
     * type to send, the server to decode. It registers no event listener, so it changes no listener order.
     * 注册 C2S 数据包类型及其服务端接收器，仅一次。由狙击手的注册中心（{@code SniperFeatureService#register()}）调用，后者在
     * 两端的通用初始化器中运行：客户端需要该类型才能发送，服务端需要它才能解码。这里不注册任何事件监听器，因此不改变监听器顺序。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(M1903A4FireC2SPayload.ID, M1903A4FireC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(M1903A4FireC2SPayload.ID,
                (payload, context) -> fire(context.player(), payload));
    }

    /**
     * One fire intent. The rifle must be the shooter's main-hand stack and the gate must say FIRE (a living participant
     * of an ACTIVE round, not held by another authority, no trait block, no running item cooldown, a round loaded);
     * every refusal is silent and spends nothing: no round, no cooldown, no sound. An accepted shot first takes the
     * payload's aim, then spends the round and writes the cooldown before anything else, so nothing later (a kill, a
     * retaliation) can undo or repeat it. Public so game tests can call the receiver's body.
     * 一次开火意图。步枪必须是射手的主手物品堆，且门槛必须给出 FIRE（ACTIVE 对局中存活的参与者、未被其他机制控制、没有词条
     * 阻止、物品冷却未在运行、已装弹）；所有拒绝都静默且不消耗任何东西：不耗弹、不进入冷却、不出声。被接受的射击先采用载荷的
     * 朝向，随后最先耗弹并写入冷却，之后的任何事（击杀、反噬）都无法撤销或重复它。设为 public 以便游戏测试调用接收器本体。
     */
    public static void fire(ServerPlayerEntity shooter, M1903A4FireC2SPayload payload) {
        if (shooter == null || payload == null) {
            return;
        }
        ItemStack rifle = shooter.getMainHandStack();
        if (!(rifle.getItem() instanceof M1903A4Item)
                || M1903A4Combat.decide(shooter, rifle, Hand.MAIN_HAND) != M1903A4Rules.Decision.FIRE) {
            return;
        }
        if (payload.hasAim()) {
            aim(shooter, payload.yaw(), payload.pitch());
        }
        M1903A4Item.popRound(rifle);
        M1903A4Cooldowns.shot(shooter);
        Vec3d muzzle = M1903A4Item.muzzle(shooter);
        shooter.getServerWorld().spawnParticles(
                WatheParticles.GUNSHOT, muzzle.x, muzzle.y, muzzle.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        M1903A4Gunplay.onFired(shooter);
        M1903A4Combat.fire(shooter, rifle);
    }

    /**
     * Turns the shooter's server rotation to the payload's aim (yaw wrapped, pitch clamped to straight up and down,
     * head yaw too, which is what a living entity's look vector reads). The attack key is handled before that tick's
     * rotation packet, so without this the shot would leave along a rotation about a tick old; and the whole hitscan
     * ({@link M1903A4Combat#fireRifle}, {@code ControlExpertTaserTargeting.findTarget}, {@link M1903A4Item#muzzle})
     * reads {@code shooter.getRotationVec}, so the rotation is set once here instead of threading a direction through
     * every seam. It is the very rotation the client's own look packet delivers a moment later, so nothing is
     * invented and nothing has to be sent back. A payload without aim (NaN) fires along the server rotation as it is.
     * 把射手的服务端朝向转到载荷的朝向（偏航取模、俯仰限制在正上与正下之间，同时设置头部偏航，生物的视线向量读取的正是它）。
     * 攻击键先于该刻的朝向数据包处理，不这样做子弹就会沿着大约一刻之前的朝向射出；而整条即时射线
     * （{@link M1903A4Combat#fireRifle}、{@code ControlExpertTaserTargeting.findTarget}、{@link M1903A4Item#muzzle}）读取的
     * 都是 {@code shooter.getRotationVec}，因此只在这里设置一次朝向，而不是把方向穿过每一个接缝。这正是客户端自己的朝向数据包
     * 稍后送达的那个朝向，因此没有凭空捏造任何东西，也无需回传。不带朝向（NaN）的载荷沿服务端当前朝向开火。
     */
    private static void aim(ServerPlayerEntity shooter, float yaw, float pitch) {
        float wrappedYaw = MathHelper.wrapDegrees(yaw);
        shooter.setYaw(wrappedYaw);
        shooter.setHeadYaw(wrappedYaw);
        shooter.setPitch(MathHelper.clamp(pitch, -90.0F, 90.0F));
    }
}
