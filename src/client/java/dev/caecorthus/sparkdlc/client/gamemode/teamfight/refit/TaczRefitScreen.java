package dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The client classes of TACZ Refabricated that the team fight refit uses: its refit screen ({@code GunRefitScreen},
 * opened the way TACZ's own refit key opens it), the attachment type selected in it
 * ({@code RefitTransform.getCurrentTransformType}), the two widgets of its attachment list
 * ({@code InventoryAttachmentSlot} showing a given stack, {@code RefitTurnPageButton}) and its install sound. The
 * widgets are TACZ's own, so the list looks native and the screen draws their tooltips by itself.
 *
 * <p>TACZ is optional and is not on the compile classpath, so everything is reached by reflection, resolved on first
 * use and fail-open: without TACZ, or with a TACZ whose seams moved, one warning is logged and every method answers
 * "nothing" ({@code null}, {@code false}). The Minecraft types in the signatures are written as class literals, so
 * they match TACZ's in a development run and in production alike. None of this is a public API of TACZ.</p>
 *
 * 团队战改装用到的 TACZ Refabricated 客户端类：它的改枪界面（{@code GunRefitScreen}，按 TACZ 自己的改枪键的方式打开）、界面中
 * 当前选中的配件类型（{@code RefitTransform.getCurrentTransformType}）、配件列表的两种控件（显示指定物品的
 * {@code InventoryAttachmentSlot} 与 {@code RefitTurnPageButton}）以及安装音效。控件是 TACZ 自己的，因此列表外观原生，
 * 提示框也由该界面自行绘制。
 *
 * <p>TACZ 是可选模组，不在编译类路径上，因此一切都通过反射访问，首次使用时解析，失败即放行：没有 TACZ，或 TACZ 的接缝发生变动时，
 * 只记录一次警告，所有方法都回答“没有”（{@code null}、{@code false}）。签名中的 Minecraft 类型以类字面量写出，因此在开发环境与
 * 正式环境中都与 TACZ 的一致。这些都不是 TACZ 的公开 API。</p>
 */
final class TaczRefitScreen {
    /** TACZ's refit screen; the tick watcher tells it by this name. / TACZ 的改枪界面；客户端刻监视以此名称识别它。 */
    static final String SCREEN_CLASS = "com.tacz.guns.client.gui.GunRefitScreen";
    private static final String SLOT_CLASS = "com.tacz.guns.client.gui.components.refit.InventoryAttachmentSlot";
    private static final String TURN_PAGE_CLASS = "com.tacz.guns.client.gui.components.refit.RefitTurnPageButton";
    private static final String TRANSFORM_CLASS = "com.tacz.guns.client.animation.screen.RefitTransform";
    private static final String ATTACHMENT_TYPE_CLASS = "com.tacz.guns.api.item.attachment.AttachmentType";
    private static final String SOUND_CLASS = "com.tacz.guns.client.sound.SoundPlayManager";
    // SoundManager.INSTALL_SOUND: the key of an attachment's install sound. / 配件安装音效的键。
    private static final String INSTALL_SOUND = "install";

    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private TaczRefitScreen() {
    }

    /**
     * Whether TACZ is installed and the screen seams resolved. The first call resolves them.
     * TACZ 是否已安装且界面接缝都解析成功。首次调用时进行解析。
     */
    static boolean isAvailable() {
        return Handles.INSTANCE != null;
    }

    /** Whether {@code screen} is TACZ's refit screen. Needs no TACZ. / {@code screen} 是否为 TACZ 的改枪界面。不需要 TACZ。 */
    static boolean isShown(@Nullable Screen screen) {
        return screen != null && SCREEN_CLASS.equals(screen.getClass().getName());
    }

    /**
     * A new refit screen, as {@code RefitKey} makes it; null when it cannot be made.
     * 一个新的改枪界面，与 {@code RefitKey} 的做法相同；无法创建时为 null。
     */
    static @Nullable Screen create() {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return null;
        }
        try {
            return (Screen) h.newScreen.invoke();
        } catch (Throwable failure) {
            return failed("refit screen", failure, null);
        }
    }

    /**
     * The attachment slot selected in the refit screen; null in the overview ({@code AttachmentType.NONE}).
     * 改枪界面中当前选中的配件槽；处于总览（{@code AttachmentType.NONE}）时为 null。
     */
    static @Nullable GunSlot selectedSlot() {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return null;
        }
        try {
            return h.currentType.invoke() instanceof Enum<?> type ? GunSlot.byName(type.name()) : null;
        } catch (Throwable failure) {
            return failed("refit slot", failure, null);
        }
    }

    /**
     * TACZ's list slot at {@code (x, y)} showing {@code stack}; null when it cannot be made.
     * 位于 {@code (x, y)}、显示 {@code stack} 的 TACZ 列表槽；无法创建时为 null。
     */
    static @Nullable ClickableWidget attachmentSlot(int x, int y, ItemStack stack, PlayerInventory inventory,
                                                    ButtonWidget.PressAction onPress) {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return null;
        }
        try {
            return (ClickableWidget) h.newSlot.invoke(x, y, stack, inventory, onPress);
        } catch (Throwable failure) {
            return failed("refit list slot", failure, null);
        }
    }

    /**
     * TACZ's previous-page ({@code up}) or next-page button; null when it cannot be made.
     * TACZ 的上一页（{@code up}）或下一页按钮；无法创建时为 null。
     */
    static @Nullable ClickableWidget turnPageButton(int x, int y, boolean up, ButtonWidget.PressAction onPress) {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return null;
        }
        try {
            return (ClickableWidget) h.newTurnPage.invoke(x, y, up, onPress);
        } catch (Throwable failure) {
            return failed("refit page button", failure, null);
        }
    }

    /**
     * The install sound of the attachment, as TACZ's own list plays it on a click. Silent when the seam is missing.
     * 配件的安装音效，与 TACZ 自己的列表在点击时播放的相同。接缝缺失时不发声。
     */
    static void playInstallSound(ItemStack attachment, ClientPlayerEntity player) {
        Handles h = Handles.INSTANCE;
        if (h == null || h.refitSound == null) {
            return;
        }
        try {
            h.refitSound.invoke(attachment, player, INSTALL_SOUND);
        } catch (Throwable failure) {
            failed("refit install sound", failure, null);
        }
    }

    private static <T> T failed(String operation, Throwable failure, T fallback) {
        if (WARNED.add(operation)) {
            SparkDLC.LOGGER.warn("TACZ {} failed; the team fight refit goes without it", operation, failure);
        }
        return fallback;
    }

    /** The TACZ seams, resolved when first asked. / TACZ 接缝，首次询问时解析。 */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        final MethodHandle newScreen;
        final MethodHandle currentType;
        final MethodHandle newSlot;
        final MethodHandle newTurnPage;
        // Only a sound: its absence costs nothing else. / 只是音效：缺失时不影响其他功能。
        final @Nullable MethodHandle refitSound;

        private Handles() throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            this.newScreen = lookup.findConstructor(type(SCREEN_CLASS), MethodType.methodType(void.class));
            this.currentType = lookup.findStatic(type(TRANSFORM_CLASS), "getCurrentTransformType",
                    MethodType.methodType(type(ATTACHMENT_TYPE_CLASS)));
            // InventoryAttachmentSlot(int x, int y, ItemStack displayStack, Inventory, Button.OnPress): the
            // constructor TACZ uses for an attachment that is not in the inventory.
            // InventoryAttachmentSlot(int x, int y, ItemStack displayStack, Inventory, Button.OnPress)：TACZ 为不在物品栏中的
            // 配件所用的构造函数。
            this.newSlot = lookup.findConstructor(type(SLOT_CLASS), MethodType.methodType(void.class,
                    int.class, int.class, ItemStack.class, PlayerInventory.class, ButtonWidget.PressAction.class));
            this.newTurnPage = lookup.findConstructor(type(TURN_PAGE_CLASS), MethodType.methodType(void.class,
                    int.class, int.class, boolean.class, ButtonWidget.PressAction.class));

            MethodHandle sound = null;
            try {
                sound = lookup.findStatic(type(SOUND_CLASS), "playerRefitSound",
                        MethodType.methodType(void.class, ItemStack.class, ClientPlayerEntity.class, String.class));
            } catch (ReflectiveOperationException | LinkageError failure) {
                SparkDLC.LOGGER.warn("TACZ refit sound not found; attachments are installed silently", failure);
            }
            this.refitSound = sound;
        }

        private static @Nullable Handles resolve() {
            // Nothing may escape a static initialiser: the class would be unusable for good.
            // 静态初始化不能漏出任何异常，否则这个类将永久不可用。
            try {
                return FabricLoader.getInstance().isModLoaded(TaczGuns.MOD_ID) ? new Handles() : null;
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ refit screen seams not found; the team fight refit is unavailable",
                        failure);
                return null;
            }
        }

        // Not initialised here: finding a handle needs the class, not its static state.
        // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
        private static Class<?> type(String name) throws ClassNotFoundException {
            return Class.forName(name, false, TaczRefitScreen.class.getClassLoader());
        }
    }
}
