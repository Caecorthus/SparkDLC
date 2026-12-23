package dev.caecorthus.sparkdlc.gamemode;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * The cutoff is the first boarding packet. Wathe has one queue, so reserve this roster's roles separately;
 * even a second request for the same role now belongs to the next round. Saved skill and trait locks stay on
 * their owners until the real draw, identified by request stamp.
 * 首次同步登车时截止。Wathe 只有一份队列，单独留出本局名单的身份，重复指定同一身份也只影响下一局。
 * 需要存档的技能和词条锁定仍留在玩家身上，真正发牌时按请求戳取走。
 */
public final class OpeningLocks {
    private final ScoreboardRoleSelectorComponent selector;
    private final Map<UUID, Role> roles = new LinkedHashMap<>();
    private final Map<UUID, Skill> skills = new LinkedHashMap<>();
    private final PlannedRoundTraits traits;
    private final Set<UUID> roster;
    private final Set<UUID> killers = new HashSet<>();
    private boolean drawing;

    private record Skill(Identifier id, long stamp) {
    }

    public OpeningLocks(ServerWorld world, List<ServerPlayerEntity> players,
                        Map<UUID, Role> dealt, PlannedRoundTraits traits) {
        roster = dealt.keySet();
        dealt.forEach((uuid, role) -> {
            if (role.canUseKiller() && !traits.carriesConscience(uuid)) {
                killers.add(uuid);
            }
        });
        this.traits = traits;
        selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            if (!roster.contains(uuid)) {
                continue;
            }
            Role role = selector.getForcedRoleForPlayer(uuid);
            if (role != null) {
                roles.put(uuid, role);
                selector.removeForcedRole(uuid);
            }
            WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
            if (component.getForcedSkillId() != null) {
                skills.put(uuid, new Skill(component.getForcedSkillId(), component.forcedSkillStamp()));
            }
        }
    }

    /** Restart boarding rather than silently change a civilian's faction. / 重新登车，不把看过好人动画的玩家暗中改成杀手。 */
    public boolean lostAllKillers(List<ServerPlayerEntity> remaining) {
        return !killers.isEmpty() && remaining.stream()
                .filter(player -> !player.isSpectator() && !player.isCreative())
                .map(ServerPlayerEntity::getUuid).noneMatch(uuid -> roster.contains(uuid) && killers.contains(uuid));
    }

    /** Same-world starts ask Wathe for the ready list again after boarding. / 同世界开局登车后会再次读取准备区。 */
    public static List<ServerPlayerEntity> participants(ServerWorld world, List<ServerPlayerEntity> ready) {
        OpeningLocks locks = ready(world);
        if (locks == null) {
            return ready;
        }
        Set<UUID> roster = locks.roster;
        List<ServerPlayerEntity> players = new ArrayList<>(ready);
        players.removeIf(player -> !roster.contains(player.getUuid()));
        return players;
    }

    /** Cancelled or absent players keep their requests unless a newer lock replaced them.
     * 开局取消或玩家缺席时保留原请求，后来的锁定优先。 */
    public void restore() {
        if (drawing) {
            return;
        }
        roles.forEach((uuid, role) -> {
            if (selector.getForcedRoleForPlayer(uuid) == null) {
                selector.addForcedRole(role, uuid);
            }
        });
        roles.clear();
    }

    /** Wathe consumes the entire queue. Isolate it before even the forced-Jotaro and trait snapshots run.
     * Wathe 会清空整个队列，强制承太郎和词条读取名单前就必须隔离下一局的请求。 */
    public static int draw(ServerWorld world, List<ServerPlayerEntity> players, IntSupplier original) {
        if (DrawPreview.isPreviewing()) {
            return original.getAsInt();
        }
        OpeningLocks locks = ready(world);
        return locks == null ? original.getAsInt() : locks.release(players, original);
    }

    private static @Nullable OpeningLocks ready(ServerWorld world) {
        OpeningLocks locks = DualSelectService.readyLocks(world);
        return locks != null ? locks : SelfSelectService.readyLocks(world);
    }

    private int release(List<ServerPlayerEntity> players, IntSupplier original) {
        Map<Role, List<UUID>> next = new LinkedHashMap<>(selector.forcedRoles);
        Map<WitchPlayerComponent, Identifier> laterSkills = new LinkedHashMap<>();
        drawing = true;
        selector.forcedRoles.clear();
        try {
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                Role role = roles.get(uuid);
                if (role != null) {
                    selector.addForcedRole(role, uuid);
                }
                WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
                Skill skill = skills.get(uuid);
                if (component.getForcedSkillId() != null && (skill == null || skill.stamp() != component.forcedSkillStamp())) {
                    laterSkills.put(component, component.getForcedSkillId());
                }
                component.setForcedSkill(skill == null ? null : skill.id());
            }
            int count = original.getAsInt();
            players.forEach(player -> roles.remove(player.getUuid()));
            return count;
        } finally {
            selector.forcedRoles.clear();
            selector.forcedRoles.putAll(next);
            laterSkills.forEach(WitchPlayerComponent::setForcedSkill);
            drawing = false;
            restore();
        }
    }

    /** Command validation compares requests for the same round only. / 指令只检查同一局的锁定是否冲突。 */
    public static @Nullable OpeningLocks forPlayer(ServerPlayerEntity player) {
        MinecraftServer server = player.getServerWorld().getServer();
        OpeningLocks locks = DualSelectService.openingLocks(server);
        if (locks != null && locks.traits.entry(player.getUuid()) != null) {
            return locks;
        }
        locks = SelfSelectService.openingLocks(server);
        return locks != null && locks.traits.entry(player.getUuid()) != null ? locks : null;
    }

    public boolean reservedSkill(ServerPlayerEntity player) {
        Skill skill = skills.get(player.getUuid());
        return skill != null && skill.stamp() == WitchPlayerComponent.KEY.get(player).forcedSkillStamp();
    }

    public boolean reservedTrait(UUID player, Identifier id, long stamp) {
        return traits.entry(player).readLocks().contains(new PlannedRoundTraits.PendingLock(id, stamp));
    }
}
