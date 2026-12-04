package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyItem;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyRules;
import dev.caecorthus.sparkdlc.mixin.compat.noellesroles.NoellesNeutralMasterKeyRolesAccessor;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherKeyFishDoors;
import dev.caecorthus.sparkdlc.role.civilian.undercover.RemovedDoorsWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.undercover.RemovedDoorsWorldComponent.RemovedBlock;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopFeatureService;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderDoorRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderParticipation;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoParticipation;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoParticipation;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.block.DoorPartBlock;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.TrainDoorBlock;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.TreeSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Pure per-player door access queries for task navigation. A door is judged by two things only: its lock, which is a
 * fact of the map (a vanilla door's kind; a Wathe door's kind, train or room, and its key name), and what the
 * requesting player can do about that lock with their own items and the abilities their role grants. Whether the door
 * is open, jammed or blasted right now is live state a far-away player cannot see, so it never counts: a jammed door
 * does not close a route, a door someone holds open or blew up does not open one, and a door the Undercover's
 * tomahawk took away keeps the lock it had ({@link RemovedDoorsWorldComponent}). Lockpicks, crowbars, the tomahawk
 * breach and remote-controlled openers never count either: they are slow or tool uses, not walking through a door.
 * Nothing here ever performs an interaction, so no door state, item, cooldown or record can change.
 * 任务导航按玩家独立判定的门权限纯查询。一扇门只按两件事判断：它的锁——地图事实（原版门的种类；Wathe 门的种类，列车门或
 * 房间门，以及钥匙名）——以及发起请求的玩家凭自己的物品和身份赋予的能力能否打开这把锁。门此刻开着、被卡住还是被炸开，
 * 是远处玩家看不见的实时状态，因此一律不算：被卡住的门不会堵死路线，别人扶着或炸开的门不会打开路线，被卧底战术斧拆掉的门
 * 保留它原有的锁（{@link RemovedDoorsWorldComponent}）。撬锁器、撬棍、战术斧拆门与遥控开门同样不算：它们是耗时或工具
 * 行为，而不是走路过门。这里从不执行交互，门状态、物品、冷却与对局记录都不会被改变。
 *
 * <p>The openings mirror the real interaction chain, calling its own rules wherever they exist: Wathe's
 * {@code SmallDoorBlock#onUse} key-lore rule and both door blocks' creative / inactive-round fallbacks; NoellesRoles'
 * door listener (Jester psycho mode, the master key, the neutral master key for its private key-role set, read through
 * {@link NoellesNeutralMasterKeyRolesAccessor}); the Corrupt Cop kit's any-neutral rule
 * ({@link CorruptCopRules#neutralMasterKeyDoorResult}); the Insider-style listeners of the Insider, the Sphinx Hao,
 * Koko and the Criminal Reasoner ({@link InsiderDoorRules#masterKeyDoorResult}); and the item gates of the Spare Key
 * ({@link SpareKeyRules#canUnlock}) and the Key Fish ({@link FisherKeyFishDoors#canUnlock}), which stay item-based:
 * whoever holds one may use it. Cooldowns are ignored: a cooling key still opens its door moments later.
 * 开门方式复刻真实交互链，凡有现成规则处都直接调用它：Wathe {@code SmallDoorBlock#onUse} 的钥匙 lore 规则与两种门的创造/
 * 未开局兜底；NoellesRoles 的开门监听（疯魔小丑、万能钥匙、其私有钥匙职业集合的中立万能钥匙，经
 * {@link NoellesNeutralMasterKeyRolesAccessor} 读取）；黑警职业强化的“任意中立”规则；内应、狮身豪、可可与推理学家的
 * 内应式监听；以及备用钥匙与钥匙鱼的物品判定，它们保持以物品为准：谁持有谁就能用。冷却被忽略：冷却中的钥匙稍后仍能开同一扇门。</p>
 */
public final class NavigationDoorAccess {
    private NavigationDoorAccess() {
    }

    /**
     * How a player may pass one door leaf: FREE for openings that cost nothing (hand use, a matching room key, the
     * master keys, role abilities, Wathe's fallbacks); ROOM or TRAIN when only the limited openings apply (the Spare Key
     * or the Key Fish, charged per entry by the query's key budget); IMPASSABLE when nothing the player has can open
     * its lock. / 玩家穿过一扇门扇的方式：FREE 表示零消耗开门（徒手、匹配的房间钥匙、万能钥匙、职业能力、Wathe 兜底）；
     * ROOM/TRAIN 表示只有受限开门方式可用（备用钥匙或钥匙鱼，由查询的钥匙预算按次计费）；IMPASSABLE 表示玩家拥有的任何东西
     * 都开不了它的锁。
     */
    public enum Passage {
        FREE,
        ROOM,
        TRAIN,
        IMPASSABLE
    }

    /**
     * A leaf position as a map fact: the door block state that stands there (or stood there before the tomahawk took
     * it), its lower half, and the lower half's key name; null key name when there is no door entity to open.
     * 作为地图事实的门扇位置：立在那里（或被战术斧拆走之前立在那里）的门方块状态、它的下半位置，以及下半的钥匙名；
     * 没有可开的门实体时钥匙名为 null。
     */
    private record Leaf(BlockState state, BlockPos lower, @Nullable String keyName) {
    }

    /**
     * Whether the player can walk through the doorway of the door leaf at {@code pos}: they can open its lock by
     * ordinary means, limited ones included — the budget is the query's concern, not this question's. Server thread
     * only. / 玩家能否穿过 pos 处门扇的门口：能以普通方式打开它的锁（受限方式也算在内——预算是查询的事，不是这个问题的事）。
     * 仅限服务端线程。
     */
    public static boolean canPass(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        return passage(player, world, pos) != Passage.IMPASSABLE;
    }

    /**
     * The passage tier of the leaf at {@code pos} for this player, from the leaf's lock and the player's own
     * capability alone. Positions that hold no door, and held none the tomahawk took, answer FREE: they block nobody.
     * A Wathe leaf without a door entity can never be toggled and answers IMPASSABLE.
     * 该玩家穿过 pos 处门扇的通行等级，只由门扇的锁与玩家自身的能力决定。没有门、也不是被战术斧拆掉的门的位置回答 FREE：
     * 它们不阻挡任何人。没有门实体的 Wathe 门扇永远无法切换，回答 IMPASSABLE。
     */
    public static Passage passage(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        Leaf leaf = leaf(world, pos);
        if (leaf == null) {
            return Passage.FREE;
        }
        Block block = leaf.state().getBlock();
        if (block instanceof DoorBlock vanilla) {
            // A vanilla door's lock is its kind: wooden doors open by hand, iron ones never do.
            // 原版门的锁就是它的种类：木门徒手可开，铁门永远不行。
            return vanilla.getBlockSetType().canOpenByHand() ? Passage.FREE : Passage.IMPASSABLE;
        }
        if (leaf.keyName() == null) {
            return Passage.IMPASSABLE;
        }
        boolean train = block instanceof TrainDoorBlock;
        boolean requiresKey = !leaf.keyName().isEmpty();
        if (canOpenFreely(player, world, train, requiresKey, leaf.keyName())) {
            return Passage.FREE;
        }
        return limitedTier(player, world, train, requiresKey);
    }

    /**
     * Whether this position holds a door the access rules apply to, as a map fact: a door block now, or air where the
     * tomahawk took a door this round. Unlike {@link #isDoorBlock} it needs the position. / 该位置作为地图事实是否为门权限
     * 规则适用的门：此刻是门方块，或者是本局被战术斧拆掉门之后留下的空气。与 isDoorBlock 不同，它需要位置。
     */
    public static boolean isDoorAt(ServerWorld world, BlockPos pos, BlockState state) {
        return isDoorBlock(state) || state.isAir() && removedLeaf(world, pos) != null;
    }

    /** Whether this block state is a door the access rules apply to. / 该方块状态是否为门权限规则适用的门。 */
    public static boolean isDoorBlock(BlockState state) {
        return state.getBlock() instanceof DoorPartBlock || state.getBlock() instanceof DoorBlock;
    }

    /**
     * The tier when only the Spare Key or the Key Fish could open this lock, or IMPASSABLE when the player holds
     * neither in a usable state. Capability only: the key needs enough points on one item for one opening and the fish
     * one item; how often the whole route may draw on them is the budget's question. The item gates are the items' own
     * rules, given the lock alone (closed, unjammed, unblasted), never the door's live state.
     * 只有备用钥匙或钥匙鱼能开这把锁时的等级，两者都没有可用的则为 IMPASSABLE。只判定能力：钥匙需要单把点数够开一次、鱼需要
     * 持有一条；整条路线能消耗多少次是预算的问题。物品判定直接调用物品自己的规则，只传入锁（关闭、未卡住、未炸开），
     * 从不传入门此刻的状态。
     */
    private static Passage limitedTier(ServerPlayerEntity player, ServerWorld world, boolean train,
                                       boolean requiresKey) {
        boolean running = GameWorldComponent.KEY.get(world).isRunning();
        boolean fish = FisherKeyFishDoors.canUnlock(false, false, false, requiresKey, train, running)
                && holdsItem(player, SparkDlcItems.keyFish());
        boolean spare = SpareKeyRules.canUnlock(false, false, false, requiresKey, train, running)
                && hasSpareKeyWithPoints(player, SpareKeyRules.doorCost(train));
        if (!fish && !spare) {
            return Passage.IMPASSABLE;
        }
        return train ? Passage.TRAIN : Passage.ROOM;
    }

    /**
     * The canonical id of the whole doorway a leaf belongs to: one entry across a double door pays once, however the
     * path crosses the two leaves. Paired leaves mirror each other across the perpendicular direction with opposite
     * facings ({@code SmallDoorBlock.getNeighborDoorEntity}), so the pair shares the smaller lower-half position;
     * unpaired doors are their own canonical id. Pairing is read from the block states (or the tomahawk's record) and
     * never loads a chunk. / 一扇门扇所属的整道门口的规范 id：穿越双开门一次只付一次费，无论路径跨过哪扇门扇。成对的门扇
     * 沿垂直方向互为镜像且朝向相反（SmallDoorBlock.getNeighborDoorEntity），因此共享较小的下半位置；无配对门自成规范 id。
     * 配对从方块状态（或战术斧的记录）读取，从不加载区块。
     */
    public static long doorwayId(ServerWorld world, BlockPos pos, BlockState state) {
        Leaf leaf = isDoorBlock(state) ? liveLeaf(world, pos, state) : leaf(world, pos);
        if (leaf == null) {
            return pos.asLong();
        }
        long canonical = leaf.lower().asLong();
        BlockPos partner = partnerLower(world, leaf);
        if (partner != null) {
            canonical = Math.min(canonical, partner.asLong());
        }
        return canonical;
    }

    /** The leaf at {@code pos}: the live door block, else the tomahawk's record. / pos 处的门扇：此刻的门方块，否则取战术斧的记录。 */
    private static @Nullable Leaf leaf(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (isDoorBlock(state)) {
            return liveLeaf(world, pos, state);
        }
        if (!state.isAir()) {
            return null;
        }
        RemovedBlock removed = removedLeaf(world, pos);
        if (removed == null) {
            return null;
        }
        BlockPos lower = lowerHalf(pos, removed.state());
        RemovedBlock lowerRecord = lower.equals(pos) ? removed : RemovedDoorsWorldComponent.KEY.get(world).at(lower);
        NbtCompound entity = lowerRecord == null ? null : lowerRecord.blockEntity();
        // The door entity's own NBT key (DoorBlockEntity#writeNbt). / 门实体自己的 NBT 键（DoorBlockEntity#writeNbt）。
        return new Leaf(removed.state(), lower, entity == null ? null : entity.getString("keyName"));
    }

    private static Leaf liveLeaf(ServerWorld world, BlockPos pos, BlockState state) {
        BlockPos lower = lowerHalf(pos, state);
        String keyName = null;
        if (state.getBlock() instanceof DoorPartBlock) {
            DoorBlockEntity door = doorEntity(world, pos, lower);
            keyName = door == null ? null : door.getKeyName();
        }
        return new Leaf(state, lower, keyName);
    }

    /** A door half the tomahawk took from {@code pos} this round, or null. / 本局战术斧从 pos 拆走的门的一半，没有则为 null。 */
    private static @Nullable RemovedBlock removedLeaf(ServerWorld world, BlockPos pos) {
        RemovedBlock removed = RemovedDoorsWorldComponent.KEY.get(world).at(pos);
        return removed != null && isDoorBlock(removed.state()) ? removed : null;
    }

    private static BlockPos lowerHalf(BlockPos pos, BlockState state) {
        // Wathe doors and vanilla doors carry the one shared DOUBLE_BLOCK_HALF property instance, so this covers
        // either type. / Wathe 门与原版门携带的是同一个共享的 DOUBLE_BLOCK_HALF 属性实例，因此对两种类型都成立。
        return state.contains(SmallDoorBlock.HALF) && state.get(SmallDoorBlock.HALF) == DoubleBlockHalf.UPPER
                ? pos.down() : pos.toImmutable();
    }

    /**
     * The lower half of the leaf paired with this one, the way {@code SmallDoorBlock.getNeighborDoorEntity} pairs
     * double doors: the same block one step counter-clockwise of the facing, facing the other way. A neighbour in a
     * chunk that is not loaded is not read (no synchronous chunk load); removed leaves pair through the record.
     * 与本门扇配对的门扇的下半位置，按 SmallDoorBlock.getNeighborDoorEntity 的双门配对方式：朝向逆时针一格处的同种方块，
     * 朝向相反。未加载区块中的邻居不读取（不触发同步加载区块）；被拆的门扇通过记录配对。
     */
    private static @Nullable BlockPos partnerLower(ServerWorld world, Leaf leaf) {
        BlockState state = leaf.state();
        if (!(state.getBlock() instanceof SmallDoorBlock)) {
            return null;
        }
        Direction facing = state.get(SmallDoorBlock.FACING);
        BlockPos neighbour = leaf.lower().offset(facing.rotateYCounterclockwise());
        BlockState neighbourState;
        if (world.isChunkLoaded(neighbour) && world.getBlockState(neighbour).isOf(state.getBlock())) {
            neighbourState = world.getBlockState(neighbour);
            if (!(world.getBlockEntity(neighbour) instanceof SmallDoorBlockEntity)) {
                return null;
            }
        } else {
            RemovedBlock removed = RemovedDoorsWorldComponent.KEY.get(world).at(neighbour);
            if (removed == null || !removed.state().isOf(state.getBlock())) {
                return null;
            }
            neighbourState = removed.state();
        }
        return neighbourState.get(SmallDoorBlock.FACING).getOpposite() == facing ? neighbour : null;
    }

    /**
     * Costless opening access to a Wathe door's lock: hand use for an unlocked room door, Wathe's creative and
     * inactive-round fallbacks, a matching room key, or a master-key grant. The Spare Key and the Key Fish are
     * deliberately absent: they are the limited openings the budget charges for. / 对一扇 Wathe 门的锁的零消耗开门权限：
     * 未上锁房门徒手可开、Wathe 的创造与未开局兜底、匹配的房间钥匙，或万能钥匙权限。备用钥匙与钥匙鱼刻意缺席：
     * 它们是预算按次计费的受限开门方式。
     */
    private static boolean canOpenFreely(ServerPlayerEntity player, ServerWorld world, boolean train,
                                         boolean requiresKey, String keyName) {
        if (!train && !requiresKey) {
            // An unlocked room door opens by hand for everyone. / 未上锁的房间门人人徒手可开。
            return true;
        }
        if (player.isCreative()) {
            return true;
        }
        if (train && !GameWorldComponent.KEY.get(world).isRunning()) {
            return true;
        }
        if (!train && hasMatchingRoomKey(player, keyName)) {
            return true;
        }
        return hasMasterKeyAccess(player, world, train, requiresKey);
    }

    /**
     * The master-key grants of a train door or a key-locked room door, the listeners' own rules called with the lock
     * alone. NoellesRoles: a Jester in psycho mode opens every closed door barehanded, the master key opens these doors
     * for anyone, and the neutral master key for the roles of its private key set (its Corrupt Cop small-door branch
     * is a subset of the kit's rule below). The kit's any-neutral rule covers neutral-key roles and the Coroner's
     * borrowed corpses. The Insider-style listeners cover the Insider, the Sphinx Hao, Koko and the Criminal Reasoner.
     * Possession anywhere in the inventory counts, because the player may swap the key into hand before the door.
     * 列车门或上锁房门的万能钥匙权限，直接调用各监听自己的规则并只传入锁。NoellesRoles：疯魔小丑徒手开所有关着的门，
     * 万能钥匙对任何人开这些门，中立万能钥匙对其私有钥匙职业集合开这些门（其黑警小门分支是下方职业强化规则的子集）。
     * 职业强化的“任意中立”规则覆盖中立钥匙身份与验尸官借用的尸体。内应式监听覆盖内应、狮身豪、可可与推理学家。
     * 背包任意位置持有即算数，因为玩家可以在到门前把钥匙换到手上。
     */
    private static boolean hasMasterKeyAccess(ServerPlayerEntity player, ServerWorld world, boolean train,
                                              boolean requiresKey) {
        Role role = GameWorldComponent.KEY.get(world).getRole(player);
        if (role == Noellesroles.JESTER && JesterPlayerComponent.KEY.get(player).inPsychoMode) {
            return true;
        }
        if (holdsItem(player, ModItems.MASTER_KEY)) {
            return true;
        }
        if (!holdsItem(player, ModItems.NEUTRAL_MASTER_KEY)) {
            return false;
        }
        if (role != null && NoellesNeutralMasterKeyRolesAccessor.sparkdlc$neutralMasterKeyRoles().contains(role)) {
            return true;
        }
        DoorInteraction.DoorType doorType = train
                ? DoorInteraction.DoorType.TRAIN_DOOR : DoorInteraction.DoorType.SMALL_DOOR;
        if (CorruptCopRules.neutralMasterKeyDoorResult(CorruptCopRules.NEUTRAL_MASTER_KEY_ID,
                CorruptCopFeatureService.neutralKeyUser(player, role),
                CorruptCopFeatureService.corruptCopKeyUser(player, role),
                doorType, false, false, false, requiresKey, false) == DoorInteraction.DoorInteractionResult.ALLOW) {
            return true;
        }
        boolean insiderStyle = InsiderParticipation.isInsider(player)
                || SphinxHaoParticipation.isSphinxHao(player)
                || KokoParticipation.isKoko(player)
                || CriminalReasonerRuntime.isReasoner(player);
        return InsiderDoorRules.masterKeyDoorResult(true, insiderStyle, doorType, false, false, false, requiresKey,
                false) == DoorInteraction.DoorInteractionResult.ALLOW;
    }

    /**
     * Wathe's room-key rule ({@code SmallDoorBlock#onUse}, inline there): the first lore line of some carried key
     * equals the door's key name. / Wathe 房间钥匙规则（在 SmallDoorBlock#onUse 中内联）：身上某把钥匙的首行 lore 与门钥匙名一致。
     */
    private static boolean hasMatchingRoomKey(PlayerEntity player, String keyName) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            String name = roomKeyName(player.getInventory().getStack(slot));
            if (name != null && name.equals(keyName)) {
                return true;
            }
        }
        return false;
    }

    /** The room a Wathe key opens: the first line of its lore, or null. / Wathe 钥匙能开的房间：其 lore 首行，没有则为 null。 */
    private static @Nullable String roomKeyName(ItemStack stack) {
        if (!stack.isOf(WatheItems.KEY)) {
            return null;
        }
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        return lore == null || lore.lines().isEmpty() ? null : lore.lines().getFirst().getString();
    }

    private static boolean hasSpareKeyWithPoints(PlayerEntity player, int cost) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.spareKey()) && SpareKeyRules.canPay(SpareKeyItem.remaining(stack), cost)) {
                return true;
            }
        }
        return false;
    }

    private static boolean holdsItem(PlayerEntity player, Item item) {
        return player.getInventory().contains(stack -> stack.isOf(item));
    }

    /**
     * The door entity of the leaf's lower half, the one every interaction reads; the leaf's own position as a fallback.
     * 门扇下半的方块实体，所有交互读取的都是它；退而取门扇自身位置。
     */
    private static @Nullable DoorBlockEntity doorEntity(ServerWorld world, BlockPos pos, BlockPos lower) {
        if (world.getBlockEntity(lower) instanceof DoorBlockEntity door) {
            return door;
        }
        if (world.getBlockEntity(pos) instanceof DoorBlockEntity door) {
            return door;
        }
        return null;
    }

    /**
     * A small fingerprint of what decides this player's door access, folded into the navigation context key: the
     * role (stable public information), the borrowed corpses, Jester psycho mode, and possession of every key kind.
     * Door cooldowns are deliberately not part of it: they expire on their own within seconds. Door state is not
     * either: access never reads it. / 决定该玩家门权限的小型指纹，并入导航上下文键：身份（稳定的公开信息）、借用的尸体、
     * 疯魔小丑状态与各类钥匙的持有情况。门钥匙冷却刻意不进指纹：它们几秒内自行结束。门状态也不进：权限从不读取它。
     */
    public static long accessFingerprint(ServerPlayerEntity player, ServerWorld world) {
        long bits = 0L;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Role role = game.getRole(player);
        if (role != null) {
            bits ^= (long) role.identifier().hashCode() << 1;
        }
        if (CoronerService.hasNeutralDisguise(player)) bits |= 1L << 33;
        if (CoronerService.hasCorruptCopDisguise(player)) bits |= 1L << 34;
        JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(player);
        if (jester != null && jester.inPsychoMode) bits |= 1L << 35;
        if (holdsItem(player, ModItems.MASTER_KEY)) bits |= 1L << 36;
        if (holdsItem(player, ModItems.NEUTRAL_MASTER_KEY)) bits |= 1L << 37;
        // Key fish counts and per-key spare points decide the route budget, so they fingerprint individually.
        // 钥匙鱼数量与逐把备用钥匙点数决定路线预算，因此它们各自独立计入指纹。
        bits ^= NavigationKeyBudget.fingerprint(player);
        // Only the set of key names matters, not counts or durability: a copy of the same key changes nothing, and
        // swapping one room's key for another must never fold to the same bits. Names fold per character into 64
        // bits (no hashCode collisions like "Aa"/"BB") and combine order-independently as a true set.
        // 有意义的只是钥匙名集合，数量与耐久无关：复制同一把钥匙不改变任何东西，而换一把房间钥匙绝不能折叠出相同的位。
        // 名称逐字符折叠为 64 位（没有 "Aa"/"BB" 这类 hashCode 碰撞），并按真正的集合以与顺序无关的方式合并。
        TreeSet<String> keyNames = new TreeSet<>();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            String name = roomKeyName(player.getInventory().getStack(slot));
            if (name != null) {
                keyNames.add(name);
            }
        }
        long nameBits = 0x9E3779B97F4A7C15L;
        for (String name : keyNames) {
            long folded = 0xCBF29CE484222325L;
            for (int i = 0; i < name.length(); i++) {
                folded = (folded ^ name.charAt(i)) * 0x100000001B3L;
            }
            folded ^= folded >>> 29;
            folded *= 0xBF58476D1CE4E5B9L;
            folded ^= folded >>> 32;
            // The set iterates in sorted order, so sequential folding is deterministic and order-independent.
            // 集合按排序顺序迭代，因此顺序折叠确定且与插入顺序无关。
            nameBits = nameBits * 0x100000001B3L + folded;
        }
        bits ^= nameBits;
        return bits;
    }
}
