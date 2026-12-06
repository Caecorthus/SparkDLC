package dev.caecorthus.sparkdlc.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPartHit;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * What a bullet of TACZ Refabricated ({@value #MOD_ID}) hits a player through (owner 2026-12-05: "HitBox 选择用部位血量的
 * Hitbox，而不是原版"). TACZ does not pick through vanilla's {@code ProjectileUtil}: its bullet tests every entity on its
 * path itself ({@code EntityUtil.getHitResult}), a player against its vanilla box moved back by the shooter's ping, and
 * calls a hit a headshot when it lands within a quarter block of eye height. With health mode on
 * ({@link PlayerHitVolumes#usesBodyParts}) a player is instead tested here against its nine body-part boxes, in the
 * poses of the shooter's rewind window ({@link BodyHitboxes#enter}, the window the mod's own guns use): the bullet
 * hits only when its path of this tick really enters a part, a headshot is a hit on the head box, and the part is
 * handed to the body-health pool ({@link BodyDamageService#tellStruckPart}) so the damage lands on the very part the
 * bullet was found to enter. With health mode off, for every other entity and on a client nothing changes.
 *
 * <p>Called only by {@code mixin.compat.tacz.TaczBulletBodyPartHitMixin}, on the server thread. TACZ is optional and
 * not on the compile classpath: its result type is built through one handle, resolved on first use and fail-open
 * (without it TACZ keeps its own test and one warning is logged).</p>
 *
 * TACZ Refabricated（{@value #MOD_ID}）的子弹依据什么命中玩家（所有者 2026-12-05：“HitBox 选择用部位血量的 Hitbox，而不是
 * 原版”）。TACZ 不经过原版的 {@code ProjectileUtil} 选靶：它的子弹自行检测路径上的每个实体（{@code EntityUtil.getHitResult}），
 * 玩家按“依射手延迟回退的原版碰撞箱”检测，命中点位于眼睛高度上下四分之一格之内即算爆头。健康模式开启时
 * （{@link PlayerHitVolumes#usesBodyParts}），玩家改在这里按其九个身体部位箱体检测，取射手回溯窗口内的各个姿态
 * （{@link BodyHitboxes#enter}，即本模组自己的枪所用的窗口）：只有当子弹这一刻的路径真正进入某个部位时才算命中，爆头即命中
 * 头部箱体，并把该部位交给部位血量池（{@link BodyDamageService#tellStruckPart}），使伤害正好落在子弹被判定进入的那个部位。
 * 健康模式关闭时、对其他实体以及在客户端，一切保持原样。
 *
 * <p>只由 {@code mixin.compat.tacz.TaczBulletBodyPartHitMixin} 在服务端线程调用。TACZ 是可选模组，不在编译类路径上：它的结果
 * 类型通过一个句柄构造，首次使用时解析，失败即放行（没有它时 TACZ 保留自己的检测，并只记录一次警告）。</p>
 */
public final class TaczBulletHits {
    public static final String MOD_ID = "tacz";
    private static final String RESULT_CLASS = "com.tacz.guns.entity.EntityKineticBullet$EntityResult";
    /**
     * How much farther TACZ's entity lookup around a bullet's path must reach so it finds a player whose body lies
     * outside its vanilla box (a crawling or sleeping one; see {@code BodyPartRayPicks}): the lookup keeps an entity
     * whose vanilla box meets it, and a prone body lies about 1.4 blocks beyond that box.
     * TACZ 围绕子弹路径的实体查找需要多伸出多远，才能找到身体位于原版碰撞箱之外的玩家（爬行或睡觉；见
     * {@code BodyPartRayPicks}）：该查找保留原版碰撞箱与之相交的实体，而趴下的身体约躺出该碰撞箱 1.4 格。
     */
    private static final double BODY_REACH = 2.0;

    // Set when building a result failed, so a broken seam is logged once and TACZ's own test is left alone after.
    // 构造结果失败后置位：接缝损坏时只记录一次，之后保留 TACZ 自己的检测。服务端线程。
    private static boolean failed;

    private TaczBulletHits() {
    }

    /**
     * Whether a bullet's test of {@code target} is answered by {@link #hit} instead of TACZ's own: a player on the
     * server, health mode on, the result type resolved. / 子弹对 {@code target} 的检测是否由 {@link #hit} 而非 TACZ
     * 自己的逻辑回答：服务端的玩家、健康模式开启、结果类型已解析。
     */
    public static boolean applies(Entity target) {
        return target instanceof ServerPlayerEntity && !failed && Handles.INSTANCE != null
                && PlayerHitVolumes.usesBodyParts(target.getWorld());
    }

    /**
     * TACZ's {@code EntityResult} for {@code bullet} flying {@code start → end} this tick, or null when that path
     * enters no part of {@code target} (a miss, exactly as TACZ's own null). Call only when {@link #applies}.
     * {@code bullet} 这一刻沿 {@code start → end} 飞行时 TACZ 的 {@code EntityResult}；该路径没有进入 {@code target} 的任何
     * 部位时为 null（未命中，与 TACZ 自己返回的 null 含义相同）。仅在 {@link #applies} 为真时调用。
     */
    public static @Nullable Object hit(ProjectileEntity bullet, ServerPlayerEntity target, Vec3d start, Vec3d end) {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return null;
        }
        ServerPlayerEntity shooter = bullet.getOwner() instanceof ServerPlayerEntity owner ? owner : null;
        // A path that begins inside the body is no hit, as with TACZ's own box. / 起点位于身体内部的路径不算命中，与 TACZ 自己的碰撞箱检测一致。
        BodyPartHit hit = BodyHitboxes.enter(shooter, target, start, end);
        if (hit == null) {
            return null;
        }
        Object result;
        try {
            result = h.result.invoke((Entity) target, hit.point(), hit.part() == BodyPart.HEAD);
        } catch (Throwable failure) {
            failed = true;
            SparkDLC.LOGGER.warn("TACZ's bullet hit result could not be built; its bullets hit players through"
                    + " the vanilla box again", failure);
            return null;
        }
        BodyDamageService.tellStruckPart(bullet, target, hit.part());
        return result;
    }

    /**
     * The margin of TACZ's entity lookup around {@code bullet}'s path: {@code reach} as TACZ wrote it, grown by
     * {@link #BODY_REACH} where players are hit through their part boxes. Every entity the wider lookup adds is still
     * tested exactly, a player against its parts and anything else against its own box.
     * TACZ 围绕 {@code bullet} 路径的实体查找余量：TACZ 原本的 {@code reach}；在玩家按部位箱体命中的世界里再加
     * {@link #BODY_REACH}。更宽的查找多找到的每个实体仍会被精确检测：玩家按其部位，其他实体按自身碰撞箱。
     */
    public static double lookupReach(ProjectileEntity bullet, double reach) {
        return !bullet.getWorld().isClient() && !failed && Handles.INSTANCE != null
                && PlayerHitVolumes.usesBodyParts(bullet.getWorld()) ? reach + BODY_REACH : reach;
    }

    /** The TACZ seam, resolved when first asked. / TACZ 接缝，首次询问时解析。 */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        // new EntityResult(Entity entity, Vec3d hitVec, boolean headshot)
        final MethodHandle result;

        private Handles() throws ReflectiveOperationException {
            // Not initialised here: finding a handle needs the class, not its static state.
            // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
            Class<?> type = Class.forName(RESULT_CLASS, false, TaczBulletHits.class.getClassLoader());
            this.result = MethodHandles.publicLookup()
                    .findConstructor(type, MethodType.methodType(void.class, Entity.class, Vec3d.class, boolean.class))
                    .asType(MethodType.methodType(Object.class, Entity.class, Vec3d.class, boolean.class));
        }

        private static @Nullable Handles resolve() {
            if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
                return null;
            }
            try {
                return new Handles();
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ's bullet hit result not found; its bullets hit players through the"
                        + " vanilla box", failure);
                return null;
            }
        }
    }
}
