package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

/**
 * The loadout a player saved with {@code /sparkdlc:loadOut} (CCA {@code sparkdlc:team_fight_loadout}, ALWAYS_COPY):
 * kept across rounds, deaths and sessions; absent until the player saves one, and the mode then starts them with
 * its default ({@code TeamFightLoadouts.orDefault}). Server only, never synced: the loadout screen is sent it.
 * 玩家用 {@code /sparkdlc:loadOut} 保存的配装（CCA {@code sparkdlc:team_fight_loadout}，ALWAYS_COPY）：跨对局、死亡与会话保留；
 * 玩家保存之前不存在，此时模式以默认配装让其开局（{@code TeamFightLoadouts.orDefault}）。仅服务端，从不同步：配装界面打开时会随包发送。
 */
public final class TeamFightLoadoutComponent implements Component {
    public static final ComponentKey<TeamFightLoadoutComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("team_fight_loadout"), TeamFightLoadoutComponent.class);

    private static final String LOADOUT_KEY = "Loadout";

    private @Nullable Loadout loadout;

    public TeamFightLoadoutComponent(PlayerEntity player) {
    }

    /** Null until the player saved one. / 玩家保存之前为 null。 */
    public @Nullable Loadout loadout() {
        return loadout;
    }

    public void setLoadout(Loadout loadout) {
        this.loadout = loadout;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        loadout = tag.contains(LOADOUT_KEY, NbtElement.COMPOUND_TYPE)
                ? Loadout.fromNbt(tag.getCompound(LOADOUT_KEY)) : null;
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (loadout != null) {
            tag.put(LOADOUT_KEY, loadout.toNbt());
        }
    }
}
