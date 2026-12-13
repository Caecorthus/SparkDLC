/*
 * Behavioral port of the skin-resolution chain of StarRailExpress's
 * org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer, licensed GPL-3.0 by its
 * authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The archive's profile compound decodes
 * through vanilla's own profile-component codec — the format is the same one — and the live-skin
 * search follows the original's order: tab list first (server-authoritative even under disguise
 * effects), then the loaded world entity, then the asynchronous profile fetch.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side resolution of the custom player plush's texture: an explicit {@code custom_texture}
 * wins outright, otherwise the archived {@code profile} compound — uuid int array, name and the
 * base64 texture properties exactly as the attachments store them — decodes into vanilla's
 * profile component and its game profile drives the lookup. When neither exists the original's
 * fallback figure texture shows, so the plush never renders bufferless.
 * <p>
 * 自定义玩家玩偶纹理的客户端解析：显式 custom_texture 直接胜出；否则归档的 profile 复合（uuid int
 * 数组、名字与 base64 纹理属性，与附件存储格式一致）解码为原版档案组件，其游戏档案驱动查找。两者皆无时
 * 显示原作的兜底人偶纹理，玩偶绝不会拿到空缓冲。
 */
public final class MapCustomPlushSkins {
    /** The original's fallback figure texture, extracted from the source archive. / 原作的兜底人偶纹理，提取自源档案。 */
    private static final Identifier FALLBACK_TEXTURE =
            Identifier.of("starrailexpress", "textures/entity/custom_psycho/th_sariel.png");
    private static final int PROFILE_CACHE_LIMIT = 128;

    private static final Map<NbtCompound, ProfileComponent> PROFILE_CACHE = new HashMap<>();

    private MapCustomPlushSkins() {
    }

    /** The render layer for an explicit texture identifier. / 显式纹理标识的渲染层。 */
    public static @Nullable RenderLayer renderLayer(@Nullable Identifier texture) {
        return texture == null ? null : RenderLayer.getEntityTranslucent(texture);
    }

    /** The render layer of one plush's profile compound, null when no profile exists. / 一个玩偶 profile 复合的渲染层；没有 profile 时为 null。 */
    public static @Nullable RenderLayer renderLayer(@Nullable NbtCompound profileNbt) {
        return profileLayer(decodeProfile(profileNbt));
    }

    static @Nullable RenderLayer profileLayer(@Nullable ProfileComponent profile) {
        if (profile == null) {
            return null;
        }
        Identifier liveSkin = findLiveSkin(profile);
        if (liveSkin != null) {
            return RenderLayer.getEntityTranslucent(liveSkin);
        }
        // Like the original's insecure-skin step: whatever the provider answers — including the
        // default pair for textureless offline profiles — is used as-is, so premium profiles
        // whose textures arrive asynchronously simply repaint on the fly.
        // 与原作的 insecure-skin 步骤一致：提供器回答什么就用什么——无纹理的离线档案会拿到默认对——
        // 正版档案的纹理异步到达后直接就地换肤。
        GameProfile gameProfile = profile.gameProfile();
        SkinTextures fetched = MinecraftClient.getInstance().getSkinProvider().getSkinTextures(gameProfile);
        if (fetched != null && fetched.texture() != null) {
            return RenderLayer.getEntityTranslucent(fetched.texture());
        }
        return RenderLayer.getEntityCutoutNoCullZOffset(FALLBACK_TEXTURE);
    }

    /** The hard fallback when neither a custom texture nor a profile exists. / 既无自定义纹理也无 profile 时的硬兜底。 */
    public static RenderLayer fallbackLayer() {
        return RenderLayer.getEntityTranslucent(FALLBACK_TEXTURE);
    }

    /**
     * Decodes the archive's profile compound with vanilla's own codec — the format is the same
     * resolvable-profile serialization Mojang writes. Results cache by compound identity of
     * content: the entity hands out copies, so keying on the copy still hits because NBT equality
     * is structural. 用原版自己的编解码器解码归档的 profile 复合——其格式与 Mojang 写入的可解析档案序列化
     * 一致。按复合内容缓存：实体给出的是副本，因 NBT 相等是结构性的，副本作为键仍然命中。
     */
    public static @Nullable ProfileComponent decodeProfile(@Nullable NbtCompound profileNbt) {
        if (profileNbt == null) {
            return null;
        }
        synchronized (PROFILE_CACHE) {
            ProfileComponent cached = PROFILE_CACHE.get(profileNbt);
            if (cached != null) {
                return cached;
            }
        }
        ProfileComponent decoded = ProfileComponent.CODEC.parse(NbtOps.INSTANCE, profileNbt)
                .result().orElse(null);
        if (decoded != null) {
            synchronized (PROFILE_CACHE) {
                if (PROFILE_CACHE.size() >= PROFILE_CACHE_LIMIT) {
                    PROFILE_CACHE.clear();
                }
                PROFILE_CACHE.put(profileNbt, decoded);
            }
        }
        return decoded;
    }

