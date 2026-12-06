package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * The server-wide team fight settings an administrator keeps (CCA {@code sparkdlc:team_fight_settings}, on the
 * scoreboard): the Operator's maximum of single body parts where it differs from the mode's default
 * ({@code healthSet}), the armor sets offered to the Operators ({@code armorSet}), and whether the running round
 * switched the body-health mode on by itself, so a round that ended in a crash still gives the switch back. Saved,
 * never synced: the loadout screen and the armor-set editor are sent what they need.
 * 管理员维护的全服团队战设置（CCA {@code sparkdlc:team_fight_settings}，挂在计分板上）：干员个别部位不同于模式默认值的血量上限
 * （{@code healthSet}）、提供给干员的护甲套（{@code armorSet}），以及当前对局是否自行打开了部位血量模式——这样即使对局因崩溃而
 * 中断，开关仍会被还原。写入存档，从不同步：配装界面与护甲套编辑界面所需的内容会随包发送。
 */
public final class TeamFightSettingsComponent implements Component {
    public static final ComponentKey<TeamFightSettingsComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("team_fight_settings"), TeamFightSettingsComponent.class);

    private static final BodyPart[] PARTS = BodyPart.values();
    private static final String PART_MAX_KEY = "PartMax";
    private static final String ARMOR_SETS_KEY = "ArmorSets";
    private static final String HEALTH_MODE_FORCED_KEY = "HealthModeForced";

    // 0: the mode's default for that part. / 0 表示该部位取模式默认值。
    private final int[] partMax = new int[PARTS.length];
    private final List<ArmorSet> armorSets = new ArrayList<>();
    private boolean healthModeForced;

    public TeamFightSettingsComponent(Scoreboard scoreboard) {
    }

    public TeamFightSettingsComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this(scoreboard);
    }

    public static TeamFightSettingsComponent get(MinecraftServer server) {
        return KEY.get(server.getScoreboard());
    }

    /** The Operator's base maximum of every part, indexed by ordinal. / 干员每个部位的基础上限，以序号为下标。 */
    public int[] partMax() {
        int[] max = TeamFightRules.defaultPartMax();
        for (BodyPart part : PARTS) {
            if (partMax[part.ordinal()] > 0) {
                max[part.ordinal()] = partMax[part.ordinal()];
            }
        }
        return max;
    }

    public int partMax(BodyPart part) {
        return partMax()[part.ordinal()];
    }

    public void setPartMax(BodyPart part, int max) {
        partMax[part.ordinal()] = BodyHealthRules.clampBase(max);
    }

    public List<ArmorSet> armorSets() {
        return List.copyOf(armorSets);
    }

    public void setArmorSets(List<ArmorSet> sets) {
        armorSets.clear();
        armorSets.addAll(sets);
    }

    /** Whether the running round switched the body-health mode on. / 当前对局是否自行打开了部位血量模式。 */
    public boolean healthModeForced() {
        return healthModeForced;
    }

    public void setHealthModeForced(boolean forced) {
        healthModeForced = forced;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        int[] saved = tag.getIntArray(PART_MAX_KEY);
        for (BodyPart part : PARTS) {
            int value = part.ordinal() < saved.length ? saved[part.ordinal()] : 0;
            partMax[part.ordinal()] = value > 0 ? BodyHealthRules.clampBase(value) : 0;
        }
        armorSets.clear();
        NbtList list = tag.getList(ARMOR_SETS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            armorSets.add(ArmorSet.fromNbt(list.getCompound(i), registryLookup));
        }
        healthModeForced = tag.getBoolean(HEALTH_MODE_FORCED_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.putIntArray(PART_MAX_KEY, partMax.clone());
        NbtList list = new NbtList();
        for (ArmorSet set : armorSets) {
            list.add(set.toNbt(registryLookup));
        }
        tag.put(ARMOR_SETS_KEY, list);
        tag.putBoolean(HEALTH_MODE_FORCED_KEY, healthModeForced);
    }
}
