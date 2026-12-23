package dev.caecorthus.sparkdlc.trait.api;

import dev.caecorthus.sparkdlc.trait.assignment.TraitAssignmentService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A round's trait plan made ahead of the round and kept until it starts. It is keyed by player UUID, not by player
 * entity, so a player who reconnects in between still gets their plan. The trait planner builds it
 * ({@code TraitAssignmentService.planAhead}) and reads it back at the real start
 * ({@code TraitAssignmentService.planFromPinned}). Dual and self select check each starting role against it before
 * offering a choice.
 * <p>
 * 在对局开始之前制定、并保留到开局的本局词条方案。它以玩家 UUID 而非玩家实体为键，因此中途重连的玩家仍能拿到自己的方案。
 * 方案由词条规划器制定（{@code TraitAssignmentService.planAhead}），并在真正开局时读回（{@code TraitAssignmentService.planFromPinned}）。
 * 双选和自选在提供选项前按此方案校验各个开局身份。
 */
public final class PlannedRoundTraits {
    /**
     * A pending trait lock as the plan read it: the trait and the stamp of the request that set the lock
     * ({@code TraitPlayerComponent.pendingTraitStamp}). The real start takes a lock from its player only while the
     * player's lock of that trait still carries this stamp.
     * 方案读取时的一个待生效词条锁定：词条，以及设置该锁定的那一次请求的戳记（{@code TraitPlayerComponent.pendingTraitStamp}）。
     * 真正开局时，只有当玩家身上该词条的锁定仍带有这个戳记，才会把它取走。
     */
    public record PendingLock(Identifier trait, long stamp) {
    }

    /**
     * One player's plan: the admin-locked traits that landed, the traits rolled or forced on top, the pending locks
     * the plan was made from (read, not taken: they stay on the player until the real start commits the plan, which
     * takes exactly these and leaves a lock set later for the next round), and the role the two lists were last
     * checked against.
     * 一名玩家的方案：生效的管理员锁定词条、在其之上抽到或强制获得的词条、方案所依据的待生效锁定（只读取、不取走：它们留在玩家身上，
     * 直到真正开局提交方案；届时只取走这些锁定，之后才设置的锁定留给下一局），以及这两份名单最近一次校验时所对应的身份。
     */
    public record Entry(List<Identifier> locked, List<Identifier> random, List<PendingLock> readLocks,
                        @Nullable Identifier role) {
        public Entry {
            locked = List.copyOf(locked);
            random = List.copyOf(random);
            readLocks = List.copyOf(readLocks);
        }

        /** The traits of the pending locks the plan read, in their order. / 方案所读取的待生效锁定的词条，按原顺序。 */
        public List<Identifier> pendingLocks() {
            return readLocks.stream().map(PendingLock::trait).toList();
        }

        /** Locked first, then the rest, without repeats. / 锁定词条在前，其余在后，不重复。 */
        public List<Identifier> traits() {
            List<Identifier> traits = new ArrayList<>(locked);
            for (Identifier trait : random) {
                if (!traits.contains(trait)) {
                    traits.add(trait);
                }
            }
            return List.copyOf(traits);
        }
    }

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private final Map<UUID, Map<Identifier, Entry>> choices = new HashMap<>();

    /** Built by the trait planner only. / 仅由词条规划器构建。 */
    public PlannedRoundTraits(Map<UUID, Entry> planned) {
        entries.putAll(planned);
    }

    /** The players the plan covers, in planning order. / 方案涵盖的玩家，按规划顺序。 */
    public Set<UUID> players() {
        return Collections.unmodifiableSet(entries.keySet());
    }

    /** Trait planner: one player's entry, or null for a player the plan does not know. / 词条规划器：某名玩家的条目；方案不认识的玩家为 null。 */
    public @Nullable Entry entry(UUID player) {
        return entries.get(player);
    }

    /** Trait planner: replaces one player's entry after fitting it to a new role. / 词条规划器：按新身份校验后替换某名玩家的条目。 */
    public void replace(UUID player, Entry entry) {
        entries.put(player, entry);
        choices.remove(player);
    }

    /** Every trait planned for the player, hidden ones included; empty for an unknown player. / 为该玩家规划的全部词条（含隐藏词条）；未知玩家为空。 */
    public List<Identifier> traitsOf(UUID player) {
        Entry entry = entries.get(player);
        return entry == null ? List.of() : entry.traits();
    }

    /**
     * The planned traits the player is told about when the round starts: a trait that is hidden from its owner at
     * the start ({@link Trait#hiddenFromOwnerAtStart()}) is left out, so showing this list ahead of the round gives
     * away nothing the round start would not.
     * 开局时会告知该玩家的规划词条：开局对本人隐藏的词条（{@link Trait#hiddenFromOwnerAtStart()}）不在其中，因此提前展示这份名单
     * 不会泄露开局本身不会透露的内容。
     */
    public List<Identifier> shownTraitsOf(UUID player) {
        List<Identifier> shown = new ArrayList<>();
        for (Identifier traitId : traitsOf(player)) {
            Trait trait = TraitRegistry.get(traitId);
            if (trait == null || !trait.hiddenFromOwnerAtStart()) {
                shown.add(traitId);
            }
        }
        return List.copyOf(shown);
    }

    /**
     * Whether the player is planned to carry Conscience: a killer who then plays for the civilians.
     * 该玩家是否被规划为携带【善良】：这样的杀手会为好人阵营而战。
     */
    public boolean carriesConscience(UUID player) {
        return traitsOf(player).contains(TraitIds.CONSCIENCE);
    }

    /**
     * With the preview roles in place, can this player keep every trait, hidden ones included, and take all the
     * candidate's required traits? Keep the accepted fit for this opening, not on the player: a departure before the
     * deal can change a trait's player-count gate, but cannot take back an offered choice.
     * 在预抽身份表上，玩家能否保留全部词条（含隐藏词条）并拿到候选身份的必备词条？通过校验的方案只记在此次开局中，
     * 不写入玩家。发牌前有人离开可能改变词条的人数门槛，但不能收回已给出的选择。
     */
    public boolean canChoose(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player, Role candidate) {
        UUID uuid = player.getUuid();
        Entry entry = entries.get(uuid);
        if (entry == null) {
            return false;
        }
        Map<Identifier, Entry> accepted = choices.computeIfAbsent(uuid, ignored -> new HashMap<>());
        return accepted.computeIfAbsent(candidate.identifier(), ignored ->
                TraitAssignmentService.fitChoice(world, game, player, candidate, entry)) != null;
    }

    /**
     * Commit the preview fit for a chosen role. A pairing change after a departure instead goes
     * through the ordinary role-change filter against the actual role map.
     * 选中的身份直接采用预抽时校验过的方案。因玩家离开而改变的配对身份则按实际身份表走换身份复核。
     */
    public void fitToCurrentRole(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        Entry entry = entries.get(uuid);
        if (entry == null) {
            return;
        }
        Role role = game.getRole(player);
        Identifier id = role == null ? null : role.identifier();
        Entry accepted = id == null ? null : choices.getOrDefault(uuid, Map.of()).get(id);
        if (accepted != null) {
            replace(uuid, accepted);
        } else if (!Objects.equals(entry.role(), id)) {
            TraitAssignmentService.fitPinnedToCurrentRole(this, world, game, player);
        }
    }
}
