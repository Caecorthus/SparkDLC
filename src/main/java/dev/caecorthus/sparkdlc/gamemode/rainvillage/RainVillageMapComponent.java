package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

/**
 * What an administrator set up for the Rain-Prayer Village mode on one map (CCA {@code sparkdlc:rain_village_map}; a
 * Wathe map is a dimension, so a world component is per map): how many Vengeful Souls a round here has
 * ({@code /sparkdlc rainVillage souls}). Saved with the world, server only, never synced.
 * 管理员为某张地图设置的祈雨村模式数据（CCA {@code sparkdlc:rain_village_map}；Wathe 的一张地图就是一个维度，因此世界组件即按地图
 * 保存）：此地图一局有多少名怨魂（{@code /sparkdlc rainVillage souls}）。随存档保存，仅服务端，从不同步。
 */
public final class RainVillageMapComponent implements Component {
    public static final ComponentKey<RainVillageMapComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("rain_village_map"), RainVillageMapComponent.class);

    private static final String SOULS_KEY = "Souls";

    private int souls = RainVillageRules.AUTO_SOULS;

    public RainVillageMapComponent(World world) {
    }

    /**
     * The configured soul count of a round here; {@link RainVillageRules#AUTO_SOULS} when never set (the mode then
     * takes its default). The round bounds it by the players ({@link RainVillageRules#soulCount}).
     * 此地图设定的一局怨魂数；从未设定时为 {@link RainVillageRules#AUTO_SOULS}（此时由模式取默认值）。对局会按玩家数对它限幅
     * （{@link RainVillageRules#soulCount}）。
     */
    public int souls() {
        return souls;
    }

    public void setSouls(int souls) {
        this.souls = Math.max(RainVillageRules.AUTO_SOULS, souls);
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        souls = Math.max(RainVillageRules.AUTO_SOULS, tag.getInt(SOULS_KEY));
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Written only once set, so a map that never used the mode saves nothing. / 仅在设定后写入，从未用过本模式的地图不写任何内容。
        if (souls != RainVillageRules.AUTO_SOULS) {
            tag.putInt(SOULS_KEY, souls);
        }
    }
}
