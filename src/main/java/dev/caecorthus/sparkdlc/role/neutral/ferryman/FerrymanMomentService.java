package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import dev.caecorthus.sparkdlc.util.MomentTitle;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 亡魂时刻: revives bodies the Ferryman already ferried (怜悯) as Lost Souls beside him, gives them an empty (spent)
 * derringer, a crowbar and a knife, and marks them for everyone with server-spawned soul-fire particles. The moment ends
 * when every Lost Soul is dead (the Ferryman dies with them), when the Ferryman is gone (the souls die with him), or
 * when nobody outside the moment is left alive (the Ferryman and the souls win, decided by {@link FerrymanWinService}).
 * Both "dies with them" kills are forced and use a trait-terminal death reason, so no protection or Last Stand
 * can veto them. Server only.
 * 亡魂时刻：把摆渡人已经摆渡（怜悯）的遗体作为迷失的灵魂在他身边复活，发给它们一把空膛（已用过的）德林加、撬棍与匕首，
 * 并由服务端在其周身生成灵魂火粒子让全场看见。所有迷失的灵魂死亡时时刻结束（摆渡人随之死亡）；摆渡人消失时灵魂随他
 * 而去；时刻之外再无存活者时，摆渡人与迷失的灵魂获胜（由 {@link FerrymanWinService} 判定）。两种“随之而去”的死亡都是
 * 强制击杀，且死因已登记为词条终结原因，任何保护或背水一战都无法否决。仅服务端。
 */
public final class FerrymanMomentService {
    private static final String START_KEY = "message.sparkdlc.ferryman.moment.start";
    private static final String SOUL_KEY = "message.sparkdlc.ferryman.moment.soul";
    private static final String DENIED_KEY = "message.sparkdlc.ferryman.moment.denied";
    private static final String LOST_KEY = "message.sparkdlc.ferryman.moment.lost";
    private static final String TITLE_KEY = "title.sparkdlc.lost_soul.warcry";

    /**
     * Replay cause for the Lost Soul role write; the Charon is its source player.
     * Lost Soul 职业写入时使用的回放原因；来源玩家为摆渡人。
     */
    public static final Identifier REVIVE_REPLAY_CAUSE = SparkDLC.id("ferryman_moment_revive");

    private static final Map<ServerWorld, Invitation> INVITATIONS = new HashMap<>();
    private static final Map<ServerPlayerEntity, StatusEffectInstance> GRANTED_VISION = new HashMap<>();
    private static boolean registered;

    private static final class Invitation {
        final ServerPlayerEntity owner;
        final int wanted;
        final Map<ServerPlayerEntity, UUID> waiting = new LinkedHashMap<>();
        final Set<UUID> accepted = new LinkedHashSet<>();
        boolean paying;
        /** Made by the no-asking path: never re-entered, so one still parked here is stale. / 免询问路径所建：不会重入，残留即过期。 */
        boolean direct;

        Invitation(ServerPlayerEntity owner, int wanted) {
            this.owner = owner;
            this.wanted = wanted;
        }
    }

    private FerrymanMomentService() {
    }

    /**
     * Installed by the optional voice-chat plugin: drops a revived soul out of every voice group, so it can never
     * keep talking in the dead channel after coming back. No-op when Simple Voice Chat is absent.
     * 由可选的语音插件安装：把复活的灵魂移出所有语音分组，避免他复活后仍在死者频道说话。没有语音模组时为空操作。
     */
    private static volatile java.util.function.Consumer<ServerPlayerEntity> voiceGroupReset = player -> {
    };

