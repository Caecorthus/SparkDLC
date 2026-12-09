package dev.caecorthus.sparkdlc.role.civilian.detective;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaDeathCauseService;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.roundbow.RoundBowItem;
import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.UserCache;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DetectiveCombat {
    public static final Identifier SHAME = SparkDLC.id("shame");
    public static final Identifier ARROW = SparkDLC.id("poison_arrow");
    private static final int PRICE = 50;
    private static final Set<AbilityLocks.Lock> DEDUCTION_LOCKS = AbilityLocks.of(AbilityLocks.Lock.ROLE_SKILL_BLOCK,
            AbilityLocks.Lock.CONTROL_EXPERT_STUN, AbilityLocks.Lock.ENGINEER_STUN, AbilityLocks.Lock.TAOTIE_DAZE);
    private static final Map<ServerWorld, Map<UUID, Long>> RECENT_KILLS = new HashMap<>();
    private static final Map<UUID, State> DETECTIVES = new HashMap<>();

    private static final class State {
        final Set<UUID> marked = new HashSet<>();
        long replenishAt;
        @Nullable Session session;
    }

    private record Session(UUID token, UUID body, UUID killer, Set<UUID> choices) {}

    private DetectiveCombat() {}

    public static void register() {
        RoleAssigned.EVENT.register((player, role) -> {
            if (!(player instanceof ServerPlayerEntity detective)) return;
            clear(detective);
            if (DetectiveRules.isDetective(role)) {
                DETECTIVES.put(player.getUuid(), new State());
                player.giveItemStack(SparkDlcItems.detectiveBow().getDefaultStack());
                player.giveItemStack(SparkDlcItems.poisonArrow().getDefaultStack());
                PlayerShopComponent.KEY.get(player).setBalance(0);
            }
        });
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) clear(victim);
        });
        ResetPlayer.EVENT.register(DetectiveCombat::clear);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            RECENT_KILLS.remove(world);
            for (var player : world.getPlayers()) {
                if (player instanceof ServerPlayerEntity serverPlayer) clear(serverPlayer);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            RECENT_KILLS.clear();
            DETECTIVES.clear();
        });
        // Task income is the shared role economy's +50 (RoleEconomyService; an Impostor detective also gets the
        // Impostor +50); the detective adds none of his own. / 任务收入为通用职业经济的 +50（RoleEconomyService；内鬼侦探另得
        // 内鬼词条的 +50）；侦探自身不再额外发放。
        CanSeeMoney.EVENT.register(player -> isDetective(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                ? CanSeeMoney.Result.ALLOW : null);
        // Empty-hand right-click on a body opens the deduction. Only an opened menu consumes the click; anything else
        // passes, so other interactions with the body still run. / 空手右键尸体打开推理。只有真正打开菜单才消耗这次点击，
        // 其余情况一律放行，使对尸体的其他交互照常执行。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                player instanceof ServerPlayerEntity detective && hand == Hand.MAIN_HAND
                        && entity instanceof PlayerBodyEntity body && detective.getMainHandStack().isEmpty()
                        && canDeduce(detective) && open(detective, body) != null ? ActionResult.SUCCESS : ActionResult.PASS);
        ServerTickEvents.END_WORLD_TICK.register(DetectiveCombat::tick);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> SparkTraitsApi.registerTerminalDeathReason(SHAME));
    }

    public static boolean isDetective(PlayerEntity player) {
        return DetectiveRules.isDetective(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    private static boolean eligible(PlayerEntity player) {
        return isDetective(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    /**
     * Whether the detective may open a deduction now: the states in which the payload policy drops its confirmation,
     * {@code sparkdlc:detective_deduction_submit} (config/payload-policy/actions.tsv: Control Expert and Engineer stun,
     * Taotie daze, Seeker remote view, inside a Rift Gate, Fear), plus the trait role-skill block, so a menu never
     * opens whose answer would be dropped.
     * 侦探此刻能否打开推理：即负载策略丢弃其确认包 {@code sparkdlc:detective_deduction_submit} 的那些状态
     * （config/payload-policy/actions.tsv：控场专家与工程师定身、饕餮眩晕、搜寻者遥控视角、身处裂隙门内、恐惧），外加词条的
     * 职业技能封锁，从而不会打开一个其答案必被丢弃的菜单。
     */
    static boolean canDeduce(ServerPlayerEntity detective) {
        return eligible(detective) && !AbilityLocks.isLocked(detective, DEDUCTION_LOCKS)
                && !SeekerRemoteSessionService.isLocked(detective) && !RiftSessionService.isInside(detective)
                && !GrandWitchFearService.denyRoleSkillIfFeared(detective);
    }

    private static boolean hasImpostor(PlayerEntity player) {
        return SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR);
    }

    /**
     * A detective bow was fired by {@code player}: a Detective's poison arrow comes back 3 s later (the role's grant,
     * {@link #tick}). Any other holder's shot starts nothing and creates no Detective state, so nothing of the role is
     * ever cleared from that holder. / {@code player} 射出了侦探之弓：侦探的毒箭在 3 秒后补回（职业的发放，{@link #tick}）。
     * 其他持有者的射击不开始任何东西，也不创建侦探状态，因此不会从该持有者身上清除任何属于职业的东西。
     */
    public static void fired(ServerPlayerEntity player) {
        State state = DETECTIVES.get(player.getUuid());
        if (state != null) {
            state.replenishAt = player.getWorld().getTime() + 60;
        }
    }

    private static void tick(ServerWorld world) {
        long now = world.getTime();
        for (ServerPlayerEntity player : world.getPlayers()) {
            State state = DETECTIVES.get(player.getUuid());
            if (state == null || !eligible(player)) continue;
            if (state.replenishAt > 0 && now >= state.replenishAt) {
                ItemStack ammo = SparkDlcItems.poisonArrow().getDefaultStack();
                if (player.getInventory().contains(stack -> stack.isOf(SparkDlcItems.poisonArrow()))
                        || player.getInventory().insertStack(ammo)) {
                    state.replenishAt = 0;
                }
            }
        }
    }

    public static void recordKill(ServerPlayerEntity actor, ServerPlayerEntity victim) {
        if (actor.getWorld() == victim.getWorld()) {
            RECENT_KILLS.computeIfAbsent(victim.getServerWorld(), ignored -> new HashMap<>())
                    .put(actor.getUuid(), victim.getWorld().getTime());
        }
    }

    /**
     * Whether {@code player} may shoot the detective bow at a player now: any holder playing and alive in an active
     * round; no role is read (AGENTS.md, items are never bound to a role). / {@code player} 此刻能否用侦探之弓射向玩家：进行中
     * 对局里任何在局存活的持有者；不读取职业（AGENTS.md，物品永不绑定职业）。
     */
    private static boolean canShoot(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    /**
     * A poison arrow of the detective bow shot by {@code player} strikes {@code target}. An Impostor shooter needs 50 and
     * the bow off cooldown. A protected target makes the arrow a no-op. An unmarked target who has killed no one
     * recently makes the shooter die of shame instead (a rule forcing the shooter's death, no attack). Otherwise the
     * arrow is one attack of the attack core (owner ruling 2, 2026-12-03): the kill in classic mode; on the pool
     * {@code RoundBowItem.ARROW_DAMAGE} on the part the arrow's flight enters, through armour, killing only a lethal pool.
     * An Impostor shooter pays 50 from the pre-hit wallet and a 15 s bow cooldown when the target really died of it, at
     * once or at a bleed-out of the wound (owner ruling 5). Marks are the Detective's; any other holder has none.
     * {@code player} 用侦探之弓射出的毒箭命中 {@code target}。内鬼射手需要 50 元且弓不在冷却。受保护的目标使这一箭无效。未被标记且
     * 近期没有杀人的目标会让射手因羞愧而死（强制射手死亡的规则，不是攻击）。否则这一箭是攻击核心的一次攻击（所有者裁决 2，
     * 2026-12-03）：原模式下为击杀；血量池上对箭的飞行轨迹进入的部位经护甲造成 {@code RoundBowItem.ARROW_DAMAGE}，只有血量池致死
     * 才击杀。目标真的因此而死时，内鬼射手从命中前的余额支付 50 元并让弓进入 15 秒冷却，立即或在伤口流血致死时支付（所有者裁决 5）。
     * 标记属于侦探；其他持有者没有标记。
     */
    public static void hit(ServerPlayerEntity player, ServerPlayerEntity target, PersistentProjectileEntity arrow) {
        if (!canShoot(player) || player == target || !GameFunctions.isPlayerPlayingAndAlive(target)) return;
        boolean impostor = hasImpostor(player);
        State state = DETECTIVES.get(player.getUuid());
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        PlayerShopComponent wallet = PlayerShopComponent.KEY.get(player);
        if (impostor && (wallet.getBalance() < PRICE
                || player.getItemCooldownManager().isCoolingDown(SparkDlcItems.detectiveBow()))) return;
        // A protected target makes the arrow a no-op, so protection is asked before the shame rule: a blocked arrow
        // never kills the detective. / 受保护的目标使这一箭无效，因此先询问保护再判定羞愧规则：被挡下的箭绝不会害死侦探。
        if (!SparkFactionApi.canAffectPlayer(player, target, ARROW, game)) return;
        boolean marked = state != null && state.marked.contains(target.getUuid());
        if (!impostor && !marked && !killedRecently(target)) {
            GameFunctions.killPlayer(player, true, null, SHAME, true);
            return;
        }
        ServerWorld world = target.getServerWorld();
        Attacks.strike(BodyHit
                .of(target, world.getDamageSources().arrow(arrow, player), player, ARROW)
                .onProjectile(arrow.getPos(), arrow.getVelocity(), RoundBowItem.ARROW_DAMAGE)
                .whenVictimDies(() -> {
                    if (impostor && !SparkTraitsApi.isLastStandDeathIntercepted(target)) {
                        // The arrow costs 50 from the pre-hit wallet; native kill rewards may have already been applied,
                        // and the Impostor reward excludes this arrow (EffectiveConsequenceService).
                        // 从命中前的余额收取 50 元，保留击杀流程已发出的正常奖励；内鬼的击杀奖励排除此弓箭（EffectiveConsequenceService）。
                        wallet.addToBalance(-PRICE);
                        player.getItemCooldownManager().set(SparkDlcItems.detectiveBow(), 300);
                    }
                })
                .build(), () -> GameFunctions.killPlayer(target, true, player, ARROW));
    }

    private static boolean killedRecently(ServerPlayerEntity target) {
        Map<UUID, Long> kills = RECENT_KILLS.get(target.getServerWorld());
        Long tick = kills == null ? null : kills.get(target.getUuid());
        return tick != null && target.getWorld().getTime() - tick <= 600;
    }

    /** Opens the deduction menu; its session token, or null when nothing opened. / 打开推理菜单；返回会话令牌，未打开时为 null。 */
    static @Nullable UUID open(ServerPlayerEntity detective, PlayerBodyEntity body) {
        if (!withinReach(detective, body)) return null;
        UUID killer = killerOf(body);
        if (killer == null) {
            detective.sendMessage(Text.translatable("message.sparkdlc.detective.no_evidence"), true);
            return null;
        }
        Map<UUID, String> candidates = new LinkedHashMap<>();
        var match = GameRecordManager.getCurrentMatch();
        if (match != null) {
            GameWorldComponent game = GameWorldComponent.KEY.get(detective.getWorld());
            // The server's user cache may be absent (it is nullable); the round's own profiles come next.
            // 服务端的用户缓存可能不存在（可为 null）；其次使用本局自身记录的档案。
            UserCache cache = detective.getServer().getUserCache();
            for (UUID id : game.getAllPlayers()) {
                if (id.equals(body.getPlayerUuid())) continue;
                GameProfile known = game.getGameProfiles().get(id);
                String fallback = known != null ? known.getName() : id.toString();
                candidates.put(id, cache == null ? fallback
                        : cache.getByUuid(id).map(GameProfile::getName).orElse(fallback));
            }
        }
        State state = DETECTIVES.computeIfAbsent(detective.getUuid(), ignored -> new State());
        UUID token = UUID.randomUUID();
        state.session = new Session(token, body.getUuid(), killer, Set.copyOf(candidates.keySet()));
        NbtCompound names = new NbtCompound();
        candidates.forEach((uuid, name) -> names.putString(uuid.toString(), name));
        ServerPlayNetworking.send(detective, new DetectiveDeductionPackets.Menu(token, names));
        return token;
    }

    static void submit(ServerPlayerEntity detective, UUID token, UUID guess) {
        State state = DETECTIVES.get(detective.getUuid());
        if (!eligible(detective) || state == null || state.session == null || !state.session.token.equals(token)
                || !state.session.choices.contains(guess)) return;
        // An already-marked suspect gains nothing from another verdict, right or wrong, so it is refused before the fee
        // and the session stays open for another pick; refusing every marked name says nothing about this body.
        // 已被标记的嫌疑人无论推理对错都不会再有收益，因此在收费前拒绝并保留会话以便重选；对所有已标记的名字一律拒绝，
        // 不会透露这具尸体的任何信息。
        if (state.marked.contains(guess)) {
            detective.sendMessage(Text.translatable("message.sparkdlc.detective.already_marked"), true);
            return;
        }
        Session session = state.session;
        state.session = null;
        if (!(detective.getServerWorld().getEntity(session.body) instanceof PlayerBodyEntity body)
                || !withinReach(detective, body) || !session.killer.equals(killerOf(body))) return;
        PlayerShopComponent wallet = PlayerShopComponent.KEY.get(detective);
        if (wallet.getBalance() < PRICE) {
            detective.sendMessage(Text.translatable("message.sparkdlc.detective.cannot_pay"), true);
            return;
        }
        wallet.addToBalance(-PRICE);
        if (!session.killer.equals(guess)) {
            detective.sendMessage(Text.translatable("message.sparkdlc.detective.wrong_guess"), true);
            return;
        }
        state.marked.add(guess);
        DetectiveDeductionPackets.syncMarks(detective, state.marked);
        if (detective.getServerWorld().getPlayerByUuid(guess) instanceof ServerPlayerEntity murderer) {
            murderer.sendMessage(Text.translatable("message.sparkdlc.detective.marked"), true);
        }
    }

    static void syncMarks(ServerPlayerEntity detective) {
        State state = DETECTIVES.get(detective.getUuid());
        DetectiveDeductionPackets.syncMarks(detective, state == null ? Set.of() : state.marked);
    }

    private static boolean withinReach(ServerPlayerEntity player, PlayerBodyEntity body) {
        return player.getWorld() == body.getWorld() && body.isAlive() && player.canSee(body)
                && player.getEyePos().squaredDistanceTo(body.getBoundingBox().getCenter()) <= 4.5 * 4.5;
    }

    private static @Nullable UUID killerOf(PlayerBodyEntity body) {
        if (!GameWorldComponent.KEY.get(body.getWorld()).isPlayerDead(body.getPlayerUuid())
                || FeigningVictims.isFakeBody(body) || SparkTraitsApi.isFakeDeathBody(body)
                || !GameRecordManager.hasActiveMatch()) return null;
        var match = GameRecordManager.getCurrentMatch();
        if (match == null || !match.getDimensionId().equals(body.getWorld().getRegistryKey().getValue())) return null;
        var events = match.getEvents();
        for (int index = events.size() - 1; index >= 0; index--) {
            var event = events.get(index);
            if (event.worldTick() < body.getDeathGameTime()) break;
            if (event.worldTick() != body.getDeathGameTime() || !GameRecordTypes.DEATH.equals(event.type())) continue;
            NbtCompound data = event.data();
            if (data.containsUuid("target") && body.getPlayerUuid().equals(data.getUuid("target"))
                    // The reason the death was recorded with: Remilia may have changed the one the corpse shows.
                    // 用死亡被记录时的死因比对：蕾米莉亚可能已改掉尸体显示的死因。
                    && RemiliaDeathCauseService.recordedReason(body).toString().equals(data.getString("death_reason"))
                    && data.containsUuid("actor")) {
                return data.getUuid("actor");
            }
        }
        return null;
    }

    private static void clear(ServerPlayerEntity player) {
        if (DETECTIVES.remove(player.getUuid()) == null) return;
        player.getInventory().remove(stack -> stack.isOf(SparkDlcItems.detectiveBow()), Integer.MAX_VALUE, player.playerScreenHandler.getCraftingInput());
        DetectiveDeductionPackets.syncMarks(player, Set.of());
    }
}
