package dev.caecorthus.sparkdlc.client.hud.rolecard;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.mapedit.MapEditClientState;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualRoleSelectionComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * The destination's private deal, not the lobby fade or a running round, owns both shots.
 * 两幕都跟随目标世界发给本人的预抽结果，不在大厅淡出时猜测阵营，也不覆盖已开始的对局。
 */
public final class BoardingHud {
    private static final int FADE = 10;
    // World rendering also drains light and chunk work not yet visible to the terrain builder.
    // 世界绘制还会处理尚未进入地形构建队列的光照与区块任务。
    private static final long WORLD_REFRESH_MS = 250L;
    private static long nextWorldFrameMs;
    private static int elapsed = -1;
    private static float renderedAge;
    private static @Nullable Identifier faction;

    private BoardingHud() {
    }

    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(PlatformScene::registerHeadlights);
        ClientTickEvents.END_CLIENT_TICK.register(BoardingHud::tick);
        HudRenderCallback.EVENT.register(BoardingHud::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(client));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            reset(client);
            PlatformScene.clear();
        });
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return SparkDLC.id("platform");
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        PlatformScene.clear();
                    }
                });
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world != null && client.player != null && SparkDlcServerConnection.isConfirmedServer()
                && !client.player.isSpectator() && !client.player.isCreative() && !MapEditClientState.toolsActive()) {
            DualRoleSelectionComponent dual = DualRoleSelectionComponent.KEY.get(world.getScoreboard());
            if (dual.localBoardingFaction() != null) {
                advance(dual.localBoardingFaction(), DrawPreview.FACTION_TICKS - dual.ticksLeft());
                return;
            }
            if (dual.showingFaction() && !dual.localOptions().isEmpty()) {
                // Older servers sent the role options during boarding. / 旧版服务端在登车时就发送双选身份。
                advance(baseFaction(dual.localOptions().getFirst()), DualRoleSelectionComponent.TOTAL_TICKS - dual.ticksLeft());
                return;
            }
            SelfSelectComponent self = SelfSelectComponent.KEY.get(world.getScoreboard());
            if (self.showingFaction() && self.localView().concerns()) {
                advance(selfFaction(self.localView()), SelfSelectComponent.TOTAL_TICKS - self.ticksLeft());
                return;
            }
        }
        if (faction != null) {
            reset(client);
        }
    }

    private static void reset(MinecraftClient client) {
        BoardingAudio.stop(client.getSoundManager());
        PlatformScene.cancelBake();
        faction = null;
        elapsed = -1;
        renderedAge = 0.0F;
    }

    private static Identifier selfFaction(SelfSelectComponent.View view) {
        return switch (view.seat()) {
            case KILLER -> FactionIds.KILLER;
            case WITCH -> SparkDlcFactions.WITCH;
            case JIAHAO -> SparkDlcFactions.JIAHAO;
            case VIEWER -> SparkTraitsApi.previewFaction(baseFaction(view.role()), view.traits());
        };
    }

    private static Identifier baseFaction(@Nullable Identifier id) {
        Role role = id == null ? null : WatheRoles.getRole(id);
        return role == null ? FactionIds.NONE : SparkFactionApi.resolveBaseFaction(role);
    }

    // Interpolate at most one board sync interval. Never let a stalled server finish the movie early.
    // 只在告示板两次同步之间补间，服务器卡顿时不提前播完。
    private static void advance(Identifier side, int serverAge) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (FactionIds.NONE.equals(side)) {
            reset(client);
            return;
        }
        faction = side;
        elapsed = Math.clamp(elapsed + 1, serverAge, Math.min(serverAge + 19, DrawPreview.FACTION_TICKS - 1));
        BoardingAudio.tick(client.getSoundManager(), client.options.getSoundVolume(SoundCategory.MASTER),
                PlatformRoute.of(side), elapsed);
    }

    /** Keep the integrated server's world icon and Iris's shader pipeline on the normal render path.
     * 单人世界图标和 Iris 光影管线需要正常的世界绘制流程。
     */
    public static boolean shouldRenderWorld() {
        if (faction == null || !PlatformScene.takeCoverage()) {
            return true;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (!visible(client) || client.getOverlay() != null || client.isIntegratedServerRunning()
                || IrisShaderPacks.inUseOrUnknown()) {
            return true;
        }
        long now = Util.getMeasuringTimeMs();
        if (now < nextWorldFrameMs && client.world.hasNoChunkUpdaters()
                && client.worldRenderer.isTerrainRenderComplete()
                && client.worldRenderer.isRenderingReady(client.player.getBlockPos())) {
            return false;
        }
        nextWorldFrameMs = now + WORLD_REFRESH_MS;
        return true;
    }

    private static boolean visible(MinecraftClient client) {
        return client.player != null && !client.options.hudHidden && client.currentScreen == null;
    }

    private static void render(DrawContext context, RenderTickCounter ticks) {
        if (faction == null || FactionIds.NONE.equals(faction)) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (visible(client)) {
            // Tick delta wraps even when elapsed is waiting for the next board update.
            // 等待告示板同步时整刻会停住，但客户端的小数刻仍会归零。
            renderedAge = Math.max(renderedAge, elapsed + ticks.getTickDelta(false));
            drawShot(context, client.player, faction, renderedAge);
        }
    }

    private static void drawShot(DrawContext context, ClientPlayerEntity player, Identifier side, float age) {
        if (SparkDlcFactions.MURDEROUS_WITCH.equals(side)) {
            side = FactionIds.NEUTRAL;
        }
        PlatformRoute route = PlatformRoute.of(side);
        PlatformScene.draw(context, age, route);
        if (age < DrawPreview.ENTRANCE_TICKS && route == PlatformRoute.STAIRS) {
            float distance = Math.abs(age - PlatformRoute.CROSS_PORTAL);
            tint(context, 0xDAADFF, 1 - PlatformRoute.ease(distance, 0, 9));
        }
        BoardingPass.draw(context, player, age, route, side);
        float edge = Math.min(Math.min(age, DrawPreview.FACTION_TICKS - age), Math.abs(age - DrawPreview.ENTRANCE_TICKS));
        tint(context, 0, 1 - PlatformRoute.ease(edge, 0, FADE));
    }

    private static void tint(DrawContext context, int rgb, float alpha) {
        if (alpha > 0) {
            context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                    (int) (255 * alpha) << 24 | rgb);
        }
    }
}
