/*
 * Derived from StarRailExpress RevivalSelectionHandler and StupidEventRegister (the necromancer pool) at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.mixin.compat.noellesroles.HiddenBodiesWorldComponentAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphBodyDisguiseWorldComponent;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.caecorthus.sparkdlc.voice.WatheVoiceGroups;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.AnnounceWelcomePayload;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.agmas.noellesroles.scavenger.HiddenBodiesWorldComponent;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * The Cat Necromancer's revival (owner 2026-12-09, StarRailExpress {@code RevivalSelectionHandler}) and the round's
 * revival pool.
 * <ul>
 *   <li>The revival is a vanilla right-click on a Wathe body with an empty main hand ({@code UseEntityCallback}, in a
 *   phase after the default one, so every interaction lock has already refused a locked player's click). An empty hand
 *   only, as the Detective's deduction: an item used on a body (the T-Virus, the body bag, ...) is never swallowed by
 *   the role. The client answers SUCCESS for a click that could be hers (Koko's corpse stream), so only the
 *   {@code interactAt} packet is sent; the server acts on that packet alone and passes the plain {@code interact} one,
 *   so one click never asks twice. Every gate is checked on the server ({@link CatNecromancerRules#reviveVerdict}).</li>
 *   <li>Like every revival of the mod, the dead player is first asked through {@link RevivalOffers}; nothing is spent
 *   before the acceptance, and the callback checks everything again (the user also still within reach of the body,
 *   the interaction range plus one block, as for the T-Virus).</li>
 *   <li>On acceptance: one revival of the pool and the 120 s cooldown are spent, and the dead stands up exactly like a
 *   T-Virus revive (Wathe's dead set, adventure, full health, back to the body, inventory cleared, poison and per-owner
 *   death traces forgotten, body discarded, voice group reset) as a Cat Killer announced through {@code RoleAssigned},
 *   with 200 coins and a shop rebuilt for the role. The welcome announcement, a totem sound and an action-bar line to
 *   every player of the world follow (StarRailExpress), the replay records who raised whom, and then Wathe's PUBLIC
 *   psycho mode starts (its bat goes into a free slot) for {@link CatKillerRules#psychoTicks} of Wathe's timer.</li>
 *   <li>The pool ({@link CatReviveWorldComponent}) gains one for every death of a killer-side player in an ACTIVE round
 *   (a Cat Killer's own included) and is cleared at both round boundaries; the cooldown
 *   ({@link CatNecromancerComponent}) is cleared on every role assignment and Wathe reset.</li>
 * </ul>
 * 猫娘召唤师的复活（所有者 2026-12-09，StarRailExpress {@code RevivalSelectionHandler}）与本局的复活池。复活是空手用主手对 Wathe 尸体
 * 的一次原版右键（{@code UseEntityCallback}，位于默认阶段之后的阶段，所有交互锁定都已先拒绝被锁定玩家的点击）。只限空手，与侦探的
 * 推理相同：对尸体使用的物品（T病毒、尸袋……）永远不会被这个职业吞掉。客户端对可能属于她的点击回答 SUCCESS（与可可的尸体直播相同），
 * 因此只发送 {@code interactAt} 数据包；服务端只处理这个数据包、放过普通的 {@code interact} 数据包，一次点击不会询问两次。所有门槛都在
 * 服务端检查。与本模组的每种复活一样，先经 {@link RevivalOffers} 询问死者；接受之前什么也不花费，回调中重新检查一切（使用者也须仍在
 * 尸体的交互距离加一格之内，与 T病毒相同）。接受后：花费复活池中的一次与 120 秒冷却，死者与 T病毒复活完全一样地站起（移出 Wathe 死亡
 * 名单、冒险模式、回满血、回到尸体处、清空背包、遗忘中毒与按尸体主人记录的死亡痕迹、移除尸体、重置语音分组），成为经
 * {@code RoleAssigned} 通知的猫娘杀手，余额 200，商店按职业重建。随后是欢迎播报、对本世界每名玩家的图腾音效与动作栏提示
 * （StarRailExpress），回放记录谁复活了谁，然后开启 Wathe 的 PUBLIC 狂暴（球棒放入空槽），时长为 Wathe 计时的
 * {@link CatKillerRules#psychoTicks}。复活池在 ACTIVE 回合中每死一名杀手方玩家（包括猫娘杀手自己）加一，并在两个回合边界清空；冷却
 * 在每次身份分配与 Wathe 重置时清空。
 */
