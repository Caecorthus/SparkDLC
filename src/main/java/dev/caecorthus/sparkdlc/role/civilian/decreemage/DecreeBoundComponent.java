package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Stable CCA contract {@code sparkdlc:decree_bound} (NEVER_COPY, never saved), on every player of any role and synced
 * to the owner only: the decree domains this player stands in right now, the spared caster's own 禁止光明 included.
 * It is THE state every decree restriction reads, on both sides, through {@link Decrees}. The server
 * ({@link DecreeDomainService}) rewrites it at the end of every world tick from live distances and at the very tick
 * of a cast; a write syncs only when the list changed, so a player who stays put costs no packet. On a client only
 * the local player's copy is ever filled: every other player's reads empty there.
 * 稳定 CCA 契约 {@code sparkdlc:decree_bound}（NEVER_COPY，从不存盘），存在于任何职业的每名玩家身上，只同步给本人：该玩家此刻
 * 身处的律令领域，包括被豁免的施法者自己的“禁止光明”。它是所有律令限制在两端经由 {@link Decrees} 读取的唯一状态。服务端
 * （{@link DecreeDomainService}）在每个世界刻末按实时距离重写它，施放的当刻也会立即写入；只有列表变化时才同步，原地不动的玩家不产生
 * 数据包。客户端上只有本地玩家的副本会被填充：其他玩家的副本在客户端始终为空。
 */
public final class DecreeBoundComponent implements AutoSyncedComponent {
    public static final ComponentKey<DecreeBoundComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("decree_bound"), DecreeBoundComponent.class);
    /** More domains than this in one sync are not read (one per mage, so far beyond any round). / 单次同步超过此数的领域不再读取（每位法师一个，远超任何对局）。 */
    static final int MAX_SYNCED_DOMAINS = 64;

    private final PlayerEntity player;
    private List<DecreeDomain> domains = List.of();

    public DecreeBoundComponent(PlayerEntity player) {
        this.player = player;
    }

    /** The domains around this player, in cast order; immutable. / 该玩家周围的领域，按施放顺序；不可变。 */
    public List<DecreeDomain> domains() {
        return domains;
    }

    /** Server only: replaces the list and syncs the owner when it changed. / 仅服务端：替换列表，有变化时同步给本人。 */
    void setDomains(List<DecreeDomain> next) {
        if (domains.equals(next)) {
            return;
        }
        domains = List.copyOf(next);
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(domains.size());
        for (DecreeDomain domain : domains) {
            buf.writeUuid(domain.caster());
            buf.writeVarInt(domain.decree().ordinal());
            buf.writeVarLong(domain.endTick());
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        int count = buf.readVarInt();
        List<DecreeDomain> read = new ArrayList<>(Math.clamp(count, 0, MAX_SYNCED_DOMAINS));
        for (int i = 0; i < count && i < MAX_SYNCED_DOMAINS; i++) {
            UUID caster = buf.readUuid();
            Decree decree = Decree.byOrdinal(buf.readVarInt());
            long endTick = buf.readVarLong();
            if (decree != null) {
                read.add(new DecreeDomain(caster, decree, endTick));
            }
        }
        domains = List.copyOf(read);
    }

    // Never saved: a domain is at most 11 s long and is rebuilt from distances every tick.
    // 从不存盘：领域最长 11 秒，并且每刻按距离重建。
    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
