package dev.caecorthus.sparkdlc.client.gamemode.rainvillage;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageSide;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * What the underworld of a Rain-Prayer Village round looks like on a client: a green fog that ends much nearer than
 * the map's, under a dark violet sky. Everybody in the world sees it, members and spectators alike, for as long as
 * the synced phase says so ({@link RainVillageRoundComponent#inUnderworld}); the fog closes in over
 * {@link #RAMP_IN_TICKS} when the phase turns and lifts over {@link #RAMP_OUT_TICKS} when it ends. Only fog distance
 * and colours change: no post shader, no block changes, no music, so it holds for ten minutes of gunfights and needs
 * neither Sodium nor Iris, nor minds them.
 * <p>A fog that is already shorter stays (Blindness, water, the Sack Ghost's realm, whose own pull at the same call
 * site is nearer), the Specter's Otherworld keeps its own colours, and the Blind's view lifts every fog.</p>
 * 祈雨村对局的里世界在客户端上的样子：绿色的雾，止点比地图自己的近得多，上方是暗紫色的天空。只要已同步的阶段如此
 * （{@link RainVillageRoundComponent#inUnderworld}），该世界中的所有人都会看到，成员与旁观者皆然；阶段翻转时雾在
 * {@link #RAMP_IN_TICKS} 内合拢，结束时在 {@link #RAMP_OUT_TICKS} 内散开。只改变雾距与颜色：没有后处理着色器、方块改动或音乐，
 * 因此能撑过十分钟的枪战，也不依赖、不妨碍 Sodium 与 Iris。
 * <p>本来更短的雾保持不变（失明、水中、布袋鬼的里世界——它在同一调用处把雾拉得更近），怨灵的里世界保留自己的颜色，盲人的视图则
 * 会抬高一切雾。</p>
 */
public final class RainVillageUnderworldLook {
    /** Where the fog starts and is full for an Operator, in blocks. / 干员眼中雾的起点与浓雾处（格）。 */
    private static final float FOG_START = 8.0F;
    private static final float OPERATOR_FOG_END = 48.0F;
    /** The souls are at home here, and whoever only watches sees as far as they do. / 怨魂在此如鱼得水；只是旁观的人看得与它们一样远。 */
    private static final float SOUL_FOG_END = 64.0F;
    /** Before the rain of the underworld darkens it by about half. / 里世界的雨会再把它压暗约一半。 */
    private static final Vec3d FOG_COLOR = new Vec3d(0.13D, 0.18D, 0.16D);
    private static final Vec3d SKY_COLOR = new Vec3d(0.07D, 0.04D, 0.10D);
    private static final int RAMP_IN_TICKS = 60;
    private static final int RAMP_OUT_TICKS = 40;

    private static @Nullable ClientWorld world;
    private static float strength;
    private static float previousStrength;

    private RainVillageUnderworldLook() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(RainVillageUnderworldLook::tick);
    }

    private static void tick(MinecraftClient client) {
        if (world != client.world) {
            // Another world has nothing to fade from. / 换了世界就没有可渐变的起点。
            world = client.world;
            strength = 0.0F;
        }
        previousStrength = strength;
        if (world != null && !client.isPaused()) {
            strength = RainVillageRoundComponent.KEY.get(world).inUnderworld()
                    ? Math.min(1.0F, strength + 1.0F / RAMP_IN_TICKS)
                    : Math.max(0.0F, strength - 1.0F / RAMP_OUT_TICKS);
        }
    }

    /** {@code WorldRenderer#render}, right before {@code setupTerrain}; render thread. / 渲染线程。 */
    public static void beforeTerrainSetup() {
        MinecraftClient client = MinecraftClient.getInstance();
        float shown = strength(client.getRenderTickCounter().getTickDelta(false));
        ClientPlayerEntity player = client.player;
        // The blackout's line sight and the Blind's view work on the fog at this same point.
        // 熄灯的线条视野与盲人的视图也在这同一位置处理雾。
        if (shown <= 0.0F || player == null || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || BlindView.isActive(client)) {
            return;
        }
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        if (Float.isNaN(start) || Float.isNaN(end)) {
            return;
        }
        float nearEnd = !player.isSpectator() && RainVillageRoundComponent.KEY.get(player.getWorld()).sideOf(player)
                == RainVillageSide.OPERATORS ? OPERATOR_FOG_END : SOUL_FOG_END;
        RenderSystem.setShaderFogStart(Math.min(start, MathHelper.lerp(shown, start, FOG_START)));
        RenderSystem.setShaderFogEnd(Math.min(end, MathHelper.lerp(shown, end, nearEnd)));
        RenderSystem.setShaderFogShape(FogShape.SPHERE);
    }

    /** The colour of the air's fog before vanilla adds rain, darkness and night vision. / 空气中雾的颜色，原版随后再叠加雨、黑暗与夜视。 */
    public static Vec3d fogColor(Vec3d vanilla, float tickDelta) {
        return tinted(vanilla, FOG_COLOR, tickDelta);
    }

    public static Vec3d skyColor(Vec3d vanilla, float tickDelta) {
        return tinted(vanilla, SKY_COLOR, tickDelta);
    }

    private static Vec3d tinted(Vec3d vanilla, Vec3d underworld, float tickDelta) {
        float shown = strength(tickDelta);
        return shown <= 0.0F || world == null || SpecterOtherworldComponent.KEY.get(world).isActive()
                ? vanilla : vanilla.lerp(underworld, shown);
    }

    private static float strength(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousStrength, strength);
    }
}