    public static void installVoiceGroupReset(java.util.function.Consumer<ServerPlayerEntity> reset) {
        voiceGroupReset = reset;
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(FerrymanMomentService::tick);
        // Round boundaries end the moment silently: Wathe already reset every player, so nobody is killed here.
        // 回合边界静默结束时刻：Wathe 已重置所有玩家，这里不再击杀任何人。
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                end(serverWorld);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                end(serverWorld);
            }
        });
        // A stopping server drops the moment without killing anyone. / 服务器停止时丢弃时刻，不击杀任何人。
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                end(world);
            }
        });
        // The traits read terminal reasons at kill time, so a Last Stand never turns "dies with them" into a revive;
        // registering at server start is early enough and idempotent (Fiend devoured / Bell toll precedent).
        // 词条在击杀时读取终结原因，背水一战因此不会把“随之而去”变成复活；服务端启动时注册即足够早且幂等
        // （与魔人被吞食、钟声的做法相同）。
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.FERRYMAN_MOMENT_LOST));
    }

    static @Nullable ShopPurchase.PurchaseResult requestPurchase(ServerPlayerEntity owner, ShopEntry entry, int index) {
        if (!FerrymanRules.MOMENT_SHOP_ENTRY_ID.equals(entry.id())) return null;
        ServerWorld world = owner.getServerWorld();
        Invitation current = INVITATIONS.get(world);
        if (current != null && current.direct) {
            // A no-asking purchase that a later shop step refused left its invitation behind: drop it and start over,
            // so this purchase counts the souls waiting now. / 免询问的购买被商店后续步骤拒绝后留下的邀约：丢弃并重新计算。
            INVITATIONS.remove(world);
            current = null;
        }
        if (current != null) {
            if (current.owner == owner && current.paying) return null;
            return ShopPurchase.PurchaseResult.deny("message.sparkdlc.revive_offer.pending");
        }
        if (!FerrymanParticipation.isActiveFerryman(owner) || FerrymanMomentWorldComponent.get(world).isActive()) {
            return ShopPurchase.PurchaseResult.deny(DENIED_KEY);
        }
        if (PlayerShopComponent.KEY.get(owner).getBalance() < entry.price()) {
            return ShopPurchase.PurchaseResult.deny("shop.error.purchase_failed");
        }
        // Decree Mage 禁止复活: the souls rise where the Charon stands, so a bound Charon cannot call them; nobody is
        // asked and nothing is charged. tryStart asks again when the answers are in.
        // 律令法师“禁止复活”：亡魂在卡戎所在处起身，因此受约束的卡戎无法召唤它们；不询问任何人，也不扣费。答复齐备后 tryStart 会再问一次。
        if (DecreeEntryGates.blocksRevival(owner, world, owner.getPos())) {
            return ShopPurchase.PurchaseResult.deny(Decrees.BLOCKED_KEY);
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var candidates = eligibleSouls(world, game, FerrymanPlayerComponent.KEY.get(owner));
        if (candidates.isEmpty()) return ShopPurchase.PurchaseResult.deny(DENIED_KEY);
        int wanted = FerrymanMomentRules.soulTarget(game.getAllPlayers().size(), candidates.size());
        Collections.shuffle(candidates);
        if (!FerrymanMomentRules.shouldAsk(FerrymanRules.soulCount(game.getAllPlayers().size()), candidates.size())) {
            // Fewer souls than bodies waiting: raise them without asking anyone (owner rule 2026-12-13). The invitation
            // carries every candidate as already accepted, so the normal start path raises them and the shop charges
            // exactly as it does after a consent.
            // 名额少于等待的遗体：不询问任何人，当场复活（所有者规则 2026-12-13）。邀约把全部候选记为已同意，因此照常由
            // 启动路径复活、由商店扣费，与同意之后的流程完全一致。
            // Same gates as an offer would apply (RevivalOffers.canAnswer): only an ACTIVE round (Wathe still counts the
            // end fade, STOPPING, as playing) and never a death FinalDeaths has sealed (the Sack Ghost's realm).
            // 与发出邀请时相同的门槛（RevivalOffers.canAnswer）：只在 ACTIVE 对局中（Wathe 仍把结算淡出 STOPPING 视为进行中），
            // 且绝不复活被 FinalDeaths 封印的死亡（麻袋鬼的领域）。
            if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return ShopPurchase.PurchaseResult.deny(DENIED_KEY);
            Invitation direct = new Invitation(owner, wanted);
            for (ServerPlayerEntity soul : candidates) {
                if (!FinalDeaths.isSealed(soul.getUuid())) direct.accepted.add(soul.getUuid());
            }
            if (direct.accepted.isEmpty()) return ShopPurchase.PurchaseResult.deny(DENIED_KEY);
            direct.paying = true;
            direct.direct = true;
            INVITATIONS.put(world, direct);
            return null;
        }
        var invite = new Invitation(owner, wanted);
        for (ServerPlayerEntity soul : candidates) {
            UUID token = RevivalOffers.offer(soul, accepted -> onReply(world, invite, soul, accepted));
            if (token != null) invite.waiting.put(soul, token);
        }
        if (invite.waiting.isEmpty()) return ShopPurchase.PurchaseResult.deny(DENIED_KEY);
        INVITATIONS.put(world, invite);
        return ShopPurchase.PurchaseResult.deny("message.sparkdlc.revive_offer.pending");
    }

    private static void onReply(ServerWorld world, Invitation invite, ServerPlayerEntity soul, boolean accepted) {
        if (INVITATIONS.get(world) != invite || invite.paying) return;
        invite.waiting.remove(soul);
        if (accepted) invite.accepted.add(soul.getUuid());
        if (invite.accepted.size() < invite.wanted && !invite.waiting.isEmpty()) return;

        invite.paying = true;
        try {
            // The last pending offers are also withdrawn (answered false) when the round leaves ACTIVE; Wathe still
            // counts STOPPING as playing, so without this gate the moment would be bought and souls raised on the
            // end screen.
            // 对局离开 ACTIVE 时，剩余的邀请也会被撤回（以 false 回调）；Wathe 仍把 STOPPING 视为进行中，没有这道门槛，
            // 时刻会在结算画面上被购买、灵魂被复活。
            if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                    || !FerrymanParticipation.isActiveFerryman(invite.owner)
                    || player(world.getServer(), invite.owner.getUuid()) != invite.owner) return;
            if (invite.accepted.isEmpty()) {
                invite.owner.sendMessage(Text.translatable("message.sparkdlc.revive_offer.denied"), true);
                return;
            }
            // Resume the normal purchase after consent, so Wathe rechecks stock, price and shop restrictions.
            // 同意后重新走原商店流程，由 Wathe 再次核对库存、价格和购买限制。
            var entries = ShopUtils.getShopEntriesForPlayer(invite.owner);
            for (int i = 0; i < entries.size(); i++) {
                if (FerrymanRules.MOMENT_SHOP_ENTRY_ID.equals(entries.get(i).id())) {
                    PlayerShopComponent.KEY.get(invite.owner).tryBuy(i);
                    break;
                }
            }
        } finally {
            cancelInvitations(world);
        }
    }

    private static void cancelInvitations(ServerWorld world) {
        Invitation invite = INVITATIONS.remove(world);
        if (invite != null) invite.waiting.forEach(RevivalOffers::cancel);
    }

    /** Shop predicate: true means the purchase went through. / 商店谓词：返回 true 表示购买完成。 */
    static boolean tryStart(net.minecraft.entity.player.PlayerEntity buyer) {
        if (!(buyer instanceof ServerPlayerEntity ferryman) || !FerrymanParticipation.isActiveFerryman(ferryman)) {
            return false;
        }
        ServerWorld world = ferryman.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
        FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(ferryman);
        List<ServerPlayerEntity> eligible = eligibleSouls(world, game, component);
        if (!FerrymanMomentRules.canStart(moment.isActive(), eligible.size())) {
            ferryman.sendMessage(Text.translatable(DENIED_KEY), true);
            return false;
        }
        Invitation invite = INVITATIONS.get(world);
        if (invite == null || !invite.paying || invite.owner != ferryman) return false;
        // Decree Mage 禁止复活, asked again now that the answers are in (the domain may have opened meanwhile): the
        // purchase is refused, so nothing is charged and no soul rises.
        // 律令法师“禁止复活”，答复齐备后再问一次（期间领域可能已出现）：购买被拒绝，因此不扣费，也没有亡魂起身。
        if (DecreeEntryGates.refuseRevival(ferryman, world, ferryman.getPos())) {
            return false;
        }
        eligible.removeIf(soul -> !invite.accepted.contains(soul.getUuid()) || FinalDeaths.isSealed(soul.getUuid()));
        // Raise in the invitation's order (the shuffle, or the order of consent), not the order of ferrying.
        // 按邀约的顺序复活（洗牌结果或同意的先后），而不是摆渡的先后。
        List<UUID> consentOrder = new ArrayList<>(invite.accepted);
        eligible.sort(java.util.Comparator.comparingInt(soul -> consentOrder.indexOf(soul.getUuid())));
        int wanted = invite.wanted;
        Set<UUID> revived = new LinkedHashSet<>();
        for (ServerPlayerEntity soul : eligible) {
            if (revived.size() >= wanted) {
                break;
            }
            if (reviveAsSoul(soul, ferryman, game, component)) {
                revived.add(soul.getUuid());
            }
        }
        if (revived.isEmpty()) {
            // Nothing came back (Wathe's dead set unreachable): refuse the purchase so nothing is charged, and never
            // start a moment that would kill the Charon for a revival failure.
            // 没有任何灵魂复活（Wathe 死者集合不可达）：拒绝购买、不扣费，也绝不开启一个会因复活失败而处死摆渡人的时刻。
            SparkDLC.LOGGER.warn("Charon moment: no Lost Soul came back; the purchase is refused");
            ferryman.sendMessage(Text.translatable(DENIED_KEY), true);
            INVITATIONS.remove(world);
            return false;
        }
        moment.start(ferryman.getUuid(), revived);
        grantNightVision(ferryman);
        FerrymanCarriageLights.start(world, ferryman.getBlockPos());
        Text message = Text.translatable(START_KEY, revived.size());
        broadcast(world, message);
        Text title = Text.translatable("title.sparkdlc.ferryman.moment").formatted(Formatting.DARK_AQUA, Formatting.BOLD);
        Text order = Text.translatable(TITLE_KEY).formatted(Formatting.RED);
        for (ServerPlayerEntity player : world.getPlayers()) {
            MomentTitle.show(player, title, revived.contains(player.getUuid()) ? order : message);
        }
        // The invitation has done its work (answered, or invented for the no-asking path): drop it, or the next
        // purchase would be refused as "pending" for the rest of the round.
        // 邀约已完成使命（已答复，或为免询问路径虚构的那份）：移除它，否则本局之后的购买都会以“等待中”被拒绝。
        INVITATIONS.remove(world);
        return true;
    }

    /**
     * Online players that {@link FerrymanMomentRules#isEligibleSoul} accepts: ferried by this Charon while the body it
     * ferried is still on the field, a round participant Wathe holds dead, not a Charon, no Last Stand trait holding the
     * death, not an active Wraith. A ferried body that is gone drops its 怜悯 mark here, so neither the HUD nor the
     * client highlight outlives the corpse; who rises among the survivors is still decided by the invitation shuffle.
     * {@link FerrymanMomentRules#isEligibleSoul} 接受的在线玩家：被本摆渡人摆渡、且它摆渡的那具遗体仍在场上，Wathe 记为
     * 死亡的本局参与者、不是摆渡人、死亡未被背水一战词条持有、不是活跃冤魂。已消失的遗体在这里顺手去掉「怜悯」标记，HUD 与
     * 客户端高亮因此不会比尸体活得更久；在活着的人里谁起身仍由邀约的洗牌决定。
     */
    static List<ServerPlayerEntity> eligibleSouls(ServerWorld world, GameWorldComponent game,
                                                  FerrymanPlayerComponent component) {
        List<ServerPlayerEntity> eligible = new ArrayList<>();
        for (UUID owner : component.ferriedOwners()) {
            if (!FerrymanBodies.isFerriedBodyOnField(world, component.ferriedBody(owner), owner)) {
                // The corpse is gone (bagged, eaten, revived away, discarded): the soul goes with it, and older marks
                // that never carried a corpse id are dropped here too.
                // 遗体没了（装袋、被吃、被别的复活消耗、被丢弃）：灵魂随遗体一起没了；从未记录过尸体 id 的旧标记也在
                // 这里一并清掉。
                component.removeFerried(owner);
                continue;
            }
            // Online and in the Charon's world: the body is checked in this world, and reviveAsSoul checks it again in
            // the soul's own world, so the two must be the same one.
            // 在线且与卡戎同一世界：遗体在这个世界里校验，reviveAsSoul 又在灵魂自己的世界里再校验一次，两者必须是同一个世界。
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(owner);
            if (player == null || player.getServerWorld() != world) {
                continue;
            }
            if (FerrymanMomentRules.isEligibleSoul(
                    true,
                    true,
                    game.hasAnyRole(owner),
                    game.isPlayerDead(owner),
                    FerrymanParticipation.isFerryman(player),
                    SparkTraitsApi.isLastStandDeathIntercepted(player),
                    WraithStateService.isActive(player))) {
                eligible.add(player);
            }
        }
        return eligible;
    }

    /**
     * Brings one ferried player back as a Lost Soul and returns whether Wathe now reports it alive. Nothing about the
     * player is touched until Wathe's dead flag is really gone, so a failed revival leaves the corpse exactly as it was.
     * 把一名已摆渡的玩家作为迷失的灵魂带回，并返回 Wathe 是否已报告其存活。在 Wathe 的死亡标记确实消失之前不改动该玩家
     * 的任何状态，因此复活失败时遗体保持原样。
     */
    private static boolean reviveAsSoul(ServerPlayerEntity soul, ServerPlayerEntity ferryman, GameWorldComponent game,
                                        FerrymanPlayerComponent component) {
        ServerWorld world = soul.getServerWorld();
        UUID soulId = soul.getUuid();
        // The invitation was answered a moment ago and the purchase was replayed since: the corpse this soul was raised
        // from must still be there. A body destroyed in that gap leaves the soul dead and refuses the purchase.
        // 邀约是刚才答的，之后又重放了一次购买：这名灵魂所在的那具遗体必须还在。间隙里被毁掉的遗体让它保持死亡，并让这次
        // 购买被拒绝。
        if (!FerrymanBodies.isFerriedBodyOnField(world, component.ferriedBody(soulId), soulId)) {
            return false;
        }
        // Wathe's killPlayer both switches the player to spectator and records the uuid in the world component's dead
        // set, and that set has no public removal. While it holds the uuid, Wathe treats the player as dead and its own
        // tick puts them back into spectator, so it must be cleared first; once it is gone (and the role is set) Wathe
        // treats the soul as alive at once, with no grace or re-assertion needed.
        // Wathe 的 killPlayer 既把玩家切成旁观，又把 uuid 记进世界组件的死者集合，而该集合没有公开的移除方法。只要集合里
        // 还有该 uuid，Wathe 就把玩家当作死人，并由自身 tick 切回旁观，因此必须先清掉；清除（并写入职业）之后 Wathe 立即
        // 视灵魂为存活，无需宽限或反复施加。
        if (!clearDeadFlag(game, soul)) {
            return false;
        }
        SparkReplayApi.withRoleChangeCause(REVIVE_REPLAY_CAUSE, ferryman,
                () -> game.addRole(soul, SparkDlcRoles.lostSoul()));
        game.sync();
        // Owner rule 2026-12-13: a Lost Soul always carries 立场坚定. The role's trait rule ran with the round's
        // planning, which is long past for a soul written here, so the trait is granted at the moment of rising.
        // 所有者规则 2026-12-13：迷失的灵魂固定自带立场坚定。该职业的词条规则在本局规划时就已跑过，而灵魂是在这里才写入的，
        // 因此在起身这一刻补上词条。
        FerrymanTraits.ensureStandsFirm(soul);
        if (!GameFunctions.isPlayerPlayingAndAlive(soul)) {
            // Defensive: the round left its running state under us. Put the death back and report the failure.
            // 防御：对局在此期间离开了运行状态。恢复死亡标记并报告失败。
            game.markPlayerDead(soulId);
            game.sync();
            return false;
        }
        // A risen soul is no longer a ferried corpse: its next body is ferried, paid and marked afresh.
        // 复活的灵魂不再是已摆渡的尸体：它的下一具遗体重新计入摆渡、报酬与标记。
        component.removeFerried(soulId);

        // Body restore like the Last Stand trait's and the T-Virus revive's: ADVENTURE (Wathe's round
        // mode, so souls cannot break the train), full health, air and food, no fall distance, own camera.
        // The three stay separate because they differ: Last Stand restores the saved effects and invulnerability and
        // leaves food and fall distance alone; the T-Virus leaves food and velocity alone.
        // 与背水一战词条、T 病毒复活类似的身体复原：冒险模式（Wathe 的对局模式，灵魂因此不能破坏
        // 列车）、满血、满氧气与饱食度、清除摔落距离、视角回到自身。三者各自保留，因为并不相同：背水一战恢复保存的
        // 效果与无敌状态，不改饱食度与摔落距离；T 病毒不改饱食度与速度。
        soul.setCameraEntity(soul);
        soul.changeGameMode(GameMode.ADVENTURE);
        soul.clearStatusEffects();
        grantNightVision(soul);
        soul.setHealth(soul.getMaxHealth());
        soul.setAir(soul.getMaxAir());
        soul.getHungerManager().setFoodLevel(20);
        soul.fallDistance = 0.0F;
        soul.teleport(world, ferryman.getX(), ferryman.getY(), ferryman.getZ(), Set.of(),
                ferryman.getYaw(), 0.0F);
        soul.setVelocity(Vec3d.ZERO);
        soul.velocityModified = true;
        // A Lost Soul keeps nothing from its old life: the whole inventory, the cursor stack and any dropped-loadout
        // leftovers go first, then the role's own kit is issued.
        // 迷失的灵魂不带走生前任何东西：先清空整个物品栏、光标上的物品以及残留，再发放本职业的套装。
        clearInventory(soul);
        soul.getInventory().insertStack(emptyDerringer());
        soul.getInventory().insertStack(new ItemStack(WatheItems.CROWBAR));
        soul.getInventory().insertStack(new ItemStack(WatheItems.KNIFE));
        soul.getInventory().markDirty();
        soul.currentScreenHandler.sendContentUpdates();
        discardBodies(world, soulId);
        // Out of every voice group: a revived soul must not keep the dead channel it was moved into on death.
        // 退出所有语音分组：复活的灵魂不能继续留在死亡时被挪进的死者频道。
        try {
            voiceGroupReset.accept(soul);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.warn("Charon moment: could not drop {} from its voice group",
                    soul.getGameProfile().getName(), exception);
        }
        soul.sendMessage(Text.translatable(SOUL_KEY), false);
        return true;
    }

    /**
     * The design's "derringer with no rounds": Wathe's derringer is loaded unless {@code USED} is true, so the soul's
     * copy is issued spent (Knight precedent). Wathe's own reload-on-kill rule is left untouched.
     * 设计中的“没有子弹的德林加”：Wathe 的德林加在 {@code USED} 不为 true 时是上膛的，因此灵魂拿到的是已用过的一把
     * （骑士先例）。Wathe 自身的击杀后装填规则保持不变。
     */
    static ItemStack emptyDerringer() {
        ItemStack derringer = new ItemStack(WatheItems.DERRINGER);
        derringer.set(WatheDataComponentTypes.USED, true);
        return derringer;
    }

    /**
     * Removes the player from Wathe's per-round dead set through the mod's one accessor on it (as the T-Virus revive and
     * Last Stand do; the accessor mixin is required, so a renamed field fails at start-up instead of here). Success
     * means Wathe itself no longer reports the player dead.
     * 通过本模组在该集合上唯一的访问器移除 Wathe 本局的死者记录（与 T病毒复活、背水一战相同；访问器 mixin 是必需的，字段改名会在
     * 启动时失败，而不是在这里）。只有 Wathe 自己不再报告该玩家死亡时才算成功。
     */
    private static boolean clearDeadFlag(GameWorldComponent game, ServerPlayerEntity soul) {
        ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(soul.getUuid());
        return !game.isPlayerDead(soul.getUuid());
    }

    private static void discardBodies(ServerWorld world, UUID owner) {
        List<Entity> bodies = new ArrayList<>();
        for (Entity entity : world.iterateEntities()) {
            if (entity instanceof PlayerBodyEntity body && owner.equals(body.getPlayerUuid())) {
                bodies.add(body);
            }
        }
        bodies.forEach(Entity::discard);
    }

    /**
     * Empties every slot the player owns: main inventory, hotbar, armour, off hand and the cursor stack, as vanilla
     * {@code /clear} does, so nothing from the old life survives into the Lost Soul.
     * 清空玩家所有槽位：主背包、快捷栏、护甲、副手与光标，行为同原版 {@code /clear}，让生前物品一件都留不进迷失的灵魂。
     */
    private static void clearInventory(ServerPlayerEntity soul) {
        soul.getInventory().clear();
        soul.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        soul.playerScreenHandler.setCursorStack(ItemStack.EMPTY);
        soul.currentScreenHandler.sendContentUpdates();
        soul.playerScreenHandler.onContentChanged(soul.getInventory());
    }

    private static void tick(MinecraftServer server) {
        long now = server.getOverworld().getTime();
        for (ServerWorld world : server.getWorlds()) {
            FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
            Invitation invite = INVITATIONS.get(world);
            if (invite != null && (player(server, invite.owner.getUuid()) != invite.owner
                    || !FerrymanParticipation.isActiveFerryman(invite.owner))) cancelInvitations(world);
            if (!moment.isActive()) continue;
            ServerPlayerEntity owner = player(server, moment.owner());
            boolean ownerActive = owner != null && FerrymanParticipation.isActiveFerryman(owner);
            if (ownerActive) grantNightVision(owner);
            int soulsAlive = ownerActive ? pruneFallenSouls(server, moment) : 0;
            switch (FerrymanMomentRules.tickAction(ownerActive, moment.soulsEverAlive(), soulsAlive)) {
                case END_WITH_SOULS ->
                        // The Charon is gone (dead, offline or re-roled): every Lost Soul goes with him (owner spec).
                        // 卡戎不在了（死亡、离线或换了职业）：所有迷失的灵魂随他一同消亡（所有者设定）。
                        endWithSouls(world, moment);
                case END_WITHOUT_DEATH -> {
                    // No soul was ever verified alive: a revival failure, not a loss, so the Charon is not killed.
                    // 没有任何灵魂被确认复活：这是复活失败而不是战败，因此不处死摆渡人。
                    SparkDLC.LOGGER.warn("Charon moment: no Lost Soul came back; ending the moment without a death");
                    end(world);
                }
                case CHARON_FOLLOWS -> {
                    // Every Lost Soul is down: the Charon follows them, forced so no protection can veto it.
                    // 迷失的灵魂全部倒下：摆渡人随之而去，强制执行，任何保护都无法否决。
                    broadcast(world, Text.translatable(LOST_KEY));
                    clearMoment(world, moment);
                    GameFunctions.killPlayer(owner, false, null, SparkDlcDeathReasons.FERRYMAN_MOMENT_LOST, true);
                }
                case CONTINUE ->
                        // The win itself is decided by FerrymanWinService on the win-condition phase.
                        // 胜负本身由 FerrymanWinService 在胜负判定阶段决定。
                        spawnSoulParticles(world, server, moment, now);
            }
        }
    }

    /**
     * Drops every soul Wathe no longer reports alive (dead or offline) and returns how many remain. A swallowed soul or
     * a Rift Gate occupant is alive in Wathe and stays.
     * 移除 Wathe 不再报告存活（死亡或离线）的灵魂，并返回剩余数量。被吞下的灵魂或传送门占位者在 Wathe 中仍存活，因此保留。
     */
    private static int pruneFallenSouls(MinecraftServer server, FerrymanMomentWorldComponent moment) {
        int alive = 0;
        for (UUID soulId : moment.souls()) {
            ServerPlayerEntity soul = player(server, soulId);
            if (FerrymanMomentRules.isSoulAlive(soul)) {
                grantNightVision(soul);
                alive++;
            } else {
                revokeNightVision(server, soulId);
                moment.removeSoul(soulId);
            }
        }
        return alive;
    }

    /**
     * Blue soul flames rise around every living, visible Lost Soul, every third tick: the lobby reads the threat from
     * the particles. Server side, so every client sees the same thing. An alive spectator (swallowed, inside a Rift
     * Gate) gets none, so the flames never give its hidden position away.
     * 每三 tick 在每名存活且可见的迷失灵魂周身升起蓝色灵魂火焰：全场从粒子读出威胁。由服务端发出，因此每个客户端看到的
     * 一致。存活的旁观者（被吞下、在传送门内）不生成粒子，火焰绝不会暴露其隐藏位置。
     */
    private static void spawnSoulParticles(ServerWorld world, MinecraftServer server, FerrymanMomentWorldComponent moment,
                                           long now) {
        if (now % 3L != 0L) {
            return;
        }
        for (UUID soulId : moment.souls()) {
            ServerPlayerEntity soul = player(server, soulId);
            if (!FerrymanMomentRules.isSoulAlive(soul) || soul.isSpectator() || soul.getServerWorld() != world) {
                continue;
            }
            world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    soul.getX(), soul.getY() + 1.1, soul.getZ(),
                    8, 0.45, 0.75, 0.45, 0.01);
        }
    }

    private static @Nullable ServerPlayerEntity player(MinecraftServer server, @Nullable UUID id) {
        return id == null ? null : server.getPlayerManager().getPlayer(id);
    }

    /** Ends the moment without killing anyone (round boundary, server stop). / 结束时刻且不击杀任何人（回合边界、停服）。 */
    public static void end(ServerWorld world) {
        cancelInvitations(world);
        clearMoment(world, FerrymanMomentWorldComponent.get(world));
    }

    /**
     * The moment ends because the Charon is gone: every Lost Soul Wathe still reports alive (swallowed ones included)
     * is killed with a forced, trait-terminal death, then the state is cleared. The names are copied before the
     * state is cleared, and the state is cleared before the kills so a re-entrant win check sees no moment.
     * 时刻因卡戎消失而结束：Wathe 仍报告存活的每一名迷失灵魂（包括被吞下的）都以强制、词条终结的死因被杀死，然后
     * 清空状态。名单在清空前复制；清空发生在击杀之前，因此重入的胜负判定看不到时刻。
     */
    public static void endWithSouls(ServerWorld world, FerrymanMomentWorldComponent moment) {
        Set<UUID> souls = moment.souls();
        clearMoment(world, moment);
        MinecraftServer server = world.getServer();
        for (UUID soulId : souls) {
            ServerPlayerEntity soul = player(server, soulId);
            if (FerrymanMomentRules.isSoulAlive(soul)) {
                GameFunctions.killPlayer(soul, false, null, SparkDlcDeathReasons.FERRYMAN_MOMENT_LOST, true);
            }
        }
    }

    private static void grantNightVision(ServerPlayerEntity player) {
        StatusEffectInstance effect = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (effect == null || !effect.isInfinite()) {
            int amplifier = effect == null ? 0 : effect.getAmplifier();
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, -1, amplifier, false, false, false));
            GRANTED_VISION.put(player, player.getStatusEffect(StatusEffects.NIGHT_VISION));
        }
    }

    private static void clearMoment(ServerWorld world, FerrymanMomentWorldComponent moment) {
        var server = world.getServer();
        if (moment.owner() != null) revokeNightVision(server, moment.owner());
        for (UUID soul : moment.souls()) revokeNightVision(server, soul);
        moment.clear();
    }

    private static void revokeNightVision(MinecraftServer server, UUID id) {
        GRANTED_VISION.entrySet().removeIf(entry -> {
            ServerPlayerEntity player = entry.getKey();
            if (player.getServer() != server || !player.getUuid().equals(id)) return false;
            if (entry.getValue() != null && player.getStatusEffect(StatusEffects.NIGHT_VISION) == entry.getValue()) {
                player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            }
            return true;
        });
    }

    private static void broadcast(ServerWorld world, Text message) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(message, false);
        }
    }
}
