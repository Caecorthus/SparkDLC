package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:sack_ghost_victim} (NEVER_COPY, never saved): what the Sack Ghost's powers and
 * the ghost arts do to a player right now, synced only to that player for its own screen. {@link #veilTicks} is the
 * Veil's black hands, {@link #suppressTicks} the realm's opening freeze (role skills blocked), {@link #pressured}
 * standing in the realm's 15-block aura, {@link #condemned} carrying a mark of the open realm, {@link #parasiteTicks}
 * a Parasite, and {@link #realmHitFlash} a number that changes on every realm hit taken.
 *
 * <p>The three tick counts go down once per server tick through {@link #tickDown} (the arts' upkeep calls it; no
 * sync, the client counts down by itself). Every setter syncs a change.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:sack_ghost_victim}（NEVER_COPY，从不保存）：布袋鬼的能力与诡物此刻对一名玩家造成的影响，只同步给
 * 该玩家用于其自己的画面。{@link #veilTicks} 是鬼遮眼的黑手，{@link #suppressTicks} 是里世界开启时的冻结（职业技能被封），
 * {@link #pressured} 表示身处里世界的 15 格压迫范围，{@link #condemned} 表示带有当前里世界的标记，{@link #parasiteTicks} 是寄生，
 * {@link #realmHitFlash} 是每次被里世界近战命中都会变化的数字。
 *
 * <p>三项刻数由 {@link #tickDown} 每服务端刻减一（诡物维护调用；不同步，客户端自行倒数）。每个 setter 在变化时同步。</p>
 */
public final class SackGhostVictimComponent implements AutoSyncedComponent, ClientTickingComponent {
    public static final ComponentKey<SackGhostVictimComponent> KEY = ComponentRegistry.getOrCreate(
            SackGhostRules.VICTIM_COMPONENT_ID, SackGhostVictimComponent.class);

    /** {@link #tickDown} answer bits: which count reached 0 on this tick. / {@link #tickDown} 的返回位：哪项计数在本刻归零。 */
    public static final int VEIL_ENDED = 1;
    public static final int SUPPRESS_ENDED = 2;
    public static final int PARASITE_ENDED = 4;

    private static final int FLAG_PRESSURED = 1;
    private static final int FLAG_CONDEMNED = 2;

    private final PlayerEntity player;
    private int veilTicks;
    private int suppressTicks;
    private int parasiteTicks;
    private boolean pressured;
    private boolean condemned;
    private int realmHitFlash;

    public SackGhostVictimComponent(PlayerEntity player) {
        this.player = player;
    }

    /** Left of the Veil's cover. / 鬼遮眼遮挡的剩余刻数。 */
    public int veilTicks() {
        return veilTicks;
    }

    public void setVeilTicks(int ticks) {
        int next = Math.max(0, ticks);
        if (next != veilTicks) {
            veilTicks = next;
            sync();
        }
    }

    /** Left of the opening freeze: role skills are blocked while above 0. / 开启冻结的剩余刻数：大于 0 时职业技能被封。 */
    public int suppressTicks() {
        return suppressTicks;
    }

    public void setSuppressTicks(int ticks) {
        int next = Math.max(0, ticks);
        if (next != suppressTicks) {
            suppressTicks = next;
            sync();
        }
    }

    /** Left of a Parasite on this player. / 该玩家身上寄生的剩余刻数。 */
    public int parasiteTicks() {
        return parasiteTicks;
    }

    public void setParasiteTicks(int ticks) {
        int next = Math.max(0, ticks);
        if (next != parasiteTicks) {
            parasiteTicks = next;
            sync();
        }
    }

    /** Whether the player stands in an open realm's 15-block aura. / 玩家是否身处开启中的里世界的 15 格压迫范围。 */
    public boolean pressured() {
        return pressured;
    }

    public void setPressured(boolean pressured) {
        if (pressured != this.pressured) {
            this.pressured = pressured;
            sync();
        }
    }

    /** Whether the player carries a mark of the open realm. / 玩家是否带有当前里世界的标记。 */
    public boolean condemned() {
        return condemned;
    }

    public void setCondemned(boolean condemned) {
        if (condemned != this.condemned) {
            this.condemned = condemned;
            sync();
        }
    }

    /** Changes on every realm hit taken (0..127, wraps). / 每次被里世界近战命中都会变化（0..127，循环）。 */
    public int realmHitFlash() {
        return realmHitFlash;
    }

    /** Server only: a realm hit landed on this player. / 仅服务端：一次里世界近战命中了该玩家。 */
    public void bumpRealmHitFlash() {
        realmHitFlash = (realmHitFlash + 1) & 0x7F;
        sync();
    }

    /**
     * Server only, once per server tick: one tick off the three counts, without a sync. Returns the bits of the
     * counts that reached 0 on this tick ({@link #VEIL_ENDED}, {@link #SUPPRESS_ENDED}, {@link #PARASITE_ENDED}); an
     * end is synced.
     * 仅服务端，每服务端刻一次：三项计数各减一刻，不同步。返回本刻归零的计数对应的位；归零会同步。
     */
    public int tickDown() {
        int ended = 0;
        if (veilTicks > 0 && --veilTicks == 0) {
            ended |= VEIL_ENDED;
        }
        if (suppressTicks > 0 && --suppressTicks == 0) {
            ended |= SUPPRESS_ENDED;
        }
        if (parasiteTicks > 0 && --parasiteTicks == 0) {
            ended |= PARASITE_ENDED;
        }
        if (ended != 0) {
            sync();
        }
        return ended;
    }

    /** Whether anything is set. / 是否有任何状态。 */
    public boolean active() {
        return veilTicks > 0 || suppressTicks > 0 || parasiteTicks > 0 || pressured || condemned || realmHitFlash != 0;
    }

    public void clear() {
        if (!active()) {
            return;
        }
        veilTicks = 0;
        suppressTicks = 0;
        parasiteTicks = 0;
        pressured = false;
        condemned = false;
        realmHitFlash = 0;
        sync();
    }

    private void sync() {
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
        buf.writeVarInt(veilTicks);
        buf.writeVarInt(suppressTicks);
        buf.writeVarInt(parasiteTicks);
        buf.writeByte((pressured ? FLAG_PRESSURED : 0) | (condemned ? FLAG_CONDEMNED : 0));
        buf.writeByte(realmHitFlash);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        veilTicks = Math.max(0, buf.readVarInt());
        suppressTicks = Math.max(0, buf.readVarInt());
        parasiteTicks = Math.max(0, buf.readVarInt());
        int flags = buf.readByte();
        pressured = (flags & FLAG_PRESSURED) != 0;
        condemned = (flags & FLAG_CONDEMNED) != 0;
        realmHitFlash = buf.readByte() & 0x7F;
    }

    /** The client's local countdown between two syncs. / 客户端在两次同步之间的本地倒数。 */
    @Override
    public void clientTick() {
        if (veilTicks > 0) {
            veilTicks--;
        }
        if (suppressTicks > 0) {
            suppressTicks--;
        }
        if (parasiteTicks > 0) {
            parasiteTicks--;
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
