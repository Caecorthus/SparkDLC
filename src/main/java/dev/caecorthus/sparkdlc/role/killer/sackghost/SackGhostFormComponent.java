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

/**
 * Stable CCA contract {@code sparkdlc:sack_ghost_form} (NEVER_COPY, never saved): what a player looks like because of
 * the Sack Ghost's powers, as a bitmask synced to EVERYONE who tracks the player. {@link #REALM} is the ghost form of
 * an open realm, {@link #SHADE} the 12 s after a substitute death, {@link #SHROUD} the Shroud art (any holder). The
 * client's renderers and the Taotie's selection veto read it; server code goes through {@link SackGhostForms}.
 * 稳定 CCA 契约 {@code sparkdlc:sack_ghost_form}（NEVER_COPY，从不保存）：玩家因布袋鬼的能力而呈现的外观，以位掩码同步给所有
 * 追踪该玩家的人。{@link #REALM} 是里世界开启时的鬼形态，{@link #SHADE} 是替死后的 12 秒，{@link #SHROUD} 是隐身诡物（任何持有者）。
 * 客户端渲染与饕餮的选取否决读取它；服务端代码经由 {@link SackGhostForms}。
 */
public final class SackGhostFormComponent implements AutoSyncedComponent {
    public static final ComponentKey<SackGhostFormComponent> KEY = ComponentRegistry.getOrCreate(
            SackGhostRules.FORM_COMPONENT_ID, SackGhostFormComponent.class);

    /** The ghost form of an open realm. / 里世界开启时的鬼形态。 */
    public static final int REALM = 1;
    /** The shade after a substitute death. / 替死后的鬼影。 */
    public static final int SHADE = 2;
    /** The Shroud art: not drawn at all. / 隐身诡物：完全不绘制。 */
    public static final int SHROUD = 4;
    public static final int ALL = REALM | SHADE | SHROUD;

    private final PlayerEntity player;
    private int flags;

    public SackGhostFormComponent(PlayerEntity player) {
        this.player = player;
    }

    public int flags() {
        return flags;
    }

    /** Whether any bit of {@code flag} is set. / {@code flag} 中是否有任一位被置位。 */
    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    /** Server only: sets the bits of {@code flag}; true when that changed anything. / 仅服务端：置位；有变化时返回 true。 */
    public boolean set(int flag) {
        return setFlags(flags | flag);
    }

    /** Server only: clears the bits of {@code flag}; true when that changed anything. / 仅服务端：清除位；有变化时返回 true。 */
    public boolean clear(int flag) {
        return setFlags(flags & ~flag);
    }

    /** Server only: replaces the whole mask and syncs a change. / 仅服务端：替换整个掩码，变化时同步。 */
    public boolean setFlags(int flags) {
        int next = flags & ALL;
        if (next == this.flags) {
            return false;
        }
        this.flags = next;
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
        return true;
    }

    public void clear() {
        setFlags(0);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeByte(flags);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        flags = buf.readByte() & ALL;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        flags = 0;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
