/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block_entity.SREPlushBlockEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC; the profile compound is carried verbatim so
 * map-authored custom-player plushies never lose their stored skin binding.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Plush payload entity: the live {@code squash} value of the squish animation plus the optional
 * authoring data of the custom player plush — the {@code profile} compound verbatim (uuid int
 * array, name, texture properties, exactly as the attachments store it), {@code click_sound},
 * {@code custom_name} and {@code custom_texture}. The squash decays every tick like the
 * original: divide by three until it falls below 0.01.
 * <p>
 * 玩偶数据实体：挤压动画的即时 squash 值，外加自定义玩家玩偶的作者数据——profile 复合逐字段保留
 * （uuid int 数组、名字、纹理属性，与附件存储格式一致）、click_sound、custom_name 与 custom_texture。
 * squash 每 tick 衰减：除以三直至低于 0.01，与原作一致。
 */
public class MapPlushBlockEntity extends BlockEntity {
    private static final String TAG_PROFILE = "profile";
    private static final String TAG_CLICK_SOUND = "click_sound";
    private static final String TAG_CUSTOM_NAME = "custom_name";
    private static final String TAG_CUSTOM_TEXTURE = "custom_texture";

    public double squash;
    @Nullable
    private NbtCompound profile;
    @Nullable
    private Identifier clickSound;
    @Nullable
    private String customNameJson;
    @Nullable
    private Identifier customTexture;

    public MapPlushBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.plushEntityType(), pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, MapPlushBlockEntity plush) {
        if (plush.squash > 0.0) {
            plush.squash /= 3.0;
            if (plush.squash < 0.01) {
                plush.squash = 0.0;
                if (world != null) {
                    world.updateListeners(pos, state, state, 2);
                }
            }
        }
    }

    public void squish(int amount) {
        this.squash += amount;
        if (this.world != null) {
            this.world.updateListeners(this.pos, getCachedState(), getCachedState(), 2);
        }
        this.markDirty();
    }

    public @Nullable NbtCompound profile() {
        return profile == null ? null : profile.copy();
    }

    public @Nullable Identifier clickSound() {
        return clickSound;
    }

    public @Nullable Identifier customTexture() {
        return customTexture;
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        nbt.putDouble("squash", this.squash);
        if (this.profile != null) {
            nbt.put(TAG_PROFILE, this.profile.copy());
        }
        if (this.clickSound != null) {
            nbt.putString(TAG_CLICK_SOUND, this.clickSound.toString());
        }
        if (this.customNameJson != null) {
            nbt.putString(TAG_CUSTOM_NAME, this.customNameJson);
        }
        if (this.customTexture != null) {
            nbt.putString(TAG_CUSTOM_TEXTURE, this.customTexture.toString());
        }
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        this.squash = nbt.getDouble("squash");
        this.profile = nbt.contains(TAG_PROFILE, NbtElement.COMPOUND_TYPE)
                ? nbt.getCompound(TAG_PROFILE).copy() : null;
        if (nbt.contains(TAG_CLICK_SOUND, NbtElement.STRING_TYPE)) {
            this.clickSound = Identifier.tryParse(nbt.getString(TAG_CLICK_SOUND));
        }
        if (nbt.contains(TAG_CUSTOM_NAME, NbtElement.STRING_TYPE)) {
            this.customNameJson = nbt.getString(TAG_CUSTOM_NAME);
        } else {
            this.customNameJson = null;
        }
        if (nbt.contains(TAG_CUSTOM_TEXTURE, NbtElement.STRING_TYPE)) {
            this.customTexture = Identifier.tryParse(nbt.getString(TAG_CUSTOM_TEXTURE));
        }
    }

    @Override
    public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return createNbt(registryLookup);
    }
}
