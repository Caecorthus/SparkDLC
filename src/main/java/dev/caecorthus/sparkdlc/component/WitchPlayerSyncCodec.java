package dev.caecorthus.sparkdlc.component;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

final class WitchPlayerSyncCodec {
    private WitchPlayerSyncCodec() {
    }

    /**
     * Who receives a player's shared private state (active skill, cooldown, mana, sword progress): the owner, a
     * creative player, and a spectator who is not a living round participant. A living player is only put into
     * spectator mode by a mechanic (inside a Rift Gate, Taotie-swallowed, feigning death); treating that as a dead
     * observer handed them every tracked player's mana and cooldowns to keep after they came back. The one predicate
     * serves both {@code shouldSyncWith} and {@link #write}.
     * 谁能收到玩家的共享私有状态（当前技能、冷却、魔力、仪式剑进度）：本人、创造模式玩家，以及不是本局存活参与者的旁观者。
     * 存活玩家只会因某个机制被切成旁观模式（在裂隙门内、被饕餮吞下、假死）；把这种情况当作死亡观察者，会让他们拿到所有被追踪
     * 玩家的魔力与冷却，并在恢复后继续持有。{@code shouldSyncWith} 与 {@link #write} 共用这一个判定。
     */
    static boolean seesPrivateState(@Nullable PlayerEntity owner, ServerPlayerEntity recipient) {
        return recipient == owner
                || isInformationObserver(recipient.isCreative(), recipient.isSpectator(),
                        GameFunctions.isPlayerPlayingAndAlive(recipient));
    }

    /** Pure: creative always; a spectator only when not playing and alive. / 纯函数：创造模式始终可见；旁观者仅在并非存活在局时可见。 */
    static boolean isInformationObserver(boolean creative, boolean spectator, boolean playingAndAlive) {
        return creative || spectator && !playingAndAlive;
    }

    static void write(WitchPlayerComponent component, RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean visible = seesPrivateState(component.player, recipient);
        boolean ownerVisible = recipient == component.player;
        writeOptionalIdentifier(buf, visible ? component.activeSkillId : null);
        buf.writeVarInt(visible ? component.cooldownTicks : 0);
        buf.writeBoolean(visible && component.manaEnabled);
        buf.writeVarInt(visible && component.manaEnabled ? component.mana : 0);
        component.sword.writeSync(buf, visible);
        // The remaining slots are owner-only, even for a recipient allowed to inspect mana.
        // 后续字段仅本人可见，即使接收者可以查看魔力也不例外。
        component.apprentice.writeSync(buf, ownerVisible);
        buf.writeVarInt(ownerVisible ? component.deferredCooldownTicks : 0);
        component.chase.writeSync(buf, ownerVisible);
        component.deathRay.writeSync(buf, ownerVisible);
        component.getSaintState().writeSync(buf, ownerVisible);
        component.parry.writeSync(buf, ownerVisible);
    }

    static void read(WitchPlayerComponent component, RegistryByteBuf buf) {
        component.activeSkillId = readOptionalIdentifier(buf);
        component.cooldownTicks = Math.max(0, buf.readVarInt());
        component.manaEnabled = buf.readBoolean();
        int syncedMana = Math.max(0, buf.readVarInt());
        component.mana = component.manaEnabled ? syncedMana : 0;
        component.manaRegenerationTicks = 0;
        component.sword.readSync(buf);
        component.apprentice.readSync(buf);
        component.deferredCooldownTicks = Math.max(0, buf.readVarInt());
        component.chase.readSync(buf);
        component.deathRay.readSync(buf);
        component.getSaintState().readSync(buf);
        component.parry.readSync(buf);
    }

    private static void writeOptionalIdentifier(RegistryByteBuf buf, @Nullable Identifier id) {
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeString(id.toString());
        }
    }

    private static @Nullable Identifier readOptionalIdentifier(RegistryByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        return Identifier.tryParse(buf.readString());
    }
}
