package dev.caecorthus.sparkdlc.item.staticrope;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.compat.tacz.TaczCrawlControl;
import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Server side of the static rope gear (owner 2026-12-04):
 * <ul>
 *   <li>the power ascender (动力爬绳器): a free round-start kit item of every effective killer, that is every killer
 *   without Conscience and every Impostor ({@link SparkTraitsApi#isEffectiveKiller}); {@link #toggle} clips the holder
 *   onto the nearest rope or lets go, and the server tick lets go of a clipped player whose rope or state no longer
 *   allows it or who no longer carries an ascender (in any slot: it need not stay in a hand);</li>
 *   <li>the static rope deployer (包芯静力绳放置器): a 25-coin TOOL row appended to the final shop list of every killer
 *   by original role, Conscience killers excepted ({@link #appendToFinalEntries}); {@link #throwRope} and
 *   {@link #plant} make the rope entity.</li>
 * </ul>
 * Who may use either item is the grappling hook's rule ({@link NinjaGrappleService#mayGrapple} and
 * {@link NinjaGrappleService#isHeld}), so a stunned, swallowed or controlled body is never moved by a rope either.
 * The clipped set is server-thread state keyed by player; it is cleared on role reset, round start and end,
 * disconnect and server stop. The owner's client drives the climb itself on the S2C {@link StaticRopeAscenderS2CPayload}.
 * A clipped player cannot use TACZ Refabricated's prone position ({@link TaczCrawlControl}, owner 2026-12-05).
 * 静力绳装备的服务端（所有者 2026-12-04）：动力爬绳器是每名有效杀手（即不带善良的杀手与所有内鬼，
 * {@link SparkTraitsApi#isEffectiveKiller}）的免费开局套件物品；{@link #toggle} 把持有者扣上最近的绳索或松开，服务端每刻检查，
 * 绳索或状态不再允许、或身上（任意格子，不必在手上）不再带有爬绳器时松开扣绳玩家。包芯静力绳放置器是追加在每名原始职业为杀手的玩家（带善良的杀手除外）最终商店列表末尾的
 * 25 金币工具条目（{@link #appendToFinalEntries}）；{@link #throwRope} 与 {@link #plant} 生成绳索实体。两件物品的使用资格沿用
 * 钩爪的规则（{@link NinjaGrappleService#mayGrapple} 与 {@link NinjaGrappleService#isHeld}），因此被眩晕、吞下或控制的身体同样
 * 不会被绳索移动。扣绳集合是按玩家记录的服务端线程状态，在职业重置、开局与结束、断线和停服时清空。本人客户端依据 S2C
 * {@link StaticRopeAscenderS2CPayload} 自行驱动攀爬。扣绳玩家不能使用 TACZ Refabricated 的趴下（{@link TaczCrawlControl}，
 * 所有者 2026-12-05）。
 */
public final class StaticRopeService {
    private static final Map<UUID, Integer> CLIPPED = new ConcurrentHashMap<>();
    /** Shops whose rows appear mid-round; see {@link #registerLateRows}. / 会在局中出现条目的商店；见 {@link #registerLateRows}。 */
    private static final CopyOnWriteArrayList<LateRows> LATE_ROWS = new CopyOnWriteArrayList<>();
    /** Killer shops that never sell the deployer; see {@link #registerExclusion}. / 永不出售放置器的杀手商店；见 {@link #registerExclusion}。 */
    private static final CopyOnWriteArrayList<Predicate<PlayerEntity>> EXCLUSIONS = new CopyOnWriteArrayList<>();

    private record LateRows(Predicate<PlayerEntity> shop, Set<String> entryIds) {
    }

    private StaticRopeService() {
    }

    /** The S2C payload type; called from the packet hub. / S2C 数据包类型；由数据包注册中心调用。 */
    public static void registerPayloads() {
        PayloadTypeRegistry.playS2C().register(StaticRopeAscenderS2CPayload.ID, StaticRopeAscenderS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StaticRopeReleaseC2SPayload.ID, StaticRopeReleaseC2SPayload.CODEC);
    }

    /** Listeners: clip upkeep, kit grant, round and player cleanup. / 监听器：扣绳维护、套件发放、对局与玩家清理。 */
    public static void register() {
        ServerTickEvents.START_SERVER_TICK.register(StaticRopeService::standClippedUp);
        ServerTickEvents.END_SERVER_TICK.register(StaticRopeService::tickClipped);
        // The client lets go at the top or the bottom of the climb; the boost up is the client's own movement.
        // 客户端在攀爬顶端或底部自行松开；向上的助推是客户端自身的移动。
        ServerPlayNetworking.registerGlobalReceiver(StaticRopeReleaseC2SPayload.ID,
                (payload, context) -> context.server().execute(() -> releaseByClient(context.player())));
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearWorld(serverWorld);
                grantStarterAscenders(serverWorld, game);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearWorld(serverWorld);
            }
        });
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                release(serverPlayer, false);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CLIPPED.remove(handler.player.getUuid()));
        // A respawned or travelling player is a new body or in another world: its client must forget the old rope id,
        // which there could name an unrelated entity. / 重生或换世界的玩家是新身体或身处另一个世界：其客户端必须忘掉旧的
        // 绳索 id，那里同一个 id 可能指向无关的实体。
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> release(newPlayer, false));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                release(player, false));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CLIPPED.clear());
    }

    /** Whether the server holds {@code player} on a rope. Server thread. / 服务端是否把 {@code player} 挂在绳上。服务端线程。 */
    public static boolean isClipped(PlayerEntity player) {
        return player != null && CLIPPED.containsKey(player.getUuid());
    }

    // ------------------------------------------------------------------ power ascender / 动力爬绳器

    /**
     * Right-click with the ascender: lets go when clipped, otherwise clips onto the nearest deployed rope in reach
     * ({@link StaticRopeRules#canClipOn}). Returns whether anything happened; a successful toggle starts a short
     * cooldown so a held use key does not clip on and off.
     * 手持爬绳器右键：已扣绳时松开，否则扣上可够到的最近一根已放置的绳索（{@link StaticRopeRules#canClipOn}）。返回是否发生了变化；
     * 成功切换后开始一个短冷却，按住使用键不会反复扣上松开。
     */
    static boolean toggle(ServerPlayerEntity player, ItemStack stack) {
        if (isClipped(player)) {
            release(player, true);
            startToggleCooldown(player, stack);
            return true;
        }
        if (!mayUse(player)) {
            return false;
        }
        StaticRopeEntity rope = nearestRope(player);
        if (rope == null) {
            player.sendMessage(Text.translatable("message.sparkdlc.power_ascender.no_rope"), true);
            return false;
        }
        CLIPPED.put(player.getUuid(), rope.getId());
        ServerPlayNetworking.send(player, new StaticRopeAscenderS2CPayload(rope.getId()));
        player.fallDistance = 0.0F;
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), SoundCategory.PLAYERS, 1.0F, 1.2F);
        startToggleCooldown(player, stack);
        return true;
    }

    private static StaticRopeEntity nearestRope(ServerPlayerEntity player) {
        double radius = StaticRopeRules.ATTACH_RADIUS + 0.5;
        // A rope's entity sits at its top, up to a full rope above the player. / 绳索实体位于绳顶，最多在玩家上方一整根绳长处。
        List<StaticRopeEntity> ropes = player.getServerWorld().getEntitiesByClass(StaticRopeEntity.class,
                player.getBoundingBox().expand(radius, StaticRopeRules.ATTACH_VERTICAL_SLACK + 1.0, radius)
                        .stretch(0.0, StaticRopeRules.MAX_ROPE_LENGTH + 1.0, 0.0),
                rope -> rope.isDeployed() && !rope.isRemoved() && StaticRopeRules.canClipOn(
                        player.getPos(), player.getHeight(), rope.getRopeTop(), rope.getRopeLength()));
        StaticRopeEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (StaticRopeEntity rope : ropes) {
            double distance = StaticRopeRules.horizontalDistanceToAxis(player.getPos(), rope.getRopeTop());
            if (distance < best) {
                best = distance;
                nearest = rope;
            }
        }
        return nearest;
    }

    private static void startToggleCooldown(ServerPlayerEntity player, ItemStack stack) {
        // Exact, past the trait cooldown modifiers: this is input debounce, not an item cooldown to tune.
        // 精确写入，越过词条冷却倍率：这是输入防抖，不是可调的物品冷却。
        SparkTraitsApi.setExactItemCooldownRemaining(player, stack.getItem(), StaticRopeRules.TOGGLE_COOLDOWN_TICKS);
    }

    private static void releaseByClient(ServerPlayerEntity player) {
        if (!isClipped(player)) {
            return;
        }
        release(player, true);
        SparkTraitsApi.setExactItemCooldownRemaining(player, SparkDlcItems.powerAscender(),
                StaticRopeRules.TOGGLE_COOLDOWN_TICKS);
    }

    /**
     * Lets go of {@code player} if clipped, telling its client; {@code audible} plays the release click.
     * 若 {@code player} 已扣绳则松开并通知其客户端；{@code audible} 时播放松开的声音。
     */
    public static void release(ServerPlayerEntity player, boolean audible) {
        if (CLIPPED.remove(player.getUuid()) == null) {
            return;
        }
        // The fall is counted from where the player lets go, not from where it clipped on.
        // 摔落距离从松开处起算，而不是从扣上处起算。
        player.fallDistance = 0.0F;
        if (player.networkHandler != null && !player.isDisconnected()) {
            ServerPlayNetworking.send(player, new StaticRopeAscenderS2CPayload(StaticRopeAscenderS2CPayload.NONE));
        }
        if (audible) {
            player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BLOCK_CHAIN_BREAK, SoundCategory.PLAYERS, 0.8F, 1.3F);
        }
    }

    private static void tickClipped(MinecraftServer server) {
        if (CLIPPED.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Integer>> it = CLIPPED.entrySet().iterator();
        List<ServerPlayerEntity> toRelease = new ArrayList<>();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            if (!stillClipped(player, entry.getValue())) {
                toRelease.add(player);
                continue;
            }
            // A hanging or sliding player never collects fall distance. / 挂在绳上或滑动的玩家不累计摔落距离。
            player.fallDistance = 0.0F;
            // A crawl request handled in the middle of this tick; see standClippedUp. / 本刻中途处理的趴下请求；见 standClippedUp。
            TaczCrawlControl.stop(player);
        }
        for (ServerPlayerEntity player : toRelease) {
            release(player, false);
        }
    }

    /**
     * No TACZ prone position on the rope (owner 2026-12-05, no message on purpose): every clipped player's TACZ crawl
     * is ended at the start of the server tick. A client's packets (the right click that clips on, TACZ's crawl
     * request) are handled between ticks, so a crawl that was on when the player clipped on, or that is asked for
     * while clipped, is gone before the player's own tick could put it in the swimming pose; {@link #tickClipped}
     * repeats it at the end of the tick for a request handled mid-tick. The owner's client refuses the key itself
     * ({@code TaczLocalPlayerCrawlMixin}); this is the server's own rule. TACZ already refuses a crawl off the ground,
     * which is where the rope keeps a steered player, so this matters for the ticks the client is not steering yet.
     * 绳上不能使用 TACZ 的趴下（所有者 2026-12-05，有意不给提示）：每个服务端刻开始时结束所有扣绳玩家的 TACZ 趴下。客户端的数据包
     * （扣绳的右键、TACZ 的趴下请求）在两刻之间处理，因此扣绳时已有的趴下或扣绳期间请求的趴下，会在玩家自身的 tick 把它变成游泳姿态
     * 之前被取消；{@link #tickClipped} 在刻末再执行一次，处理在刻中途到达的请求。玩家本人的客户端会自行拒绝按键
     * （{@code TaczLocalPlayerCrawlMixin}）；这里是服务端自己的规则。TACZ 本就拒绝离地趴下，而绳索让被驱动的玩家始终离地，
     * 所以这条规则作用于客户端尚未开始驱动的那几刻。
     */
    private static void standClippedUp(MinecraftServer server) {
        if (CLIPPED.isEmpty()) {
            return;
        }
        for (UUID uuid : CLIPPED.keySet()) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player != null) {
                TaczCrawlControl.stop(player);
            }
        }
    }

    private static boolean stillClipped(ServerPlayerEntity player, int ropeId) {
        return player.getServerWorld().getEntityById(ropeId) instanceof StaticRopeEntity rope
                && !rope.isRemoved()
                && rope.isDeployed()
                && mayUse(player)
                && hasAscender(player)
                && !StaticRopeRules.hasDriftedOff(player.getPos(), player.getHeight(), rope.getRopeTop(),
                rope.getRopeLength());
    }

    /**
     * One free ascender per effective killer per round, from {@code ON_FINISH_INITIALIZE} like the Impostor's pry tool:
     * roles and traits are final there and the round is not ACTIVE yet.
     * 每名有效杀手每局免费一个爬绳器，与内鬼撬锁工具一样在 {@code ON_FINISH_INITIALIZE} 发放：此时身份与词条已确定，对局尚未进入
     * ACTIVE。
     */
    private static void grantStarterAscenders(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            grantStarterAscender(player, game);
        }
    }

    /**
     * Issue the killer kit once roles and traits are final, at round start or after a mid-round conversion.
     * 开局或局中转职后，等身份与词条确定再发放杀手的动力爬绳器。
     */
    public static void grantStarterAscender(ServerPlayerEntity player, GameWorldComponent game) {
        if (game.hasAnyRole(player)
                && SparkTraitsApi.isEffectiveKiller(game.getRole(player), player)
                && !hasAscender(player)
                && !player.currentScreenHandler.getCursorStack().isOf(SparkDlcItems.powerAscender())) {
            player.giveItemStack(new ItemStack(SparkDlcItems.powerAscender()));
        }
    }

    /**
     * Whether the player carries an ascender anywhere in its inventory (hands included). A clipped player stays on the
     * rope with the ascender in any slot (owner 2026-12-05), so it may hold and use other items while hanging; dropping,
     * storing or losing the last one lets go.
     * 玩家背包任意位置（含双手）是否带有爬绳器。扣绳玩家的爬绳器放在任意格子都能继续挂在绳上（所有者 2026-12-05），因此悬挂时可以
     * 拿着并使用其他物品；丢掉、存放或失去最后一个爬绳器即松开。
     */
    private static boolean hasAscender(ServerPlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.powerAscender())) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ static rope deployer / 包芯静力绳放置器

    /** Throws a deployer from the player's eyes. / 从玩家眼部投出放置器。 */
    static boolean throwRope(ServerPlayerEntity player, ItemStack stack) {
        if (!mayUse(player)) {
            return false;
        }
        ServerWorld world = player.getServerWorld();
        world.spawnEntity(StaticRopeEntity.thrown(world, player));
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.6F, 0.6F);
        spend(player, stack);
        return true;
    }

    /**
     * Plants the core in the clicked block face at {@code hitPos}; the rope top is one block forward along the user's
     * horizontal facing (shorter if a block is in the way) and the rope hangs from there. Refused, the deployer kept,
     * on an invisible map wall or when less than {@link StaticRopeRules#MIN_PLANTED_ROPE_LENGTH} of rope would hang.
     * 把钢芯插进所点方块面上的 {@code hitPos}；绳顶位于沿使用者水平朝向向前一格处（有方块阻挡时更短），绳索从那里垂下。若是地图隐形墙，
     * 或能垂下的绳长不足 {@link StaticRopeRules#MIN_PLANTED_ROPE_LENGTH}，则拒绝放置并保留放置器。
     */
    static boolean plant(ServerPlayerEntity player, ItemStack stack, BlockPos blockPos, Direction side, Vec3d hitPos) {
        if (!mayUse(player)) {
            return false;
        }
        ServerWorld world = player.getServerWorld();
        if (StaticRopeEntity.isMapWall(world.getBlockState(blockPos))) {
            player.sendMessage(Text.translatable("message.sparkdlc.static_rope.no_room"), true);
            return false;
        }
        Vec3d anchor = hitPos.add(Vec3d.of(side.getVector()).multiply(StaticRopeRules.FACE_LIFT));
        Vec3d top = StaticRopeEntity.coreEnd(world, anchor,
                StaticRopeRules.plantedCoreDirection(player.getHorizontalFacing()), player);
        double length = StaticRopeEntity.ropeLengthBelow(world, top, player);
        if (length < StaticRopeRules.MIN_PLANTED_ROPE_LENGTH) {
            player.sendMessage(Text.translatable("message.sparkdlc.static_rope.no_room"), true);
            return false;
        }
        world.spawnEntity(StaticRopeEntity.planted(world, player, anchor, side, top, length));
        world.playSound(null, anchor.x, anchor.y, anchor.z,
                SoundEvents.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 1.0F, 0.8F);
        spend(player, stack);
        return true;
    }

    private static void spend(ServerPlayerEntity player, ItemStack stack) {
        player.incrementStat(Stats.USED.getOrCreateStat(stack.getItem()));
        stack.decrementUnlessCreative(1, player);
    }

    /**
     * Appends the deployer to the final shop list of a killer by original role (the killer shop's own access rule,
     * {@code FactionShopAccessRules#canUseKillerShop}) that does not have Conscience, whose shop is open at all and
     * that no {@link #registerExclusion} keeps out.
     * Appended after every other step of the final list, so every earlier index is unchanged (before a shop's mid-round
     * rows, {@link #registerLateRows}, so it keeps its own index too); asked on both sides,
     * because purchases resolve by index, and both inputs (the role and the owner's own traits) are synced.
     * 把放置器追加到原始职业为杀手（沿用杀手商店自身的准入规则 {@code FactionShopAccessRules#canUseKillerShop}）、不带善良、商店本就
     * 开放且未被 {@link #registerExclusion} 排除的玩家的最终商店列表末尾。它排在最终列表的所有其他步骤之后，此前所有条目的下标都不变；两端都会询问，因为购买按下标解析，
     * 而两项输入（职业与本人的词条）都已同步。
     */
    public static List<ShopEntry> appendToFinalEntries(PlayerEntity player, List<ShopEntry> entries) {
        if (player == null || entries == null || entries.isEmpty()
                || !hasKillerShopRole(player)
                || SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE)) {
            return entries;
        }
        for (Predicate<PlayerEntity> exclusion : EXCLUSIONS) {
            if (exclusion.test(player)) {
                return entries;
            }
        }
        for (ShopEntry entry : entries) {
            if (StaticRopeRules.SHOP_ENTRY_ID.equals(entry.id())) {
                return entries;
            }
        }
        // Display components stay off the purchased stack. / 展示用组件不进入实际购买的物品堆。
        ItemStack display = SparkDlcItems.staticRopeDeployer().getDefaultStack();
        display.set(DataComponentTypes.ITEM_NAME, Text.translatable("shop.sparkdlc.static_rope_deployer"));
        display.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.translatable("shop.sparkdlc.static_rope_deployer.description")
                        .styled(style -> style.withColor(0x808080).withItalic(false)))));
        ShopEntry deployer = new ShopEntry.Builder(StaticRopeRules.SHOP_ENTRY_ID, display, StaticRopeRules.SHOP_PRICE,
                ShopEntry.Type.TOOL)
                .actualStack(SparkDlcItems.staticRopeDeployer().getDefaultStack())
                .build();
        List<ShopEntry> result = new ArrayList<>(entries);
        result.add(deployerRowIndex(player, entries), SparkTraitsApi.discountShopEntryForCharisma(player, deployer));
        return result;
    }

    /**
     * The killer shop's own access rule (the original role's faction may use killer features, never the effective
     * alignment), asked through the faction contract.
     * 杀手商店自身的准入规则（原始职业所属阵营能否使用杀手功能，不看有效阵营翻转），经阵营契约查询。
     */
    private static boolean hasKillerShopRole(PlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return role != null && SparkFactionApi.capabilities(SparkFactionApi.resolveBaseFaction(role)).canUseKillerFeatures();
    }

    /**
     * Registers a shop that appends rows mid-round (the Commander's last-killer grenade and psycho mode): for a player
     * {@code shop} accepts, the deployer row goes right before the first of {@code entryIds} instead of at the end, so
     * it keeps its index when those rows appear. Wathe keys stock by id but buys by row index, so a row that moves
     * under an open shop screen would buy another item. Asked on both sides; {@code shop} must answer the same on
     * client and server.
     * 登记一个会在局中追加条目的商店（指挥官成为最后杀手时的手雷与疯魔模式）：对 {@code shop} 接受的玩家，放置器条目放在
     * {@code entryIds} 中第一个出现的条目之前，而不是末尾，使这些条目出现时它的下标不变。Wathe 按 id 记录库存，却按下标购买，
     * 商店界面打开期间挪动的条目会买到别的物品。两端都会询问，{@code shop} 在客户端与服务端必须回答一致。
     */
    public static void registerLateRows(Predicate<PlayerEntity> shop, Set<String> entryIds) {
        LATE_ROWS.add(new LateRows(Objects.requireNonNull(shop), Set.copyOf(entryIds)));
    }

    /**
     * Registers a killer shop that never sells the deployer (a role whose shop is the lockpick alone, the Cat
     * Necromancer and the Cat Killer, owner 2026-12-09). The deployer is appended after every {@code BuildShopEntries}
     * listener, so a role shop cannot remove it there; it registers here instead, as for the M67
     * ({@code M67ShopService.registerExclusion}). Asked on both sides, because purchases resolve by index; it must
     * answer the same on client and server. Registering the same instance twice has no extra effect.
     * 登记一个永不出售放置器的杀手商店（商店只有开锁器的职业：猫娘召唤师与猫娘杀手，所有者 2026-12-09）。放置器在所有
     * {@code BuildShopEntries} 监听器之后追加，职业商店无法在那里移除它，因此与 M67 一样改为在此登记
     * （{@code M67ShopService.registerExclusion}）。两端都会询问它，因为购买按下标解析，客户端与服务端的回答必须一致。重复登记同一
     * 实例没有额外效果。
     */
    public static void registerExclusion(Predicate<PlayerEntity> exclusion) {
        EXCLUSIONS.addIfAbsent(Objects.requireNonNull(exclusion));
    }

    private static int deployerRowIndex(PlayerEntity player, List<ShopEntry> entries) {
        for (LateRows late : LATE_ROWS) {
            if (!late.shop().test(player)) {
                continue;
            }
            for (int index = 0; index < entries.size(); index++) {
                if (late.entryIds().contains(entries.get(index).id())) {
                    return index;
                }
            }
        }
        return entries.size();
    }

    // ------------------------------------------------------------------ shared / 共用

    private static boolean mayUse(ServerPlayerEntity player) {
        return NinjaGrappleService.mayGrapple(player) && !NinjaGrappleService.isHeld(player);
    }

    /** Breaks every rope of the world and lets go of everyone clipped there. / 毁掉该世界的所有绳索，并松开在该世界扣绳的所有人。 */
    private static void clearWorld(ServerWorld world) {
        for (StaticRopeEntity rope : world.getEntitiesByType(SparkDlcEntities.staticRope(), rope -> true)) {
            rope.discard();
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            release(player, false);
        }
    }
}
