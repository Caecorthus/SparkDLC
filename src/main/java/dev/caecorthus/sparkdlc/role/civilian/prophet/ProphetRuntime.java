package dev.caecorthus.sparkdlc.role.civilian.prophet;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesHiddenBodiesBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.NecrologyEntry;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianDecoyBodies;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCorpseComponent;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroFakeBodies;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFakeBodies;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.UserCache;
import org.jetbrains.annotations.Nullable;

/**
 * Server-authoritative passive Death Sense: role-assignment arming, match binding, the periodic world-wide corpse
 * snapshot, and round cleanup for {@link ProphetPlayerComponent}.
 * 服务端权威的被动死亡感知：分配职业时启用、绑定对局、周期性的全世界尸体快照，以及 {@link ProphetPlayerComponent} 的回合清理。
 */
public final class ProphetRuntime {
    static final String SENSE_FOUND_KEY = "message.sparkdlc.prophet.sense.found";
    static final String SENSE_NONE_KEY = "message.sparkdlc.prophet.sense.none";
    static final String SENSE_FOUND_ILLUSION_KEY = "message.sparkdlc.prophet.sense.found_illusion";
    static final String SENSE_NONE_ILLUSION_KEY = "message.sparkdlc.prophet.sense.none_illusion";
    private static boolean registered;

