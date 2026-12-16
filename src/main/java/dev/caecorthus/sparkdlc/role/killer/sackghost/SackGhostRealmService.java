/*
 * Derived from StarRailExpress MaChenXuRoleData (the realm: opening, upkeep, melee, marks, ending) and
 * SackGhostActors (the body left behind: bed search, safe return) at commit
 * 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.block.TrimmedBedBlock;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.Dismounting;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The realm (里世界): Role Skill 2 from stage 3. The Sack Ghost leaves its body lying where it stood (on a free bed
 * within six blocks when there is one) and walks on as an untouchable mist for 30 s (40 s at stage 4): fast, pressing
 * everyone near it, and hitting with a melee that drains mood until the victim is marked. When the realm's own timer
 * runs out the marked are executed; any other end (a hit on the body that kills or triggers the substitute death, the
 * body gone, the ghost dead, gone or no longer the role, the round over) is an interruption that drops the marks.
 * Either way the ghost returns to its body.
 * <p>The body is a held Magician puppet ({@link MagicianPlaybackManager#spawnHeldPuppet}), so every weapon that can
 * end a Magician's puppet can hit it; the hit is the weapon's own attack on the ghost ({@link SackGhostBodyHits}).
 * The role's one ticker calls {@link #tick} once per unpaused tick for a living Sack Ghost; a sweep of its own ends a
 * realm whose ghost that ticker no longer reaches.</p>
 * 里世界：3 阶段起的职业技能 2。布袋鬼把本体留在原地躺下（六格内有空床时躺到床上），自己化为不可触碰的雾继续行动 30 秒（4 阶段
 * 40 秒）：速度很快，压迫附近所有人，并以削减心情值的近战攻击直到受害者被打上标记。里世界自身计时走完时处决被标记者；其他任何
 * 结束（本体受击致死或触发替死、本体消失、布袋鬼死亡、离开或失去身份、回合结束）都是中断，标记作废。无论哪种，布袋鬼都回到本体。
 * <p>本体是一具被持有的魔术师皮套，因此凡能结束魔术师皮套的武器都能打到它；这次命中即该武器对布袋鬼的攻击
 * （{@link SackGhostBodyHits}）。职业唯一的计时器对存活的布袋鬼每个未暂停刻调用一次 {@link #tick}；另有本类自己的巡查，用来结束
 * 那个计时器已经够不到其主人的里世界。</p>
 */
public final class SackGhostRealmService {
    /** Own phase of the realm melee, before the default one (the soul devour listens there). / 里世界近战自己的阶段，先于默认阶段。 */
    public static final Identifier MELEE_PHASE = SackGhostRules.ROLE_ID.withSuffixedPath("_realm_melee");

    private static final String KEY = "message.sparkdlc.sack_ghost.";
    /** Height of the pillow point above the bed head's bottom, and of the body lying on the bed. / 枕头点与躺卧本体距床头底面的高度。 */
    private static final double PILLOW_HEIGHT = 0.8D, BED_BODY_HEIGHT = 0.6875D;

    /** Open realms by ghost (server thread only). / 按布袋鬼登记的开启中的里世界（仅服务端线程）。 */
    private static final Map<UUID, Realm> OPEN = new HashMap<>();
    private static boolean registered;

    private SackGhostRealmService() {
    }

    /** What an open realm keeps outside the component: the body and who it touched. / 开启中的里世界在组件之外保存的内容。 */
    private static final class Realm {
        final ServerWorld world;
        final MagicianPlaybackEntity body;
        /** The ghost's entity id, which the realm payload names. / 布袋鬼的实体 id，里世界数据包以它指名。 */
        final int ghostEntityId;
        /** Where the ghost stood at the opening. / 开启时布袋鬼所站的位置。 */
        final Vec3d origin;
        @Nullable Bed bed;
        final Set<UUID> pressured = new HashSet<>();
        final Set<UUID> fleeing = new HashSet<>();

        Realm(ServerWorld world, MagicianPlaybackEntity body, int ghostEntityId, Vec3d origin, @Nullable Bed bed) {
            this.ghostEntityId = ghostEntityId;
            this.world = world;
            this.body = body;
            this.origin = origin;
            this.bed = bed;
        }
    }

    /** A bed's head block, the direction from its foot to its head and its block. / 床头方块、从床尾指向床头的方向及其方块。 */
    record Bed(BlockPos head, Direction direction, Block block) {
        BlockPos foot() {
            return head.offset(direction.getOpposite());
        }
    }

    /** Where a body would lie. / 本体将躺卧的位置。 */
    record BodyPlace(Vec3d pos, Direction direction, @Nullable Bed bed) {
    }

    // ==================== registration / 注册 ====================

