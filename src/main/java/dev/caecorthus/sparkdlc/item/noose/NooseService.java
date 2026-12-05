package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server authority of 二阶堂希罗's Noose (owner spec 2026-12-04; numbers and pure decisions in {@link NooseRules}).
 * <ul>
 *   <li><b>Place</b> ({@link #place}, from {@code NooseItem.useOnBlock}): {@link NoosePlacement}.</li>
 *   <li><b>Throw</b> ({@link #toss}, from {@code NooseItem.use}): {@link NooseThrow}; a throw that hits the underside
 *       of a block hangs there like a placement, anything else drops it as an item.</li>
 *   <li><b>Catch</b>: an empty noose looks every tick for players in the column under it ({@link NooseRules#TRIGGER_DEPTH}
 *       deep, {@link NooseRules#TRIGGER_HALF_WIDTH} half-wide) whom the knot can see; the nearest one the gate lets
 *       through ({@link NooseTargeting#mayCatch}) is caught: a raised item is cleared (never released: a released Wathe
 *       knife would stab), and the victim rides the noose, which lifts it over {@link NooseRules#LIFT_TICKS}. Riding
 *       keeps it in the air on both sides, and {@code mixin/item/noose/PlayerEntityNooseDismountMixin} stops sneaking
 *       from getting it down. {@link NooseHold} plugs the ride into the Control Expert stun, so the victim cannot act;
 *       {@link #isHanged} mutes its voice and its tablet public chat.</li>
 *   <li><b>Strangle</b>: one strangle tick per server tick while no rescue runs. Every hurt is the noose's one attack
 *       ({@link #strike}, {@code Attacks.strike}, like the Rope's): {@code sparkdlc:strangled}, credited to the placer
 *       (null when offline), ignoring shields, so every shield steps aside unspent ("不破盾") while traits and
 *       immunities still answer. When the attack lands on the body-health pool ({@code Attacks.landsOnPool}), each
 *       second from 5 s on is one such hit of {@link NooseRules#HEALTH_DAMAGE_POINTS} on the unarmoured head, and a
 *       hit that leaves the pool lethal kills at once. At {@link NooseRules#STRANGLE_TICKS} the same attack, made
 *       outright (the kill in both modes, never a pool hit), is the death: the victim is let down where it was
 *       caught, a normal (non-forced) {@code killPlayer} runs, and the corpse Wathe leaves takes the victim's seat
 *       in the noose ({@link #hangCorpse}, owner 2026-12-05: the hanged stay hanging, visibly dead); a protected
 *       victim simply lives and the noose is gone.</li>
 *   <li><b>Rescue</b>: any free living participant (killers included) holding right-click on the victim (or on the
 *       knot) channels the rescue: one rescuer at a time, vanilla's repeated entity use every 4 ticks keeps it alive,
 *       {@link NooseRules#RESCUE_PRESS_TIMEOUT_TICKS} without a press, a rescuer out of reach or no longer free ends it
 *       and the strangle clock goes on. At {@link NooseRules#RESCUE_TICKS} the victim is let down alive and the noose
 *       is gone.</li>
 *   <li><b>Break</b> ({@link #breakNoose}): the Seeker break pipeline hands every accepted hit here before any Seeker
 *       logic. The victim is let down alive, the placer is told privately (never who broke it).</li>
 *   <li><b>Lifecycle</b>: a noose catches once. It is discarded by its self-check ({@link #passesSelfCheck}: round
 *       running, same match, placer online and alive), by a lost support block, by round end, reset, the death or
 *       departure of its victim or placer, and server stop. Every removal lets a victim down first
 *       ({@link #onRemoved}). A noose holding a corpse is spent: it no longer needs its placer (the placer's death or
 *       departure leaves it up), counts toward no cap, can be broken again, and goes when its support, the round, a
 *       break or the corpse itself goes (a body bag, a Vulture's meal); the corpse then falls from where it
 *       hangs.</li>
 * </ul>
 * Server thread only, except {@link #isHanged}, which voice chat reads from its own thread (hence the concurrent map).
 * 二阶堂希罗套绳的服务端权威逻辑（所有者规格 2026-12-04；数值与纯判定见 {@link NooseRules}）。放置：{@link NoosePlacement}。投掷：{@link NooseThrow}，撞到方块底面就像放置一样挂上，其他情况作为物品掉落。
 * 套住：空闲的套绳每刻在其下方的柱体内（深 {@link NooseRules#TRIGGER_DEPTH}，半宽 {@link NooseRules#TRIGGER_HALF_WIDTH}）寻找绳结看得见
 * 的玩家，套住其中通过门槛（{@link NooseTargeting#mayCatch}）的最近一人：清除（绝不释放：释放举起的 Wathe 小刀会刺出）其举起的物品，
 * 受害者骑乘在套绳上，并在 {@link NooseRules#LIFT_TICKS} 内被提起。骑乘使其在两端都悬在半空，
 * {@code mixin/item/noose/PlayerEntityNooseDismountMixin} 使潜行无法下来；{@link NooseHold} 把骑乘接入控场专家眩晕，受害者无法行动；
 * {@link #isHanged} 静音其语音与平板公共聊天。勒杀：没有解救进行时每个服务端刻推进一刻。每次伤害都是套绳唯一的攻击（{@link #strike}，{@code Attacks.strike}，与绳索相同）：
 * {@code sparkdlc:strangled}、记在放置者名下（离线则为 null）、无视护盾，因此所有护盾让开且不被消耗（「不破盾」），词条与免疫照常作答。
 * 攻击落在部位血量池上时（{@code Attacks.landsOnPool}），从 5 秒起每秒一次这样的受击，对不计护甲的头部造成
 * {@link NooseRules#HEALTH_DAMAGE_POINTS} 点伤害，让血量池致死的那一击立即击杀。到 {@link NooseRules#STRANGLE_TICKS} 时，同一攻击以
 * 直接击杀的方式（两种模式下都是击杀，从不是血量池受击）造成死亡：先把受害者放回被套住的位置，再发起普通（非强制）
 * {@code killPlayer}，Wathe 留下的尸体随即接替受害者挂在套绳上（{@link #hangCorpse}，所有者 2026-12-05：被吊死的人一直挂着，
 * 看得出已经死了）；受保护的受害者直接活下来，套绳消失。解救：任何可自由行动的存活参与者（包括杀手）对受害者
 * （或绳结）持续右键即可引导解救：同一时间只有一名解救者，原版每 4 刻重复的实体使用维持引导，{@link NooseRules#RESCUE_PRESS_TIMEOUT_TICKS}
 * 内没有按压、解救者离开距离或不再自由都会结束引导，勒杀计时随即继续；满 {@link NooseRules#RESCUE_TICKS} 时受害者被活着放下，套绳消失。
 * 破坏（{@link #breakNoose}）：搜寻者损坏管线在任何搜寻者逻辑之前把每次有效命中交到这里；受害者被活着放下，放置者收到私密提示（从不
 * 说出破坏者）。生命周期：套绳只触发一次；自检（{@link #passesSelfCheck}：对局进行中、同一对局、放置者在线且存活）失败、所挂方块消失、
 * 对局结束、重置、受害者或放置者死亡或离开、服务器停止时都会移除；每次移除都先放下受害者（{@link #onRemoved}）。吊着尸体的套绳已用尽：
 * 不再需要放置者（放置者死亡或离开时它仍挂着），不计入任何上限，可以再次被打坏；所挂方块、对局、一次破坏或尸体本身（裹尸袋、秃鹫进食）
 * 消失时它随之消失，尸体从挂着的地方掉下去。除语音线程读取的
 * {@link #isHanged}（因此使用并发映射）外，仅在服务端线程运行。
 */
public final class NooseService {
    static final String CAUGHT_KEY = "message.sparkdlc.noose.caught";
    static final String RESCUED_KEY = "message.sparkdlc.noose.rescued";
    static final String RESCUER_KEY = "message.sparkdlc.noose.rescuer";
    static final String FREED_KEY = "message.sparkdlc.noose.freed";
    static final String BROKEN_KEY = "message.sparkdlc.noose.broken";
    /**
     * Rescue presses decide before every default-phase entity-use listener, so a held item (a knife, a gun) is never
     * used on a hanged player and no other feature's right-click on players takes the press.
     * 解救按压先于所有默认阶段的实体使用监听器判定，因此对被吊者永远不会使用手持物品（小刀、枪），其他功能对玩家的右键也不会抢走这次按压。
     */
    public static final Identifier RESCUE_PHASE = SparkDLC.id("noose_rescue");

    private static final float CATCH_VOLUME = 0.9F;
    private static final float CATCH_PITCH = 0.8F;
    private static final float CHOKE_VOLUME = 1.0F;
    private static final float CHOKE_PITCH = 0.75F;
    private static final float BREAK_VOLUME = 0.9F;
    private static final float BREAK_PITCH = 1.0F;
    /**
     * How far from the knot's column the victim's fresh corpse is looked for: Wathe leaves it a block in front of the
     * victim. / 在距绳结所在柱多远的范围内寻找受害者的新尸体：Wathe 把它留在受害者前方一格处。
     */
    private static final double CORPSE_SEARCH_RADIUS = 2.5D;
    /**
     * Fixed-range copies of vanilla sounds (the Rope's choke precedent): sent only within
     * {@link NooseRules#SOUND_RANGE} blocks and faded out there. No new asset or registry entry.
     * 原版音效的固定距离副本（绳索窒息声先例）：只发送给 {@link NooseRules#SOUND_RANGE} 格内的玩家并在该距离衰减为零。不新增资源或注册项。
     */
    private static final RegistryEntry<SoundEvent> KNOT_SOUND = RegistryEntry.of(
            SoundEvent.of(SoundEvents.ENTITY_LEASH_KNOT_PLACE.getId(), NooseRules.SOUND_RANGE));
    private static final RegistryEntry<SoundEvent> CHOKE_SOUND = RegistryEntry.of(
            SoundEvent.of(SoundEvents.ENTITY_PLAYER_HURT_DROWN.getId(), NooseRules.SOUND_RANGE));
    private static final RegistryEntry<SoundEvent> BREAK_SOUND = RegistryEntry.of(
            SoundEvent.of(SoundEvents.ENTITY_LEASH_KNOT_BREAK.getId(), NooseRules.SOUND_RANGE));

    /**
     * Hanged player uuid -> the noose holding it. Read by voice chat from its own thread. / 被吊玩家 uuid -> 吊着它的套绳。
     * 语音聊天会从自己的线程读取。
     */
    private static final Map<UUID, NooseEntity> HANGED = new ConcurrentHashMap<>();

    private static boolean registered;

    private NooseService() {
    }

    /** Both sides: the rescue listener runs on clients too (see {@link #onUseEntity}). / 两端注册：解救监听器在客户端也运行。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        NooseReplay.register();
        UseEntityCallback.EVENT.addPhaseOrdering(RESCUE_PHASE, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(RESCUE_PHASE, NooseService::onUseEntity);
        KillPlayer.AFTER.register((victim, killer, reason) -> onDeath(victim));
        ServerDisconnectCleanup.register((player, server) -> onGone(player, server));
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                discardHolding(serverPlayer.getUuid());
                discardThrownBy(serverPlayer.getServer(), serverPlayer.getUuid());
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                discardAll(serverWorld.getServer());
                discardThrownBy(serverWorld.getServer(), null);
            }
            HANGED.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> HANGED.clear());
    }

    /**
     * Cross-feature seam (voice chat, tablet public chat): whether {@code player} hangs in a noose right now. Server
     * truth, safe from any thread.
     * 跨功能接缝（语音、平板公共聊天）：{@code player} 此刻是否被套绳吊着。服务端权威，任何线程均可安全读取。
     */
    public static boolean isHanged(@Nullable PlayerEntity player) {
        return player != null && HANGED.containsKey(player.getUuid());
    }

    /** Server entry of {@code NooseItem.useOnBlock}. / {@code NooseItem.useOnBlock} 的服务端入口。 */
    static ActionResult place(ServerPlayerEntity placer, ItemUsageContext context) {
        return NoosePlacement.place(placer, context);
    }

    /** Server entry of {@code NooseItem.use} (a throw). / {@code NooseItem.use}（投掷）的服务端入口。 */
    static TypedActionResult<ItemStack> toss(ServerPlayerEntity thrower, Hand hand) {
        return NooseThrow.toss(thrower, hand);
    }

    // ---- Entity hooks (called by NooseEntity) ----

    /**
     * Replaces the Seeker owner-of-record self-check: a running round with the match the noose was placed in, and a
     * placer who is online and alive in Wathe. Otherwise the base class discards the noose, which lets a victim down.
     * A noose holding a corpse asks only the round and the match: the dead stay hanging whatever becomes of the placer.
     * 替代搜寻者的记录拥有者自检：对局进行中且仍是放置时的对局，放置者在线且在 Wathe 中存活。否则基类会移除套绳，并放下受害者。
     * 吊着尸体的套绳只询问对局与对局 id：无论放置者之后怎样，死者都一直挂着。
     */
    public static boolean passesSelfCheck(ServerWorld world, NooseEntity noose) {
        UUID owner = noose.ownerUuid();
        if (owner == null || !GameWorldComponent.KEY.get(world).isRunning()) {
            return false;
        }
        String currentMatch = SeekerTargeting.currentMatchId(world);
        if (currentMatch == null || !currentMatch.equals(noose.matchId())) {
            return false;
        }
        if (noose.holdsCorpse()) {
            return true;
        }
        ServerPlayerEntity placer = world.getServer().getPlayerManager().getPlayer(owner);
        return placer != null && !placer.isDisconnected() && GameFunctions.isPlayerPlayingAndAlive(placer);
    }

    /** Every server tick of a live noose, after its self-check. / 存活套绳的每个服务端刻，在自检之后。 */
    public static void tick(ServerWorld world, NooseEntity noose) {
        if (noose.age % NooseRules.SUPPORT_CHECK_INTERVAL_TICKS == 0 && !hasSupport(world, noose)) {
            playBreak(world, noose);
            noose.discard();
            return;
        }
        if (!noose.isOccupied()) {
            tryCatch(world, noose);
            return;
        }
        // Spent: the corpse just hangs; once it is gone (bagged, eaten, carried off) so is the noose.
        // 已用尽：尸体只是挂着；尸体一旦消失（被装袋、被吃掉、被带走），套绳也随之消失。
        if (noose.holdsCorpse()) {
            return;
        }
        // A victim that left the ride (a teleport, a spectator switch, a feign) or the round ends the noose: it caught once.
        // 受害者已离开骑乘（传送、切换旁观、假死）或不再在局内时，套绳结束：它只触发一次。
        if (!(noose.victim() instanceof ServerPlayerEntity victim) || !stillHangs(victim)) {
            noose.discard();
            return;
        }
        victim.fallDistance = 0.0F;
        Rescue rescue = stepRescue(world, noose, victim);
        if (rescue != Rescue.NONE) {
            return;
        }
        int hangTicks = noose.hangTicks() + 1;
        noose.setHangTicks(hangTicks);
        if (NooseRules.chokeDue(hangTicks)) {
            world.playSound(null, victim.getX(), victim.getEyeY(), victim.getZ(), CHOKE_SOUND, SoundCategory.PLAYERS,
                    CHOKE_VOLUME, CHOKE_PITCH, world.getRandom().nextLong());
        }
        if (NooseRules.strangleComplete(hangTicks)) {
            strike(world, noose, victim, true);
            return;
        }
        // A head hit only where the attack lands on the pool: in classic mode only the death at 15 s hurts.
        // 只有攻击落在血量池上时才有头部受击：原模式下只有 15 秒时的死亡造成伤害。
        if (NooseRules.healthDamageDue(hangTicks)
                && Attacks.landsOnPool(victim, placer(world, noose), SparkDlcDeathReasons.STRANGLED)) {
            strike(world, noose, victim, false);
        }
    }

    /**
     * Every way a noose leaves the world (discard, break, kill, sweep): let the victim (or the corpse) down while the
     * noose is still alive, so vanilla puts it where {@link NooseEntity#updatePassengerForDismount} says (a corpse falls
     * from where it hangs). Idempotent.
     * 套绳离开世界的每种方式（移除、损坏、击杀、清扫）：在套绳仍存活时放下受害者（或尸体），使原版按
     * {@link NooseEntity#updatePassengerForDismount} 放置它（尸体从挂着的地方掉下去）。幂等。
     */
    public static void onRemoved(ServerWorld world, NooseEntity noose) {
        if (noose.victim() instanceof ServerPlayerEntity victim) {
            release(noose, victim);
        }
        PlayerBodyEntity corpse = noose.corpse();
        if (corpse != null) {
            corpse.stopRiding();
            corpse.setVelocity(Vec3d.ZERO);
            corpse.fallDistance = 0.0F;
        }
        HANGED.values().removeIf(holder -> holder == noose);
    }

    /**
     * The break sink: the Seeker pipeline ({@code SeekerDeviceService.breakDevice}) hands every accepted hit on a noose
     * here before any Seeker logic, so no Seeker mark, cooldown, tablet suspect or owner message ever happens. The
     * victim is let down alive; the placer learns privately that a noose broke, never who broke it. A noose holding a
     * corpse breaks too (owner 2026-12-05), and the corpse falls.
     * 损坏收口：搜寻者管线（{@code SeekerDeviceService.breakDevice}）在任何搜寻者逻辑之前把对套绳的每次有效命中交到这里，因此不会产生
     * 搜寻者标记、冷却、平板嫌疑人或拥有者消息。受害者被活着放下；放置者私下得知有一个套绳被破坏，但从不得知是谁。吊着尸体的套绳
     * 同样可被打坏（所有者 2026-12-05），尸体随之掉落。
     */
    public static void breakNoose(ServerWorld world, NooseEntity noose, SeekerBreakSource source,
                                  @Nullable ServerPlayerEntity breaker) {
        // A knot holding a living victim cannot be hit (NooseEntity.canHit); an ownerless blast that still reaches it
        // leaves it be. / 吊着活人的绳结不可被命中（NooseEntity.canHit）；仍波及到它的无主爆炸也不会打坏它。
        if (noose.isRemoved() || (noose.isOccupied() && !noose.holdsCorpse())) {
            return;
        }
        UUID owner = noose.ownerUuid();
        UUID freed = null;
        playBreak(world, noose);
        if (noose.victim() instanceof ServerPlayerEntity victim) {
            freed = victim.getUuid();
            release(noose, victim);
            victim.sendMessage(Text.translatable(FREED_KEY), true);
        }
        noose.discard();
        NooseReplay.recordBroken(world, owner, source.attributable() ? breaker : null, freed);
        ServerPlayerEntity placer = owner == null ? null : world.getServer().getPlayerManager().getPlayer(owner);
        if (placer != null) {
            placer.sendMessage(Text.translatable(BROKEN_KEY), false);
        }
    }

    // ---- Catch ----

    private static void tryCatch(ServerWorld world, NooseEntity noose) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        UUID owner = noose.ownerUuid();
        ServerPlayerEntity placer = owner == null ? null : world.getServer().getPlayerManager().getPlayer(owner);
        if (placer == null || !NooseTargeting.isActiveRound(game)) {
            return;
        }
        double top = noose.ropeTopY();
        double half = NooseRules.TRIGGER_HALF_WIDTH;
        Box column = new Box(noose.getX() - half, top - NooseRules.TRIGGER_DEPTH, noose.getZ() - half,
                noose.getX() + half, top, noose.getZ() + half);
        ServerPlayerEntity picked = null;
        double best = Double.POSITIVE_INFINITY;
        for (ServerPlayerEntity candidate : world.getPlayers()) {
            if (!candidate.getBoundingBox().intersects(column)) {
                continue;
            }
            double dx = candidate.getX() - noose.getX();
            double dz = candidate.getZ() - noose.getZ();
            double distance = dx * dx + dz * dz;
            if (distance < best && NooseTargeting.mayCatch(placer, candidate, game)
                    && NooseTargeting.knotSees(noose, candidate)) {
                picked = candidate;
                best = distance;
            }
        }
        if (picked != null) {
            hang(world, noose, picked);
        }
    }

    private static void hang(ServerWorld world, NooseEntity noose, ServerPlayerEntity victim) {
        // Clear, never release: releasing a raised Wathe knife would stab. / 只清除、绝不释放：释放举起的 Wathe 小刀会触发刺击。
        victim.clearActiveItem();
        // Set before the ride starts: the player's startRiding places the passenger at once. / 在开始骑乘前设置：玩家的
        // startRiding 会立即摆放乘客位置。
        noose.startHang(victim.getY());
        noose.clearRescue();
        if (!victim.startRiding(noose, true)) {
            noose.discard();
            return;
        }
        HANGED.put(victim.getUuid(), noose);
        victim.setVelocity(Vec3d.ZERO);
        victim.velocityModified = true;
        victim.fallDistance = 0.0F;
        world.playSound(null, noose.getX(), noose.getY(), noose.getZ(), KNOT_SOUND, SoundCategory.PLAYERS,
                CATCH_VOLUME, CATCH_PITCH, world.getRandom().nextLong());
        world.playSound(null, victim.getX(), victim.getEyeY(), victim.getZ(), CHOKE_SOUND, SoundCategory.PLAYERS,
                CHOKE_VOLUME, CHOKE_PITCH, world.getRandom().nextLong());
        NooseReplay.recordCaught(world, victim, noose.ownerUuid());
        victim.sendMessage(Text.translatable(CAUGHT_KEY), true);
    }

    private static boolean stillHangs(ServerPlayerEntity victim) {
        return !victim.isRemoved() && !victim.isDisconnected() && !victim.isSpectator()
                && GameFunctions.isPlayerPlayingAndAlive(victim);
    }

    /** The placer while online, else null. / 在线时的放置者，否则为 null。 */
    @Nullable
    private static ServerPlayerEntity placer(ServerWorld world, NooseEntity noose) {
        UUID owner = noose.ownerUuid();
        return owner == null ? null : world.getServer().getPlayerManager().getPlayer(owner);
    }

    /**
     * The noose's one attack ({@code Attacks.strike}, the Rope's shape): the placer (null when offline) strangles
     * {@code victim} for {@code sparkdlc:strangled} from the knot, ignoring shields ("不破盾": every shield steps aside
     * unspent, immunities still answer). {@code death} is the 15 s death, made outright: the kill in both damage modes,
     * never a pool hit. Otherwise it is one pool hit of {@link NooseRules#HEALTH_DAMAGE_POINTS} on the unarmoured head,
     * the vanilla hurt shown only when it lands, and the kill runs only when it leaves the pool lethal. Whenever the kill
     * runs, the victim is let down first; a death leaves its corpse hanging in the noose ({@link #hangCorpse}), anything
     * else (a protection, no corpse) ends the noose.
     * 套绳唯一的攻击（{@code Attacks.strike}，与绳索同一形态）：放置者（离线则为 null）从绳结处以 {@code sparkdlc:strangled} 勒杀
     * {@code victim}，无视护盾（「不破盾」：所有护盾让开且不被消耗，免疫照常作答）。{@code death} 即 15 秒时的死亡，以直接击杀的方式
     * 发起：两种伤害模式下都是击杀，从不是血量池受击。否则它是一次血量池受击，对不计护甲的头部造成
     * {@link NooseRules#HEALTH_DAMAGE_POINTS} 点伤害，只有落下时才表现原版受击，且只有让血量池致死时才执行击杀。只要执行击杀，都先放下
     * 受害者；受害者死亡时其尸体挂在套绳上（{@link #hangCorpse}），其他情况（某项保护、没有尸体）套绳同样结束。
     */
    private static void strike(ServerWorld world, NooseEntity noose, ServerPlayerEntity victim, boolean death) {
        ServerPlayerEntity placer = placer(world, noose);
        DamageSource source = placer != null ? world.getDamageSources().playerAttack(placer)
                : world.getDamageSources().generic();
        // The death declares the same head hit (every hit lands something); being outright, it never lands on the pool.
        // 死亡同样声明这次头部受击（每次受击都要落下些什么）；它是直接击杀，从不落在血量池上。
        BodyHit hit = BodyHit.of(victim, source, placer, SparkDlcDeathReasons.STRANGLED)
                .unarmored(EnumSet.of(BodyPart.HEAD), NooseRules.HEALTH_DAMAGE_POINTS)
                .ignoringShields()
                .from(noose.getPos())
                .outright(death)
                // The choke heard every second stands in for vanilla's hurt sound. / 每秒的窒息声代替原版的受击音。
                .withoutHurtShown()
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                .build();
        AttackOutcome outcome = Attacks.strike(hit, () -> {
            // Let down first: the kill and everything it triggers (a corpse, a feign, a revive) must see a free player
            // standing where it was caught. / 先放下：击杀及其触发的一切（尸体、假死、复活）看到的必须是站在被套住位置的自由玩家。
            release(noose, victim);
            // Normal, non-forced kill (the Rope's): BEFORE listeners, traits and role immunities all run.
            // 普通的非强制击杀（与绳索相同）：BEFORE 监听、词条与职业免疫全部照常执行。
            GameFunctions.killPlayer(victim, true, placer, SparkDlcDeathReasons.STRANGLED);
            if (!hangCorpse(world, noose, victim) && !noose.isRemoved()) {
                noose.discard();
            }
        });
        if (death && !outcome.killRan() && !noose.isRemoved()) {
            // The 15 s are up whatever answered: the noose caught once. / 无论谁作答，15 秒已到：套绳只触发一次。
            noose.discard();
        }
    }

    /**
     * The hanged stay hanging (owner 2026-12-05): after the noose's own kill, the corpse Wathe just left for
     * {@code victim} ({@code GameFunctions.killPlayer} spawns it about a block in front of where the victim stood) takes
     * the victim's seat, at the same height under the knot, and rides the noose from then on; vanilla syncs the ride and
     * the client draws it hanging limp ({@code NooseHangedBodyPoseMixin}). Nothing about the kill or the corpse itself
     * changes, so every body feature (the Coroner, a body bag, the Vulture, Koko, the Medium...) finds it as usual. False,
     * and the caller ends the noose, when the victim is not dead in Wathe (a protection, a feign, a held kill replayed
     * later), the noose is already gone or no fresh corpse of the victim lies near it.
     * 被吊死的人一直挂着（所有者 2026-12-05）：套绳自己的击杀之后，Wathe 刚为 {@code victim} 留下的尸体（{@code GameFunctions.killPlayer}
     * 把它生成在受害者站立处前方约一格）接替受害者的位置，在绳结下方同样的高度，从此骑乘在套绳上；原版同步这一骑乘关系，客户端把它画成
     * 软垂的吊挂姿势（{@code NooseHangedBodyPoseMixin}）。击杀与尸体本身没有任何改变，因此所有与尸体有关的功能（验尸官、裹尸袋、秃鹫、
     * Koko、灵媒……）照常找到它。受害者在 Wathe 中并未死亡（某项保护、假死、之后重放的被扣下的击杀）、套绳已经消失或附近没有该受害者的
     * 新尸体时返回 false，由调用方结束套绳。
     */
    private static boolean hangCorpse(ServerWorld world, NooseEntity noose, ServerPlayerEntity victim) {
        if (noose.isRemoved() || noose.hasPassengers()
                || !GameWorldComponent.KEY.get(world).isPlayerDead(victim.getUuid())) {
            return false;
        }
        PlayerBodyEntity corpse = freshCorpse(world, noose, victim.getUuid());
        if (corpse == null) {
            return false;
        }
        noose.clearRescue();
        // Moved first, so its first riding tick is no walk the body's yaw would follow. / 先移过去，使它骑乘的第一刻不像一次
        // 行走而让身体朝向跟着转。
        corpse.refreshPositionAndAngles(noose.getX(), noose.victimFeetY(1.0F), noose.getZ(), corpse.getYaw(),
                corpse.getPitch());
        if (!corpse.startRiding(noose, true)) {
            return false;
        }
        corpse.setVelocity(Vec3d.ZERO);
        corpse.fallDistance = 0.0F;
        return true;
    }

    /**
     * The youngest free corpse of {@code dead} near the knot's column: the one the kill just spawned.
     * 绳结所在柱附近 {@code dead} 最新的、未被占用的尸体：即这次击杀刚生成的那一具。
     */
    @Nullable
    private static PlayerBodyEntity freshCorpse(ServerWorld world, NooseEntity noose, UUID dead) {
        double reach = CORPSE_SEARCH_RADIUS;
        Box around = new Box(noose.getX() - reach, noose.liftFromY() - reach, noose.getZ() - reach,
                noose.getX() + reach, noose.ropeTopY(), noose.getZ() + reach);
        PlayerBodyEntity youngest = null;
        for (PlayerBodyEntity body : world.getEntitiesByClass(PlayerBodyEntity.class, around,
                body -> !body.isRemoved() && !body.hasVehicle() && dead.equals(body.getPlayerUuid()))) {
            if (youngest == null || body.age < youngest.age) {
                youngest = body;
            }
        }
        return youngest;
    }

    // ---- Rescue ----

    private enum Rescue {
        NONE,
        RUNNING,
        COMPLETED
    }

    /**
     * Fabric entity use, both sides. A target that hangs in a noose (or the occupied knot itself) answers SUCCESS to
     * every living non-spectator but the victim, on the client too: a client PASS would let vanilla go on to use the
     * held item (Hunter trap dismantle precedent). Only the server counts the press. The dead and spectators get PASS.
     * Fabric 实体使用，两端运行。目标被套绳吊着（或目标就是已占用的绳结）时，对除受害者以外的所有存活非旁观者返回 SUCCESS，客户端也一样：
     * 客户端返回 PASS 会让原版继续使用手持物品（猎人陷阱拆除先例）。只有服务端计入按压。死者与旁观者得到 PASS。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        NooseEntity noose = entity instanceof NooseEntity knot ? knot
                : entity.getVehicle() instanceof NooseEntity knot ? knot : null;
        if (noose == null || !noose.isOccupied()) {
            return ActionResult.PASS;
        }
        PlayerEntity victim = noose.victim();
        if (victim == null || victim == player || player.isSpectator()
                || GameWorldComponent.KEY.get(world).isPlayerDead(player.getUuid())) {
            return ActionResult.PASS;
        }
        if (!world.isClient() && player instanceof ServerPlayerEntity rescuer && world instanceof ServerWorld serverWorld) {
            press(serverWorld, noose, victim, rescuer);
        }
        return ActionResult.SUCCESS;
    }

    /**
     * One accepted press: starts the channel, or continues it when the same rescuer presses again before the timeout;
     * another player's presses are ignored while the channel lives. Each press floors the rescuer's carried items for
     * as long as the channel could still go on (Hunter dismantle precedent, through the forced-cooldown contract).
     * 一次有效按压：开始引导；同一解救者在超时前再次按压则延续引导；引导存续期间忽略其他玩家的按压。每次按压把解救者携带的物品冷却
     * 抬到至少引导仍可继续的时长（猎人拆除先例，经强制冷却契约）。
     */
    private static void press(ServerWorld world, NooseEntity noose, PlayerEntity victim, ServerPlayerEntity rescuer) {
        if (noose.isRemoved() || !NooseTargeting.mayRescue(rescuer, victim)) {
            return;
        }
        long now = world.getTime();
        int current = noose.rescuerId();
        boolean alive = current >= 0 && !NooseRules.rescueTimedOut(now, noose.lastRescuePress());
        if (alive && current != rescuer.getId()) {
            return;
        }
        noose.setRescue(rescuer.getId(), alive ? noose.rescueTicks() : 0, now);
        ForcedCooldowns.raiseAll(rescuer, CooldownKind.ITEM, NooseRules.RESCUE_HELD_ITEM_COOLDOWN_TICKS);
    }

    private static Rescue stepRescue(ServerWorld world, NooseEntity noose, ServerPlayerEntity victim) {
        int rescuerId = noose.rescuerId();
        if (rescuerId < 0) {
            return Rescue.NONE;
        }
        if (!(world.getEntityById(rescuerId) instanceof ServerPlayerEntity rescuer)
                || NooseRules.rescueTimedOut(world.getTime(), noose.lastRescuePress())
                || !NooseTargeting.mayRescue(rescuer, victim)) {
            noose.clearRescue();
            return Rescue.NONE;
        }
        int ticks = noose.rescueTicks() + 1;
        noose.setRescue(rescuerId, ticks, noose.lastRescuePress());
        if (!NooseRules.rescueComplete(ticks)) {
            return Rescue.RUNNING;
        }
        playBreak(world, noose);
        release(noose, victim);
        noose.discard();
        NooseReplay.recordRescued(world, victim.getUuid(), rescuer);
        victim.sendMessage(Text.translatable(RESCUED_KEY), true);
        rescuer.sendMessage(Text.translatable(RESCUER_KEY), true);
        return Rescue.COMPLETED;
    }

    // ---- Release and lifecycle ----

    /**
     * Lets the victim down while the noose is alive (vanilla then places it at the catch height under the knot) and
     * forgets the hold; no fall damage, no momentum. Idempotent.
     * 在套绳仍存活时放下受害者（原版随即把它放在绳结下方被套住时的高度）并遗忘定身；无摔落伤害、无惯性。幂等。
     */
    private static void release(NooseEntity noose, ServerPlayerEntity victim) {
        HANGED.remove(victim.getUuid(), noose);
        if (victim.getVehicle() == noose) {
            victim.stopRiding();
        }
        victim.fallDistance = 0.0F;
        victim.setVelocity(Vec3d.ZERO);
        victim.velocityModified = true;
    }

    // A real death of a hanged victim lets its noose go; a placer's real death takes its nooses down at once (the
    // self-check would on the next tick). / 被吊者真正死亡时其套绳随之结束；放置者真正死亡时立即撤下其套绳（自检本会在下一刻处理）。
    private static void onDeath(ServerPlayerEntity dead) {
        discardHolding(dead.getUuid());
        if (!GameFunctions.isPlayerPlayingAndAlive(dead)) {
            discardOwnedBy(dead.getServer(), dead.getUuid());
        }
    }

    // Runs before Wathe's ESCAPED kill and before vanilla removes the player (and its mount). / 先于 Wathe 的 ESCAPED 击杀，
    // 也先于原版移除玩家（及其坐骑）。
    private static void onGone(ServerPlayerEntity player, MinecraftServer server) {
        discardHolding(player.getUuid());
        discardOwnedBy(server, player.getUuid());
    }

    private static void discardHolding(UUID victim) {
        NooseEntity noose = HANGED.remove(victim);
        if (noose != null && !noose.isRemoved()) {
            noose.discard();
        }
    }

    // A noose holding a corpse stays: the dead hang on whatever becomes of the placer. / 吊着尸体的套绳保留：无论放置者
    // 怎样，死者都一直挂着。
    private static void discardOwnedBy(@Nullable MinecraftServer server, UUID owner) {
        if (server == null) {
            return;
        }
        for (ServerWorld world : server.getWorlds()) {
            List<? extends NooseEntity> nooses = world.getEntitiesByType(TypeFilter.instanceOf(NooseEntity.class),
                    noose -> !noose.isRemoved() && noose.isOwnedBy(owner) && !noose.holdsCorpse());
            for (NooseEntity noose : nooses) {
                noose.discard();
            }
        }
    }

    private static void discardAll(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerWorld world : server.getWorlds()) {
            for (NooseEntity noose : world.getEntitiesByType(TypeFilter.instanceOf(NooseEntity.class),
                    noose -> !noose.isRemoved())) {
                noose.discard();
            }
        }
    }

    /**
     * Discards in-flight throws without a drop: those of {@code thrower}, or every one when it is null. A throw belongs
     * to the round it left the hand in, so a reset or the round's finish takes it out of the air.
     * 移除飞行中的投掷套绳且不掉落：{@code thrower} 的，或在其为 null 时全部移除。投掷属于出手时的对局，因此重置或对局结束会把它从空中
     * 撤走。
     */
    private static void discardThrownBy(@Nullable MinecraftServer server, @Nullable UUID thrower) {
        if (server == null) {
            return;
        }
        for (ServerWorld world : server.getWorlds()) {
            for (NooseProjectileEntity projectile : world.getEntitiesByType(
                    TypeFilter.instanceOf(NooseProjectileEntity.class),
                    projectile -> !projectile.isRemoved() && (thrower == null || projectile.isThrownBy(thrower)))) {
                projectile.discard();
            }
        }
    }

    // The block the noose hangs from must still hold it, by the rule it was hung by. / 套绳所挂方块必须仍能按挂上时的规则挂住它。
    private static boolean hasSupport(ServerWorld world, NooseEntity noose) {
        return NoosePlacement.holdsNoose(world, noose.supportPos(), noose.knotTop());
    }

    private static void playBreak(ServerWorld world, NooseEntity noose) {
        world.playSound(null, noose.getX(), noose.getY(), noose.getZ(), BREAK_SOUND, SoundCategory.PLAYERS,
                BREAK_VOLUME, BREAK_PITCH, world.getRandom().nextLong());
    }
}