    private ProphetRuntime() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ProphetNecrologyLoadoutService.register();
        ResetPlayer.EVENT.register(player -> ProphetPlayerComponent.KEY.get(player).clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, gameComponent) -> {
            if (world instanceof ServerWorld serverWorld) {
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    ProphetPlayerComponent.KEY.get(player).clear();
                }
            }
        });
    }

    /**
     * Every Prophet assignment starts a fresh record with the first pulse one interval later. Any other role loses
     * the Death Sense, the role's passive, but keeps the pages already written (owner 2026-12-01: the Necrology stays
     * with its holder across a role change, and its pages with it). The match id binds later in {@link #tick}, since
     * Wathe starts the match record after RoleAssigned at round start.
     * 每次分配先知都会重新开始记录，首次感知在一个周期之后。其他职业失去死亡感知（职业的被动），但保留已写下的书页
     * （所有者 2026-12-01：亡者名录换职业后仍留给持有者，书页随之保留）。对局 id 稍后在 {@link #tick} 中绑定，
     * 因为开局时 Wathe 在 RoleAssigned 之后才开始对局记录。
     */
    public static void assignForRole(ServerPlayerEntity player, @Nullable Role role) {
        ProphetPlayerComponent component = ProphetPlayerComponent.KEY.get(player);
        if (ProphetRules.isProphet(role)) {
            component.arm();
        } else {
            component.endSense();
        }
    }

    /**
     * Death Sense runs only for a living, playing, non-spectating Prophet and ignores Fear (owner decision Q7).
     * 死亡感知仅对存活、参与对局且非旁观的先知推进，不受恐惧影响（所有者决定 Q7）。
     */
    public static void tick(ServerPlayerEntity player, ProphetPlayerComponent component) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!ProphetRules.isProphet(game.getRole(player))) {
            if (component.hasState()) {
                // Not the Prophet: no Death Sense runs and no corpse is highlighted. The pages of the book this player
                // may hold stay his inside their own match; pages left over from another match are dropped. The book
                // itself is never taken here (owner 2026-12-01).
                // 不是先知：不运行死亡感知，也不高亮尸体。该玩家可能持有的书的书页在其原对局内仍归他；其他对局遗留的
                // 书页被丢弃。书本本身从不在此收走（所有者 2026-12-01）。
                if (ProphetPlayerState.isStale(component.matchId(), currentMatchId())) {
                    component.clear();
                } else {
                    component.endSense();
                }
            }
            return;
        }
        UUID currentMatch = currentMatchId();
        if (ProphetPlayerState.isStale(component.matchId(), currentMatch)) {
            component.clear();
            ProphetNecrologyLoadoutService.removeNecrology(player);
        }
        if (!component.isSenseArmed()) {
            // Self-heal for an assignment path that skipped RoleAssigned. / 为未触发 RoleAssigned 的分配路径兜底。
            component.arm();
        }
        if (currentMatch != null && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            component.bindMatch(currentMatch);
        }
        boolean eligible = GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
        if (eligible) {
            // Exactly one bound Necrology while alive and playing. / 存活且参与对局时始终恰好持有一本名录。
            ProphetNecrologyLoadoutService.restoreIfNeeded(player);
        }
        if (component.tickSense(eligible) == ProphetPlayerState.TickOutcome.PULSE) {
            pulse(player, world, component);
        }
    }

    /**
     * Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): what opening the Necrology does for a reader who is not the
     * Prophet. The book is the list of the dead, so reading it writes down, once per use, the owners of the bodies
     * lying in the world now, through the very filter of the Prophet's pulse ({@link #sensedBodies}: nothing hidden,
     * faked or decoyed is listed). The Death Sense itself stays the role's passive: no periodic pulse, no sound, no
     * count and no corpse highlight for this reader. A Prophet's pages are written by his own pulses, so this is a
     * no-op for him.
     * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：不是先知的阅读者打开亡者名录时发生什么。这本书就是亡者的名单，
     * 因此每次使用时会记下此刻世界中尸体的主人，并经过与先知感知完全相同的过滤（{@link #sensedBodies}：隐藏、假死与诱饵的
     * 尸体都不会列入）。死亡感知本身仍是职业的被动：该阅读者没有周期感知、没有音效、没有计数，也没有尸体高亮。先知的书页
     * 由他自己的感知写入，因此对先知无操作。
     */
    public static void recordForReader(ServerPlayerEntity reader) {
        ServerWorld world = reader.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        UUID currentMatch = currentMatchId();
        if (currentMatch == null || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || ProphetRules.isProphet(game.getRole(reader))) {
            return;
        }
        ProphetPlayerComponent component = ProphetPlayerComponent.KEY.get(reader);
        component.bindMatch(currentMatch);
        component.recordNames(necrologyEntries(world, sensedBodies(world).bodies(), component));
    }

    /** The bodies one pulse lists, oldest death first, and whether a Magician decoy was skipped. / 一次感知列出的尸体（按死亡时间先后），以及是否跳过了魔术师诱饵。 */
    private record SensedBodies(List<PlayerBodyEntity> bodies, boolean skippedDecoy) {
    }

    /** Body owners in first-seen order, one entry per player, named as the server knows them now. / 按首次出现顺序列出尸体主人，每名玩家一条，名字取服务端此刻所知。 */
    private static List<NecrologyEntry> necrologyEntries(ServerWorld world, List<PlayerBodyEntity> bodies,
                                                         ProphetPlayerComponent component) {
        Map<UUID, String> knownNames = new LinkedHashMap<>();
        component.necrology().forEach(entry -> knownNames.put(entry.player(), entry.name()));
        Map<UUID, NecrologyEntry> owners = new LinkedHashMap<>();
        for (PlayerBodyEntity body : bodies) {
            owners.computeIfAbsent(body.getPlayerUuid(), uuid -> new NecrologyEntry(
                    uuid,
                    resolveName(world.getServer(), uuid, knownNames.get(uuid))
            ));
        }
        return List.copyOf(owners.values());
    }

    /**
     * Snapshots every visible body in the Prophet's world (no distance limit; Scavenger-hidden, Depression fake-death
     * and Magician decoy bodies excluded), then sends a private sound and action-bar count to the Prophet alone. When a
     * decoy was skipped, the line says some bodies were illusions (owner decision 2026-10-07 D8).
     * 快照先知所在世界里所有可见尸体（不限距离，排除拾荒者隐藏、抑郁假死与魔术师诱饵尸体），然后只向先知本人播放私有音效并
     * 发送动作栏计数。跳过了诱饵尸体时，提示中会说明有尸体是幻象（所有者 2026-10-07 决定 D8）。
     */
    private static void pulse(ServerPlayerEntity prophet, ServerWorld world, ProphetPlayerComponent component) {
        SensedBodies sensed = sensedBodies(world);
        List<PlayerBodyEntity> bodies = sensed.bodies();
        boolean skippedDecoy = sensed.skippedDecoy();
        List<UUID> bodyUuids = new ArrayList<>(bodies.size());
        for (PlayerBodyEntity body : bodies) {
            bodyUuids.add(body.getUuid());
        }
        component.recordPulse(bodyUuids, necrologyEntries(world, bodies, component));

        prophet.playSoundToPlayer(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.8F, 0.6F);
        String messageKey = senseMessageKey(bodies.size(), skippedDecoy);
        prophet.sendMessage(
                bodies.isEmpty()
                        ? Text.translatable(messageKey)
                        : Text.translatable(messageKey, bodies.size()),
                true
        );
    }

    /**
     * The one body filter of the Death Sense, shared by the Prophet's pulse and a reader's use of the book.
     * 死亡感知唯一的尸体过滤，由先知的感知与阅读者使用书本共用。
     */
    private static SensedBodies sensedBodies(ServerWorld world) {
        List<? extends PlayerBodyEntity> visible = world.getEntitiesByType(
                WatheEntities.PLAYER_BODY,
                body -> !body.isRemoved()
                        && body.getPlayerUuid() != null
                        && !NoellesHiddenBodiesBridge.isHidden(world, body.getPlayerUuid())
                        // Owner decision: Depression fake-death bodies are skipped, so the Necrology never lists a
                        // living player that the Prophecy list would then omit.
                        // 所有者决定：跳过抑郁假死尸体，避免名录记下活人而预言列表缺席，从而暴露假死。
                        && !SparkTraitsApi.isFakeDeathBody(body)
                        // A Fiend feign-death corpse is skipped the same way, silently (2026-10-16).
                        // 魔人假死尸体同样被静默跳过（2026-10-16）。
                        && !FiendFakeBodies.isFake(body)
                        // So is the fake corpse of a 二阶堂希罗 victim whose death is still undecided (2026-11-11).
                        // 死亡尚未落定的二阶堂希罗受害者的假尸体同样被静默跳过（2026-11-11）。
                        && !HiroFakeBodies.isFake(body)
                        // A killed Partygoer is no passenger's death: skipped silently (2026-10-21).
                        // 被打死的派对客不是乘客死亡：静默跳过（2026-10-21）。
                        && !PartygoerCorpseComponent.isPartygoerCorpse(body)
        );
        // Owner decision D8: a Magician decoy is skipped like a fake-death body (no count, outline or Necrology line);
        // the decoy registry is server-only, so the owner-synced outline set never carries one.
        // 所有者决定 D8：魔术师诱饵尸体与假死尸体一样被跳过（不计数、不描边、不进名录）；诱饵登记表仅在服务端，
        // 因此只同步给先知本人的描边集合中永远不会出现诱饵。
        List<PlayerBodyEntity> bodies = new ArrayList<>(visible.size());
        boolean skippedDecoy = false;
        for (PlayerBodyEntity body : visible) {
            if (MagicianDecoyBodies.isDecoy(body)) {
                skippedDecoy = true;
            } else {
                bodies.add(body);
            }
        }
        bodies.sort(Comparator.comparingInt(PlayerBodyEntity::getDeathGameTime).thenComparing(Entity::getUuid));
        return new SensedBodies(List.copyOf(bodies), skippedDecoy);
    }

    /**
     * Action-bar key of one pulse: the found/none line, or its illusion variant when a decoy was skipped.
     * 单次感知的动作栏键：发现/未发现，跳过诱饵尸体时改用对应的幻象版本。
     */
    static String senseMessageKey(int bodyCount, boolean skippedDecoy) {
        if (bodyCount <= 0) {
            return skippedDecoy ? SENSE_NONE_ILLUSION_KEY : SENSE_NONE_KEY;
        }
        return skippedDecoy ? SENSE_FOUND_ILLUSION_KEY : SENSE_FOUND_KEY;
    }

    private static String resolveName(@Nullable MinecraftServer server, UUID uuid, @Nullable String knownName) {
        if (server != null) {
            ServerPlayerEntity online = server.getPlayerManager().getPlayer(uuid);
            if (online != null) {
                return online.getGameProfile().getName();
            }
            UserCache cache = server.getUserCache();
            if (cache != null) {
                String cached = cache.getByUuid(uuid).map(GameProfile::getName).orElse(null);
                if (cached != null && !cached.isBlank()) {
                    return cached;
                }
            }
        }
        if (knownName != null && !knownName.isBlank()) {
            return knownName;
        }
        return uuid.toString().substring(0, 8);
    }

    private static @Nullable UUID currentMatchId() {
        GameRecordManager.MatchRecord match = GameRecordManager.getCurrentMatch();
        return GameRecordManager.hasActiveMatch() && match != null ? match.getMatchId() : null;
    }
}
