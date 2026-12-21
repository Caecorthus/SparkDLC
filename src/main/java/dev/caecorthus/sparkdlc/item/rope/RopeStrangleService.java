package dev.caecorthus.sparkdlc.item.rope;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.ShouldPiercePsychoArmour;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative Rope strangle (owner spec 2026-11-11; numbers and pure decisions in {@link RopeRules}).
 * <ul>
 *   <li><b>Start</b> ({@link #tryStart}, from {@code RopeItem.use}): the user gate, the Taser-style aimed target, the
 *       back check and the traits' melee seams. A refusal costs nothing (private action-bar line, no cooldown).</li>
 *   <li><b>Hold</b>: both players are held for {@link RopeRules#CHANNEL_TICKS}. {@link RopeStrangleHold} plugs the
 *       session table into {@code ControlExpertStun.isStunned}, so every stun guard, payload deny-list and the client
 *       key lock apply to both; the owner-synced {@link RopeHoldComponent} drives the client. Each player is snapped to
 *       an anchor at the start and pulled back when drifting (the rotation sent is the player's own, so cameras stay
 *       free). The victim is returned to its anchor however far it got, so its own movement never frees it.</li>
 *   <li><b>Hits</b>: at ticks 20, 40 and 60 the victim shows one vanilla hurt (the vanilla hurt packet with an
 *       attacker-less source) and a short choke is heard within {@link RopeRules#CHOKE_SOUND_RANGE} blocks. The server
 *       damage pipeline is deliberately not entered: {@code damage()} would end a NoellesRoles spirit projection, wake
 *       and move a sleeper, be swallowed by invulnerable states and leave real invulnerability frames.</li>
 *   <li><b>Kill</b>: at tick 60 a normal (non-forced) {@code killPlayer} with {@code sparkdlc:strangled}, made as the
 *       rope's one attack ({@link #strike}, {@code Attacks.strike}), which ignores shields: shields step aside
 *       without being spent ({@link RopeShieldPolicy}, "不破盾", one encoding in both modes), traits and role immunities
 *       still apply. The rope is consumed only when the kill succeeded ({@link RopeRules#outcome}); otherwise it is kept
 *       and cools down.</li>
 *   <li><b>Interrupt</b> ({@link RopeRules.Interrupt}): an attack on the user by another player that no earlier
 *       immunity voided ({@link #answer}, a protection that never voids; its classic hook is
 *       {@code mixin/item/rope/GameFunctionsRopeStrangleInterruptMixin}; also when a shield then blocks it), any control over
 *       the user, a push or teleport of the user off the anchor, the two coming apart
 *       ({@link RopeRules#pairSeparated}: a fall, a moving seat), the rope leaving the user's hands, either player
 *       dying or leaving, or {@link #interruptUser} (a Fire Poker push calls it: the per-tick pull-back would
 *       otherwise swallow the push). The victim is released unharmed, the rope is kept and cools down for
 *       {@link RopeRules#INTERRUPT_COOLDOWN_TICKS}.</li>
 *   <li><b>Lifecycle</b>: sessions live in memory only and always release (death, disconnect, player reset, round
 *       end, server stop). Every rope a player carries is deleted when that player dies (Ninja item precedent).</li>
 *   <li><b>Body-health pool</b> (the rope's attack lands on the pool, {@code Attacks.landsOnPool}; owner 2026-11-30):
 *       each of the three hits is the rope's attack itself ({@link #strike}), {@link RopeRules#CHOKE_HEAD_DAMAGE} on the
 *       head with no armour, past every shield without spending it ({@link #choke}); the kill above runs at the hit
 *       that leaves the pool lethal (the third on a whole head, earlier on a hurt one), and a last hit that leaves the
 *       victim alive ends the strangle like a protected victim. The damage of the chokes stays when the strangle is
 *       interrupted, so that victim is released hurt, not unharmed.</li>
 * </ul>
 * Server thread only, except the two session lookups behind {@link #isStrangling} / {@link RopeStrangleHold}, which
 * payload guards may read from a network thread (hence the concurrent maps).
 * 服务端权威的绳索勒杀（所有者规格 2026-11-11；数值与纯判定见 {@link RopeRules}）。开始：使用者门槛、电击枪式的瞄准目标、背后判定与
 * 词条的近战接缝；被拒绝没有任何代价（仅私有提示，无冷却）。定身：双方被定身 {@link RopeRules#CHANNEL_TICKS}；
 * {@link RopeStrangleHold} 把会话表接入 {@code ControlExpertStun.isStunned}，因此所有眩晕拦截、数据包拦截名单与客户端按键锁都对双方
 * 生效，仅同步给本人的 {@link RopeHoldComponent} 驱动客户端；开始时把双方对齐到锚点，漂移时拉回（发送的朝向就是玩家自己的朝向，视角
 * 自由）；目标无论偏离多远都会被送回锚点，因此它自身的移动永远无法脱身。受击：
 * 第 20、40、60 刻目标各显示一次原版受击（无攻击者来源的原版受击数据包），{@link RopeRules#CHOKE_SOUND_RANGE} 格内可听到短促的窒息声；
 * 有意不进入服务端伤害流程：{@code damage()} 会终止 NoellesRoles 的灵魂出窍、唤醒并移动睡眠者、被无敌状态吞掉，并留下真实的无敌帧。
 * 击杀：第 60 刻以 {@code sparkdlc:strangled} 发起普通（非强制）{@code killPlayer}，作为绳索唯一的攻击（{@link #strike}，
 * {@code Attacks.strike}），它无视护盾：护盾让开且不被消耗（{@link RopeShieldPolicy}，「不破盾」，两种模式同一种写法），
 * 词条与职业免疫照常生效；只有击杀成功才消耗绳索（{@link RopeRules#outcome}），否则保留并进入冷却。打断
 * （{@link RopeRules.Interrupt}）：他人对使用者、未被更早的免疫判为无效的攻击（{@link #answer}，从不判无效的保护；其原模式钩子是
 * {@code mixin/item/rope/GameFunctionsRopeStrangleInterruptMixin}；随后被护盾挡下时同样触发）、使用者受到任何控制、使用者被推离或传送离开锚点、双方分开（{@link RopeRules#pairSeparated}：坠落、移动的座位）、绳索
 * 离手、任一方死亡或离开，或调用 {@link #interruptUser}（火钳的推搡会调用它：否则每刻的拉回会把推搡吞掉）；目标毫发无伤地被放开，
 * 绳索保留并冷却 {@link RopeRules#INTERRUPT_COOLDOWN_TICKS}。生命周期：会话只存在于内存且必定释放（死亡、断线、玩家重置、
 * 回合结束、服务器停止）；玩家死亡时其携带的所有绳索都会被删除（忍者道具先例）。部位血量池（绳索的攻击落在血量池上，
 * {@code Attacks.landsOnPool}；所有者 2026-11-30）：三次受击都是绳索的攻击本身（{@link #strike}），头部受到
 * {@link RopeRules#CHOKE_HEAD_DAMAGE}，不经护甲、越过所有护盾且不消耗它们（{@link #choke}）；上述击杀在让血量池致死的那次受击时
 * 执行（完好的头部是第三次，受伤的头部更早），最后一次受击后目标仍活着时勒杀像目标受保护时一样结束。勒杀被打断时勒颈造成的伤害
 * 保留，因此该目标被放开时是受了伤的，而不是毫发无伤。除 {@link #isStrangling} / {@link RopeStrangleHold} 背后的
 * 两个会话查询可能被数据包拦截从网络线程读取（因此使用并发映射）外，仅在服务端线程运行。
 */
public final class RopeStrangleService {
    /**
     * The strangle interrupt as a protection (an immunity that never voids). Not saved, not on the wire.
     * 勒杀打断作为一项保护（从不判无效的免疫）。不保存，也不上线路。
     */
    public static final Identifier INTERRUPT_PROTECTION = SparkDLC.id("rope_strangle_interrupt");

    static final String BLOCKED_KEY = "message.sparkdlc.rope.blocked";
    static final String NO_TARGET_KEY = "message.sparkdlc.rope.no_target";
    static final String NOT_BEHIND_KEY = "message.sparkdlc.rope.not_behind";
    static final String STRANGLING_KEY = "message.sparkdlc.rope.strangling";
    static final String STRANGLED_KEY = "message.sparkdlc.rope.strangled";
    static final String INTERRUPTED_KEY = "message.sparkdlc.rope.interrupted";
    static final String RELEASED_KEY = "message.sparkdlc.rope.released";
    static final String PROTECTED_KEY = "message.sparkdlc.rope.protected";

    private static final float START_VOLUME = 0.8F;
    private static final float START_PITCH = 0.7F;
    private static final float CHOKE_VOLUME = 1.0F;
    private static final float CHOKE_PITCH = 0.75F;
    /**
     * Fixed-range copies of two vanilla sounds: the server only sends them within
     * {@link RopeRules#CHOKE_SOUND_RANGE} blocks and the client fades them out at that distance. No new asset or
     * registry entry. / 两个原版音效的固定距离副本：服务端只发送给 {@link RopeRules#CHOKE_SOUND_RANGE} 格内的玩家，客户端也在该距离
     * 衰减为零。不新增资源或注册项。
     */
    private static final RegistryEntry<SoundEvent> START_SOUND = RegistryEntry.of(
            SoundEvent.of(SoundEvents.ENTITY_LEASH_KNOT_PLACE.getId(), RopeRules.CHOKE_SOUND_RANGE));
    private static final RegistryEntry<SoundEvent> CHOKE_SOUND = RegistryEntry.of(
            SoundEvent.of(SoundEvents.ENTITY_PLAYER_HURT_DROWN.getId(), RopeRules.CHOKE_SOUND_RANGE));

    /** Strangler uuid -> session and strangled uuid -> the same session. / 勒杀者 uuid -> 会话；被勒者 uuid -> 同一会话。 */
    private static final Map<UUID, Session> BY_USER = new ConcurrentHashMap<>();
    private static final Map<UUID, Session> BY_VICTIM = new ConcurrentHashMap<>();
    /**
     * Players who already grabbed somebody this round, so only their first grab takes the longer cooldown. Forgotten
     * on {@link ResetPlayer} and at the round's end.
     * 本局已经成功抓取过的玩家，只有第一次抓取使用更长的冷却。在 {@link ResetPlayer} 与对局结束时清除。
     */
    private static final Set<UUID> HAS_GRABBED = ConcurrentHashMap.newKeySet();

    private static boolean registered;

    private RopeStrangleService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Shield pass, psycho armour: Wathe's own event (Savior precedent), answered from the attack running on the
        // victim (its ignoresShields, the rope's "不破盾"). The Specter's Otherworld shield, the Two-Faced curtain and the
        // Bell Ringer's layer sit behind the same answer, so they step aside too; none spends a layer.
        // 穿盾之疯魔护甲：使用 Wathe 自带事件（救世主先例），按受害者身上正在进行的攻击作答（其 ignoresShields，即绳索的
        // 「不破盾」）。幽魂里世界护盾、双面怜人谢幕护盾与敲钟人的护盾层依赖同一答案，因此同样让开；都不消耗层数。
        ShouldPiercePsychoArmour.EVENT.register((victim, reason) -> RopeShieldPolicy.attackPassesShields(victim));
        // The strangle start is a recordItemUse; Wathe shows it only through a formatter registered for the rope id.
        // 开始勒杀记为 recordItemUse；Wathe 只有在为绳索 id 注册了格式化器时才会显示它。
        RopeReplayFormatter.register();
        ServerTickEvents.END_SERVER_TICK.register(RopeStrangleService::tick);
        KillPlayer.AFTER.register((victim, killer, reason) -> onDeath(victim));
        ServerDisconnectCleanup.register((player, server) -> onGone(player));
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                releaseSilently(serverPlayer);
            }
            HAS_GRABBED.remove(player.getUuid());
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            HAS_GRABBED.clear();
            if (world instanceof ServerWorld serverWorld) {
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    releaseSilently(player);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            BY_USER.clear();
            BY_VICTIM.clear();
            HAS_GRABBED.clear();
        });
    }

    /**
     * Cross-feature seam (stable signature): aborts the strangle {@code user} is performing, exactly like an attack on
     * the user would. Returns whether one was running. 死亡回归 calls this when Hiro returns to her record point, the
     * Fire Poker when its push lands on a strangler.
     * 跨功能接缝（签名稳定）：中止 {@code user} 正在进行的勒杀，效果等同于使用者受到攻击；返回是否确有勒杀在进行。
     * 希罗触发死亡回归、传送回记录点时调用；火钳的推搡命中勒杀者时也会调用。
     */
    public static boolean interruptUser(ServerPlayerEntity user) {
        Session session = user == null ? null : BY_USER.get(user.getUuid());
        if (session == null) {
            return false;
        }
        end(user.getServer(), session, RopeRules.Interrupt.USER_ATTACKED);
        return true;
    }

    /**
     * Whether {@code player} is the one strangling right now. Both sides; a client only knows its own player.
     * {@code player} 此刻是否正在勒杀他人。两端可用；客户端只知道本地玩家自己的状态。
     */
    public static boolean isStrangling(PlayerEntity player) {
        return RopeStrangleHold.side(player) == RopeHoldComponent.Side.STRANGLER;
    }

    /** Server truth for {@link RopeStrangleHold}. / {@link RopeStrangleHold} 的服务端权威读取。 */
    static RopeHoldComponent.Side serverSide(PlayerEntity player) {
        UUID id = player.getUuid();
        if (BY_USER.containsKey(id)) {
            return RopeHoldComponent.Side.STRANGLER;
        }
        return BY_VICTIM.containsKey(id) ? RopeHoldComponent.Side.STRANGLED : RopeHoldComponent.Side.NONE;
    }

    /**
     * Server entry of {@code RopeItem.use}. Returns whether a strangle started; every refusal leaves the rope, the
     * cooldown and both players untouched.
     * {@code RopeItem.use} 的服务端入口。返回是否开始了勒杀；任何拒绝都不改动绳索、冷却与双方玩家。
     */
    static boolean tryStart(ServerPlayerEntity user, Hand hand) {
        ItemStack rope = user.getStackInHand(hand);
        // The traits' new-action gate (Last Escape, a Close Quarters lock on this item): silent, like every weapon.
        // 词条的新动作门槛（脱险、近身格挡对该物品的锁定）：与其他武器一样静默拒绝。
        if (!rope.isOf(SparkDlcItems.rope()) || SparkTraitsApi.blocksWeaponAction(user, rope)) {
            return false;
        }
        boolean mayAct = RopeTargeting.mayAct(user);
        ServerPlayerEntity victim = mayAct ? RopeTargeting.findTarget(user) : null;
        RopeRules.Refusal refusal = RopeRules.refusal(mayAct, victim != null,
                victim != null && RopeTargeting.isBehind(user, victim));
        if (refusal != RopeRules.Refusal.NONE) {
            user.sendMessage(Text.translatable(switch (refusal) {
                case USER_BLOCKED -> BLOCKED_KEY;
                case NOT_BEHIND -> NOT_BEHIND_KEY;
                default -> NO_TARGET_KEY;
            }), true);
            return false;
        }
        // Trait protection, not a shield: a Close Quarters parry stops the grab and applies its own counter.
        // 词条保护而非护盾：近身格挡会挡下这次出手并施加自己的反制。
        if (SparkTraitsApi.shouldCancelMeleeAttack(user, victim, rope)) {
            return false;
        }
        start(user, victim);
        // First grab of the round takes the longer cooldown, every later one the shorter. Set at the start: a kill
        // consumes this rope, so the cooldown is what the next rope the user carries or buys inherits; an interrupt or a
        // protected victim later overwrites it with the shorter INTERRUPT_COOLDOWN_TICKS (PR #8, by design).
        // 本局第一次抓取使用更长的冷却，之后每次较短。在开始时设置：击杀会消耗这根绳索，所以这份冷却由使用者身上或之后买到的下一根绳索
        // 继承；被打断或目标存活时会被更短的 INTERRUPT_COOLDOWN_TICKS 覆盖（PR #8 的设计）。
        boolean firstGrab = HAS_GRABBED.add(user.getUuid());
        user.getItemCooldownManager().set(SparkDlcItems.rope(),
                firstGrab ? RopeRules.INITIAL_COOLDOWN_TICKS : RopeRules.USE_COOLDOWN_TICKS);
        return true;
    }

    private static void start(ServerPlayerEntity user, ServerPlayerEntity victim) {
        ServerWorld world = user.getServerWorld();
        Session session = new Session(user.getUuid(), victim.getUuid(), world, user.getServer().getTicks(),
                new Anchor(user, true), new Anchor(victim, false));
        BY_USER.put(session.user, session);
        BY_VICTIM.put(session.victim, session);
        hold(user, RopeHoldComponent.Side.STRANGLER);
        hold(victim, RopeHoldComponent.Side.STRANGLED);
        GameRecordManager.recordItemUse(user, RopeRules.ITEM_ID, victim, null);
        world.playSound(null, victim.getX(), victim.getEyeY(), victim.getZ(), START_SOUND, SoundCategory.PLAYERS,
                START_VOLUME, START_PITCH, world.getRandom().nextLong());
        sendProgress(user, victim, 0);
    }

    private static void hold(ServerPlayerEntity player, RopeHoldComponent.Side side) {
        // Clear, never release: releasing a raised Wathe knife would stab. / 只清除、绝不释放：释放举起的 Wathe 小刀会触发刺击。
        player.clearActiveItem();
        // The lock is synced before the snap, so the client is already locked when it confirms the teleport.
        // 先同步锁再对齐位置，客户端确认传送时已处于锁定状态。
        RopeHoldComponent.KEY.get(player).set(side);
        if (isFreeStanding(player)) {
            // Snap to the server position: vanilla ignores movement packets until the client confirms, so latency never
            // reads as drift or displacement. In 1.21.1 the yaw and pitch arguments are absolute (the ROT flags only make
            // the packet carry their difference from the server's own), so passing the player's own keeps the camera
            // free; zeros would turn both players to yaw 0 / pitch 0.
            // 对齐到服务端位置：原版在客户端确认前忽略移动数据包，因此延迟不会被误判为漂移或移位。1.21.1 中朝向参数是绝对值（ROT 标志
            // 只是让数据包携带它与服务端自身朝向之差），因此传入玩家自己的朝向才能保持视角自由；传 0 会把双方的视角扭到 yaw 0 / pitch 0。
            player.networkHandler.requestTeleport(player.getX(), player.getY(), player.getZ(), player.getYaw(),
                    player.getPitch(), PositionFlag.ROT);
        }
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
    }

    /** END_SERVER_TICK: runs every strangle. / 服务端刻末：处理所有勒杀。 */
    private static void tick(MinecraftServer server) {
        if (BY_USER.isEmpty()) {
            return;
        }
        for (Session session : List.copyOf(BY_USER.values())) {
            if (BY_USER.get(session.user) == session) {
                step(server, session);
            }
        }
    }

    private static void step(MinecraftServer server, Session session) {
        ServerPlayerEntity user = server.getPlayerManager().getPlayer(session.user);
        ServerPlayerEntity victim = server.getPlayerManager().getPlayer(session.victim);
        boolean userPresent = user != null && user.getWorld() == session.world && RopeTargeting.isParticipant(user);
        boolean victimPresent = victim != null && victim.getWorld() == session.world
                && RopeTargeting.staysVictim(victim);
        RopeRules.HoldStep userStep = userPresent ? session.userAnchor.step(user) : RopeRules.HoldStep.KEEP;
        RopeRules.HoldStep victimStep = victimPresent ? session.victimAnchor.step(victim) : RopeRules.HoldStep.KEEP;
        RopeRules.Interrupt interrupt = RopeRules.interrupt(userPresent, victimPresent,
                // Handcuffs put on the strangler end the hold like a stun. / 给勒杀者戴上手铐会像眩晕一样结束勒杀。
                userPresent && (RopeTargeting.isControlled(user) || Handcuffs.isCuffed(user)),
                userPresent && RopeTargeting.holdsRope(user),
                userStep == RopeRules.HoldStep.DISPLACED);
        if (interrupt != RopeRules.Interrupt.NONE) {
            end(server, session, interrupt);
            return;
        }
        session.userAnchor.settle(user, userStep);
        session.victimAnchor.settle(victim, victimStep);
        // Asked after the pull-backs, so a victim walking or blinking away (a modified client) is already back on its
        // anchor and breaks nothing; what remains is a real separation (a fall, a moving seat, a stale grab).
        // 在拉回之后判定：自行走开或瞬移的目标（修改过的客户端）此时已回到锚点，不会造成中断；剩下的才是真正的分离（坠落、移动的座位、
        // 过期位置的抓取）。
        if (RopeRules.pairSeparated(user.getWorld() == victim.getWorld(),
                RopeTargeting.eyeToBodySquared(user, victim))) {
            end(server, session, RopeRules.Interrupt.PAIR_SEPARATED);
            return;
        }
        int elapsed = server.getTicks() - session.startTick;
        // The cadence follows the landing (the one gate, Attacks.landsOnPool): on the pool every hit tick is the rope's
        // attack; in classic mode the hit ticks only show, and the attack is the kill at the last tick.
        // 节奏随落点而定（唯一的关口 Attacks.landsOnPool）：在血量池上每个受击刻都是绳索的攻击；原模式下受击刻只做表现，攻击是
        // 最后一刻的击杀。
        if (RopeRules.isHitTick(elapsed)) {
            if (Attacks.landsOnPool(victim, user, SparkDlcDeathReasons.STRANGLED)) {
                if (choke(session, user, victim, elapsed)) {
                    return;
                }
            } else {
                cosmeticHit(victim);
            }
        }
        if (RopeRules.isComplete(elapsed)) {
            strike(user, victim, () -> finish(session, user, victim));
        } else if (elapsed > 0 && elapsed % RopeRules.HIT_INTERVAL_TICKS == 0) {
            sendProgress(user, victim, elapsed);
        }
    }

    // A seated or sleeping player is positioned by the seat or bed; teleporting would eject them.
    // 坐着或睡着的玩家由座位或床决定位置；传送会把他们弹出。
    private static boolean isFreeStanding(ServerPlayerEntity player) {
        return !player.hasVehicle() && !player.isSleeping();
    }

    /**
     * One vanilla hurt (red flash, the victim's camera shake and own hurt sound) through the vanilla hurt packet with an
     * attacker-less, knockback-free source, plus the short public choke. Nothing on the server changes: no health, no
     * invulnerability frames, no attacker, no {@code damage()} hook of any mod.
     * 通过原版受击数据包（无攻击者、无击退的来源）表现一次原版受击（红闪、受害者的镜头晃动与自身受击音），外加公开的短促窒息声。服务端
     * 状态完全不变：不改生命值、不产生无敌帧、不记录攻击者，也不经过任何模组的 {@code damage()} 钩子。
     */
    private static void cosmeticHit(ServerPlayerEntity victim) {
        showHurt(victim);
        playChoke(victim);
    }

    private static void showHurt(ServerPlayerEntity victim) {
        ServerWorld world = victim.getServerWorld();
        world.sendEntityDamage(victim, world.getDamageSources().generic());
    }

    private static void playChoke(ServerPlayerEntity victim) {
        ServerWorld world = victim.getServerWorld();
        world.playSound(null, victim.getX(), victim.getEyeY(), victim.getZ(), CHOKE_SOUND, SoundCategory.PLAYERS,
                CHOKE_VOLUME, CHOKE_PITCH, world.getRandom().nextLong());
    }

    /**
     * One choke on the body-health pool (owner 2026-11-30): {@link RopeRules#CHOKE_HEAD_DAMAGE} on the head, with no
     * armour and past every shield without spending it, the immunities still answering; the hurt shows only when it
     * lands, the choke is heard either way. The kill is the strangle's own {@link #finish}, run when the choke leaves
     * the pool lethal, at whichever hit tick that is. A choke on the last tick that leaves the victim alive (an immunity
     * voided a choke, a kill taken back) ends the strangle as a protected victim does: the rope is kept and cools down.
     * Damage the chokes dealt stays, also after an interrupt. Returns whether the strangle ended here.
     * 部位血量池上的一次勒颈（所有者 2026-11-30）：头部受到 {@link RopeRules#CHOKE_HEAD_DAMAGE}，不经护甲、越过所有护盾且不消耗它们，
     * 免疫照常作答；只有落下时才表现受击，窒息声无论如何都会响起。击杀即勒杀自身的 {@link #finish}，在勒颈让血量池致死时执行，无论
     * 那是第几个受击刻。最后一刻的勒颈未能杀死目标时（某次勒颈被免疫判为无效、击杀被取消），勒杀像目标受保护时一样结束：绳索保留并
     * 进入冷却。勒颈造成的伤害保留，被打断后也是如此。返回勒杀是否在此结束。
     */
    private static boolean choke(Session session, ServerPlayerEntity user, ServerPlayerEntity victim, int elapsed) {
        playChoke(victim);
        AttackOutcome outcome = strike(user, victim, () -> finish(session, user, victim));
        if (outcome.killRan()) {
            return true;
        }
        if (!RopeRules.isComplete(elapsed)) {
            return false;
        }
        forget(session);
        release(user);
        release(victim);
        coolDown(user);
        user.sendMessage(Text.translatable(PROTECTED_KEY), true);
        return true;
    }

    /**
     * The rope's one attack, the same object in both damage modes ({@code Attacks.strike}): {@code user} strangles
     * {@code victim} for {@code sparkdlc:strangled}, from the user's eyes, ignoring shields ("不破盾", owner 2026-11-11:
     * every shield steps aside unspent, the immunities still answer). On the body-health pool it is one choke,
     * {@link RopeRules#CHOKE_HEAD_DAMAGE} on the head, unarmoured, the vanilla hurt shown when it lands, and
     * {@code kill} runs for a lethal pool ({@link #choke}); in classic mode it is the kill at the strangle's last tick,
     * {@code kill} being that kill call ({@link #finish}). Returns what became of it.
     * 绳索唯一的攻击，两种伤害模式下是同一个对象（{@code Attacks.strike}）：{@code user} 以 {@code sparkdlc:strangled} 勒杀
     * {@code victim}，来自使用者的眼睛，无视护盾（「不破盾」，所有者 2026-11-11：所有护盾让开且不被消耗，免疫照常作答）。在部位血量池
     * 上它是一次勒颈，头部受到 {@link RopeRules#CHOKE_HEAD_DAMAGE}，不经护甲，落下时表现原版受击，血量池致死时执行 {@code kill}
     * （{@link #choke}）；原模式下它是勒杀最后一刻的击杀，{@code kill} 即那次击杀调用（{@link #finish}）。返回这次攻击的结局。
     */
    public static AttackOutcome strike(ServerPlayerEntity user, ServerPlayerEntity victim, Runnable kill) {
        ServerWorld world = victim.getServerWorld();
        return Attacks.strike(BodyHit
                .of(victim, world.getDamageSources().playerAttack(user), user, SparkDlcDeathReasons.STRANGLED)
                .unarmored(EnumSet.of(BodyPart.HEAD), BodyDamageRules.fromVanilla(RopeRules.CHOKE_HEAD_DAMAGE))
                .ignoringShields()
                .from(user.getEyePos())
                // The choke's own hurt (the victim's packet and the public choke sound, a drowning hurt) stands in
                // for vanilla's. / 勒颈自己的受击表现（受害者的数据包与公开的窒息声，即溺水受击音）代替原版的受击。
                .withoutHurtShown()
                .onLanding(() -> showHurt(victim))
                .build(), kill);
    }

    /**
     * The strangle interrupt as an immunity that never voids, the same in both damage modes
     * ({@code SparkDLC#registerProtections}, at the place of its classic hook, HEAD 1030, which asks it through
     * {@code ClassicProtection}): an attack on a strangler that another player answers for interrupts the strangle
     * ({@link #onKillAttempt}), so a wound breaks the grip too, and so does an attack a later immunity voids or a shield
     * takes; an attack an earlier immunity voided does not reach it. Always {@code pass}.
     * 勒杀打断作为一项从不判无效的免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}，位于其原模式钩子的位置 HEAD 1030，
     * 该钩子经 {@code ClassicProtection} 询问它）：由其他玩家负责、落在勒杀者身上的攻击会打断勒杀（{@link #onKillAttempt}），因此伤势
     * 同样会让人松手，被其后的免疫判为无效或被护盾接下的攻击也是如此；被更早的免疫判为无效的攻击到不了这里。总是答复 {@code pass}。
     */
    public static ProtectionAnswer answer(Attack attack) {
        onKillAttempt(attack.victim(), attack.killer());
        return ProtectionAnswer.pass();
    }

    private static void sendProgress(ServerPlayerEntity user, ServerPlayerEntity victim, int elapsed) {
        int seconds = RopeRules.secondsLeft(elapsed);
        user.sendMessage(Text.translatable(STRANGLING_KEY, seconds), true);
        victim.sendMessage(Text.translatable(STRANGLED_KEY, seconds), true);
    }

    private static void finish(Session session, ServerPlayerEntity user, ServerPlayerEntity victim) {
        // Release first: the kill and everything it triggers (a feign, a revive) must see two free players, and a
        // nested kill attempt on the user finds no session to interrupt.
        // 先解除定身：击杀及其触发的一切（假死、复活）看到的必须是两名自由的玩家，嵌套的对使用者的击杀尝试也找不到可打断的会话。
        forget(session);
        release(user);
        release(victim);
        ItemStack rope = heldRope(user);
        // Normal, non-forced kill: BEFORE listeners, traits and role immunities all run. / 普通的非强制击杀：BEFORE 监听、词条与职业免疫全部照常执行。
        GameFunctions.killPlayer(victim, true, user, SparkDlcDeathReasons.STRANGLED);
        RopeRules.Outcome outcome = RopeRules.outcome(
                GameWorldComponent.KEY.get(session.world).isPlayerDead(session.victim),
                SparkTraitsApi.isLastStandPending(victim),
                HiroReturnService.isFeignedVictim(victim));
        if (outcome == RopeRules.Outcome.CONSUMED) {
            // The shared EMPTY stack is never written. / 绝不写入共享的 EMPTY 物品堆。
            if (!rope.isEmpty()) {
                rope.decrement(1);
            }
            return;
        }
        coolDown(user);
        user.sendMessage(Text.translatable(PROTECTED_KEY), true);
    }

    /** Ends a running strangle before its kill. / 在击杀前结束进行中的勒杀。 */
    private static void end(@Nullable MinecraftServer server, Session session, RopeRules.Interrupt interrupt) {
        if (!forget(session) || server == null) {
            return;
        }
        ServerPlayerEntity user = server.getPlayerManager().getPlayer(session.user);
        ServerPlayerEntity victim = server.getPlayerManager().getPlayer(session.victim);
        release(user);
        release(victim);
        if (user != null && RopeRules.interruptCoolsDown(interrupt)) {
            coolDown(user);
            user.sendMessage(Text.translatable(INTERRUPTED_KEY), true);
        }
        if (victim != null && interrupt != RopeRules.Interrupt.VICTIM_GONE) {
            victim.sendMessage(Text.translatable(RELEASED_KEY), true);
        }
    }

    /**
     * What the interrupt does ({@link #answer}): an attack on a strangling player by another player breaks the
     * strangle. Never cancels anything.
     * 打断所做的事（{@link #answer}）：其他玩家对勒杀者的攻击会打断勒杀。绝不取消任何东西。
     */
    public static void onKillAttempt(@Nullable ServerPlayerEntity target, @Nullable ServerPlayerEntity killer) {
        if (target == null || killer == null || BY_USER.isEmpty() || killer.getUuid().equals(target.getUuid())) {
            return;
        }
        Session session = BY_USER.get(target.getUuid());
        if (session != null) {
            end(target.getServer(), session, RopeRules.Interrupt.USER_ATTACKED);
        }
    }

    // A real death: end the dead player's strangle at once and delete every rope they carry.
    // 真正的死亡：立即结束该玩家所在的勒杀，并删除其携带的所有绳索。
    private static void onDeath(ServerPlayerEntity dead) {
        onGone(dead);
        removeRopes(dead);
    }

    private static void onGone(ServerPlayerEntity player) {
        Session asUser = BY_USER.get(player.getUuid());
        if (asUser != null) {
            end(player.getServer(), asUser, RopeRules.Interrupt.USER_GONE);
        }
        Session asVictim = BY_VICTIM.get(player.getUuid());
        if (asVictim != null) {
            end(player.getServer(), asVictim, RopeRules.Interrupt.VICTIM_GONE);
        }
    }

    // Player reset and round end: no cooldown, no message. / 玩家重置与回合结束：无冷却、无提示。
    private static void releaseSilently(ServerPlayerEntity player) {
        Session asUser = BY_USER.get(player.getUuid());
        Session asVictim = BY_VICTIM.get(player.getUuid());
        for (Session session : new Session[]{asUser, asVictim}) {
            if (session != null && forget(session)) {
                MinecraftServer server = player.getServer();
                release(server.getPlayerManager().getPlayer(session.user));
                release(server.getPlayerManager().getPlayer(session.victim));
            }
        }
        // Also clears a stale synced flag (a session lost without its end). / 同时清除残留的同步标记（会话在未结束的情况下丢失）。
        release(player);
    }

    private static boolean forget(Session session) {
        boolean removed = BY_USER.remove(session.user, session);
        BY_VICTIM.remove(session.victim, session);
        return removed;
    }

    // The zero sync is what unlocks the owner's client. / 零值同步才会解除本人客户端的锁定。
    private static void release(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        RopeHoldComponent.KEY.get(player).set(RopeHoldComponent.Side.NONE);
    }

    // Plain vanilla cooldown so the Fast Hands trait may shorten it (Taser precedent). / 使用普通原版冷却，快手词条可缩短（电击枪先例）。
    private static void coolDown(ServerPlayerEntity user) {
        user.getItemCooldownManager().set(SparkDlcItems.rope(), RopeRules.INTERRUPT_COOLDOWN_TICKS);
    }

    private static ItemStack heldRope(ServerPlayerEntity user) {
        if (user.getMainHandStack().isOf(SparkDlcItems.rope())) {
            return user.getMainHandStack();
        }
        return user.getOffHandStack().isOf(SparkDlcItems.rope()) ? user.getOffHandStack() : ItemStack.EMPTY;
    }

    /**
     * Role-agnostic, like the Ninja's weapons: inventory, the personal 2x2 crafting grid and the cursor; external
     * container slots stay untouched. / 与忍者武器一样不区分职业：背包、个人 2x2 合成格与光标；外部容器槽位保持不变。
     */
    private static void removeRopes(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.rope())) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        var personalCraftingInput = player.playerScreenHandler.getCraftingInput();
        for (int slot = 0; slot < personalCraftingInput.size(); slot++) {
            if (personalCraftingInput.getStack(slot).isOf(SparkDlcItems.rope())) {
                personalCraftingInput.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (player.currentScreenHandler.getCursorStack().isOf(SparkDlcItems.rope())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().markDirty();
        }
    }

    /** One running strangle. / 一次进行中的勒杀。 */
    private static final class Session {
        final UUID user;
        final UUID victim;
        final ServerWorld world;
        final int startTick;
        final Anchor userAnchor;
        final Anchor victimAnchor;

        Session(UUID user, UUID victim, ServerWorld world, int startTick, Anchor userAnchor, Anchor victimAnchor) {
            this.user = user;
            this.victim = victim;
            this.world = world;
            this.startTick = startTick;
            this.userAnchor = userAnchor;
            this.victimAnchor = victimAnchor;
        }
    }

    /**
     * Where one held player must stay. The spot moves only with a fall, with our own pull-back, or when the player
     * leaves or takes a seat or bed: getting up moves a player by about a block on its own, which must neither free a
     * strangled player nor read as an outside push, so the anchor is simply taken again at the new spot. Only the
     * strangler's anchor breaks the strangle when left by more than a block; the victim's returns the victim.
     * 一名被定身者必须停留的位置。该位置只随下落、我们自己的拉回，或玩家离开/坐上座位与床而改变：起身本身就会让玩家移动约一格，这既不能
     * 让被勒者脱身，也不能被读作外来推搡，因此直接在新位置重新取锚点。只有勒杀者的锚点在偏离超过一格时会中断勒杀；目标的锚点则把目标
     * 送回原位。
     */
    private static final class Anchor {
        private final boolean breaksWhenDisplaced;
        private Vec3d spot;
        private boolean freeStanding;

        Anchor(ServerPlayerEntity player, boolean breaksWhenDisplaced) {
            this.breaksWhenDisplaced = breaksWhenDisplaced;
            this.spot = player.getPos();
            this.freeStanding = isFreeStanding(player);
        }

        RopeRules.HoldStep step(ServerPlayerEntity player) {
            if (isFreeStanding(player) != freeStanding) {
                freeStanding = !freeStanding;
                spot = player.getPos();
            }
            return RopeRules.holdStep(player.getX() - spot.x, player.getY() - spot.y, player.getZ() - spot.z,
                    breaksWhenDisplaced);
        }

        void settle(ServerPlayerEntity player, RopeRules.HoldStep step) {
            if (step == RopeRules.HoldStep.FOLLOW_FALL) {
                spot = new Vec3d(spot.x, player.getY(), spot.z);
                return;
            }
            if (step != RopeRules.HoldStep.PULL_BACK && step != RopeRules.HoldStep.RETURN || !freeStanding) {
                return;
            }
            if (step == RopeRules.HoldStep.PULL_BACK) {
                // Never lift a falling player back up. A RETURN keeps the exact spot instead: after a long way the
                // lower height may be inside a block. / 绝不把下落中的玩家重新抬起。RETURN 则保持原位：走远之后较低的高度可能在方块里。
                spot = new Vec3d(spot.x, Math.min(spot.y, player.getY()), spot.z);
            }
            // Our own correction lands exactly on the anchor, so it can never read as a displacement next tick. The
            // rotation passed is the player's own (absolute in 1.21.1), so the camera never snaps.
            // 我们自己的纠正恰好落在锚点上，下一刻绝不会被读作移位。传入的是玩家自己的朝向（1.21.1 中为绝对值），视角不会跳动。
            player.networkHandler.requestTeleport(spot.x, spot.y, spot.z, player.getYaw(), player.getPitch(),
                    PositionFlag.ROT);
            player.setVelocity(Vec3d.ZERO);
        }
    }
}
