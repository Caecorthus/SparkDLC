package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.scope.ScopeClient;
import dev.caecorthus.sparkdlc.client.scope.ScopeFrame;
import dev.caecorthus.sparkdlc.client.scope.ScopeProfile;
import dev.caecorthus.sparkdlc.client.scope.ScopeRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

/**
 * The M1903A4's scope profile for the shared {@code client/scope} renderer (owner 2026-12-05: right click raises the
 * rifle and opens its scope, left click fires), registered once through {@link ScopeClient#registerProvider} by
 * {@link M1903A4Client}. It is offered on a confirmed SparkDLC server while the local player holds use with the rifle
 * in the main hand ({@code M1903A4Item.use} only raises, and never from the off hand); {@code ScopeClient} decides
 * whether that frame is actually scoped (first person, the camera is the player, no screen, ...). Zoom and look
 * sensitivity both follow the shown (eased) 1x-4x magnification of {@link M1903A4ZoomState}, the wheel is consumed
 * while scoped (it zooms and never changes the hotbar slot), the lens is drawn and the hand hidden (the defaults), and
 * the reticle is the code-drawn fine crosshair of the real rifle's M73B1 telescope ({@link M1903A4ReticleRenderer}).
 * Client-only presentation; the server never sees it, and no packet says the rifle is scoped.
 * M1903A4 供共享 {@code client/scope} 渲染器使用的开镜配置（所有者 2026-12-05：右键举枪并打开瞄准镜，左键开火），由
 * {@link M1903A4Client} 经 {@link ScopeClient#registerProvider} 注册一次。在已确认的 SparkDLC 服务器上、本地玩家主手持步枪并
 * 按住使用键时提供（{@code M1903A4Item.use} 只负责举枪，且从不从副手开始）；该帧是否真正开镜（第一人称、相机即玩家、无界面
 * 等）由 {@code ScopeClient} 决定。放大与视角灵敏度都跟随 {@link M1903A4ZoomState} 显示（缓动后）的 1-4 倍倍率，开镜时滚轮被
 * 消耗（用于缩放，从不切换快捷栏），绘制镜片并隐藏手（默认行为），分划是用代码绘制的、现实中该步枪 M73B1 瞄准镜的细十字线
 * （{@link M1903A4ReticleRenderer}）。仅为客户端表现；服务端从不知晓，也没有任何数据包告知步枪正在开镜。
 */
public final class M1903A4ScopeProfile implements ScopeProfile {
    public static final M1903A4ScopeProfile INSTANCE = new M1903A4ScopeProfile();

    private M1903A4ScopeProfile() {
    }

    /** {@code ScopeClient} provider: this profile while the rifle is raised, else null. / 举枪时返回本配置，否则为 null。 */
    public static @Nullable ScopeProfile provide() {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        return isRaised(MinecraftClient.getInstance().player) ? INSTANCE : null;
    }

    /**
     * The raised-rifle state: no spectator, holding use with the main hand, and the item in use is the M1903A4.
     * 举枪状态：不是旁观者，正用主手按住使用键，且正在使用的物品是 M1903A4。
     */
    public static boolean isRaised(@Nullable PlayerEntity player) {
        return player != null && !player.isSpectator() && player.isUsingItem()
                && player.getActiveHand() == Hand.MAIN_HAND && player.getActiveItem().isOf(SparkDlcItems.m1903a4());
    }

    /** True when the shared renderer is scoped through this profile this frame. / 本帧共享渲染器正通过本配置开镜。 */
    public static boolean isActive() {
        return ScopeClient.activeProfile() == INSTANCE;
    }

    @Override
    public float fovMultiplier() {
        return M1903A4ZoomState.fovMultiplier();
    }

    @Override
    public float sensitivityMultiplier() {
        return M1903A4ZoomState.fovMultiplier();
    }

    /**
     * Full-Screen Zoom periphery blur follows the shown (eased) magnification through the module's ready-made curve:
     * none at 1x, about 0.93 at the 2.5x the scope opens at, full from 3x up.
     * 全画面放大的镜外模糊经模块现成的曲线跟随显示（缓动后）的倍率：1 倍时没有，开镜时的 2.5 倍约为 0.93，3 倍起为满强度。
     */
    @Override
    public float peripheryBlur() {
        return ScopeRules.peripheryBlurFor(M1903A4ZoomState.magnification());
    }

    /** Every wheel event while scoped zooms; none reaches the hotbar. / 开镜时每个滚轮事件都用于缩放，不会切换快捷栏。 */
    @Override
    public boolean onWheel(double notches) {
        M1903A4ZoomState.scroll(notches);
        return true;
    }

    @Override
    public void drawReticle(DrawContext context, ScopeFrame frame) {
        M1903A4ReticleRenderer.draw(context, frame, MinecraftClient.getInstance().getWindow().getScaleFactor());
    }
}
