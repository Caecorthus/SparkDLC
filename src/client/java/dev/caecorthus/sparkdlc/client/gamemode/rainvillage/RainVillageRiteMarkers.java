package dev.caecorthus.sparkdlc.client.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.gui.widget.UiColors;
import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.RelicView;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.State;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteService;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageSide;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Where the objectives of a Rain-Prayer Village round are, for its living Operators alone (owner 2026-12-15; the
 * server sends nobody else the positions): an icon at every unreleased dead one's place, at every keepsake lying on the
 * ground and at the altar, seen through walls, in the surface world too so that they can scout. A far one is smaller
 * and fainter, and only the one nearest to the crosshair is named, with its distance. The altar is larger, never faint
 * and breathes while the viewer carries something or everything is offered: that is when there is something to do at it.
 * Drawn at {@code LAST} like the sabotage fixtures' labels, through the see-through text layer, so neither walls nor the
 * underworld's fog hide them.
 * 祈雨村对局的目标所在，仅对存活的干员显示（所有者 2026-12-15；服务端也不会把位置发给其他人）：在每处尚未超度的亡魂所在地、每件掉在
 * 地上的信物与祭坛处显示图标，可透过墙看到，表世界中同样显示，以便探路。远处的更小更淡，只有离准星最近的一个显示名称与距离。观看者
 * 携带信物或信物已全部供奉时，祭坛更大、不变淡并缓缓起伏：此时在那里才有事可做。与破坏设施的标签一样在 {@code LAST} 阶段、经由透视
 * 文字图层绘制，因此墙体与里世界的雾都挡不住。
 */
final class RainVillageRiteMarkers {
    private static final Identifier ALTAR = SparkDLC.id("textures/gui/rain_village/altar.png");
    private static final String LABEL_KEY = "hud.sparkdlc.rain_village.marker";
    private static final int PLACE_COLOR = 0xF1EADC;
    private static final int FALLEN_COLOR = 0xFF9A6B;
    private static final int ALTAR_COLOR = 0xFFD35A;
    private static final int LABEL_PLATE_ALPHA = 0x80;
    /** The text renderer draws an alpha this close to 0 as opaque. / 文字渲染器会把这样接近 0 的透明度当作不透明绘制。 */
    private static final int MIN_TEXT_ALPHA = 8;
    private static final CachedHudText<Label> LABEL = new CachedHudText<>(
            (label, metres, key) -> Text.translatable(LABEL_KEY, Text.translatable(label.nameKey()), metres),
            Label::metres, Label::metres);

    private record Marker(Identifier texture, String nameKey, int color, Vec3d position, boolean highlighted) {
    }

    private record Label(String nameKey, int metres) {
    }

    // Made anew when the component replaces its list, which it does on every change. / 组件每次变化都会整体替换列表，届时重新生成。
    private static List<RelicView> markedRelics = List.of();
    private static @Nullable Vec3d markedAltar;
    private static List<Marker> markers = List.of();

    private RainVillageRiteMarkers() {
    }

