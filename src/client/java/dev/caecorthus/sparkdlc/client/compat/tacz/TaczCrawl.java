package dev.caecorthus.sparkdlc.client.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Standing up from TACZ Refabricated's prone position. Two ways out were closed:
 *
 * <ul>
 * <li><b>Releasing the crawl key.</b> Hold-to-crawl is TACZ's default, and upstream ends the crawl in a per-tick check
 * of the key ({@code CrawlKey.onCrawlHoldingInput}). The Fabric port has that method but never registers it, so
 * letting go of the key did nothing. It is run here at the end of every client tick, as upstream does.</li>
 * <li><b>Jumping.</b> TACZ ends a crawl while the player's jump input is set. On a map that forbids jumping Wathe
 * reports the jump key as not pressed, so the input never was. The jump key is let through while the local player is
 * prone ({@link ShouldAllowSuppressedKey}); Wathe still takes the jump itself away (jump strength, and the cancelled
 * jump on the server), so the key only stands the player up.</li>
 * </ul>
 *
 * <p>TACZ is optional and is reached by reflection, resolved on first use and fail-open: with a TACZ whose seams
 * moved, a warning is logged once and the piece does nothing.</p>
 *
 * 从 TACZ Refabricated 的趴下姿态起身。原先有两条出路被堵死：
 *
 * <ul>
 * <li><b>松开趴下键。</b>“按住趴下”是 TACZ 的默认设置，上游靠每刻检查按键（{@code CrawlKey.onCrawlHoldingInput}）来结束趴下。
 * Fabric 移植版保留了这个方法却从未注册，因此松开按键毫无反应。这里按上游的做法，在每个客户端刻结束时执行它。</li>
 * <li><b>跳跃。</b>玩家的跳跃输入置位时 TACZ 会结束趴下。在禁止跳跃的地图上，Wathe 把跳跃键报告为未按下，于是该输入永远不会
 * 置位。本地玩家趴下期间放行跳跃键（{@link ShouldAllowSuppressedKey}）；Wathe 仍会拿掉跳跃本身（跳跃力度，以及服务端取消的
 * 跳跃），所以这个键只会让玩家起身。</li>
 * </ul>
 *
 * <p>TACZ 是可选模组，通过反射访问，首次使用时解析，失败即关闭：遇到接缝变动的 TACZ 时只记录一次警告，该部分不再起作用。</p>
 */
public final class TaczCrawl {
    public static final String MOD_ID = "tacz";
    private static final String CRAWL_KEY_CLASS = "com.tacz.guns.client.input.CrawlKey";
    private static final String OPERATOR_CLASS = "com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator";

    private static boolean resolved;
    private static MethodHandle holdCheck;
    private static Class<?> operatorType;
    private static MethodHandle isCrawl;

    private TaczCrawl() {
    }

    /**
     * Registers both ways out; nothing is registered without TACZ.
     * 注册两条出路；没有 TACZ 时什么都不注册。
     */
    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(TaczCrawl::endTick);
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return client.player != null && keyBinding == client.options.jumpKey && isProne(client);
        });
    }

    /**
     * The held-key check, then the stand-up in a round without prone (owner 2026-12-07, {@code compat.tacz.
     * TaczCrawlModes}): a crawl that was on when the round started, or that slipped past the refused key, ends here.
     * 先做按住键检查，再在不能趴下的对局中让玩家起身（所有者 2026-12-07，{@code compat.tacz.TaczCrawlModes}）：开局时已有的
     * 趴下，或绕过了被拒按键的趴下，在这里结束。
     */
    private static void endTick(MinecraftClient client) {
        checkHeldKey(client);
        if (client.player != null && TaczLocalCrawl.forbiddenByMode()) {
            TaczLocalCrawl.stop(client.player);
        }
    }

    private static void checkHeldKey(MinecraftClient client) {
        resolve();
        if (holdCheck == null || client.player == null) {
            return;
        }
        try {
            holdCheck.invoke(client);
        } catch (Throwable failure) {
            holdCheck = null;
            SparkDLC.LOGGER.warn("TACZ crawl key check failed; releasing the key no longer ends a crawl", failure);
        }
    }

    /** Whether the local player is prone by TACZ's own state. / 按 TACZ 自己的状态，本地玩家是否正趴着。 */
    private static boolean isProne(MinecraftClient client) {
        resolve();
        if (isCrawl == null || !operatorType.isInstance(client.player)) {
            return false;
        }
        try {
            return (boolean) isCrawl.invoke(client.player);
        } catch (Throwable failure) {
            isCrawl = null;
            SparkDLC.LOGGER.warn("TACZ crawl state could not be read; the jump key no longer ends a crawl", failure);
            return false;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            holdCheck = lookup.findStatic(Class.forName(CRAWL_KEY_CLASS), "onCrawlHoldingInput",
                    MethodType.methodType(void.class, MinecraftClient.class));
        } catch (ReflectiveOperationException | LinkageError failure) {
            SparkDLC.LOGGER.warn("TACZ crawl key check not found; releasing the key will not end a crawl", failure);
        }
        try {
            operatorType = Class.forName(OPERATOR_CLASS);
            isCrawl = lookup.findVirtual(operatorType, "isCrawl", MethodType.methodType(boolean.class))
                    .asType(MethodType.methodType(boolean.class, Object.class));
        } catch (ReflectiveOperationException | LinkageError failure) {
            SparkDLC.LOGGER.warn("TACZ crawl state not found; the jump key will not end a crawl", failure);
        }
    }
}