public final class CatNecromancerReviveService {
    /**
     * Runs after the default phase of {@code UseEntityCallback}, so every lock guard (stun, hypnosis, Rift Gate,
     * Kidnapper control, Knight duel seal, opening safe time, Taotie daze) has already refused a locked player's click.
     * 排在 {@code UseEntityCallback} 默认阶段之后，因此所有锁定拦截（眩晕、催眠、裂隙门、绑匪控制、骑士决斗封印、开局安全时间、
     * 饕餮眩晕）都已先行拒绝被锁定玩家的点击。
     */
    static final Identifier REVIVE_PHASE = SparkDLC.id("cat_necromancer_revive");
    static final String COOLDOWN_KEY = "message.sparkdlc.cat_necromancer.revive.cooldown";
    static final String NO_REVIVES_KEY = "message.sparkdlc.cat_necromancer.revive.no_revives";
    static final String NO_SLOT_KEY = "message.sparkdlc.cat_necromancer.revive.no_slot";
    static final String FAILED_KEY = "message.sparkdlc.cat_necromancer.revive.failed";
    static final String DONE_KEY = "message.sparkdlc.cat_necromancer.revive.done";
    static final String REVIVED_KEY = "message.sparkdlc.cat_necromancer.revived";
    static final String BROADCAST_KEY = "message.sparkdlc.cat_necromancer.broadcast";

    private static boolean registered;