    /** Start-up, from the role's hub; idempotent. / 启动步骤，由职业的功能总入口调用；幂等。 */
    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AttackEntityCallback.EVENT.addPhaseOrdering(MELEE_PHASE, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(MELEE_PHASE, (player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayerEntity ghost)) {
                return ActionResult.PASS;
            }
            // The shade attacks nothing; the realm ghost's left click on a player is the realm melee, never the
            // vanilla attack. / 鬼影不能攻击任何目标；里世界中的布袋鬼左键点击玩家是里世界近战，绝不是原版攻击。
            if (SackGhostEscape.inShade(ghost)) {
                return ActionResult.FAIL;
            }
            if (!isOpen(ghost) || !(entity instanceof PlayerEntity)) {
                return ActionResult.PASS;
            }
            if (entity instanceof ServerPlayerEntity victim) {
                melee(ghost, victim);
            }
            return ActionResult.FAIL;
        });
        // The realm is still a valid target for guesses and judgments. The 12-second shade rejects every selection.
        // 里世界里的身份仍可被猜测、审判。替死后的 12 秒鬼影依然无法被任何单体技能选中。
        DirectSkillTargeting.registerSelectionVeto((caster, target, selection) ->
                SackGhostForms.has(target, SackGhostFormComponent.SHADE)
                        || selection != DirectSkillTargeting.Selection.VERDICT
                        && SackGhostForms.has(target, SackGhostFormComponent.REALM));
        // A mark does not outlive its victim. / 标记不会比受害者活得更久。
        KillPlayer.AFTER.register((victim, killer, reason) -> dropMark(victim));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            server.execute(() -> {
                dropMark(player);
                if (OPEN.containsKey(player.getUuid())) {
                    end(player, false);
                }
            });
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendOpenRealms(handler.getPlayer()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (OPEN.containsKey(player.getUuid())) {
                end(player, false);
            }
            sendOpenRealms(player);
        });
        ServerTickEvents.END_SERVER_TICK.register(SackGhostRealmService::sweep);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> OPEN.clear());
        ReplayRegistry.registerGlobalEventFormatter(SackGhostRules.REALM_OPENED_EVENT,
                SackGhostRealmService::formatRealmOpened);
    }

    private static @Nullable Text formatRealmOpened(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                                    ServerWorld world) {
        if (!event.data().containsUuid("actor")) {
            return null;
        }
        return Text.translatable("replay.global.sparkdlc.sack_ghost_realm_opened",
                ReplayGenerator.formatPlayerName(event.data().getUuid("actor"),
                        ReplayGenerator.getPlayerInfoCache(match)));
    }

    // ==================== queries / 查询 ====================

    /**
     * Whether {@code player}'s own realm is open right now (its component's remaining realm time is above 0). Safe on
     * both sides; on a client it is true only for the local player's own realm.
     * {@code player} 自己的里世界此刻是否开启（其组件的里世界剩余时间大于 0）。两端可用；客户端上只对本地玩家自己的里世界为真。
     */
    public static boolean isOpen(@Nullable PlayerEntity player) {
        return player != null && SackGhostComponent.KEY.get(player).realmOpen();
    }

    /** Server only: the lying body of {@code ghost}'s open realm, or null. / 仅服务端：该布袋鬼开启中的里世界的躺卧本体，或 null。 */
    public static @Nullable MagicianPlaybackEntity body(@Nullable PlayerEntity ghost) {
        Realm realm = ghost == null ? null : OPEN.get(ghost.getUuid());
        return realm == null ? null : realm.body;
    }

    /**
     * Where {@code ghost} would stand if its open realm were interrupted right now (the same choice as the real
     * return); null when it has no open realm or no place is safe.
     * {@code ghost} 开启中的里世界若此刻被中断，它会站在哪里（与真正的回归同一套选择）；没有开启的里世界或没有安全位置时为 null。
     */
    static @Nullable Vec3d returnPlace(ServerPlayerEntity ghost) {
        Realm realm = OPEN.get(ghost.getUuid());
        if (realm == null || ghost.getServerWorld() != realm.world) {
            return null;
        }
        return returnPosition(ghost, realm, realm.body.getPos(), GameWorldComponent.KEY.get(realm.world));
    }

    // ==================== opening / 开启 ====================

    /**
     * Role Skill 2: opens the realm. Called by the {@link UseSackGhostRealmC2SPacket} receiver on the server thread,
     * after the payload policy let the packet through; every gate is re-checked here against server state.
     * 职业技能 2：开启里世界。由 {@link UseSackGhostRealmC2SPacket} 的接收方在服务端线程调用，此前数据包策略已放行；这里按服务端
     * 状态重新检查每个门槛。
     */
    public static void tryOpen(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!SackGhostRules.isSackGhost(game.getRole(player))
                || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()
                || NoellesTaotieSeekerBridge.isSwallowed(player) || ControlExpertStun.isStunned(player)
                || SparkTraitsApi.isRoleSkillBlocked(player) || SackGhostClock.paused(player)) {
            return;
        }
        if (GrandWitchFearService.isPlayerFeared(player)) {
            GrandWitchFearService.sendSkillBlocked(player);
            return;
        }
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        if (state.realmOpen() || OPEN.containsKey(player.getUuid()) || SackGhostEscape.inShade(player)) {
            return;
        }
        if (!SackGhostRules.realmUnlocked(state.stage())) {
            tell(player, Text.translatable(KEY + "realm_locked"));
            return;
        }
        if (state.realmCooldown() > 0) {
            tell(player, Text.translatable(KEY + "cooldown", TickTime.ceilSeconds(state.realmCooldown())));
            return;
        }
        // Decree Mage 禁止变身: opening the realm turns the Sack Ghost into its ghost form, so a bound one cannot open
        // it (no cooldown starts). The shade of a substitute death is a death-saver and never asks.
        // 律令法师“禁止变身”：开启里世界会让布袋鬼变为鬼形态，因此受约束时无法开启（不进冷却）。替死后的鬼影属于免死，从不询问。
        if (DecreeEntryGates.refuseMorph(player)) {
            return;
        }
        if (!open(player, state, game)) {
            tell(player, Text.translatable(KEY + "realm_no_place"));
        }
    }

    /** Opens the realm; false when no body could be placed (nothing changed then). / 开启里世界；无法放置本体时返回 false（此时没有任何改动）。 */
    private static boolean open(ServerPlayerEntity ghost, SackGhostComponent state, GameWorldComponent game) {
        ServerWorld world = ghost.getServerWorld();
        BodyPlace place = bodyPlace(ghost);
        if (place == null) {
            return false;
        }
        UUID id = ghost.getUuid();
        MagicianPlaybackEntity body = MagicianPlaybackManager.spawnHeldPuppet(ghost, place.pos(),
                place.direction().asRotation(), EntityPose.SLEEPING, new BodyHost(id));
        if (body == null) {
            return false;
        }
        // It answers an arrow that hurt the ghost as a hit, and must not be pushed by it: the ghost returns to where it
        // lies. / 伤到布袋鬼的箭会被它视为命中，但不能推动它：布袋鬼会回到它躺着的位置。
        body.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1.0);
        int stage = state.stage();
        Realm realm = new Realm(world, body, ghost.getId(), ghost.getPos(), place.bed());
        OPEN.put(id, realm);
        state.clearMarks();
        state.clearVirtualHealth();
        state.setBody(body.getId(), place.pos(), ghost.getYaw());
        state.openRealm(SackGhostRules.realmDurationTicks(stage));
        SackGhostForms.set(ghost, SackGhostFormComponent.REALM);
        setSpeed(ghost, SackGhostRules.REALM_SPEED_MODIFIER_ID, SackGhostRules.REALM_SPEED_BONUS);

        // The opening: darkness and the warning for everyone alive, the two-second freeze for the ghost's enemies.
        // The other souls of a Rain-Prayer Village fight on the ghost's side and keep their sight.
        // 开场：所有存活者陷入黑暗并收到警告，布袋鬼的敌人被定住两秒。祈雨村中的其他怨魂与布袋鬼同一阵营，视野不受影响。
        RainVillageRoundComponent village = RainVillageRoundComponent.KEY.get(world);
        Text title = Text.translatable(KEY + "realm_warning_title")
                .formatted(Formatting.DARK_RED, Formatting.BOLD, Formatting.OBFUSCATED);
        Text subtitle = Text.translatable(KEY + "realm_warning_subtitle").formatted(Formatting.RED);
        Text chat = Text.translatable(KEY + "realm_begins");
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (player == ghost || !village.sameSide(ghost, player)) {
                player.addStatusEffect(hidden(StatusEffects.DARKNESS, SackGhostRules.REALM_OPENING_DARKNESS_TICKS, 0));
            }
            title(player, title, subtitle, 10, 60, 20);
            player.sendMessage(chat, false);
            sound(player, SoundEvents.ENTITY_WARDEN_EMERGE, 0.8F, 0.7F);
            if (SackGhostTargets.roleEnemy(ghost, player, game)) {
                SackGhostVictims.suppress(player, SackGhostRules.REALM_OPENING_LOCK_TICKS);
            }
        }
        refreshFlee(ghost, realm, game);
        SackGhostEffects.send(world, SackGhostEffect.REALM_DEPART, place.pos(), 25, ghost.getId());
        broadcast(world, new SackGhostRealmS2CPayload(ghost.getId(), state.realmRemaining(), state.realmDuration(),
                stage));
        GameRecordManager.recordGlobalEvent(world, SackGhostRules.REALM_OPENED_EVENT, ghost, null);
        return true;
    }

    // ==================== the body / 本体 ====================

    /**
     * Where the body would lie: on the nearest free bed within six blocks that the ghost can see, else where the
     * ghost stands, head towards where it looks. Null when that spot is outside the world.
     * 本体将躺卧的位置：六格内布袋鬼看得见的最近空床；否则就在布袋鬼所站之处，头朝其面向。该位置在世界之外时为 null。
     */
    static @Nullable BodyPlace bodyPlace(ServerPlayerEntity ghost) {
        ServerWorld world = ghost.getServerWorld();
        Bed bed = findBed(ghost);
        BodyPlace place = bed == null
                ? new BodyPlace(ghost.getPos(), ghost.getHorizontalFacing(), null)
                : new BodyPlace(Vec3d.ofBottomCenter(bed.head()).add(0.0, BED_BODY_HEIGHT, 0.0), bed.direction(), bed);
        return validPosition(world, place.pos()) ? place : null;
    }

    private static boolean validPosition(ServerWorld world, @Nullable Vec3d pos) {
        return pos != null && Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z)
                && world.isInBuildLimit(BlockPos.ofFloored(pos)) && world.getWorldBorder().contains(pos.x, pos.z);
    }

    /**
     * The bed search: head blocks of Wathe's trimmed beds and vanilla beds in the 13-block cube around the ghost whose
     * pillow point is within six blocks; the bed must be whole, free (not occupied, no other lying body on it) and
     * its pillow in a clear collider line from the ghost's eye. Nearest wins, ties by the lower block position.
     * Nothing is written to the bed.
     * 找床：布袋鬼周围 13 格立方体内、枕头点在六格以内的 Wathe 镶边床与原版床的床头方块；床必须完整、空闲（未被占用、上面没有其他
     * 躺卧的本体），且从布袋鬼的眼睛到枕头的碰撞视线畅通。取最近者，距离相同取方块坐标较小者。不向床写入任何状态。
     */
    static @Nullable Bed findBed(ServerPlayerEntity ghost) {
        ServerWorld world = ghost.getServerWorld();
        BlockPos center = ghost.getBlockPos();
        int range = SackGhostRules.BODY_BED_RANGE;
        Bed nearest = null;
        double nearestDistance = (double) range * range;
        for (BlockPos pos : BlockPos.iterate(center.add(-range, -range, -range), center.add(range, range, range))) {
            if (!world.isChunkLoaded(pos)) {
                continue;
            }
            BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof BedBlock) || state.get(BedBlock.PART) != BedPart.HEAD) {
                continue;
            }
            Bed bed = new Bed(pos.toImmutable(), state.get(BedBlock.FACING), state.getBlock());
            Vec3d pillow = Vec3d.ofBottomCenter(pos).add(0.0, PILLOW_HEIGHT, 0.0);
            double distance = ghost.getPos().squaredDistanceTo(pillow);
            if (distance > nearestDistance || !intact(world, bed) || occupied(world, bed)) {
                continue;
            }
            if (world.raycast(new RaycastContext(ghost.getEyePos(), pillow, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, ghost)).getType() != HitResult.Type.MISS) {
                continue;
            }
            if (distance == nearestDistance && nearest != null && pos.asLong() >= nearest.head().asLong()) {
                continue;
            }
            nearest = bed;
            nearestDistance = distance;
        }
        return nearest;
    }

    private static boolean intact(ServerWorld world, Bed bed) {
        BlockState head = world.getBlockState(bed.head());
        BlockState foot = world.getBlockState(bed.foot());
        return head.isOf(bed.block()) && foot.isOf(bed.block())
                && head.get(BedBlock.PART) == BedPart.HEAD && foot.get(BedBlock.PART) == BedPart.FOOT
                && head.get(BedBlock.FACING) == bed.direction() && foot.get(BedBlock.FACING) == bed.direction();
    }

    private static boolean occupied(ServerWorld world, Bed bed) {
        if (world.getBlockState(bed.head()).get(BedBlock.OCCUPIED)
                || world.getBlockState(bed.foot()).get(BedBlock.OCCUPIED)) {
            return true;
        }
        Box space = new Box(bed.head()).union(new Box(bed.foot())).expand(0.0, PILLOW_HEIGHT, 0.0);
        return !world.getEntitiesByClass(MagicianPlaybackEntity.class, space,
                puppet -> puppet.isInPose(EntityPose.SLEEPING) && !puppet.isRemoved()).isEmpty();
    }

    /**
     * The host of the held puppet: a validated weapon hit, or vanilla damage, reached the body. Ignored (a miss) while
     * the ghost's clock stands still, when the ghost is gone, or for the owner and its own side; otherwise the
     * attack on the ghost ({@link SackGhostBodyHits}). The realm itself is ended by what the attack leads to: the
     * substitute death or the death hook ({@link SackGhostEscape}).
     * 被持有皮套的持有方：一次经校验的武器命中或一次原版伤害到达了本体。布袋鬼的时钟停走、布袋鬼已不在，或攻击者是主人本人或其
     * 一方时忽略（按未命中处理）；否则就是对布袋鬼的攻击（{@link SackGhostBodyHits}）。里世界本身由这次攻击的后果结束：替死或
     * 死亡钩子（{@link SackGhostEscape}）。
     */
    private record BodyHost(UUID ownerId) implements MagicianPlaybackManager.HeldPuppetHost {
        @Override
        public boolean onWeaponHit(MagicianPlaybackEntity puppet, @Nullable ServerPlayerEntity attacker,
                                   Identifier reason, @Nullable String weaponKey) {
            ServerPlayerEntity owner = ownerBehind(puppet);
            return owner != null && reason != null && SackGhostBodyHits.strike(owner, attacker, reason);
        }

        @Override
        public boolean onVanillaDamage(MagicianPlaybackEntity puppet, DamageSource source, float amount) {
            ServerPlayerEntity owner = ownerBehind(puppet);
            return owner != null && source.getAttacker() instanceof ServerPlayerEntity attacker
                    && SackGhostBodyHits.damage(owner, attacker, source, amount);
        }

        /** The ghost {@code puppet} is the body of, while it can be struck. / 以 {@code puppet} 为本体、且此刻可被击中的布袋鬼。 */
        private @Nullable ServerPlayerEntity ownerBehind(MagicianPlaybackEntity puppet) {
            Realm realm = OPEN.get(ownerId);
            MinecraftServer server = puppet.getServer();
            ServerPlayerEntity owner = server == null ? null : server.getPlayerManager().getPlayer(ownerId);
            return realm == null || realm.body != puppet || owner == null || owner.getServerWorld() != realm.world
                    || SackGhostClock.paused(owner) ? null : owner;
        }
    }

    // ==================== upkeep / 维护 ====================

    /**
     * Called by the role's ticker once per unpaused tick for a living Sack Ghost, after {@link SackGhostEscape#tick}:
     * for an open realm it does the upkeep (body checks, pressure aura, glow pulse, flee speed, the realm payload)
     * and counts the realm's timer, natural end included. The ticker itself counts the realm cooldown and the melee
     * interval down (with the draw cooldown); this method only sets them.
     * 由职业计时器对存活的布袋鬼每个未暂停刻调用一次，在 {@link SackGhostEscape#tick} 之后：为开启中的里世界做维护（本体检查、压迫
     * 光环、发光脉冲、逃跑加速、里世界数据包）并给里世界计时，包括自然结束。里世界冷却与近战间隔（连同抽取冷却）由计时器自己倒数；
     * 本方法只负责设置它们。
     */
    public static void tick(ServerPlayerEntity ghost, SackGhostComponent state) {
        Realm realm = OPEN.get(ghost.getUuid());
        if (!state.realmOpen()) {
            if (realm != null) {
                end(ghost, false);
            }
            return;
        }
        if (realm == null || dangling(ghost, realm)) {
            end(ghost, false);
            return;
        }
        ServerWorld world = realm.world;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        keepBody(realm, state);
        int elapsed = state.realmElapsed();
        if (elapsed % SackGhostRules.REALM_PRESSURE_INTERVAL_TICKS == 0) {
            pressure(ghost, realm, game);
        }
        if (elapsed > 0 && elapsed % SackGhostRules.REALM_GLOW_INTERVAL_TICKS == 0) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (SackGhostTargets.roleEnemy(ghost, player, game)) {
                    player.addStatusEffect(hidden(StatusEffects.GLOWING, SackGhostRules.REALM_GLOW_TICKS, 0));
                }
            }
        }
        if (elapsed % SackGhostRules.SYNC_INTERVAL_TICKS == 0) {
            refreshFlee(ghost, realm, game);
            if (elapsed > 0) {
                broadcast(world, new SackGhostRealmS2CPayload(ghost.getId(), state.realmRemaining(),
                        state.realmDuration(), state.stage()));
            }
        }
        if (state.advanceRealm()) {
            end(ghost, true);
        }
    }

    /**
     * Whether an open realm lost what it stands on: its body (removed, or its chunk unloaded), its world, or its
     * ghost as a living participant who holds the role and is not swallowed.
     * 开启中的里世界是否失去了依托：本体（被移除或所在区块卸载）、所在世界，或作为持有该职业、未被吞下的存活参与者的布袋鬼。
     */
    private static boolean dangling(ServerPlayerEntity ghost, Realm realm) {
        ServerWorld world = realm.world;
        return realm.body.isRemoved() || !MagicianPlaybackManager.isHeld(realm.body)
                || ghost.isRemoved() || ghost.isDisconnected() || ghost.getServerWorld() != world
                || !world.isChunkLoaded(realm.body.getBlockPos())
                || !GameFunctions.isPlayerPlayingAndAlive(ghost) || ghost.isSpectator()
                || !SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(world).getRole(ghost))
                || NoellesTaotieSeekerBridge.isSwallowed(ghost);
    }

    /**
     * Every server tick, paused or not: ends a realm the role's ticker no longer reaches (its ghost died, left, lost
     * the role or was swallowed, or its body is gone). / 每个服务端刻（无论是否暂停）：结束职业计时器已够不到的里世界。
     */
    private static void sweep(MinecraftServer server) {
        if (OPEN.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Realm> entry : List.copyOf(OPEN.entrySet())) {
            ServerPlayerEntity ghost = server.getPlayerManager().getPlayer(entry.getKey());
            if (ghost == null) {
                discard(entry.getKey(), entry.getValue());
            } else if (dangling(ghost, entry.getValue())) {
                end(ghost, false);
            }
        }
    }

    /** A bed broken under the body lays it on the floor of the bed's head block. / 身下的床被破坏时，本体落到床头方块的地面上。 */
    private static void keepBody(Realm realm, SackGhostComponent state) {
        Bed bed = realm.bed;
        if (bed != null && !intact(realm.world, bed)) {
            Vec3d ground = Vec3d.ofBottomCenter(bed.head());
            realm.body.setPosition(ground.x, ground.y, ground.z);
            realm.bed = null;
            // The stored origin follows the body (the gun warning reads it). / 记录的本体位置随之更新（枪械警示读取它）。
            state.setBody(realm.body.getId(), ground, state.bodyYaw());
        }
    }

    /**
     * The pressure aura: enemies within 15 blocks of the ghost (through walls) are blinded and limp for 30 ticks and
     * tremble; one who left the range trembles no more (the two effects run out on their own).
     * 压迫光环：布袋鬼 15 格内（可穿墙）的敌人失明并跛行 30 刻，同时颤抖；离开范围的人不再颤抖（两项效果自行到期）。
     */
    private static void pressure(ServerPlayerEntity ghost, Realm realm, GameWorldComponent game) {
        Set<UUID> now = new HashSet<>();
        for (ServerPlayerEntity player : realm.world.getPlayers()) {
            if (!SackGhostTargets.roleEnemy(ghost, player, game)
                    || !SackGhostRules.inRealmPressureRange(player.squaredDistanceTo(ghost))) {
                continue;
            }
            now.add(player.getUuid());
            player.addStatusEffect(hidden(StatusEffects.BLINDNESS, SackGhostRules.REALM_PRESSURE_EFFECT_TICKS, 0));
            player.addStatusEffect(hidden(StatusEffects.SLOWNESS, SackGhostRules.REALM_PRESSURE_EFFECT_TICKS, 0));
            SackGhostVictimComponent.KEY.get(player).setPressured(true);
        }
        for (UUID left : realm.pressured) {
            if (!now.contains(left)) {
                ServerPlayerEntity player = realm.world.getServer().getPlayerManager().getPlayer(left);
                if (player != null) {
                    SackGhostVictimComponent.KEY.get(player).setPressured(false);
                }
            }
        }
        realm.pressured.clear();
        realm.pressured.addAll(now);
    }

    /** Enemies run faster while the realm is open; whoever stopped being one loses the bonus. / 里世界开启期间敌人跑得更快；不再是敌人的人失去加成。 */
    private static void refreshFlee(ServerPlayerEntity ghost, Realm realm, GameWorldComponent game) {
        Set<UUID> now = new HashSet<>();
        for (ServerPlayerEntity player : realm.world.getPlayers()) {
            if (SackGhostTargets.roleEnemy(ghost, player, game)) {
                now.add(player.getUuid());
                setSpeed(player, SackGhostRules.REALM_FLEE_MODIFIER_ID, SackGhostRules.REALM_FLEE_SPEED_BONUS);
            }
        }
        for (UUID left : realm.fleeing) {
            if (!now.contains(left)) {
                ServerPlayerEntity player = realm.world.getServer().getPlayerManager().getPlayer(left);
                if (player != null) {
                    clearSpeed(player, SackGhostRules.REALM_FLEE_MODIFIER_ID);
                }
            }
        }
        realm.fleeing.clear();
        realm.fleeing.addAll(now);
    }

    // ==================== melee and marks / 近战与标记 ====================

    /**
     * The realm melee: past the two-second opening lock, once a second, on an enemy within 3.3 blocks (eye to the
     * closest point of its box) in sight. An unmarked victim with real mood loses 50 SAN (70 at stage 4; boosted by
     * the drain) and is marked at 0; one without real mood loses 10 (14) of the realm's 20 virtual health and is
     * marked at 0. A marked victim takes nothing more, but still feels the hit.
     * 里世界近战：过了两秒开启锁定后每秒一次，作用于 3.3 格内（眼睛到其碰撞箱最近点）且可见的敌人。未被标记、有真实心情值的受害者
     * 失去 50 SAN（4 阶段 70；再经削减加成），归零即被标记；没有真实心情值的受害者失去里世界 20 点虚拟血量中的 10（14）点，归零即被
     * 标记。已被标记者不再受损，但仍会感到这一击。
     */
    static boolean melee(ServerPlayerEntity ghost, ServerPlayerEntity victim) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        GameWorldComponent game = GameWorldComponent.KEY.get(ghost.getWorld());
        if (!state.realmOpen() || !OPEN.containsKey(ghost.getUuid()) || SackGhostClock.paused(ghost)
                || SackGhostEscape.inShade(ghost)
                || !SackGhostRules.realmMeleeUnlocked(state.realmElapsed()) || state.hitCooldown() > 0
                || !SackGhostTargets.roleEnemy(ghost, victim, game)) {
            return false;
        }
        Vec3d eye = ghost.getEyePos();
        Box box = victim.getBoundingBox();
        if (SeekerDamageRules.squaredDistanceToBox(eye, box) > SackGhostRules.MELEE_REACH * SackGhostRules.MELEE_REACH
                || !SeekerDamageRules.hasLineOfSight(ghost.getWorld(), eye, box, ghost)) {
            return false;
        }
        state.setHitCooldown(SackGhostRules.HIT_INTERVAL_TICKS);
        SackGhostForms.breakShroud(ghost);
        int stage = state.stage();
        boolean marked = state.isMarked(victim.getUuid());
        if (!marked) {
            if (SackGhostMood.hasRealMood(victim)) {
                int san = SackGhostRules.realmMeleeSan(stage);
                state.addFear(SackGhostMood.drain(ghost, victim, san, true));
                victim.sendMessage(Text.translatable(KEY + "realm_hit",
                        amount(SackGhostRules.boostedSanDrain(san, true))), true);
                marked = SackGhostRules.isEmptyMood(SackGhostMood.mood(victim)) && mark(ghost, state, victim);
            } else {
                int damage = SackGhostRules.realmMeleeVirtualDamage(stage);
                int left = state.damageVirtualHealth(victim.getUuid(), damage);
                victim.sendMessage(Text.translatable(KEY + "realm_hit_virtual", damage), true);
                marked = left <= 0 && mark(ghost, state, victim);
            }
        }
        SackGhostVictimComponent.KEY.get(victim).bumpRealmHitFlash();
        ghost.getServerWorld().playSound(null, ghost.getX(), ghost.getY(), ghost.getZ(),
                SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.8F, 0.6F);
        sound(victim, SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.8F, 0.8F);
        SackGhostEffects.send(ghost.getServerWorld(), SackGhostEffect.REALM_HIT, victim.getPos(), 16,
                victim.getId(), ghost.getId(), marked ? 1.0F : 0.0F);
        return true;
    }

    private static String amount(double san) {
        String text = String.format(Locale.ROOT, "%.2f", san);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }

    /** Marks {@code victim} for the realm's natural end. / 给 {@code victim} 打上里世界自然结束时结算的标记。 */
    private static boolean mark(ServerPlayerEntity ghost, SackGhostComponent state, ServerPlayerEntity victim) {
        if (!state.mark(victim.getUuid())) {
            return state.isMarked(victim.getUuid());
        }
        SackGhostVictimComponent.KEY.get(victim).setCondemned(true);
        victim.sendMessage(Text.translatable(KEY + "condemned").formatted(Formatting.DARK_RED), false);
        return true;
    }

    /** A dead or departed player is on nobody's list. / 已死亡或离开的玩家不在任何人的名单上。 */
    private static void dropMark(ServerPlayerEntity victim) {
        if (OPEN.isEmpty() || victim.getServer() == null) {
            return;
        }
        for (UUID ghostId : OPEN.keySet()) {
            ServerPlayerEntity ghost = victim.getServer().getPlayerManager().getPlayer(ghostId);
            if (ghost != null && SackGhostComponent.KEY.get(ghost).unmark(victim.getUuid())) {
                SackGhostVictimComponent.KEY.get(victim).setCondemned(false);
            }
        }
    }

    // ==================== ending / 结束 ====================

    /**
     * Ends {@code ghost}'s open realm (no-op when none is open). {@code natural} = its timer ran out: only then, and
     * only in an ACTIVE round, are the marked executed (sealed as final deaths, then a forced kill); any other end is
     * an interruption that drops the marks. Either way the form, the speed bonuses and the victims' flags go, the
     * cooldown starts, the body is removed and a ghost who still plays an ACTIVE round returns to it.
     * 结束 {@code ghost} 开启中的里世界（未开启时无操作）。{@code natural} 表示计时走完：只有此时、且对局仍为 ACTIVE，才处决被标记者
     * （先记为终局死亡，再强制击杀）；其他结束都是中断，标记作废。无论哪种，形态、速度加成与受害者标记都会清除，冷却开始，本体被移除，
     * 仍在 ACTIVE 对局中的布袋鬼回到本体。
     */
    public static void end(ServerPlayerEntity ghost, boolean natural) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        Realm realm = OPEN.remove(ghost.getUuid());
        if (realm == null && !state.realmOpen() && !SackGhostForms.has(ghost, SackGhostFormComponent.REALM)) {
            return;
        }
        MinecraftServer server = ghost.getServer();
        ServerWorld world = realm != null ? realm.world : ghost.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean active = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        List<UUID> marks = new ArrayList<>(state.marks());
        Vec3d bodyPos = realm != null ? realm.body.getPos() : state.bodyOrigin();
        float yaw = state.bodyYaw();

        SackGhostForms.clear(ghost, SackGhostFormComponent.REALM);
        clearSpeed(ghost, SackGhostRules.REALM_SPEED_MODIFIER_ID);
        state.closeRealm();
        state.clearMarks();
        state.clearVirtualHealth();
        state.clearBody();
        state.setHitCooldown(0);
        state.setRealmCooldown(SackGhostRules.REALM_COOLDOWN_TICKS);
        if (realm != null) {
            releaseVictims(server, realm, marks);
            MagicianPlaybackManager.discardHeldPuppet(realm.body);
        }

        // The return: only a ghost who still plays an ACTIVE round in the body's world (a round that is over moves
        // its players itself). / 回归：只有仍在本体所在世界、ACTIVE 对局中的布袋鬼才会被送回（已结束的对局自己会移动玩家）。
        if (active && bodyPos != null && ghost.getServerWorld() == world && !ghost.isDisconnected()
                && GameFunctions.isPlayerPlayingAndAlive(ghost) && !ghost.isSpectator()) {
            Vec3d destination = returnPosition(ghost, realm, bodyPos, game);
            if (destination != null) {
                ghost.stopRiding();
                ghost.teleport(world, destination.x, destination.y, destination.z, Set.of(), yaw, 0.0F);
                ghost.setVelocity(Vec3d.ZERO);
                ghost.velocityModified = true;
                ghost.fallDistance = 0.0F;
            }
        }
        if (bodyPos != null) {
            SackGhostEffects.send(world, SackGhostEffect.REALM_RETURN, bodyPos, 25, ghost.getId());
        }
        broadcast(world, SackGhostRealmS2CPayload.closed(ghost.getId()));
        Text bar = Text.translatable(KEY + (natural ? "realm_ended" : "realm_broken"));
        Text title = Text.translatable(KEY + "realm_end_notice").formatted(Formatting.GREEN);
        for (ServerPlayerEntity player : world.getPlayers()) {
            sound(player, SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.6F, 0.7F);
            player.sendMessage(bar, true);
            title(player, title, Text.empty(), 10, 40, 20);
        }

        if (natural && active && server != null) {
            for (UUID id : marks) {
                ServerPlayerEntity victim = server.getPlayerManager().getPlayer(id);
                if (victim == null || !SackGhostTargets.roleEnemy(ghost, victim, game)) {
                    continue;
                }
                // The realm's verdict: no attack (nothing answers it, forced) and no way back (sealed first).
                // 里世界的判决：不是攻击（强制击杀，任何保护都不作答），也无法复活（先记为终局死亡）。
                FinalDeaths.seal(victim);
                GameFunctions.killPlayer(victim, true, ghost, SparkDlcDeathReasons.SACK_GHOST_CONDEMNED, true);
            }
        }
    }

    /** Drops a realm whose ghost is offline: the body and the victims' flags only. / 清掉主人已离线的里世界：只处理本体与受害者标记。 */
    private static void discard(UUID ghostId, Realm realm) {
        OPEN.remove(ghostId, realm);
        releaseVictims(realm.world.getServer(), realm, List.of());
        MagicianPlaybackManager.discardHeldPuppet(realm.body);
        for (ServerPlayerEntity player : realm.world.getPlayers()) {
            SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(player);
            if (victim.condemned()) {
                victim.setCondemned(false);
            }
        }
        broadcast(realm.world, SackGhostRealmS2CPayload.closed(realm.ghostEntityId));
    }

    private static void releaseVictims(@Nullable MinecraftServer server, Realm realm, List<UUID> marks) {
        if (server == null) {
            return;
        }
        Set<UUID> touched = new HashSet<>(realm.pressured);
        touched.addAll(realm.fleeing);
        touched.addAll(marks);
        for (UUID id : touched) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player == null) {
                continue;
            }
            clearSpeed(player, SackGhostRules.REALM_FLEE_MODIFIER_ID);
            SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(player);
            victim.setPressured(false);
            victim.setCondemned(false);
        }
    }

    /**
     * Where the returning ghost stands, the first that is safe: the body's place, the bed's wake-up spot, a spot near
     * the body, near where the realm was opened, near the ghost's room, near where it is. Null = stay.
     * 回归的布袋鬼站在哪里，取第一个安全的：本体所在处、床的起身点、本体附近、里世界开启处附近、自己房间附近、当前位置附近。
     * null 表示留在原地。
     */
    private static @Nullable Vec3d returnPosition(ServerPlayerEntity ghost, @Nullable Realm realm, Vec3d bodyPos,
                                                  GameWorldComponent game) {
        ServerWorld world = ghost.getServerWorld();
        if (safeStanding(ghost, bodyPos)) {
            return bodyPos;
        }
        Bed bed = realm == null ? null : realm.bed;
        if (bed != null && intact(world, bed)) {
            float yaw = SackGhostComponent.KEY.get(ghost).bodyYaw();
            Vec3d stand = (bed.block() instanceof TrimmedBedBlock
                    ? TrimmedBedBlock.findWakeUpPosition(EntityType.PLAYER, world, bed.head(), bed.direction(), yaw)
                    : BedBlock.findWakeUpPosition(EntityType.PLAYER, world, bed.head(), bed.direction(), yaw))
                    .filter(pos -> safeStanding(ghost, pos)).orElse(null);
            if (stand != null) {
                return stand;
            }
        }
        Vec3d near = nearbyStanding(ghost, bodyPos);
        if (near == null && realm != null) {
            near = nearbyStanding(ghost, realm.origin);
        }
        if (near == null) {
            near = nearbyStanding(ghost, roomSpawn(world, game, ghost));
        }
        return near != null ? near : nearbyStanding(ghost, ghost.getPos());
    }

    private static @Nullable Vec3d roomSpawn(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player) {
        int room = game.getPlayerRoomIndex(player.getUuid());
        if (room <= 0) {
            return null;
        }
        var config = MapEnhancementsWorldComponent.KEY.get(world).getRoomConfig(room);
        if (config.isEmpty() || config.get().spawnPoints().isEmpty()) {
            return null;
        }
        return config.get().spawnPoints().getFirst().toVec3d();
    }

    private static @Nullable Vec3d nearbyStanding(ServerPlayerEntity ghost, @Nullable Vec3d center) {
        ServerWorld world = ghost.getServerWorld();
        if (!validPosition(world, center)) {
            return null;
        }
        if (safeStanding(ghost, center)) {
            return center;
        }
        Vec3d nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        BlockPos origin = BlockPos.ofFloored(center);
        for (BlockPos pos : BlockPos.iterate(origin.add(-3, -2, -3), origin.add(3, 2, 3))) {
            if (!world.isInBuildLimit(pos)) {
                continue;
            }
            Vec3d candidate = Dismounting.findRespawnPos(EntityType.PLAYER, world, pos, true);
            if (candidate == null || !safeStanding(ghost, candidate)) {
                continue;
            }
            double next = candidate.squaredDistanceTo(center);
            if (next < distance) {
                nearest = candidate;
                distance = next;
            }
        }
        return nearest;
    }

    /** Room for a standing player, no fluid, and something to stand on. / 能容下站立的玩家、没有流体，且脚下有支撑。 */
    private static boolean safeStanding(ServerPlayerEntity ghost, @Nullable Vec3d pos) {
        ServerWorld world = ghost.getServerWorld();
        if (!validPosition(world, pos)) {
            return false;
        }
        Box box = ghost.getDimensions(EntityPose.STANDING).getBoxAt(pos);
        return world.getWorldBorder().contains(box) && world.isSpaceEmpty(ghost, box)
                && world.getFluidState(BlockPos.ofFloored(pos)).isEmpty()
                && !world.isSpaceEmpty(ghost, box.offset(0.0, -0.05, 0.0));
    }

    // ==================== helpers / 辅助 ====================

    /** The realm payload of every realm open in a player's world, for a player who just arrived. / 把玩家所在世界中开启的里世界发给刚到的玩家。 */
    private static void sendOpenRealms(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (OPEN.isEmpty() || server == null) {
            return;
        }
        for (Map.Entry<UUID, Realm> entry : OPEN.entrySet()) {
            ServerPlayerEntity ghost = server.getPlayerManager().getPlayer(entry.getKey());
            if (ghost == null || entry.getValue().world != player.getServerWorld()) {
                continue;
            }
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            if (state.realmOpen() && ServerPlayNetworking.canSend(player, SackGhostRealmS2CPayload.ID)) {
                ServerPlayNetworking.send(player, new SackGhostRealmS2CPayload(ghost.getId(),
                        state.realmRemaining(), state.realmDuration(), state.stage()));
            }
        }
    }

    private static void broadcast(ServerWorld world, SackGhostRealmS2CPayload payload) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (ServerPlayNetworking.canSend(player, SackGhostRealmS2CPayload.ID)) {
                ServerPlayNetworking.send(player, payload);
            }
        }
    }

    /** Hidden particles, icon shown (the design's rule for the role's vanilla effects). / 隐藏粒子、显示图标。 */
    static StatusEffectInstance hidden(RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect, int ticks,
                                       int amplifier) {
        return new StatusEffectInstance(effect, ticks, amplifier, false, false, true);
    }

    static void setSpeed(ServerPlayerEntity player, Identifier id, double bonus) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(id)) {
            speed.addTemporaryModifier(new EntityAttributeModifier(id, bonus,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    static void clearSpeed(ServerPlayerEntity player, Identifier id) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(id);
        }
    }

    static void sound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        player.playSoundToPlayer(sound, SoundCategory.HOSTILE, volume, pitch);
    }

    private static void title(ServerPlayerEntity player, Text title, Text subtitle, int in, int stay, int out) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(in, stay, out));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
    }
}