    /**
     * Offline profiles carry no textures, and the skin provider then answers the default skin —
     * so the live players are searched first: the tab list by uuid or name (server-authoritative
     * even when a disguise effect repaints the world entity), then the loaded entity itself.
     * Only a real skin wins; defaults fall through to the profile's own asynchronous fetch.
     * 离线档案没有纹理，皮肤提供器会回答默认皮肤——因此先搜在线玩家：按 uuid 或名字查 Tab 列表（即便伪装
     * 效果重绘了世界实体，它仍由服务端权威给出），再查已加载的实体本身。只有真皮肤胜出；默认皮肤回落到
     * 档案自己的异步获取。
     */
    private static @Nullable Identifier findLiveSkin(ProfileComponent profile) {
        MinecraftClient client = MinecraftClient.getInstance();
        UUID id = profile.id().orElse(null);
        if (id == null) {
            id = profile.gameProfile().getId();
        }
        String name = profile.name().orElse(null);
        if ((name == null || name.isBlank()) && profile.gameProfile() != null) {
            name = profile.gameProfile().getName();
        }

        PlayerListEntry entry = findPlayerListEntry(client, id, name);
        Identifier tabSkin = skinTexture(entry == null ? null : entry.getSkinTextures());
        if (isCustomSkin(tabSkin)) {
            return tabSkin;
        }

        AbstractClientPlayerEntity player = findLoadedPlayer(client, id, name);
        if (player != null) {
            Identifier shown = skinTexture(player.getSkinTextures());
            if (isCustomSkin(shown)) {
                return shown;
            }
        }
        return null;
    }

    private static @Nullable PlayerListEntry findPlayerListEntry(MinecraftClient client, @Nullable UUID id,
            @Nullable String name) {
        ClientPlayNetworkHandler connection = client.getNetworkHandler();
        if (connection != null) {
            if (isRealId(id)) {
                PlayerListEntry byId = connection.getPlayerListEntry(id);
                if (byId != null) {
                    return byId;
                }
            }
            if (name != null && !name.isBlank()) {
                PlayerListEntry byName = connection.getPlayerListEntry(name);
                if (byName != null) {
                    return byName;
                }
                for (PlayerListEntry candidate : connection.getListedPlayerListEntries()) {
                    if (candidate.getProfile() != null && namesMatch(candidate.getProfile().getName(), name)) {
                        return candidate;
                    }
                }
            }
        }
        if (isRealId(id)) {
            PlayerListEntry cached = dev.doctor4t.wathe.client.WatheClient.PLAYER_ENTRIES_CACHE == null
                    ? null
                    : dev.doctor4t.wathe.client.WatheClient.PLAYER_ENTRIES_CACHE.get(id);
            if (cached != null) {
                return cached;
            }
        }
        if (name != null && !name.isBlank()
                && dev.doctor4t.wathe.client.WatheClient.PLAYER_ENTRIES_CACHE != null) {
            for (PlayerListEntry cached : dev.doctor4t.wathe.client.WatheClient.PLAYER_ENTRIES_CACHE.values()) {
                if (cached.getProfile() != null && namesMatch(cached.getProfile().getName(), name)) {
                    return cached;
                }
            }
        }
        return null;
    }

    private static @Nullable AbstractClientPlayerEntity findLoadedPlayer(MinecraftClient client, @Nullable UUID id,
            @Nullable String name) {
        ClientWorld world = client.world;
        if (world == null) {
            return null;
        }
        if (isRealId(id) && world.getPlayerByUuid(id) instanceof AbstractClientPlayerEntity byId) {
            return byId;
        }
        if (name == null || name.isBlank()) {
            return null;
        }
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (namesMatch(player.getGameProfile().getName(), name)) {
                return player;
            }
        }
        return null;
    }

    private static boolean isRealId(@Nullable UUID id) {
        return id != null && (id.getMostSignificantBits() != 0L || id.getLeastSignificantBits() != 0L);
    }

    private static boolean namesMatch(@Nullable String candidate, String wanted) {
        return candidate != null && candidate.equalsIgnoreCase(wanted);
    }

    private static @Nullable Identifier skinTexture(@Nullable SkinTextures skin) {
        return skin == null ? null : skin.texture();
    }

    /** A real skin is anything that is not the plain default pair, mirroring the original's test. / 真皮肤指不是朴素默认对的任何东西，与原作判定一致。 */
    private static boolean isCustomSkin(@Nullable Identifier texture) {
        if (texture == null || !"minecraft".equals(texture.getNamespace())) {
            return texture != null;
        }
        String path = texture.getPath();
        return !path.equals("textures/entity/player/wide/steve.png")
                && !path.equals("textures/entity/player/slim/alex.png");
    }
}
