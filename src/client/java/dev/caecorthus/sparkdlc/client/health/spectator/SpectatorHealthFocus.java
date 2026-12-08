package dev.caecorthus.sparkdlc.client.health.spectator;

import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Which living player the spectator health card shows, ticked at the end of each client tick
 * ({@link SpectatorHealthHud#register}). A spectator who watches a living player through their eyes (vanilla spectating,
 * {@code client.getCameraEntity()}) always gets that player; otherwise the living player under the crosshair, picked
 * from the camera up to {@link SpectatorHealthRules#PICK_RANGE} blocks and not through blocks one cannot see through
 * (glass and panes do not hide a player; the block the camera is inside is ignored, since a spectator flies through
 * walls), who stays for
 * {@link SpectatorHealthRules#LINGER_TICKS} after the crosshair leaves. The card slides in and out over
 * {@link SpectatorHealthRules#SLIDE_TICKS}; the last player is kept while it slides out. A player who is no longer a
 * living participant (dead, left, out of range) drops at once. Client render thread only; display only.
 * 旁观者血量卡显示哪名存活玩家，在每个客户端刻结束时更新（{@link SpectatorHealthHud#register}）。以某名存活玩家的视角观看
 * （原版旁观附身，{@code client.getCameraEntity()}）时总是显示该玩家；否则显示准星下的存活玩家：从摄像机出发最远
 * {@link SpectatorHealthRules#PICK_RANGE} 格、不穿过看不透的方块（玻璃与玻璃板不会挡住玩家；摄像机所在的方块被忽略，因为旁观者会穿墙飞行）选取，
 * 准星离开后再停留 {@link SpectatorHealthRules#LINGER_TICKS} 刻。卡片在 {@link SpectatorHealthRules#SLIDE_TICKS} 刻内滑入滑出；
 * 滑出期间保留最后一名玩家。不再是存活参与者的玩家（死亡、离开、超出范围）立即移除。仅限客户端渲染线程；仅用于展示。
 */
public final class SpectatorHealthFocus {
    private static @Nullable UUID focus;
    /** The last focused player, kept while the card slides out. / 最后聚焦的玩家，卡片滑出期间保留。 */
    private static @Nullable UUID shown;
    private static int linger;
    private static int slide;
    private static int previousSlide;

    private SpectatorHealthFocus() {
    }

    /** End of a client tick; {@code active} is the HUD's own gate. / 客户端刻结束时；{@code active} 为 HUD 自身的门槛。 */
    static void tick(MinecraftClient client, boolean active) {
        previousSlide = slide;
        if (!active || client.player == null || client.world == null) {
            reset();
            return;
        }
        PlayerEntity watched = watchedThroughEyes(client);
        PlayerEntity aimed = watched != null ? watched : aimed(client);
        if (aimed != null) {
            focus = aimed.getUuid();
        }
        linger = SpectatorHealthRules.lingerAfterTick(linger, aimed != null);
        if (focus != null && (linger == 0 || living(client.world, focus) == null)) {
            focus = null;
            linger = 0;
        }
        if (focus != null) {
            shown = focus;
        }
        slide = SpectatorHealthRules.slideAfterTick(slide, focus != null);
        if (slide == 0 && previousSlide == 0) {
            shown = null;
        }
    }

    /** Back to nothing (disconnect, HUD gate closed). / 恢复为空（断开连接、HUD 门槛关闭）。 */
    static void reset() {
        focus = null;
        shown = null;
        linger = 0;
        slide = 0;
        previousSlide = 0;
    }

    /** The player the card is drawn for, focused or sliding out, or null. / 卡片所绘制的玩家（聚焦中或滑出中），没有则为 null。 */
    static @Nullable PlayerEntity shown(ClientWorld world) {
        return shown == null ? null : living(world, shown);
    }

    /** The player the roster marks: the focused one only, not one sliding out. / 名单标记的玩家：仅聚焦中的，不含滑出中的。 */
    static @Nullable UUID focused() {
        return focus;
    }

    /** How far the card is in, {@code 0..1}. / 卡片滑入的程度，{@code 0..1}。 */
    static float slideIn(float tickDelta) {
        return SpectatorHealthRules.slideIn(previousSlide, slide, tickDelta);
    }

    /**
     * A living participant of the round, other than the local player, whose pool the HUD shows: Wathe's
     * playing-and-alive (synced to every client), not in spectator mode, and on the pool (health mode on for them:
     * the world-wide switch, or a coverage rule, {@code health.BodyPoolCoverage#healthModeFor}). A dead player, a
     * Wraith (dead by Wathe) and a player outside the round never are; with the switch off, neither is a player no
     * rule covers. / 本局除本地玩家外、HUD 显示其血量池的存活参与者：Wathe 的参与且存活（同步给所有客户端）、不处于旁观模式，且
     * 处于血量池上（血量模式对其开启：全局开关，或覆盖规则，{@code health.BodyPoolCoverage#healthModeFor}）。死者、冤魂（Wathe
     * 视为已死）与对局外的玩家都不是；开关关闭时，没有规则覆盖的玩家也不是。
     */
    static boolean isLivingParticipant(PlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        return player != client.player && !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player)
                && BodyPoolCoverage.healthModeFor(player);
    }

    private static @Nullable PlayerEntity living(ClientWorld world, UUID uuid) {
        PlayerEntity player = world.getPlayerByUuid(uuid);
        return player != null && isLivingParticipant(player) ? player : null;
    }

    private static @Nullable PlayerEntity watchedThroughEyes(MinecraftClient client) {
        Entity camera = client.getCameraEntity();
        return camera instanceof PlayerEntity player && isLivingParticipant(player) ? player : null;
    }

    private static @Nullable PlayerEntity aimed(MinecraftClient client) {
        Entity camera = client.getCameraEntity();
        if (camera == null) {
            return null;
        }
        double range = SpectatorHealthRules.PICK_RANGE;
        Vec3d eye = camera.getCameraPosVec(1.0F);
        Vec3d look = camera.getRotationVec(1.0F);
        Vec3d end = eye.add(look.multiply(range));
        Box sweep = camera.getBoundingBox().stretch(look.multiply(range)).expand(1.0);
        EntityHitResult hit = ProjectileUtil.raycast(camera, eye, end, sweep,
                entity -> entity instanceof PlayerEntity player && isLivingParticipant(player), range * range);
        if (hit == null || !(hit.getEntity() instanceof PlayerEntity player)) {
            return null;
        }
        // Visual shapes: glass and panes (the train's windows) do not hide a player. A block the camera is inside
        // (a spectator flies through walls and seats) does not either.
        // 使用视觉形状：玻璃与玻璃板（列车的窗户）不会挡住玩家。摄像机所在的方块（旁观者会穿过墙壁与座椅）同样不会。
        BlockHitResult wall = client.world.raycast(new RaycastContext(eye, hit.getPos(), RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, camera));
        if (wall.getType() != HitResult.Type.MISS && !wall.isInsideBlock()
                && wall.getPos().squaredDistanceTo(eye) < hit.getPos().squaredDistanceTo(eye) - 1.0E-4) {
            return null;
        }
        return player;
    }
}
