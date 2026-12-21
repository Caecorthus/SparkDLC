package dev.caecorthus.sparkdlc.client.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/** Carries an already opaque start fade across its matching lobby-to-arena world replacement.
 * 全黑后切换对应副本时衔接已有黑幕；普通传送、重生与进服界面保持原样。
 */
public final class SlimeTransitionClient {
    private static @Nullable RegistryKey<World> destination;
    private static int capturedFade;

    private SlimeTransitionClient() { }

    /** Wathe fades the entire lobby, but only players on the roster have a scene to cover it.
     * Wathe 会让整个大厅黑屏，但只有名单内的玩家能看到覆盖黑幕的开场。
     */
    public static void clearObserverFade(World world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (World.OVERWORLD.equals(world.getRegistryKey()) && game.getGameStatus() == GameWorldComponent.GameStatus.STARTING) {
            game.setFade(0);
        }
    }

    /** Called on the render thread, immediately before vanilla replaces the old client world. */
    public static void capture(RegistryKey<World> target) {
        reset();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        RegistryKey<World> logical = NativeSlimeWorld.sourceKey(target);
        if (logical.equals(target) || !World.OVERWORLD.equals(client.world.getRegistryKey())) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.STARTING || game.getFade() < 40) return;
        destination = target;
        capturedFade = game.getFade();
    }

    /** Covers the first render before the destination's normal component packet arrives. */
    public static void restoreFade() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!masksTerrainScreen()) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        game.setFade(Math.max(capturedFade, game.getFade()));
    }

    public static boolean masksTerrainScreen() {
        MinecraftClient client = MinecraftClient.getInstance();
        return destination != null && client.world != null && destination.equals(client.world.getRegistryKey());
    }

    public static void reset() {
        destination = null;
        capturedFade = 0;
    }
}
