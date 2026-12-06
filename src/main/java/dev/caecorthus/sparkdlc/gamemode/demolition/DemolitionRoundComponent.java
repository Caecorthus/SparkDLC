package dev.caecorthus.sparkdlc.gamemode.demolition;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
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
 * The running demolition round of one world (CCA {@code sparkdlc:demolition_round}), next to the teams of
 * {@code TeamFightRoundComponent}: which team attacks and, once the bomb is planted, where it stands. The attacking
 * team and whether the bomb is planted are synced to every client of the world, since the bomb's outline is decided
 * there; the place is the server's. Saved with the world like the teams, so a server that restarts in the middle of
 * a round still has a bomb to defuse; the fuse itself is Wathe's round clock, which Wathe saves. Empty outside a
 * demolition round, which is what {@link #active()} says.
 * 某个世界里正在进行的爆破对局（CCA {@code sparkdlc:demolition_round}），与 {@code TeamFightRoundComponent} 的队伍并存：哪支队伍进攻，
 * 以及炸弹安放后的位置。进攻队伍与炸弹是否已安放会同步给该世界的所有客户端，因为炸弹的描边在客户端判定；位置只在服务端。与队伍一样
 * 随世界存盘，因此对局中途重启的服务器仍有一颗待拆的炸弹；引信本身就是 Wathe 的对局时钟，由 Wathe 存盘。爆破对局之外为空，
 * {@link #active()} 说的就是这一点。
 */
public final class DemolitionRoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<DemolitionRoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("demolition_round"), DemolitionRoundComponent.class);

    private static final String ATTACKERS_KEY = "Attackers";
    private static final String PLANTED_KEY = "Planted";
    private static final String BOMB_X_KEY = "BombX";
    private static final String BOMB_Y_KEY = "BombY";
    private static final String BOMB_Z_KEY = "BombZ";

    private final World world;
    private int attackers;
    private boolean planted;
    // Server only. / 仅服务端。
    private @Nullable Vec3d bombPos;

    public DemolitionRoundComponent(World world) {
        this.world = world;
    }

    /** Whether a demolition round runs in this world. / 该世界是否正在进行爆破对局。 */
    public boolean active() {
        return attackers > 0;
    }

    /** The attacking team, 0 outside a round. / 进攻队伍；对局之外为 0。 */
    public int attackers() {
        return attackers;
    }

    /** The defending team, 0 outside a round. / 防守队伍；对局之外为 0。 */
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

    /** Server only: begins a round in which {@code attackers} carry the bomb. / 仅服务端：开始一局，由 {@code attackers} 队携带炸弹。 */
    public void begin(int attackers) {
        this.attackers = attackers;
        planted = false;
        bombPos = null;
        KEY.sync(world);
    }

    /** Server only. / 仅服务端。 */
    public void plant(Vec3d pos) {
        planted = true;
        bombPos = pos;
        KEY.sync(world);
    }

    /** Server only: ends the round; a no-op when none runs. / 仅服务端：结束对局；没有对局时什么也不做。 */
    public void clear() {
        if (!active()) {
            return;
        }
        attackers = 0;
        planted = false;
        bombPos = null;
        KEY.sync(world);
    }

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
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (!active()) {
            // Nothing outside a round. / 对局之外不写任何内容。
            return;
        }
        tag.putInt(ATTACKERS_KEY, attackers);
        tag.putBoolean(PLANTED_KEY, planted);
        if (planted && bombPos != null) {
            tag.putDouble(BOMB_X_KEY, bombPos.x);
            tag.putDouble(BOMB_Y_KEY, bombPos.y);
            tag.putDouble(BOMB_Z_KEY, bombPos.z);
        }
    }
}
