package dev.caecorthus.sparkdlc.client.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.tacz.TaczCrawlControl;
import dev.caecorthus.sparkdlc.compat.tacz.TaczCrawlModes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Client-side stand-up from the prone position of TACZ Refabricated, its "crawl". TACZ keeps the local player's crawl
 * in a client state of its own ({@code LocalPlayerCrawl}) and only tells the server about changes, so the server
 * ending a crawl ({@code compat.tacz.TaczCrawlControl}) does not stand the owner's own client up; {@link #stop} does,
 * through TACZ's public client operator ({@code IClientPlayerGunOperator.crawl(false)}), which also sends TACZ's own
 * "not crawling" message.
 *
 * <p>{@code crawl(false)} is only called while {@code isCrawl()} is true: an older TACZ (0.7.0) sent a message and
 * started its crawl cooldown on every call. That TACZ also refuses to leave during the 10 ticks of that cooldown, so
 * there the local player can stay prone that long after {@link #stop}; callers repeat it every tick. TACZ is optional and is reached by reflection, resolved on first use and fail-open:
 * without TACZ nothing happens, with a TACZ whose seam moved one warning is logged and nothing happens.</p>
 *
 * 客户端让本地玩家从 TACZ Refabricated 的趴下姿态（它的 crawl）起身。TACZ 把本地玩家的趴下保存在它自己的客户端状态里
 * （{@code LocalPlayerCrawl}），只把变化告诉服务端，因此服务端结束趴下（{@code compat.tacz.TaczCrawlControl}）并不会让玩家本人的
 * 客户端起身；{@link #stop} 通过 TACZ 的公开客户端操作接口（{@code IClientPlayerGunOperator.crawl(false)}）做到这一点，它同时会
 * 发出 TACZ 自己的“未趴下”消息。
 *
 * <p>只有 {@code isCrawl()} 为真时才调用 {@code crawl(false)}：旧版 TACZ（0.7.0）每次调用都会发消息并开始趴下冷却。该版本在这
 * 10 刻冷却期间也拒绝退出趴下，因此在它上面调用 {@link #stop} 后本地玩家最多还会趴这么久；调用方每刻都会重复调用。TACZ 是可选模组，
 * 通过反射访问，首次使用时解析，失败即放行：没有 TACZ 时什么都不做；遇到接缝变动的 TACZ 时只记录一次警告，同样什么都不做。</p>
 */
public final class TaczLocalCrawl {
    private static final String OPERATOR_CLASS = "com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator";

    // Set when a call failed, so a broken seam is logged once and then left alone. Client thread.
    // 调用失败后置位，接缝损坏时只记录一次，之后不再尝试。客户端线程。
    private static boolean failed;

    private TaczLocalCrawl() {
    }

    /**
     * Ends the local player's TACZ crawl if it has one; does nothing otherwise, and nothing without TACZ. Client thread.
     * 若本地玩家正处于 TACZ 的趴下状态则结束它；否则什么都不做，没有 TACZ 时也什么都不做。客户端线程。
     */
    public static void stop(ClientPlayerEntity player) {
        Handles h = Handles.INSTANCE;
        if (h == null || failed || player == null || !h.operatorType.isInstance(player)) {
            return;
        }
        try {
            if ((boolean) h.isCrawl.invoke(player)) {
                h.crawl.invoke(player, false);
            }
        } catch (Throwable failure) {
            failed = true;
            SparkDLC.LOGGER.warn("TACZ crawl could not be ended; a prone local player is no longer stood up", failure);
        }
    }

    /**
     * Whether the local world is in a round whose mode forbids TACZ's crawl ({@link TaczCrawlModes}). Client thread.
     * 本地世界是否正处于禁止 TACZ 趴下的模式的对局中（{@link TaczCrawlModes}）。客户端线程。
     */
    public static boolean forbiddenByMode() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world != null && TaczCrawlModes.forbidsCrawl(client.world);
    }

    /** The TACZ seams, resolved when first asked. / TACZ 接缝，首次询问时解析。 */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        // IClientPlayerGunOperator: implemented by the local player when TACZ is installed.
        // IClientPlayerGunOperator：装有 TACZ 时由本地玩家实现。
        final Class<?> operatorType;
        final MethodHandle isCrawl;
        final MethodHandle crawl;

        private Handles() throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            // Not initialised here: finding a handle needs the class, not its static state.
            // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
            this.operatorType = Class.forName(OPERATOR_CLASS, false, TaczLocalCrawl.class.getClassLoader());
            this.isCrawl = lookup.findVirtual(operatorType, "isCrawl", MethodType.methodType(boolean.class))
                    .asType(MethodType.methodType(boolean.class, Object.class));
            this.crawl = lookup.findVirtual(operatorType, "crawl", MethodType.methodType(void.class, boolean.class))
                    .asType(MethodType.methodType(void.class, Object.class, boolean.class));
        }

        private static @Nullable Handles resolve() {
            if (!FabricLoader.getInstance().isModLoaded(TaczCrawlControl.MOD_ID)) {
                return null;
            }
            try {
                return new Handles();
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ local crawl seams not found; a prone local player is not stood up", failure);
                return null;
            }
        }
    }
}
