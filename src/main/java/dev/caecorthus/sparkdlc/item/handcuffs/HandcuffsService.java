package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.event.InteractionLockGuards;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionArmStrain;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.item.FlashlightItem;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.noose.NooseService;
import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.civilian.attendant.FlashlightBlackoutService;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenActingRole;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneWeaponHits;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtFeature;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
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
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Handcuffs (手铐, owner 2026-12-16): who wears them and what that locks.
 * <ul>
 *   <li><b>On</b> ({@link #cuff}): an item use, so it never reads the user's role. The wearer's running item use ends
 *   without its release, a raised blade stance and an inventory treatment end, a lit flashlight in hand goes out, a
 *   static rope is let go, an open container closes.</li>
 *   <li><b>The hands lock</b> reads {@link Handcuffs#isCuffed} only, the same on both sides: the five vanilla
 *   interactions ({@link InteractionLockGuards}, bare hands included, in {@link #LOCK_PHASE}), every weapon path of
 *   the mod ({@code SparkTraitsApi.registerWeaponActionBlock}), and the wearer's hotbar, hand-swap, drop and slot-click
 *   packets ({@code mixin.item.handcuffs}). Moving, chatting, looking into the inventory, buying and role skills,
 *   key-bound or cast from the inventory panel's buttons (owner 2026-12-16), stay free.</li>
 *   <li><b>Off</b>: {@link #takeOff} by a law-role player's empty hand, not a disguised Black Raven's (a role
 *   action, {@link #TAKE_OFF_PHASE}; the cuffs go to that player), {@link #breakCuffs} after three seconds of sneaking
 *   and holding use (the cuffs are gone), {@link #snap} when a wearer goes psycho or a Dream puts the mask on
 *   (owner 2026-12-16: "手铐崩断"; whoever cannot be cuffed cannot stay cuffed, the cuffs are gone), or
 *   {@link #clear} without a word when the wearer dies (a death Last Stand intercepts included), leaves, is reset or
 *   the round ends. Becoming a Lone Walker or a Final Moment Loose End also snaps them.</li>
 * </ul>
 * 手铐（所有者 2026-12-16）：谁戴着手铐，以及手铐锁住什么。（1）戴上（{@link #cuff}）：属于使用物品，因此从不读取使用者的职业。
 * 佩戴者正在进行的物品使用被结束且不触发松手，举起的刀架势与背包中的治疗随之结束，手中亮着的手电筒熄灭，静力绳被松开，
 * 打开的容器被关闭。（2）双手锁只读取 {@link Handcuffs#isCuffed}，两端一致：五种原版交互（{@link InteractionLockGuards}，
 * 包括空手，位于 {@link #LOCK_PHASE}）、本模组的每条武器路径（{@code SparkTraitsApi.registerWeaponActionBlock}），以及佩戴者的
 * 快捷栏、换手、丢弃与槽位点击数据包（{@code mixin.item.handcuffs}）。移动、聊天、查看背包、购买与职业技能（按键或背包面板
 * 按钮释放，所有者 2026-12-16）不受影响。（3）取下：嘉豪或警职玩家空手取下，伪装中的黑羽鸦除外（{@link #takeOff}，属于职业
 * 动作，位于 {@link #TAKE_OFF_PHASE}；手铐归该玩家），佩戴者蹲下按住使用键三秒挣脱（{@link #breakCuffs}；
 * 手铐消失），佩戴者进入疯魔或巨幕戴上面具时崩断（{@link #snap}，所有者 2026-12-16：“手铐崩断”；铐不住的人也铐不久，手铐消失），
 * 或在佩戴者死亡（包括被背水一战拦截的死亡）、离开、被重置或对局结束时无声清除（{@link #clear}）。
 * 变成孤行者或终局亡命徒也会崩断手铐。
 */
public final class HandcuffsService {
    /**
     * The hands lock's event phase. Before {@link Event#DEFAULT_PHASE}, and before every phase that acts inside a
     * callback ahead of the default one ({@link #orderLockBeforeActingPhases}).
     * 双手锁所在的事件阶段。排在 {@link Event#DEFAULT_PHASE} 之前，也排在所有先于默认阶段、在回调内直接行动的阶段之前
     * （{@link #orderLockBeforeActingPhases}）。
     */
    public static final Identifier LOCK_PHASE = SparkDLC.id("handcuffs");
    /**
     * The take-off's event phase, after {@link Event#DEFAULT_PHASE}: every interaction lock, the cuffs' own included,
     * has refused a locked clicker by then, and no held item is taken over.
     * 取下手铐所在的事件阶段，排在 {@link Event#DEFAULT_PHASE} 之后：此时每个交互锁（包括手铐自身的）都已拒绝被锁玩家的点击，
     * 也不会抢走任何手持物品的使用。
     */
    public static final Identifier TAKE_OFF_PHASE = SparkDLC.id("handcuffs_take_off");
    public static final String LOCKED_KEY = "message.sparkdlc.handcuffs.locked";
    public static final String CUFFED_USER_KEY = "message.sparkdlc.handcuffs.cuffed_user";
    public static final String CUFFED_TARGET_KEY = "message.sparkdlc.handcuffs.cuffed_target";
    public static final String UNAVAILABLE_KEY = "message.sparkdlc.handcuffs.unavailable";
    public static final String OUT_OF_RANGE_KEY = "message.sparkdlc.handcuffs.out_of_range";
    public static final String ALREADY_CUFFED_KEY = "message.sparkdlc.handcuffs.already_cuffed";
    public static final String PSYCHO_KEY = "message.sparkdlc.handcuffs.psycho";
    public static final String MASKED_KEY = "message.sparkdlc.handcuffs.masked";
    public static final String TAKEN_OFF_USER_KEY = "message.sparkdlc.handcuffs.taken_off_user";
    public static final String TAKEN_OFF_TARGET_KEY = "message.sparkdlc.handcuffs.taken_off_target";
    public static final String BROKEN_KEY = "message.sparkdlc.handcuffs.broken";
    public static final String SNAPPED_KEY = "message.sparkdlc.handcuffs.snapped";

    /** Server thread only: the wearers, so the tick costs nothing while nobody is cuffed. / 仅服务端线程：佩戴者名单，无人被铐时 tick 不产生开销。 */
    private static final Map<UUID, Escape> WEARERS = new HashMap<>();
    private static boolean registered;

    private HandcuffsService() {
    }

    /** Both sides, once, from {@code SparkDLC#onInitialize}. / 两端各一次，由 {@code SparkDLC#onInitialize} 调用。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        InteractionLockGuards.register(LOCK_PHASE, Handcuffs::isCuffed, InteractionLockGuards.BareHandBlockUse.REFUSED);
        orderLockBeforeActingPhases();
        SparkTraitsApi.registerWeaponActionBlock((player, stack) -> Handcuffs.isCuffed(player),
                HandcuffsService::tellLocked);
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, TAKE_OFF_PHASE);
        UseEntityCallback.EVENT.register(TAKE_OFF_PHASE, HandcuffsService::onUseEntity);
        registerCleanup();
        ServerTickEvents.END_SERVER_TICK.register(HandcuffsService::tick);
        HandcuffsReplay.register();
    }

    /**
     * Some features answer a click in a phase of their own ahead of the default one, and Fabric leaves two such
     * phases unordered. Each of these acts on the click instead of only refusing it, so the cuffs must have refused
     * first: a ghost art cast and the Shroud a tried attack breaks, the Sack Ghost's realm melee, a weapon on a drone,
     * a press on a hanged player, and the arm strain a tried hand action rolls for.
     * 有些功能在各自的、先于默认阶段的阶段里应答点击，而 Fabric 不为两个这样的阶段排序。下列阶段都会对点击采取行动而不只是拒绝，
     * 因此手铐必须先行拒绝：诡物的施放与被尝试的攻击打破的隐身、布袋鬼的里世界近战、对无人机使用武器、对被吊玩家的按压，以及
     * 尝试手部动作时掷出的手臂劳损。
     */
    private static void orderLockBeforeActingPhases() {
        UseItemCallback.EVENT.addPhaseOrdering(LOCK_PHASE, GhostArtFeature.ART_PHASE);
        UseItemCallback.EVENT.addPhaseOrdering(LOCK_PHASE, DroneWeaponHits.PHASE);
        UseItemCallback.EVENT.addPhaseOrdering(LOCK_PHASE, BodyConditionArmStrain.PHASE);
        UseBlockCallback.EVENT.addPhaseOrdering(LOCK_PHASE, GhostArtFeature.ART_PHASE);
        UseBlockCallback.EVENT.addPhaseOrdering(LOCK_PHASE, BodyConditionArmStrain.PHASE);
        UseEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, GhostArtFeature.ART_PHASE);
        UseEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, NooseService.RESCUE_PHASE);
        UseEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, BodyConditionArmStrain.PHASE);
        AttackEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, GhostArtFeature.ART_PHASE);
        AttackEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, SackGhostRealmService.MELEE_PHASE);
        AttackEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, DroneWeaponHits.PHASE);
        AttackEntityCallback.EVENT.addPhaseOrdering(LOCK_PHASE, BodyConditionArmStrain.PHASE);
        AttackBlockCallback.EVENT.addPhaseOrdering(LOCK_PHASE, BodyConditionArmStrain.PHASE);
    }

    /**
     * Bookkeeping only; a kill is never touched. A death Last Stand intercepts clears the cuffs too (owner 2026-12-16):
     * the wearer stands up again without them, and no item comes back.
     * 仅做记录，从不改动击杀。被背水一战拦截的死亡同样清除手铐（所有者 2026-12-16）：佩戴者重新站起时已不再被铐，也不返还物品。
     */
    private static void registerCleanup() {
        KillPlayer.AFTER.register((victim, killer, reason) -> clear(victim));
        ServerDisconnectCleanup.register((player, server) -> clear(player));
        ResetPlayer.EVENT.register(HandcuffsService::clear);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearAll(serverWorld.getServer());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> WEARERS.clear());
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.playC2S().register(HandcuffLockpickC2SPacket.ID, HandcuffLockpickC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(HandcuffLockpickS2CPacket.ID, HandcuffLockpickS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HandcuffLockpickC2SPacket.ID,
                (payload, context) -> receive(context.player(), payload));
    }

    // ---- On / 戴上 ----

    /**
     * The client checks only the synced timer. The server charges an attempt before checking its target: a miss
     * costs the same time as a hit, but never a pair. The timer belongs to the player, even after spending the pair.
     * 客户端只查同步的冷却。服务端在判断目标前就开始计时：空放与铐住的冷却相同，但空放不消耗手铐。消耗手铐后冷却仍留在使用者身上。
     */
    static boolean beginUse(PlayerEntity user) {
        if (coolingDown(user)) {
            return false;
        }
        if (user instanceof ServerPlayerEntity serverUser) {
            if (GameWorldComponent.KEY.get(user.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                    || !SparkPlayers.isLivingParticipant(user)) {
                return false;
            }
            startCooldown(serverUser);
        }
        return true;
    }

    private static boolean coolingDown(PlayerEntity player) {
        return player.getItemCooldownManager().isCoolingDown(SparkDlcItems.handcuffs());
    }

    private static void startCooldown(ServerPlayerEntity player) {
        player.getItemCooldownManager().set(SparkDlcItems.handcuffs(), HandcuffsRules.USE_COOLDOWN_TICKS);
    }

    /**
     * Server only: {@code user} tries the cuffs on {@code target}; true when they went on (the caller spends the
     * item). Owner 2026-12-01: use never reads the role, so any living holder in an active round may cuff. The target
     * is the Rope's victim ({@code RopeTargeting.staysVictim}: a connected, living role holder who is not hidden,
     * untouchable or held by something else) that the faction core and the direct-skill vetoes let the user affect.
     * A refusal that could tell what the target is reads as the plain "cannot be cuffed" line.
     * 仅服务端：{@code user} 尝试给 {@code target} 戴上手铐；戴上时返回 true（由调用方消耗物品）。所有者 2026-12-01：使用从不读取
     * 职业，因此进行中对局里任何存活的持有者都能铐人。目标须是绳索意义上的受害者（{@code RopeTargeting.staysVictim}：在线、存活、
     * 有职业，且未被隐藏、不可触碰或已被别的东西控制），并且阵营核心与单体技能否决都允许使用者影响他。可能透露目标身份的拒绝一律
     * 显示为普通的“铐不了”。
     */
    public static boolean cuff(ServerPlayerEntity user, ServerPlayerEntity target) {
        boolean attempted = beginUse(user);
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        HandcuffsRules.CuffVerdict verdict = HandcuffsRules.cuffVerdict(attempted,
                target != user && !immuneByRole(target) && RopeTargeting.staysVictim(target)
                        && DirectSkillTargeting.allows(user, target)
                        && SparkFactionApi.canAffectPlayer(user, target, HandcuffsRules.ACTION_ID, game),
                // Measured like the Virus: to the target's box, or in health mode to the box around its drawn body.
                // 与病毒相同的量法：量到目标的碰撞箱；健康模式下量到包住其绘制身体的箱体。
                PlayerHitVolumes.envelope(target).squaredMagnitude(user.getEyePos()),
                user.canSee(target),
                Handcuffs.isCuffed(target),
                inPsychoMode(target),
                isMaskedDream(target));
        if (verdict != HandcuffsRules.CuffVerdict.OK) {
            user.sendMessage(Text.translatable(refusalKey(verdict)), true);
            return false;
        }
        put(target);
        sound(target, SoundEvents.BLOCK_CHAIN_PLACE, 1.3F);
        HandcuffsReplay.recordCuffed(user, target);
        user.sendMessage(Text.translatable(CUFFED_USER_KEY, target.getDisplayName()), true);
        target.sendMessage(Text.translatable(CUFFED_TARGET_KEY), true);
        return true;
    }

    private static String refusalKey(HandcuffsRules.CuffVerdict verdict) {
        return switch (verdict) {
            case OUT_OF_RANGE -> OUT_OF_RANGE_KEY;
            case ALREADY_CUFFED -> ALREADY_CUFFED_KEY;
            case PSYCHO -> PSYCHO_KEY;
            case MASKED -> MASKED_KEY;
            default -> UNAVAILABLE_KEY;
        };
    }

    /**
     * The cuffs close. What the wearer was doing with their hands ends as under a stun: a running use without its
     * release (a raised knife does not stab, a drawn bow does not shoot), the blade stance, which outlives the use
     * that raised it, and a treatment from the inventory. A lit flashlight in either hand goes out, and a wearer
     * clipped onto a static rope lets go, as on any other loss of grip. Escape progress belongs to this pair alone.
     * 手铐合上。佩戴者手上正在做的事像被眩晕时一样结束：正在进行的使用（不触发松手：举起的刀不会刺出，拉开的弓不会射出）、比举起它
     * 的那次使用活得更久的举刀架势，以及背包中进行的治疗。任一只手里亮着的手电筒熄灭，扣在静力绳上的佩戴者像其他失去抓握时一样
     * 松开。挣脱进度只属于这一副手铐。
     */
    private static void put(ServerPlayerEntity wearer) {
        HandcuffedComponent.KEY.get(wearer).set(true);
        WEARERS.put(wearer.getUuid(), new Escape());
        if (wearer.isUsingItem()) {
            wearer.clearActiveItem();
        }
        BladeStance.end(wearer);
        MedicalSessions.interrupt(wearer);
        switchOffFlashlights(wearer);
        StaticRopeService.release(wearer, false);
        if (wearer.currentScreenHandler != wearer.playerScreenHandler) {
            wearer.closeHandledScreen();
        }
    }

    /**
     * Turns a lit flashlight in either hand off by the flashlight's own off path ({@code FlashlightItem#use}).
     * 按手电筒自身的关闭路径（{@code FlashlightItem#use}）关掉任一只手里亮着的手电筒。
     */
    private static void switchOffFlashlights(ServerPlayerEntity wearer) {
        boolean switchedOff = false;
        for (Hand hand : Hand.values()) {
            ItemStack stack = wearer.getStackInHand(hand);
            if (FlashlightItem.isOn(stack)) {
                FlashlightItem.setOn(stack, false);
                switchedOff = true;
            }
        }
        if (switchedOff) {
            FlashlightBlackoutService.onFlashlightToggled(wearer, false);
        }
    }

    // ---- Off / 取下 ----

    /**
     * Both sides. A click with an empty main hand on a cuffed player by someone who may take the cuffs off. Client: it
     * answers SUCCESS by its own synced facts (the round, its role, the two cuffed flags), so Fabric sends the
     * {@code interactAt} packet alone and nothing else is predicted. Server: {@link #takeOff} for that packet (the one
     * with a hit result); a plain {@code interact} packet of the same click finds the cuffs gone and passes.
     * 两端可用。可以取下手铐的人以空主手点击被铐玩家。客户端：依据自己已同步的事实（对局、自己的职业、两个被铐标记）答复
     * SUCCESS，因此 Fabric 只发送 {@code interactAt} 数据包，不做其他预测。服务端：对该数据包（带命中结果的那个）调用
     * {@link #takeOff}；同一次点击的普通 {@code interact} 数据包发现手铐已不在，放行。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerEntity wearer) || !player.getMainHandStack().isEmpty()
                || !mayTakeOff(player, wearer)) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return ActionResult.SUCCESS;
        }
        if (hit == null || !(player instanceof ServerPlayerEntity officer)
                || !(wearer instanceof ServerPlayerEntity target)) {
            return ActionResult.PASS;
        }
        return takeOff(officer, target) ? ActionResult.SUCCESS : ActionResult.PASS;
    }

    /**
     * Both sides. A Black Raven acting another role takes nothing off, as its disguised shop sells no cuffs; both sides
     * read the same acting index for the clicker, so the client's SUCCESS matches the server.
     * 两端可用。扮演其他职业的黑羽鸦不能取下手铐，与其伪装后的商店不卖手铐一致；两端对点击者读取同一扮演索引，因此客户端的
     * SUCCESS 与服务端一致。
     */
    private static boolean mayTakeOff(PlayerEntity clicker, PlayerEntity wearer) {
        GameWorldComponent game = GameWorldComponent.KEY.get(clicker.getWorld());
        return HandcuffsRules.mayTakeOff(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(clicker) && !clicker.isSpectator(),
                HandcuffsRules.isLawRole(game.getRole(clicker)) && !BlackRavenActingRole.isDisguised(clicker),
                Handcuffs.isCuffed(clicker),
                Handcuffs.isCuffed(wearer)) && !coolingDown(clicker);
    }

    /**
     * Server only: {@code officer}, a law-role player with free hands, takes the cuffs off {@code target} and keeps
     * them; false when the click is not theirs to answer (the gate, a target out of sight as when cuffing, or a target
     * the faction core keeps the officer away from). The cuffs go into a shown slot; the click came from an empty main
     * hand, so one is free. A wearer who gained immunity since the last tick has burst the cuffs already:
     * they snap, and nobody keeps them.
     * 仅服务端：双手自由的嘉豪或警职玩家 {@code officer} 取下 {@code target} 的手铐并收回；这次点击不该由其应答时（门槛不通过、
     * 与戴上时一样看不见目标，或阵营核心不允许其接触目标）返回 false。手铐放进显示栏位；点击来自空的主手，因此必有空位。自上一刻以来
     * 获得免疫的佩戴者已经把手铐崩断，谁也拿不到。
     */
    public static boolean takeOff(ServerPlayerEntity officer, ServerPlayerEntity target) {
        if (!mayTakeOff(officer, target) || !officer.canSee(target) || !SparkFactionApi.canAffectPlayer(officer,
                target, HandcuffsRules.ACTION_ID, GameWorldComponent.KEY.get(officer.getWorld()))) {
            return false;
        }
        if (snapsCuffs(target)) {
            snap(target);
            return true;
        }
        clear(target);
        startCooldown(officer);
        LimitedInventoryDelivery.insertInShownSlot(officer, new ItemStack(SparkDlcItems.handcuffs()));
        sound(target, SoundEvents.BLOCK_CHAIN_BREAK, 1.3F);
        HandcuffsReplay.recordTakenOff(officer, target);
        officer.sendMessage(Text.translatable(TAKEN_OFF_USER_KEY, target.getDisplayName()), true);
        target.sendMessage(Text.translatable(TAKEN_OFF_TARGET_KEY, officer.getDisplayName()), true);
        return true;
    }

    /** Only the server tick advances the hold. / 只有服务端刻能推进挣脱进度。 */
    public static void receive(ServerPlayerEntity player, HandcuffLockpickC2SPacket packet) {
        Escape escape = WEARERS.get(player.getUuid());
        if (escape == null) {
            return;
        }
        if (packet.action() == HandcuffLockpickC2SPacket.CLOSE) {
            escape.reset();
        } else if (packet.action() == HandcuffLockpickC2SPacket.HOLD && player.isSneaking()) {
            escape.heartbeatTicksLeft = HandcuffsRules.HOLD_TIMEOUT_TICKS;
        }
    }

    private static final class Escape {
        private int heartbeatTicksLeft;
        private int elapsedTicks;

        private void reset() {
            heartbeatTicksLeft = 0;
            elapsedTicks = 0;
        }

        private void tick(ServerPlayerEntity wearer) {
            if (heartbeatTicksLeft == 0 || !wearer.isSneaking() || wearer.isSpectator()
                    || ControlExpertStun.isStunned(wearer) || RopeTargeting.isControlled(wearer)
                    || TimeStops.isFrozen(wearer) || PartygoerCarry.isCarried(wearer)) {
                reset();
                return;
            }
            heartbeatTicksLeft--;
            if (elapsedTicks % 20 == 0) {
                ServerPlayNetworking.send(wearer, HandcuffLockpickS2CPacket.clock(elapsedTicks));
            }
            if (++elapsedTicks == HandcuffsRules.ESCAPE_TICKS) {
                breakCuffs(wearer);
            }
        }
    }

    /** Server only: the wearer breaks free and no item comes back. / 仅服务端：佩戴者挣脱后不返还手铐。 */
    private static void breakCuffs(ServerPlayerEntity wearer) {
        clear(wearer);
        sound(wearer, SoundEvents.ENTITY_ITEM_BREAK, 1.0F);
        HandcuffsReplay.recordBroken(wearer);
        wearer.sendMessage(Text.translatable(BROKEN_KEY), true);
    }

    /**
     * Server only: the cuffs burst on a wearer they can no longer hold and are gone, no item comes back.
     * 仅服务端：手铐在已经铐不住的佩戴者手上崩断并消失，不返还物品。
     */
    private static void snap(ServerPlayerEntity wearer) {
        clear(wearer);
        sound(wearer, SoundEvents.ENTITY_ITEM_BREAK, 0.7F);
        HandcuffsReplay.recordSnapped(wearer);
        wearer.sendMessage(Text.translatable(SNAPPED_KEY), true);
    }

    private static boolean snapsCuffs(PlayerEntity wearer) {
        return inPsychoMode(wearer) || isMaskedDream(wearer) || immuneByRole(wearer);
    }

    /** Ordinary Loose Ends in Survival are not immune. / 生还模式的普通亡命徒不免疫。 */
    private static boolean immuneByRole(PlayerEntity player) {
        return LoneWalkerRules.isLoneWalker(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                || SparkTraitsApi.isFinalMomentLooseEnd(player);
    }

    private static boolean inPsychoMode(PlayerEntity player) {
        return PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0;
    }

    private static boolean isMaskedDream(PlayerEntity player) {
        return DreamRole.isDream(player) && DreamRole.masked(player);
    }

    /** Server only: the cuffs are off, without a word; nothing when there are none. / 仅服务端：无声地取下手铐；没有手铐时不做任何事。 */
    public static void clear(PlayerEntity wearer) {
        WEARERS.remove(wearer.getUuid());
        HandcuffedComponent.KEY.get(wearer).set(false);
    }

    private static void clearAll(MinecraftServer server) {
        for (UUID id : List.copyOf(WEARERS.keySet())) {
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(id);
            if (wearer != null) {
                clear(wearer);
            }
        }
        WEARERS.clear();
    }

    /**
     * END_SERVER_TICK: a wearer who is no longer playing and alive loses the cuffs, whatever took them out of the
     * round. A wearer who gains immunity bursts them instead.
     * 服务端刻末：不再参与对局或已不再存活的佩戴者失去手铐，无论是什么让其离开了对局。获得免疫的佩戴者会把手铐崩断。
     */
    public static void tick(MinecraftServer server) {
        if (WEARERS.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(WEARERS.keySet())) {
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(id);
            if (wearer == null) {
                WEARERS.remove(id);
            } else if (!GameFunctions.isPlayerPlayingAndAlive(wearer)) {
                clear(wearer);
            } else if (snapsCuffs(wearer)) {
                snap(wearer);
            } else {
                WEARERS.get(id).tick(wearer);
            }
        }
    }

    /**
     * Server only: true, with the notice, when the player's hands are cuffed. For a packet receiver of an item
     * action that no weapon-action block covers.
     * 仅服务端：玩家双手被铐时返回 true 并给出提示。供不经武器动作封锁的物品动作数据包接收器使用。
     */
    public static boolean refusesHands(ServerPlayerEntity player) {
        if (!Handcuffs.isCuffed(player)) {
            return false;
        }
        tellLocked(player);
        return true;
    }

    /** Server only: the short notice a refused hand action shows the wearer. / 仅服务端：手部动作被拒绝时给佩戴者的简短提示。 */
    public static void tellLocked(ServerPlayerEntity wearer) {
        wearer.sendMessage(Text.translatable(LOCKED_KEY), true);
    }

    private static void sound(ServerPlayerEntity at, SoundEvent sound, float pitch) {
        at.getServerWorld().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundCategory.PLAYERS, 1.0F, pitch);
    }
}