    static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        RainVillageRiteComponent rite = RainVillageRiteComponent.KEY.get(client.world);
        Vec3d altar = rite.altar();
        if (altar == null
                || RainVillageRoundComponent.KEY.get(client.world).sideOf(player) != RainVillageSide.OPERATORS
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.hasStatusEffect(StatusEffects.BLINDNESS)) {
            return;
        }
        List<RelicView> relics = rite.relics();
        if (relics != markedRelics || altar != markedAltar) {
            markedRelics = relics;
            markedAltar = altar;
            markers = markers(relics, altar, rite.allOffered(), player.getUuid());
        }
        Camera camera = context.camera();
        Marker named = nearestToCrosshair(camera);
        float pulse = RainVillageRiteLayout.pulse(Util.getMeasuringTimeMs());
        VertexConsumerProvider.Immediate consumers = client.getBufferBuilders().getEntityVertexConsumers();
        for (Marker marker : markers) {
            draw(client.textRenderer, context.matrixStack(), consumers, camera, player, marker, marker == named, pulse);
        }
        consumers.draw();
    }

    private static List<Marker> markers(List<RelicView> relics, Vec3d altar, boolean allOffered, UUID viewer) {
        List<Marker> made = new ArrayList<>();
        boolean carrying = false;
        for (RelicView view : relics) {
            carrying |= viewer.equals(view.carrier());
            if (view.position() == null) {
                continue;
            }
            // A fallen keepsake is named itself: it no longer lies at its place. / 掉落的信物显示自己的名字：它已不在原处。
            boolean fallen = view.state() == State.FALLEN;
            made.add(new Marker(view.relic().texture(), fallen ? view.relic().nameKey() : view.relic().placeKey(),
                    fallen ? FALLEN_COLOR : PLACE_COLOR, view.position(), false));
        }
        made.add(new Marker(ALTAR, RainVillageRiteService.ALTAR_KEY, ALTAR_COLOR, altar, carrying || allOffered));
        return made;
    }

    /** The marker the viewer looks at most directly, null when they look near none. / 观看者最正对的标记；没有看向任何标记附近时为 null。 */
    private static @Nullable Marker nearestToCrosshair(Camera camera) {
        Marker nearest = null;
        float best = 0.0F;
        for (Marker marker : markers) {
            float focus = focus(camera, marker);
            if (focus > best) {
                best = focus;
                nearest = marker;
            }
        }
        return nearest;
    }

    private static float focus(Camera camera, Marker marker) {
        Vec3d offset = offset(camera, marker);
        Vector3f look = camera.getHorizontalPlane();
        return RainVillageRiteLayout.focus(
                (offset.x * look.x + offset.y * look.y + offset.z * look.z) / offset.length());
    }

    private static Vec3d offset(Camera camera, Marker marker) {
        return marker.position().subtract(camera.getPos()).add(0.0D, RainVillageRiteLayout.MARKER_LIFT, 0.0D);
    }

    private static void draw(TextRenderer font, MatrixStack matrices, VertexConsumerProvider consumers, Camera camera,
                             ClientPlayerEntity player, Marker marker, boolean named, float pulse) {
        Vec3d offset = offset(camera, marker);
        double distance = offset.length();
        double pull = RainVillageRiteLayout.pull(distance);
        float focus = focus(camera, marker);
        float scale = RainVillageRiteLayout.markerScale(distance, focus, marker.highlighted(), pulse);
        matrices.push();
        matrices.translate(offset.x * pull, offset.y * pull, offset.z * pull);
        matrices.multiply(camera.getRotation());
        matrices.scale(scale, -scale, scale);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        icon(consumers.getBuffer(RenderLayer.getTextSeeThrough(marker.texture())), matrix,
                RainVillageRiteLayout.markerAlpha(distance, focus, marker.highlighted()));
        int textAlpha = Math.round(255.0F * focus);
        if (named && textAlpha >= MIN_TEXT_ALPHA) {
            int metres = (int) Math.round(player.getPos().distanceTo(marker.position()));
            LABEL.update(new Label(marker.nameKey(), metres), null, font);
            font.draw(LABEL.text(), -LABEL.width() / 2.0F, RainVillageRiteLayout.MARKER_LABEL_Y,
                    UiColors.withAlpha(marker.color(), textAlpha), false, matrix, consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH, Math.round(LABEL_PLATE_ALPHA * focus) << 24,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
        matrices.pop();
    }

    private static void icon(VertexConsumer buffer, Matrix4f matrix, float alpha) {
        float half = RainVillageRiteLayout.MARKER_HALF_ICON;
        corner(buffer, matrix, -half, -half, 0.0F, 0.0F, alpha);
        corner(buffer, matrix, -half, half, 0.0F, 1.0F, alpha);
        corner(buffer, matrix, half, half, 1.0F, 1.0F, alpha);
        corner(buffer, matrix, half, -half, 1.0F, 0.0F, alpha);
    }

    private static void corner(VertexConsumer buffer, Matrix4f matrix, float x, float y, float u, float v,
                               float alpha) {
        buffer.vertex(matrix, x, y, 0.0F).color(1.0F, 1.0F, 1.0F, alpha).texture(u, v)
                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }
}
