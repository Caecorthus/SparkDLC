package dev.caecorthus.sparkdlc.client.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.tacz.TaczCrawlControl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Whether the local player is aiming down the sights of a TACZ Refabricated gun, and at what magnification. TACZ keeps
 * the local player's aim in a client state of its own ({@code LocalPlayerAim}); it is read through TACZ's public client
 * operator ({@code IClientPlayerGunOperator.isAim()} and {@code getClientAimingProgress}) and the gun item
 * ({@code IGun.getAimingZoom}, the zoom TACZ's own world FOV uses: the scope attachment's current zoom, else the
 * gun's iron-sight zoom). Read only: nothing here starts, ends or changes an aim, and nothing is sent.
 *
 * <p>TACZ is optional and is reached by reflection, resolved on first use and fail-open: without TACZ the answer is
 * "not aiming", with a TACZ whose seam moved one warning is logged and the answer stays "not aiming".</p>
 *
 * 本地玩家是否正在用 TACZ Refabricated 的枪械举枪瞄准，以及瞄准倍率。TACZ 把本地玩家的瞄准保存在它自己的客户端状态里
 * （{@code LocalPlayerAim}）；这里通过 TACZ 的公开客户端操作接口（{@code IClientPlayerGunOperator.isAim()} 与
 * {@code getClientAimingProgress}）和枪械物品（{@code IGun.getAimingZoom}，即 TACZ 自己的世界 FOV 所用的倍率：瞄具配件当前的
 * 倍率，没有时为枪械机瞄的倍率）读取。只读：这里不会开始、结束或改变瞄准，也不发送任何内容。
 *
 * <p>TACZ 是可选模组，通过反射访问，首次使用时解析，失败即放行：没有 TACZ 时回答“未瞄准”；遇到接缝变动的 TACZ 时只记录一次
 * 警告，同样回答“未瞄准”。</p>
 */
public final class TaczLocalAim {
    /** {@link #magnification} when the local player is not aiming a TACZ gun. / 本地玩家没有用 TACZ 枪械瞄准时的返回值。 */
    public static final float NOT_AIMING = 0.0F;

    private static final String OPERATOR_CLASS = "com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator";
    private static final String GUN_CLASS = "com.tacz.guns.api.item.IGun";

    // Set when a call failed, so a broken seam is logged once and then left alone. Client thread.
    // 调用失败后置位，接缝损坏时只记录一次，之后不再尝试。客户端线程。
    private static boolean failed;

    private TaczLocalAim() {
    }

    /**
     * The magnification of the sight the local player is aiming through (1 = no zoom, 4 = a 4x scope), or
     * {@link #NOT_AIMING}: no TACZ, no gun in the main hand, the aim key not held, or the aim not yet begun
     * (TACZ's aiming progress still 0, as it is while TACZ itself refuses the aim). A zoom TACZ reports below 1, or
     * one that is not a number, answers 1. Client thread.
     * 本地玩家正在使用的瞄具倍率（1 = 不放大，4 = 4 倍镜），或 {@link #NOT_AIMING}：没有 TACZ、主手不是枪、没有按住瞄准，
     * 或瞄准尚未开始（TACZ 的瞄准进度仍为 0，TACZ 自己拒绝瞄准时即如此）。TACZ 给出的倍率小于 1 或不是数值时按 1 回答。客户端线程。
     */
    public static float magnification(@Nullable ClientPlayerEntity player) {
        Handles h = Handles.INSTANCE;
        if (h == null || failed || player == null || !h.operatorType.isInstance(player)) {
            return NOT_AIMING;
        }
        try {
            ItemStack stack = player.getMainHandStack();
            if (stack.isEmpty() || !h.gunType.isInstance(stack.getItem())
                    || !(boolean) h.isAim.invoke(player) || (float) h.aimingProgress.invoke(player, 1.0F) <= 0.0F) {
                return NOT_AIMING;
            }
            float zoom = (float) h.aimingZoom.invoke(stack.getItem(), stack);
            return Float.isFinite(zoom) && zoom > 1.0F ? zoom : 1.0F;
        } catch (Throwable failure) {
            failed = true;
            SparkDLC.LOGGER.warn("TACZ aim could not be read; aiming a TACZ gun is treated as not aiming", failure);
            return NOT_AIMING;
        }
    }

    /** The TACZ seams, resolved when first asked. / TACZ 接缝，首次询问时解析。 */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        // IClientPlayerGunOperator: implemented by the local player when TACZ is installed.
        // IClientPlayerGunOperator：装有 TACZ 时由本地玩家实现。
        final Class<?> operatorType;
        // IGun: the item of every gun stack. / IGun：所有枪械物品的 Item。
        final Class<?> gunType;
        final MethodHandle isAim;
        final MethodHandle aimingProgress;
        final MethodHandle aimingZoom;

        private Handles() throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            // Not initialised here: finding a handle needs the class, not its static state.
            // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
            ClassLoader loader = TaczLocalAim.class.getClassLoader();
            this.operatorType = Class.forName(OPERATOR_CLASS, false, loader);
            this.gunType = Class.forName(GUN_CLASS, false, loader);
            this.isAim = lookup.findVirtual(operatorType, "isAim", MethodType.methodType(boolean.class))
                    .asType(MethodType.methodType(boolean.class, Object.class));
            this.aimingProgress = lookup.findVirtual(operatorType, "getClientAimingProgress",
                            MethodType.methodType(float.class, float.class))
                    .asType(MethodType.methodType(float.class, Object.class, float.class));
            this.aimingZoom = lookup.findVirtual(gunType, "getAimingZoom",
                            MethodType.methodType(float.class, ItemStack.class))
                    .asType(MethodType.methodType(float.class, Object.class, ItemStack.class));
        }

        private static @Nullable Handles resolve() {
            if (!FabricLoader.getInstance().isModLoaded(TaczCrawlControl.MOD_ID)) {
                return null;
            }
            try {
                return new Handles();
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ local aim seams not found; aiming a TACZ gun is treated as not aiming",
                        failure);
                return null;
            }
        }
    }
}
