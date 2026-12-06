package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The running team fight round of one world (CCA {@code sparkdlc:team_fight_round}): who is on which team (teams
 * are numbered from 1), whether the opening truce still holds, and, on the server only, the round clock and each
 * team's kills. Teams and the truce are synced to every client of the world, since the same rules answer there
 * (who may hurt whom, whom instinct outlines). Saved with the world, because Wathe saves its running game too: a
 * server that restarts in the middle of a round comes back with the same teams, clock and kills instead of a game
 * that nothing can end. Empty outside a team fight round, which is what {@link #active()} says.
 * 某个世界里正在进行的团队战对局（CCA {@code sparkdlc:team_fight_round}）：谁在哪支队伍（队伍从 1 开始编号）、开局的非交战时间
 * 是否仍然有效，以及仅在服务端保存的对局时钟与各队击杀数。队伍与非交战状态会同步给该世界的所有客户端，因为同样的规则也在客户端
 * 作答（谁能伤害谁、本能勾勒谁）。随世界存盘，因为 Wathe 也会保存进行中的对局：对局中途重启的服务器会带着同样的队伍、时钟与击杀数
 * 回来，而不是留下一局无人能结束的游戏。团队战对局之外为空，{@link #active()} 说的就是这一点。
 */
public final class TeamFightRoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<TeamFightRoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("team_fight_round"), TeamFightRoundComponent.class);

    private static final String TEAM_COUNT_KEY = "TeamCount";
    private static final String TRUCE_KEY = "Truce";
    private static final String TRUCE_TICKS_KEY = "TruceTicks";
    private static final String TICKS_KEY = "Ticks";
    private static final String DECIDED_KEY = "Decided";
    private static final String KILLS_KEY = "Kills";
    private static final String MEMBERS_KEY = "Members";
    private static final String MEMBER_ID_KEY = "Id";
    private static final String MEMBER_TEAM_KEY = "Team";
    private static final String MEMBER_ARMOR_KEY = "Armor";

    private final World world;
    private final Map<UUID, Integer> teams = new HashMap<>();
    private int teamCount;
    private boolean truce;
    // Server only: how long the truce of this round lasts (a mode built on the team fight may set its own).
    // 仅服务端：本局非交战时间的长度（建立在团队战之上的模式可以自行设定）。
    private int truceTicks = TeamFightRules.TRUCE_TICKS;
    // Server only. / 仅服务端。
    private int ticks;
    private int[] kills = new int[0];
    private boolean decided;
    // Server only: the armor set each Operator was handed this round, which is the one the shop refills.
    // 仅服务端：每名干员本局实际领到的护甲套，商店补充的就是它。
    private final Map<UUID, String> issuedArmor = new HashMap<>();

    public TeamFightRoundComponent(World world) {
        this.world = world;
    }

    /** Whether a team fight round runs in this world. / 该世界是否正在进行团队战对局。 */
    public boolean active() {
        return teamCount > 0;
    }

    public int teamCount() {
        return teamCount;
    }

    /** The team of a player, from 1; 0 for a player who is in no team. / 玩家所在的队伍，从 1 起；不在任何队伍中为 0。 */
    public int teamOf(UUID player) {
        return teams.getOrDefault(player, 0);
    }

    public int teamOf(PlayerEntity player) {
        return teamOf(player.getUuid());
    }

    public boolean sameTeam(PlayerEntity first, PlayerEntity second) {
        int team = teamOf(first);
        return team != 0 && team == teamOf(second);
    }

    public Map<UUID, Integer> teams() {
        return Collections.unmodifiableMap(teams);
    }

    /** Whether the opening truce still holds. / 开局的非交战时间是否仍然有效。 */
    public boolean truce() {
        return truce;
    }

    /** Server only: how long the truce of this round lasts. / 仅服务端：本局非交战时间的长度。 */
    public int truceTicks() {
        return truceTicks;
    }

    /** Server only: ticks since the round began. / 仅服务端：对局开始以来的刻数。 */
    public int ticks() {
        return ticks;
    }

    /** Server only: the kills of {@code team} on other teams. / 仅服务端：{@code team} 队对其他队伍的击杀数。 */
    public int kills(int team) {
        return team >= 1 && team <= kills.length ? kills[team - 1] : 0;
    }

    /** Server only: whether this round's result has been written. / 仅服务端：本局结果是否已写入。 */
    public boolean decided() {
        return decided;
    }

    /**
     * Server only: the armor set {@code player} was handed this round, "" for none. Not the saved loadout's: a loadout
     * saved after the truce belongs to the next round.
     * 仅服务端：{@code player} 本局领到的护甲套，没有则为 ""。不是已保存配装里的那一套：非交战时间之后保存的配装属于下一局。
     */
    public String issuedArmor(UUID player) {
        return issuedArmor.getOrDefault(player, "");
    }

    /** Server only. / 仅服务端。 */
    public void setIssuedArmor(UUID player, String armorSet) {
        if (armorSet.isEmpty()) {
            issuedArmor.remove(player);
        } else {
            issuedArmor.put(player, armorSet);
        }
    }

    /** Server only: begins a round with these teams, in the team fight's truce. / 仅服务端：以这些队伍开始一局，处于团队战的非交战时间。 */
    public void begin(Map<UUID, Integer> assigned, int teamCount) {
        begin(assigned, teamCount, TeamFightRules.TRUCE_TICKS);
    }

    /**
     * Server only: begins a round with these teams, in a truce of {@code truceTicks}.
     * 仅服务端：以这些队伍开始一局，处于长度为 {@code truceTicks} 的非交战时间。
     */
    public void begin(Map<UUID, Integer> assigned, int teamCount, int truceTicks) {
        teams.clear();
        teams.putAll(assigned);
        this.teamCount = teamCount;
        this.truceTicks = Math.max(1, truceTicks);
        truce = true;
        ticks = 0;
        kills = new int[teamCount];
        decided = false;
        issuedArmor.clear();
        KEY.sync(world);
    }

    /** Server only: one more round tick; returns the new count. / 仅服务端：对局再过一刻；返回新的刻数。 */
    public int tick() {
        ticks++;
        if (truce && ticks >= truceTicks) {
            truce = false;
            KEY.sync(world);
        }
        return ticks;
    }

    /**
     * Server only: the same teams start over in a new truce, in the same game: the next round of a mode that plays
     * several rounds in one Wathe game ({@code TeamFightService.restartRound}). Teams and kills stay.
     * 仅服务端：同样的队伍在同一局游戏里以新的非交战时间重新开始：即在一局 Wathe 游戏内进行多个回合的模式的下一回合
     * （{@code TeamFightService.restartRound}）。队伍与击杀数保留。
     */
    public void restart() {
        truce = true;
        ticks = 0;
        KEY.sync(world);
    }

    /** Server only. / 仅服务端。 */
    public void addKill(int team) {
        if (team >= 1 && team <= kills.length) {
            kills[team - 1]++;
        }
    }

    /** Server only. / 仅服务端。 */
    public void markDecided() {
        decided = true;
    }

    /** Server only: ends the round; a no-op when none runs. / 仅服务端：结束对局；没有对局时什么也不做。 */
    public void clear() {
        if (!active() && teams.isEmpty()) {
            return;
        }
        teams.clear();
        teamCount = 0;
        truce = false;
        truceTicks = TeamFightRules.TRUCE_TICKS;
        ticks = 0;
        kills = new int[0];
        decided = false;
        issuedArmor.clear();
        KEY.sync(world);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(teamCount);
        buf.writeBoolean(truce);
        buf.writeVarInt(teams.size());
        teams.forEach((player, team) -> {
            buf.writeUuid(player);
            buf.writeVarInt(team);
        });
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        teamCount = buf.readVarInt();
        truce = buf.readBoolean();
        teams.clear();
        int size = buf.readVarInt();
        for (int i = 0; i < size; i++) {
            UUID player = buf.readUuid();
            teams.put(player, buf.readVarInt());
        }
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        teams.clear();
        issuedArmor.clear();
        teamCount = Math.max(0, tag.getInt(TEAM_COUNT_KEY));
        truce = tag.getBoolean(TRUCE_KEY);
        truceTicks = tag.contains(TRUCE_TICKS_KEY, NbtElement.NUMBER_TYPE)
                ? Math.max(1, tag.getInt(TRUCE_TICKS_KEY)) : TeamFightRules.TRUCE_TICKS;
        ticks = Math.max(0, tag.getInt(TICKS_KEY));
        decided = tag.getBoolean(DECIDED_KEY);
        kills = new int[teamCount];
        int[] saved = tag.getIntArray(KILLS_KEY);
        System.arraycopy(saved, 0, kills, 0, Math.min(saved.length, kills.length));
        NbtList members = tag.getList(MEMBERS_KEY, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < members.size(); i++) {
            NbtCompound member = members.getCompound(i);
            int team = member.getInt(MEMBER_TEAM_KEY);
            if (!member.containsUuid(MEMBER_ID_KEY) || team < 1 || team > teamCount) {
                continue;
            }
            UUID id = member.getUuid(MEMBER_ID_KEY);
            teams.put(id, team);
            String armor = member.getString(MEMBER_ARMOR_KEY);
            if (!armor.isEmpty()) {
                issuedArmor.put(id, armor);
            }
        }
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (!active()) {
            // Nothing outside a round, as before the round was saved. / 对局之外不写任何内容，与对局尚不存盘时相同。
            return;
        }
        tag.putInt(TEAM_COUNT_KEY, teamCount);
        tag.putBoolean(TRUCE_KEY, truce);
        // Only a truce of another length is written, so a team fight round saves as before.
        // 只写入长度不同的非交战时间，团队战对局的存档与以往相同。
        if (truceTicks != TeamFightRules.TRUCE_TICKS) {
            tag.putInt(TRUCE_TICKS_KEY, truceTicks);
        }
        tag.putInt(TICKS_KEY, ticks);
        tag.putBoolean(DECIDED_KEY, decided);
        tag.putIntArray(KILLS_KEY, kills.clone());
        NbtList members = new NbtList();
        teams.forEach((id, team) -> {
            NbtCompound member = new NbtCompound();
            member.putUuid(MEMBER_ID_KEY, id);
            member.putInt(MEMBER_TEAM_KEY, team);
            String armor = issuedArmor.get(id);
            if (armor != null) {
                member.putString(MEMBER_ARMOR_KEY, armor);
            }
            members.add(member);
        });
        tag.put(MEMBERS_KEY, members);
    }
}
