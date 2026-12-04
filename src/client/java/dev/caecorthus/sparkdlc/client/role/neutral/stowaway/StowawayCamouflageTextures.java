package dev.caecorthus.sparkdlc.client.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway.StowawaySpriteImageAccessor;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkills;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

public final class StowawayCamouflageTextures {
    private record Layer(SpriteContents sprite, int tint, int frame) {}
    private record SkinKey(List<Layer> layers, boolean slim) {}
    private record Frame(int index, int duration) {}
    private record Animation(List<Frame> frames, long period) {
        int at(long tick) {
            long offset = Math.floorMod(tick, period);
            for (Frame frame : frames) {
                if (offset < frame.duration()) return frame.index();
                offset -= frame.duration();
            }
            return 0;
        }
    }

    private static final Animation STATIC_TEXTURE = new Animation(List.of(new Frame(0, 1)), 1);
    private static final int TEXTURE_CACHE_SIZE = 256;
    private static final LinkedHashMap<SkinKey, Identifier> SKINS = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<SpriteContents, Animation> ANIMATIONS = new HashMap<>();

    private StowawayCamouflageTextures() {}

    static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() { return SparkDLC.id("stowaway_camouflage_textures"); }

            @Override
            public void reload(ResourceManager resources) {
                var textures = MinecraftClient.getInstance().getTextureManager();
                SKINS.values().forEach(textures::destroyTexture);
                SKINS.clear();
                ANIMATIONS.clear();
            }
        });
    }

    public static boolean disguised(AbstractClientPlayerEntity player) {
        return SparkDlcServerConnection.isConfirmedServer() && StowawaySkills.isCamouflaged(player);
    }

    public static Identifier texture(AbstractClientPlayerEntity player, Identifier original) {
        if (!disguised(player)) return original;
        var camouflage = StowawayPlayerComponent.KEY.get(player).camouflage();
        if (camouflage == null) return original;
        MinecraftClient client = MinecraftClient.getInstance();
        var model = client.getBlockRenderManager().getModel(camouflage.block());
        var quads = new ArrayList<>(model.getQuads(camouflage.block(), camouflage.face(), Random.create(0)));
        model.getQuads(camouflage.block(), null, Random.create(0)).stream()
                .filter(quad -> quad.getFace() == camouflage.face()).forEach(quads::add);
        long tick = player.getWorld().getTime();
        var layers = new LinkedHashSet<Layer>();
        for (var quad : quads) {
            int tint = quad.hasColor() ? client.getBlockColors().getColor(camouflage.block(), null, null, quad.getColorIndex())
                    : -1;
            layers.add(layer(quad.getSprite().getContents(), tint, tick));
        }
        if (layers.isEmpty()) layers.add(layer(model.getParticleSprite().getContents(), -1, tick));
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        Identifier texture = SKINS.computeIfAbsent(new SkinKey(List.copyOf(layers), slim),
                key -> createSkin(key.layers(), key.slim()));
        if (SKINS.size() > TEXTURE_CACHE_SIZE) {
            client.getTextureManager().destroyTexture(SKINS.pollFirstEntry().getValue());
        }
        return texture;
    }

    private static Layer layer(SpriteContents sprite, int tint, long tick) {
        return new Layer(sprite, tint, ANIMATIONS.computeIfAbsent(sprite, StowawayCamouflageTextures::animation).at(tick));
    }

    private static Animation animation(SpriteContents sprite) {
        NativeImage image = ((StowawaySpriteImageAccessor) sprite).sparkdlc$getImage();
        int columns = image.getWidth() / sprite.getWidth();
        int rows = image.getHeight() / sprite.getHeight();
        int frameCount = columns * rows;
        if (frameCount <= 1) return STATIC_TEXTURE;

        var metadata = sprite.getMetadata().decode(AnimationResourceMetadata.READER);
        if (metadata.isEmpty()) return STATIC_TEXTURE;

        var frames = new ArrayList<Frame>();
        var animation = metadata.get();
        animation.forEachFrame((index, time) -> frames.add(new Frame(index, time)));
        if (frames.isEmpty()) {
            int duration = animation.getDefaultFrameTime();
            for (int index = 0; index < frameCount; index++) {
                frames.add(new Frame(index, duration));
            }
        }
        frames.removeIf(frame -> frame.index() < 0 || frame.index() >= frameCount || frame.duration() <= 0);

        // With fewer than two valid frames, Minecraft uploads the tile at the image origin.
        // 有效帧少于两帧时，Minecraft 使用图片左上角的第零帧。
        if (frames.size() < 2) return STATIC_TEXTURE;
        return new Animation(List.copyOf(frames), frames.stream().mapToLong(Frame::duration).sum());
    }

    private static Identifier createSkin(List<Layer> layers, boolean slim) {
        var skin = new NativeImage(64, 64, true);
        paintBox(skin, layers, 0, 0, 8, 8, 8);
        paintBox(skin, layers, 16, 16, 8, 12, 4);
        paintBox(skin, layers, 0, 16, 4, 12, 4);
        paintBox(skin, layers, 16, 48, 4, 12, 4);
        paintBox(skin, layers, 40, 16, slim ? 3 : 4, 12, 4);
        paintBox(skin, layers, 32, 48, slim ? 3 : 4, 12, 4);
        return MinecraftClient.getInstance().getTextureManager()
                .registerDynamicTexture("sparkdlc_stowaway", new NativeImageBackedTexture(skin));
    }

    /** The six rectangles of a Minecraft skin cuboid receive the full selected block face.
     * Minecraft 皮肤立方体的六个贴图矩形各自映射被选中的完整方块面。 */
    private static void paintBox(NativeImage skin, List<Layer> layers, int x, int y, int width, int height, int depth) {
        paintFace(skin, layers, x + depth, y, width, depth);
        paintFace(skin, layers, x + depth + width, y, width, depth);
        paintFace(skin, layers, x, y + depth, depth, height);
        paintFace(skin, layers, x + depth, y + depth, width, height);
        paintFace(skin, layers, x + depth + width, y + depth, depth, height);
        paintFace(skin, layers, x + 2 * depth + width, y + depth, width, height);
    }

    private static void paintFace(NativeImage skin, List<Layer> layers, int x, int y, int width, int height) {
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int pixel = 0xFFFFFFFF;
                for (Layer layer : layers) {
                    SpriteContents sprite = layer.sprite();
                    NativeImage image = ((StowawaySpriteImageAccessor) sprite).sparkdlc$getImage();
                    int columns = image.getWidth() / sprite.getWidth();
                    int pixelX = layer.frame() % columns * sprite.getWidth()
                            + (2 * column + 1) * sprite.getWidth() / (2 * width);
                    int pixelY = layer.frame() / columns * sprite.getHeight()
                            + (2 * row + 1) * sprite.getHeight() / (2 * height);
                    int color = image.getColor(pixelX, pixelY);
                    pixel = composite(color, layer.tint(), pixel);
                }
                skin.setColor(x + column, y + row, pixel);
            }
        }
    }

    // NativeImage stores ABGR, while the block tint is RGB. / NativeImage 为 ABGR，方块颜色为 RGB。
    static int composite(int color, int tint, int background) {
        int alpha = color >>> 24;
        int result = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (color >>> shift) & 0xFF;
            int tintChannel = (tint >>> (16 - shift)) & 0xFF;
            int baseChannel = (background >>> shift) & 0xFF;
            int value = (channel * tintChannel / 255 * alpha + baseChannel * (255 - alpha) + 127) / 255;
            result |= value << shift;
        }
        return result;
    }
}