    private CatNecromancerReviveService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, REVIVE_PHASE);
        UseEntityCallback.EVENT.register(REVIVE_PHASE, (player, world, hand, entity, hit) ->
                onUseEntity(player, world, hand, entity, hit));
        // Every role assignment and every Wathe reset starts from "ready": no opening cooldown (StarRailExpress sets
        // none). / 每次身份分配与每次 Wathe 重置都回到“就绪”：没有开局冷却（StarRailExpress 未设置）。
        RoleAssigned.EVENT.register((player, role) -> CatNecromancerComponent.KEY.get(player).clear());
        ResetPlayer.EVENT.register(player -> CatNecromancerComponent.KEY.get(player).clear());
        KillPlayer.AFTER.register(CatNecromancerReviveService::afterKill);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clearPool(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearPool(world));
    }

    private static void clearPool(World world) {
        if (world instanceof ServerWorld serverWorld) {
            CatReviveWorldComponent.KEY.get(serverWorld).clear();
        }
    }

    /**
     * The pool: every death of a killer-side player in an ACTIVE round adds one revival (StarRailExpress counts every
     * killer death; a Cat Killer's own counts too). Bookkeeping after the kill, never a protection.
     * 复活池：ACTIVE 回合中每死一名杀手方玩家就增加一次复活（StarRailExpress 统计每一名杀手的死亡；猫娘杀手自己也算）。击杀之后的
     * 记账，从不是保护。
     */
    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (victim == null || !(victim.getWorld() instanceof ServerWorld world)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && CatNecromancerRules.isKillerSide(game.getRole(victim))) {
            CatReviveWorldComponent.KEY.get(world).add();
        }
    }

    /**
     * Both sides. Client: a living Cat Necromancer's empty-main-hand click on a body in an ACTIVE round answers SUCCESS,
     * so Fabric sends the {@code interactAt} packet alone and the off hand is never used by the same click; nothing else
     * is predicted. Server: {@link #tryRevive} for the {@code interactAt} packet (the one with a hit result); the plain
     * {@code interact} packet of the same click passes.
     * 两端都会执行。客户端：ACTIVE 回合中存活的猫娘召唤师空主手点击尸体时回答 SUCCESS，于是 Fabric 只发送 {@code interactAt} 数据包，
     * 同一次点击也不会使用副手；除此之外不做预测。服务端：对 {@code interactAt} 数据包（带命中结果的那个）执行 {@link #tryRevive}；
     * 同一次点击的普通 {@code interact} 数据包放行。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body) || player.isSpectator()
                || !player.getMainHandStack().isEmpty()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!CatNecromancerRules.isCatNecromancer(game.getRole(player))) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && GameFunctions.isPlayerPlayingAndAlive(player) ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (hit == null || !(player instanceof ServerPlayerEntity user)) {
            return ActionResult.PASS;
        }
        return tryRevive(user, body);
    }

    /**
     * Server only: answers a click and, when every gate holds, sends the dead player the revival offer. PASS when the
     * click is not hers to answer; SUCCESS when an offer went out; FAIL (the click consumed, a short action-bar line,
     * never naming anything about the corpse's owner) otherwise. Nothing is spent here.
     * 仅服务端：答复一次点击，所有门槛都满足时向死者发出复活邀请。点击与她无关时为 PASS；邀请已发出为 SUCCESS；其余为 FAIL（点击被
     * 消耗，给出简短的动作栏提示，从不透露尸体主人的任何信息）。此处不花费任何东西。
     */
    public static ActionResult tryRevive(ServerPlayerEntity user, PlayerBodyEntity body) {
        return handle(user, body, false);
    }

    private static ActionResult handle(ServerPlayerEntity user, PlayerBodyEntity body, boolean accepted) {
        if (!(body.getWorld() instanceof ServerWorld world) || body.isRemoved() || user.getServerWorld() != world
                || world.getServer().getPlayerManager().getPlayer(user.getUuid()) != user) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        long now = world.getTime();
        CatNecromancerComponent state = CatNecromancerComponent.KEY.get(user);
        int cooldown = state.reviveCooldownRemaining(now);
        CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(world);
        UUID ownerId = body.getPlayerUuid();
        ServerPlayerEntity owner = ownerId == null ? null : world.getServer().getPlayerManager().getPlayer(ownerId);
        CatNecromancerRules.ReviveVerdict verdict = CatNecromancerRules.reviveVerdict(
                CatNecromancerRules.isCatNecromancer(game.getRole(user)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                SparkPlayers.isLivingParticipant(user),
                NoellesTaotieSeekerBridge.isSwallowed(user),
                ControlExpertStun.isStunned(user),
                SparkTraitsApi.isRoleSkillBlocked(user),
                cooldown <= 0,
                pool.available(),
                CatNecromancerRules.hasKillerSlot(livingKillerSide(world, game), game.getStartingKillerCount()),
                GrandWitchFearService.isPlayerFeared(user),
                CatNecromancerRules.revivableBody(
                        owner != null && owner.getServerWorld() == world,
                        ownerId != null && game.hasAnyRole(ownerId),
                        ownerId != null && game.isPlayerDead(ownerId),
                        owner != null && owner.isSpectator(),
                        user.getUuid().equals(ownerId),
                        ownerId != null && isNewestBody(world, body, ownerId),
                        SparkTraitsApi.isFakeDeathBody(body),
                        ownerId != null && HiddenBodiesWorldComponent.KEY.get(world).isHidden(ownerId),
                        owner != null && SparkTraitsApi.isLastStandDeathIntercepted(owner)));
        switch (verdict) {
            case PASS -> {
                return ActionResult.PASS;
            }
            case COOLING_DOWN -> tell(user, Text.translatable(COOLDOWN_KEY, TickTime.ceilSeconds(cooldown)));
            case NO_REVIVES -> tell(user, Text.translatable(NO_REVIVES_KEY));
            case NO_KILLER_SLOT -> tell(user, Text.translatable(NO_SLOT_KEY));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(user);
            case INVALID_BODY -> tell(user, Text.translatable(FAILED_KEY));
            case OFFER -> {
                if (owner == null) {
                    return ActionResult.FAIL;
                }
                if (accepted) {
                    // The answer can come up to 15 s after the click: the user must still be within reach of the body
                    // (the interaction range plus one block), as for the T-Virus, or nothing happens and nothing is
                    // spent. / 答复可能在点击后 15 秒内才到：与 T病毒相同，使用者必须仍在尸体的交互距离加一格之内，否则
                    // 什么也不发生，也不花费任何东西。
                    if (!user.canInteractWithEntityIn(body.getBoundingBox(), 1.0D) || !pool.spend()) {
                        return ActionResult.FAIL;
                    }
                    state.setReviveReadyTick(CatNecromancerRules.readyTickAfterRevive(now, state.reviveReadyTick()));
                    revive(user, body, owner, world, game);
                    return ActionResult.SUCCESS;
                }
                UUID token = RevivalOffers.offer(owner, consent -> {
                    if (consent) {
                        if (handle(user, body, true) != ActionResult.SUCCESS) {
                            tell(user, Text.translatable(FAILED_KEY));
                        }
                    } else {
                        user.sendMessage(Text.translatable("message.sparkdlc.revive_offer.denied"), true);
                    }
                });
                user.sendMessage(Text.translatable(token == null
                        ? "message.sparkdlc.revive_offer.unavailable" : "message.sparkdlc.revive_offer.pending"), true);
                return token == null ? ActionResult.FAIL : ActionResult.SUCCESS;
            }
        }
        return ActionResult.FAIL;
    }

    /** Living killer-side players of the world (StarRailExpress counts alive survival players). / 本世界存活的杀手方玩家。 */
    static int livingKillerSide(ServerWorld world, GameWorldComponent game) {
        int living = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (SparkPlayers.isLivingParticipant(player) && CatNecromancerRules.isKillerSide(game.getRole(player))) {
                living++;
            }
        }
        return living;
    }

    private static void revive(ServerPlayerEntity user, PlayerBodyEntity body, ServerPlayerEntity owner,
                               ServerWorld world, GameWorldComponent game) {
        UUID ownerId = owner.getUuid();
        double x = body.getX();
        double y = body.getY();
        double z = body.getZ();
        float yaw = body.getYaw();

        // Alive again, exactly like the T-Virus (and Last Stand). / 与 T病毒（及背水一战）一样恢复存活。
        ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(ownerId);
        game.sync();
        owner.setCameraEntity(owner);
        owner.changeGameMode(GameMode.ADVENTURE);
        owner.clearStatusEffects();
        owner.setHealth(owner.getMaxHealth());
        owner.setAir(owner.getMaxAir());
        owner.fallDistance = 0.0F;
        owner.teleport(world, x, y, z, Set.of(), yaw, owner.getPitch());
        owner.getInventory().clear();
        PlayerPoisonComponent.KEY.get(owner).reset();
        forgetDeathTraces(world, ownerId);

        Role catKiller = SparkDlcRoles.catKiller();
        SparkReplayApi.withRoleChangeCause(CatNecromancerRules.REVIVED_EVENT, (UUID) null,
                () -> game.addRole(owner, catKiller));
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(owner);
        try {
            // The other listeners reset their role state. / 其他监听器重置各自的身份状态。
            RoleAssigned.EVENT.invoker().assignRole(owner, catKiller);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("Cat Necromancer revive committed but a role-assignment listener failed for {}",
                    ownerId, exception);
        } finally {
            // A grant, not income: setBalance never reaches the killer team purse (KillerTeamShopMixin wraps only
            // addToBalance). / 这是发放而不是收入：setBalance 不会进入杀手团队资金（KillerTeamShopMixin 只包装 addToBalance）。
            shop.setBalance(CatKillerRules.REVIVE_BALANCE);
            shop.initializeShop(ShopUtils.getShopEntriesForPlayer(owner));
            shop.sync();
            game.sync();
        }

        body.discard();
        WatheVoiceGroups.resetPlayer(ownerId, "Unable to reset the voice chat group after a Cat Necromancer revive");

        int killers = game.getStartingKillerCount();
        ServerPlayNetworking.send(owner, new AnnounceWelcomePayload(
                catKiller.identifier().toString(),
                killers,
                Math.max(0, game.getAllPlayers().size() - killers)
        ));
        owner.sendMessage(Text.translatable(REVIVED_KEY), false);
        user.sendMessage(Text.translatable(DONE_KEY), true);
        Text line = Text.translatable(BROADCAST_KEY, roleName(SparkDlcRoles.catNecromancer()), roleName(catKiller))
                .formatted(Formatting.DARK_RED);
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.playSoundToPlayer(SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1.2F, 1.5F);
            player.sendMessage(line, true);
        }
        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", ownerId);
        GameRecordManager.recordGlobalEvent(world, CatNecromancerRules.REVIVED_EVENT, user, extra);

        // Psycho at once, for Wathe's timer × 1.1; its bat goes into a free slot of the emptied hotbar. Set after
        // RoleAssigned so no role listener resets it, and after ON_PSYCHO_START so the scaled length is the one kept.
        // 立即狂暴，时长为 Wathe 计时 × 1.1；球棒放入已清空快捷栏的空槽。在 RoleAssigned 之后设置，使职业监听器不会重置它；
        // 在 ON_PSYCHO_START 之后设置，使保留的是缩放后的时长。
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(owner);
        if (psycho.startPsycho(PsychoType.PUBLIC)) {
            psycho.setPsychoTicks(CatKillerRules.psychoTicks(GameConstants.PSYCHO_TIMER));
        } else {
            SparkDLC.LOGGER.error("Cat Necromancer revive: Wathe's psycho mode did not start for {}", ownerId);
        }
    }

    private static Text roleName(Role role) {
        return Text.translatable(RoleDisplayTextRules.roleTranslationKey(role)).withColor(role.color());
    }

    /**
     * Only the owner's newest corpse may be revived; an older one is just a leftover from an earlier death.
     * 只能复活尸体主人最新的一具尸体；更早的尸体只是之前死亡的残留。
     */
    private static boolean isNewestBody(ServerWorld world, PlayerBodyEntity body, UUID ownerId) {
        for (Entity entity : world.iterateEntities()) {
            if (entity != body
                    && entity instanceof PlayerBodyEntity other
                    && !other.isRemoved()
                    && ownerId.equals(other.getPlayerUuid())
                    && other.getDeathGameTime() > body.getDeathGameTime()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Per-owner death state keyed by UUID that would otherwise follow the revived player into its next death.
     * 按 UUID 记录、否则会跟随复活玩家进入下一次死亡的尸体状态。
     */
    private static void forgetDeathTraces(ServerWorld world, UUID ownerId) {
        HiddenBodiesWorldComponent hidden = HiddenBodiesWorldComponent.KEY.get(world);
        if (((HiddenBodiesWorldComponentAccessor) hidden).sparkdlc$getHiddenBodies().remove(ownerId)) {
            HiddenBodiesWorldComponent.KEY.sync(world);
        }
        MorphBodyDisguiseWorldComponent.KEY.get(world).clearBodyDisguise(ownerId);
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message.copy().formatted(Formatting.RED), true);
    }
}
