package dev.caecorthus.sparkdlc.gamemode.demolition;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * The running demolition match of one world (CCA {@code sparkdlc:demolition_round}), next to the teams of
 * {@code TeamFightRoundComponent}: which team attacks in the round being played and, once the bomb is planted, where
 * it stands; and of the match (owner 2026-12-06: {@link DemolitionRules#TOTAL_ROUNDS} rounds with a side switch),
 * which round this is, how many rounds each team has won, which team attacked first and how long the pause before
 * the next round still lasts. The attacking team and whether the bomb is planted are synced to every client of the
 * world, since the bomb's outline is decided there; the place and the match are the server's (the players read the
 * score in titles and chat). Saved with the world like the teams, so a server that restarts in the middle of a match
 * comes back in the same round with the same score and, if there was one, a bomb to defuse; the fuse itself is
 * Wathe's round clock, which Wathe saves. Empty outside a demolition match, which is what {@link #active()} says.
 * 某个世界里正在进行的爆破比赛（CCA {@code sparkdlc:demolition_round}），与 {@code TeamFightRoundComponent} 的队伍并存：当前回合
 * 哪支队伍进攻，以及炸弹安放后的位置；还有比赛本身（所有者 2026-12-06：共 {@link DemolitionRules#TOTAL_ROUNDS} 回合并换边）：
 * 现在是第几回合、各队已赢下几回合、哪支队伍先攻，以及下一回合开始前的间隔还剩多久。进攻队伍与炸弹是否已安放会同步给该世界的
 * 所有客户端，因为炸弹的描边在客户端判定；位置与比赛进度只在服务端（玩家从标题与聊天栏读到比分）。与队伍一样随世界存盘，因此
 * 比赛中途重启的服务器会回到同一回合、同样的比分，若当时有炸弹则仍有一颗待拆；引信本身就是 Wathe 的对局时钟，由 Wathe 存盘。
 * 爆破比赛之外为空，{@link #active()} 说的就是这一点。
 */
public final class DemolitionRoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<DemolitionRoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("demolition_round"), DemolitionRoundComponent.class);

    private static final String ATTACKERS_KEY = "Attackers";
    private static final String PLANTED_KEY = "Planted";
    private static final String BOMB_X_KEY = "BombX";
    private static final String BOMB_Y_KEY = "BombY";
    private static final String BOMB_Z_KEY = "BombZ";
    private static final String ROUND_KEY = "Round";
    private static final String FIRST_ATTACKERS_KEY = "FirstAttackers";
    private static final String SCORES_KEY = "Scores";
    private static final String INTERMISSION_KEY = "Intermission";

    private final World world;
    private int attackers;
    private boolean planted;
    // Server only. / 仅服务端。
    private @Nullable Vec3d bombPos;
    // Server only, the match: the round being played (from 1), the team that attacked in the first round, the rounds
    // won by team 1 and team 2, and the ticks left of the pause between two rounds (0 while a round is played).
    // 仅服务端，比赛进度：正在进行的回合（从 1 起）、第一回合的进攻队伍、第 1 队与第 2 队各自赢下的回合数，以及两回合之间的间隔
    // 还剩多少刻（回合进行中为 0）。
    private int roundNumber;
    private int firstAttackers;
    private final int[] scores = new int[DemolitionRules.TEAMS];
    private int intermission;

    public DemolitionRoundComponent(World world) {
        this.world = world;
    }

    /** Whether a demolition match runs in this world. / 该世界是否正在进行爆破比赛。 */
    public boolean active() {
        return attackers > 0;
    }

    /** The team attacking in this round, 0 outside a match. / 本回合的进攻队伍；比赛之外为 0。 */
    public int attackers() {
        return attackers;
    }

    /** The team defending in this round, 0 outside a match. / 本回合的防守队伍；比赛之外为 0。 */
    public int defenders() {
        return active() ? DemolitionRules.defenders(attackers) : 0;
    }

    public boolean planted() {
        return planted;
    }

    /** Server only: where the planted bomb stands (its feet), null while it is not planted. / 仅服务端：已安放炸弹的位置（底部），未安放时为 null。 */
    public @Nullable Vec3d bombPos() {
        return bombPos;
    }

    /** Server only: the round being played, from 1; 0 outside a match. / 仅服务端：正在进行的回合，从 1 起；比赛之外为 0。 */
    public int roundNumber() {
        return roundNumber;
    }

    /** Server only: the team that attacked in the first round. / 仅服务端：第一回合的进攻队伍。 */
    public int firstAttackers() {
        return firstAttackers;
    }

    /** Server only: the rounds {@code team} has won in this match. / 仅服务端：{@code team} 队在本场比赛中赢下的回合数。 */
    public int score(int team) {
        return team >= 1 && team <= scores.length ? scores[team - 1] : 0;
    }

    /**
     * Server only: whether the match is between two rounds: the last one is decided and counted, the next has not
     * begun.
     * 仅服务端：比赛是否处于两回合之间：上一回合已分出胜负并计分，下一回合尚未开始。
     */
    public boolean intermission() {
        return intermission > 0;
    }

    /** Server only: the ticks left of the pause between two rounds. / 仅服务端：两回合之间的间隔还剩多少刻。 */
    public int intermissionTicks() {
        return intermission;
    }

    /**
     * Server only: begins a match whose first round {@code attackers} attack.
     * 仅服务端：开始一场比赛，第一回合由 {@code attackers} 队进攻。
     */
    public void begin(int attackers) {
        this.attackers = attackers;
        planted = false;
        bombPos = null;
        roundNumber = 1;
        firstAttackers = attackers;
        scores[0] = 0;
        scores[1] = 0;
        intermission = 0;
        KEY.sync(world);
    }

    /** Server only. / 仅服务端。 */
    public void plant(Vec3d pos) {
        planted = true;
        bombPos = pos;
        KEY.sync(world);
    }

    /**
     * Server only: the round being played is decided and goes to {@code winner} (a team number; anything else is a
     * round nobody won).
     * 仅服务端：正在进行的回合已分出胜负，记给 {@code winner}（队伍编号；其他值表示无人赢下这一回合）。
     */
    public void winRound(int winner) {
        if (winner >= 1 && winner <= scores.length) {
            scores[winner - 1]++;
        }
    }

    /** Server only: the pause before the next round begins. / 仅服务端：下一回合开始前的间隔开始。 */
    public void beginIntermission(int ticks) {
        intermission = Math.max(1, ticks);
    }

    /**
     * Server only: one tick of the pause between two rounds; true in the tick it runs out.
     * 仅服务端：两回合间隔的一刻；在间隔结束的那一刻返回 true。
     */
    public boolean tickIntermission() {
        return intermission > 0 && --intermission == 0;
    }

    /**
     * Server only: the next round begins. The bomb is unplanted again and the side of each team is the one that
     * round has ({@link DemolitionRules#attackersOfRound}).
     * 仅服务端：开始下一回合。炸弹回到未安放状态，各队的攻守取该回合应有的一方（{@link DemolitionRules#attackersOfRound}）。
     */
    public void nextRound() {
        roundNumber++;
        attackers = DemolitionRules.attackersOfRound(firstAttackers, roundNumber);
        planted = false;
        bombPos = null;
        intermission = 0;
        KEY.sync(world);
    }

    /** Server only: ends the match; a no-op when none runs. / 仅服务端：结束比赛；没有比赛时什么也不做。 */
    public void clear() {
        if (!active()) {
            return;
        }
        attackers = 0;
        planted = false;
        bombPos = null;
        roundNumber = 0;
        firstAttackers = 0;
        scores[0] = 0;
        scores[1] = 0;
        intermission = 0;
        KEY.sync(world);
    }

    // The packet is as it was before the match existed: the clients need the side and the plant, nothing else.
    // 数据包与比赛出现之前相同：客户端只需要攻守与是否已安放。
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(attackers);
        buf.writeBoolean(planted);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        attackers = buf.readVarInt();
        planted = buf.readBoolean();
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        int saved = tag.getInt(ATTACKERS_KEY);
        attackers = saved == 1 || saved == 2 ? saved : 0;
        planted = attackers > 0 && tag.getBoolean(PLANTED_KEY);
        bombPos = planted ? new Vec3d(tag.getDouble(BOMB_X_KEY), tag.getDouble(BOMB_Y_KEY), tag.getDouble(BOMB_Z_KEY))
                : null;
        scores[0] = 0;
        scores[1] = 0;
        if (attackers == 0) {
            roundNumber = 0;
            firstAttackers = 0;
            intermission = 0;
            return;
        }
        // A round saved before the match existed is its first round. / 在比赛出现之前存盘的对局即其第一回合。
        roundNumber = Math.max(1, tag.getInt(ROUND_KEY));
        int first = tag.getInt(FIRST_ATTACKERS_KEY);
        firstAttackers = first == 1 || first == 2 ? first
                : DemolitionRules.attackersOfRound(attackers, roundNumber);
        if (tag.contains(SCORES_KEY, NbtElement.INT_ARRAY_TYPE)) {
            int[] savedScores = tag.getIntArray(SCORES_KEY);
            for (int i = 0; i < Math.min(savedScores.length, scores.length); i++) {
                scores[i] = Math.max(0, savedScores[i]);
            }
        }
        intermission = Math.max(0, tag.getInt(INTERMISSION_KEY));
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (!active()) {
            // Nothing outside a match. / 比赛之外不写任何内容。
            return;
        }
        tag.putInt(ATTACKERS_KEY, attackers);
        tag.putBoolean(PLANTED_KEY, planted);
        if (planted && bombPos != null) {
            tag.putDouble(BOMB_X_KEY, bombPos.x);
            tag.putDouble(BOMB_Y_KEY, bombPos.y);
            tag.putDouble(BOMB_Z_KEY, bombPos.z);
        }
        tag.putInt(ROUND_KEY, roundNumber);
        tag.putInt(FIRST_ATTACKERS_KEY, firstAttackers);
        tag.putIntArray(SCORES_KEY, scores.clone());
        if (intermission > 0) {
            tag.putInt(INTERMISSION_KEY, intermission);
        }
    }
}
