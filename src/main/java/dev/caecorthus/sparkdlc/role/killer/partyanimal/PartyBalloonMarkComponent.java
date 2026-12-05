package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.UUID;

/**
 * "Given a Party Balloon" on one player, for the rest of the round. The marked player is never told; only Party Animals
 * and whoever gave the balloon get the flag (it drives their yellow outline). Being marked makes the player a Partygoer
 * target. No game logic here.
 * 单名玩家本局“被塞了派对气球”的状态。被标记者本人不会得知；只同步给派对狂和塞出这个气球的人（用于其黄色透视）。
 * 被标记者会成为派对客的目标。这里不含游戏逻辑。
 *
 * <p>Owner 2026-11-30: whoever holds a balloon can give it, so the giver sees its mark whatever the giver's role
 * ({@link PartyBalloonRules#markShownTo}). The synced flag is the whole answer for the client, which no longer asks
 * the viewer's role: the wire format is the same one boolean, written per recipient, and a viewer who stops being a
 * Party Animal mid-round is told to forget the marks that viewer did not give ({@link #serverTick}).
 * 所有者 2026-11-30：谁持有气球谁就能塞，因此塞气球的人不论身份都能看到这个标记（见 {@link PartyBalloonRules#markShownTo}）。
 * 同步过去的标志就是客户端的全部依据，客户端不再询问观察者的身份：线上格式仍是同一个布尔值，按接收者写入；对局中途不再是
 * 派对狂的观察者，会被告知忘掉不是自己塞出的标记（见 {@link #serverTick}）。</p>
 */
public final class PartyBalloonMarkComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<PartyBalloonMarkComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("party_balloon_mark"),
            PartyBalloonMarkComponent.class
    );

    private final PlayerEntity player;
    private boolean marked;
    private @Nullable UUID marker;
    /**
     * Server only, not saved: whether this player, as a viewer of other players' marks, was a Party Animal last tick.
     * 仅服务端，不存盘：本玩家作为他人标记的观察者，上一刻是否为派对狂。
     */
    private boolean partyAnimalViewer;

    public PartyBalloonMarkComponent(PlayerEntity player) {
        this.player = player;
    }

    public static boolean isMarked(@Nullable PlayerEntity player) {
        return player != null && KEY.get(player).isMarked();
    }

    public boolean isMarked() {
        return marked;
    }

    /** Server only; {@code giver} is whoever gave the balloon, of any role. / 仅服务端；{@code giver} 为塞气球的人，不论身份。 */
    public void mark(@Nullable UUID giver) {
        boolean changed = !marked;
        marked = true;
        marker = giver;
        if (changed) {
            sync();
        }
    }

    /** Server only. / 仅服务端。 */
    public void clear() {
        boolean changed = marked;
        marked = false;
        if (changed) {
            // The giver is forgotten only after this sync, so a giver who is no Party Animal is told as well.
            // 同步之后才忘掉塞气球的人，这样不是派对狂的塞气球者也会收到清除。
            sync();
        }
        marker = null;
    }

    public void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return shownTo(recipient);
    }

    /**
     * Whether {@code recipient} may see this player's mark: a Party Animal, or the giver of this balloon.
     * {@code recipient} 能否看到本玩家的标记：派对狂，或塞出这个气球的人。
     */
    private boolean shownTo(ServerPlayerEntity recipient) {
        return PartyBalloonRules.markShownTo(isPartyAnimal(recipient), recipient.getUuid().equals(marker));
    }

    private static boolean isPartyAnimal(ServerPlayerEntity player) {
        return PartyAnimalRules.isPartyAnimal(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * This player as a viewer. The client draws every mark it was sent without asking its own role, so a viewer who
     * stops being a Party Animal (a role change fires no common event; the round's end is one too) is sent every other
     * player's state again: false, unless that viewer gave the balloon. Unmarked players are sent as well, because a
     * mark cleared after the role was lost never reached this viewer. Becoming a Party Animal sends nothing here, as
     * before.
     * 把本玩家当作观察者。客户端对收到的标记一律绘制、不再询问自己的身份，因此不再是派对狂的观察者（身份变更没有统一事件，
     * 对局结束也属于这种情况）会重新收到其他每名玩家的状态：为 false，除非这个气球是该观察者塞出的。未被标记的玩家同样补发，
     * 因为失去身份之后才清除的标记没有发给过该观察者。成为派对狂时这里不补发，与此前一致。
     */
    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayerEntity viewer)) {
            return;
        }
        boolean partyAnimal = isPartyAnimal(viewer);
        if (partyAnimalViewer && !partyAnimal) {
            for (ServerPlayerEntity target : viewer.getServerWorld().getPlayers()) {
                if (target != viewer) {
                    KEY.syncWith(viewer, (ComponentProvider) target, KEY.get(target), recipient -> true);
                }
            }
        }
        partyAnimalViewer = partyAnimal;
    }

    /**
     * One boolean, as before; it is true only for a recipient who may see the mark, which is every recipient of an
     * ordinary sync and decides the forced one in {@link #serverTick}.
     * 仍是一个布尔值；只有可以看到标记的接收者才为 true：普通同步的接收者都满足，{@link #serverTick} 的强制同步则由它决定。
     */
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(marked && shownTo(recipient));
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        marked = buf.readBoolean();
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (!marked) {
            return;
        }
        tag.putBoolean("Marked", true);
        if (marker != null) {
            tag.putUuid("Marker", marker);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        marked = tag.getBoolean("Marked");
        marker = marked && tag.containsUuid("Marker") ? tag.getUuid("Marker") : null;
    }
}
