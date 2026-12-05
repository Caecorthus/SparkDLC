package dev.caecorthus.sparkdlc.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Server-side stand-up from the prone position of TACZ Refabricated ({@value #MOD_ID}), its "crawl": a
 * feature that must not be used prone calls {@link #stop} for the entity while its own state lasts (the static rope
 * does, every tick a player is clipped on).
 *
 * <p>Only TACZ's public operator API is used ({@code IGunOperator.crawl(false)}, which every living entity implements
 * through TACZ's own mixin): leaving is never refused by TACZ, and it clears the forced swimming pose itself. TACZ is
 * optional and not on the compile classpath, so the method is reached by reflection, resolved on first use and
 * fail-open: without TACZ nothing happens, and with a TACZ whose seam moved one warning is logged and nothing happens.
 * The owner's client keeps its own crawl state ({@code LocalPlayerCrawl}) and is handled on the client
 * ({@code client.compat.tacz.TaczLocalCrawl}); this side is the authority and the backstop.</p>
 *
 * 服务端让实体从 TACZ Refabricated（{@value #MOD_ID}）的趴下姿态（它的 crawl）起身：不允许趴着使用的功能，在自身状态持续
 * 期间为该实体调用 {@link #stop}（静力绳在玩家扣绳的每一刻都会调用）。
 *
 * <p>只使用 TACZ 的公开操作接口（{@code IGunOperator.crawl(false)}，TACZ 通过自己的 mixin 让所有生物实体实现它）：TACZ 从不拒绝
 * 退出趴下，并会自行清除强制的游泳姿态。TACZ 是可选模组，不在编译类路径上，因此通过反射访问，首次使用时解析，失败即放行：没有 TACZ
 * 时什么都不做；遇到接缝变动的 TACZ 时只记录一次警告，同样什么都不做。玩家本人的客户端另有自己的趴下状态
 * （{@code LocalPlayerCrawl}），由客户端处理（{@code client.compat.tacz.TaczLocalCrawl}）；这一端是权威与兜底。</p>
 */
public final class TaczCrawlControl {
    public static final String MOD_ID = "tacz";
    private static final String OPERATOR_CLASS = "com.tacz.guns.api.entity.IGunOperator";

    // Set when a call failed, so a broken seam is logged once and then left alone. Server thread.
    // 调用失败后置位，接缝损坏时只记录一次，之后不再尝试。服务端线程。
    private static boolean failed;

    private TaczCrawlControl() {
    }

    /**
     * Ends the entity's TACZ crawl if it has one; does nothing otherwise, and nothing without TACZ. Server thread.
     * 若该实体正处于 TACZ 的趴下状态则结束它；否则什么都不做，没有 TACZ 时也什么都不做。服务端线程。
     */
    public static void stop(LivingEntity entity) {
        Handles h = Handles.INSTANCE;
        if (h == null || failed || entity == null || !h.operatorType.isInstance(entity)) {
            return;
        }
        try {
            h.crawl.invoke(entity, false);
        } catch (Throwable failure) {
            failed = true;
            SparkDLC.LOGGER.warn("TACZ crawl could not be ended; a prone player is no longer stood up", failure);
        }
    }

    /** The TACZ seam, resolved when first asked. / TACZ 接缝，首次询问时解析。 */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        // IGunOperator: implemented by every LivingEntity when TACZ is installed. / IGunOperator：装有 TACZ 时所有生物实体都实现它。
        final Class<?> operatorType;
        final MethodHandle crawl;

        private Handles() throws ReflectiveOperationException {
            // Not initialised here: finding a handle needs the class, not its static state.
            // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
            this.operatorType = Class.forName(OPERATOR_CLASS, false, TaczCrawlControl.class.getClassLoader());
            this.crawl = MethodHandles.publicLookup()
                    .findVirtual(operatorType, "crawl", MethodType.methodType(void.class, boolean.class))
                    .asType(MethodType.methodType(void.class, Object.class, boolean.class));
        }

        private static @Nullable Handles resolve() {
            if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
                return null;
            }
            try {
                return new Handles();
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ crawl seam not found; a prone player is not stood up", failure);
                return null;
            }
        }
    }
}
