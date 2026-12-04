package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyItem;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopRules;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderParticipation;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoParticipation;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoParticipation;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.TrainDoorBlock;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Pure per-player door access queries for task navigation: whether the player can pass a door block right now, using
 * only the ordinary openings the real interaction chain grants (hand use, a matching room key, the master keys, the
 * Spare Key and the Key Fish) and Wathe's own fallbacks (creative, an inactive round for train doors). Lockpicks,
 * crowbars, the tomahawk breach and remote-controlled openers never count: they are slow or tool uses, not walking
 * through a door. Nothing here ever performs an interaction, so no door state, item, cooldown or record can change.
 * 任务导航按玩家独立判定的门权限纯查询：玩家此刻能否穿过一个门方块，只使用真实交互链给予的普通开门方式（徒手、
 * 匹配的房间钥匙、万能钥匙、备用钥匙与钥匙鱼）以及 Wathe 自身的兜底（创造模式、未开局时的列车门）。撬锁器、撬棍、
 * 战斧拆门与遥控 opener 一律不算：它们是耗时或工具行为，而不是走路过门。这里从不执行交互，门状态、物品、冷却与
 * 对局记录都不会被改变。
 *
 * <p>The answers mirror these sources, read as the players' current public capabilities: Wathe's
 * {@code SmallDoorBlock#determineInteractionType} key-lore rule and both door blocks' PASS fallbacks, NoellesRoles'
 * master-key listener ({@code Noellesroles} registerEvents), and SparkDLC's {@code SpareKeyDoors},
 * {@code FisherKeyFishDoors}, {@code InsiderDoorService}, {@code KokoKeyService}, {@code SphinxHaoKitService},
 * {@code CriminalReasonerRuntime} and {@code CorruptCopFeatureService}. Cooldowns are ignored: a cooling key still
 * opens its door moments later, and paths are revalidated as the world changes.
 * 答案按玩家当前公开能力复刻以下来源：Wathe {@code SmallDoorBlock#determineInteractionType} 的钥匙 lore 规则与两种门
 * 的 PASS 兜底、NoellesRoles 的万能钥匙监听（{@code Noellesroles} registerEvents），以及 SparkDLC 的
 * {@code SpareKeyDoors}、{@code FisherKeyFishDoors}、{@code InsiderDoorService}、{@code KokoKeyService}、
 * {@code SphinxHaoKitService}、{@code CriminalReasonerRuntime} 与 {@code CorruptCopFeatureService}。冷却被忽略：
 * 冷却中的钥匙稍后仍能开同一扇门，而世界变化时路径会重新校验。</p>
 */
public final class NavigationDoorAccess {
    private NavigationDoorAccess() {
    }

    /**
     * How a player may pass one closed door leaf: FREE for openings that cost nothing (hand use, a matching room
     * key, the master keys, role abilities, Wathe's fallbacks, or a leaf already open or blasted); ROOM or TRAIN when
     * only the limited openings apply (the Spare Key or the Key Fish, charged per entry by the query's key budget);
     * IMPASSABLE when nothing the player honestly has can open it. / 玩家穿过一扇关着的门扇的方式：FREE 表示零消耗开门
     * （徒手、匹配的房间钥匙、万能钥匙、职业能力、Wathe 兜底，或门扇已开/已炸开）；ROOM/TRAIN 表示只有受限开门方式可用
     * （备用钥匙或钥匙鱼，由查询的钥匙预算按次计费）；IMPASSABLE 表示玩家诚实持有的任何东西都开不了它。
     */
    public enum Passage {
        FREE,
        ROOM,
        TRAIN,
        IMPASSABLE
    }

    /**
     * Whether the player can walk through the doorway of the door block at {@code pos} right now: the leaf is blasted
     * or physically open, or it is closed but the player can open it by ordinary means, limited ones included — the
     * budget is the query's concern, not this physical question's. Server thread only.
     * 玩家此刻能否步行穿过 pos 处门方块的门口：门扇被炸开或物理上开着，或者关着但玩家能以普通方式打开（受限方式也算在内——
     * 预算是查询的事，不是这个物理问题的事）。仅限服务端线程。
     */
    public static boolean canPass(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        return passage(player, world, pos) != Passage.IMPASSABLE;
    }

    /**
     * The passage tier of the leaf at {@code pos} for this player. Positions that hold no door at all answer FREE:
     * they block nobody. A jammed closed leaf never opens; a jammed open leaf is still open space (its auto-close
     * timer keeps running, and revalidation catches the close). Limited openings also require the doorway's other
     * leaf unjammed, exactly like {@code SpareKeyRules#canUnlock} and the Key Fish do.
     * 该玩家穿过 pos 处门扇的通行等级。根本不是门的位置回答 FREE：它们不阻挡任何人。被卡住的关门永远开不了；被卡住的
     * 开着的门仍是开放空间（其自动关门计时仍在走，关门会被重新校验捕获）。受限开门还要求门口另一扇门扇未被卡住，
     * 与 SpareKeyRules.canUnlock 及钥匙鱼完全一致。
     */
    public static Passage passage(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof DoorBlock vanilla) {
            if (state.get(DoorBlock.OPEN)) {
                return Passage.FREE;
            }
            return vanilla.getBlockSetType().canOpenByHand() ? Passage.FREE : Passage.IMPASSABLE;
        }
        if (!(block instanceof dev.doctor4t.wathe.block.DoorPartBlock)) {
            return Passage.FREE;
        }
        if (state.get(dev.doctor4t.wathe.block.DoorPartBlock.OPEN)) {
            return Passage.FREE;
        }
        DoorBlockEntity door = doorEntity(world, pos, state);
        if (door == null) {
            // Without the entity nothing can be toggled; treat the leaf as its collision says (closed doors are
            // already solid in the shared geometry). / 没有实体就无法切换；按碰撞对待（关闭的门在共享几何里本来就是实心）。
            return Passage.IMPASSABLE;
        }
        if (door.isBlasted() || door.isOpen()) {
            return Passage.FREE;
        }
        if (door.isJammed()) {
            return Passage.IMPASSABLE;
        }
        boolean train = block instanceof TrainDoorBlock;
        if (canOpenFreely(player, world, train, door)) {
            return Passage.FREE;
        }
        return limitedTier(player, world, pos, state, train, door);
    }

    /**
     * The tier when only the Spare Key or the Key Fish could open this leaf, or IMPASSABLE when neither is honestly
     * usable right now. Capability only: the key needs enough points on one item for one opening and the fish one
     * item; how often the whole route may draw on them is the budget's question. / 只有备用钥匙或钥匙鱼能开这扇门扇时的
     * 等级，两者此刻都确实不可用则为 IMPASSABLE。只判定能力：钥匙需要单把点数够开一次、鱼需要持有一条；整条路线能
     * 消耗多少次是预算的问题。
     */
    private static Passage limitedTier(ServerPlayerEntity player, ServerWorld world, BlockPos pos, BlockState state,
                                       boolean train, DoorBlockEntity door) {
        boolean running = GameWorldComponent.KEY.get(world).isRunning();
        if (!train && door.getKeyName().isEmpty()) {
            // Unkeyed room doors were already free; this is only a paranoia guard. / 无钥匙名的房门本来已免费；
            // 这只是一个防御性兜底。
            return Passage.FREE;
        }
        boolean fish = holdsItem(player, SparkDlcItems.keyFish()) && (train ? running : true);
        boolean spare = running && hasSpareKeyWithPoints(player,
                train ? SpareKeyRules.TRAIN_DOOR_COST : SpareKeyRules.ROOM_DOOR_COST);
        if (!fish && !spare) {
            return Passage.IMPASSABLE;
        }
        // Both limited openings refuse a doorway whose other leaf is jammed. / 两种受限开门都拒绝另一扇门扇被卡住的门口。
        DoorBlockEntity partner = partnerDoor(world, pos, state);
        if (partner != null && partner.isJammed()) {
            return Passage.IMPASSABLE;
        }
        return train ? Passage.TRAIN : Passage.ROOM;
    }

    /** The paired leaf's entity, the way {@code SmallDoorBlock.getNeighborDoorEntity} pairs double doors. / 成对的另一扇门扇实体，按 SmallDoorBlock.getNeighborDoorEntity 的双门配对方式。 */
    private static @Nullable DoorBlockEntity partnerDoor(ServerWorld world, BlockPos pos, BlockState state) {
        BlockPos lower = pos;
        BlockState lowerState = state;
        if (state.contains(SmallDoorBlock.HALF)
                && state.get(SmallDoorBlock.HALF) == net.minecraft.block.enums.DoubleBlockHalf.UPPER) {
            lower = pos.down();
            lowerState = world.getBlockState(lower);
        }
        if (SmallDoorBlock.getNeighborDoorEntity(lowerState, world, lower) instanceof DoorBlockEntity partner) {
            return partner;
        }
        return null;
    }

    /**
     * The canonical id of the whole doorway a leaf belongs to: one entry across a double door pays once, however the
     * path crosses the two leaves. Paired leaves mirror each other across the perpendicular direction with opposite
     * facings ({@code SmallDoorBlock.getNeighborDoorEntity}), so the pair shares the smaller lower-half position;
     * unpaired doors are their own canonical id. / 一扇门扇所属的整道门口的规范 id：穿越双开门一次只付一次费，无论路径
     * 跨过哪扇门扇。成对的门扇沿垂直方向互为镜像且朝向相反（SmallDoorBlock.getNeighborDoorEntity），因此共享较小的
     * 下半位置；无配对门自成规范 id。
     */
    public static long doorwayId(ServerWorld world, BlockPos pos, BlockState state) {
        BlockPos lower = pos;
        // Both wathe doors and vanilla doors carry the one shared DOUBLE_BLOCK_HALF property instance, so this
        // normalization covers either type. / Wathe 门与原版门携带的是同一个共享的 DOUBLE_BLOCK_HALF 属性实例，
        // 因此这里的归一化对两种类型都成立。
        if (state.contains(SmallDoorBlock.HALF)
                && state.get(SmallDoorBlock.HALF) == net.minecraft.block.enums.DoubleBlockHalf.UPPER) {
            lower = pos.down();
        }
        long canonical = lower.asLong();
        DoorBlockEntity partner = partnerDoor(world, pos, state);
        if (partner != null) {
            canonical = Math.min(canonical, partner.getPos().asLong());
        }
        return canonical;
    }

    /** Whether this block position holds any door the access rules apply to. / 该位置是否为门权限规则适用的门方块。 */
    public static boolean isDoorBlock(BlockState state) {
        return state.getBlock() instanceof dev.doctor4t.wathe.block.DoorPartBlock
                || state.getBlock() instanceof DoorBlock;
    }

    /**
     * Costless opening access to a closed, unjammed, unblasted Wathe door: hand use, a matching key, a master key,
     * or Wathe's own creative/inactive-round fallbacks. The Spare Key and the Key Fish are deliberately absent:
     * they are the limited openings the budget charges for. / 对一扇关闭、未卡住、未炸开的 Wathe 门的零消耗开门权限：
     * 徒手、匹配的钥匙、万能钥匙，或 Wathe 自身的创造/未开局兜底。备用钥匙与钥匙鱼刻意缺席：它们是预算按次计费的受限开门方式。
     */
    private static boolean canOpenFreely(ServerPlayerEntity player, ServerWorld world, boolean train,
                                         DoorBlockEntity door) {
        if (!train && door.getKeyName().isEmpty()) {
            // An unlocked room door opens by hand for everyone. / 未上锁的房间门人人徒手可开。
            return true;
        }
        if (player.isCreative()) {
            return true;
        }
        boolean running = GameWorldComponent.KEY.get(world).isRunning();
        if (train && !running) {
            return true;
        }
        if (!train && hasMatchingRoomKey(player, door.getKeyName())) {
            return true;
        }
        return hasMasterKeyAccess(player, world, train);
    }

    /**
     * The master-key grants: the unrestricted master key always; the neutral master key for NoellesRoles' key roles,
     * the Corrupt Cop and his borrowed corpses, neutral-aligned roles, and the SparkDLC roles whose listeners reuse
     * the Insider's rule (the Insider, the Sphinx Hao, Koko, the Criminal Reasoner); and a Jester in psycho mode,
     * who opens every closed door barehanded. Possession anywhere in the inventory counts, because the player may
     * swap it into hand for free before reaching the door.
     * 万能钥匙权限：无限制万能钥匙总是可用；中立万能钥匙适用于 NoellesRoles 的钥匙职业、黑警及其借用的尸体身份、
 * 与中立对齐的身份，以及复用内应规则的 SparkDLC 职业（内应、狮身豪、可可、推理学家）；疯魔小丑状态的小丑则徒手
     * 开所有关着的门。背包任意位置持有即算数，因为玩家可以在到达门前免费换到手上。
     */
    private static boolean hasMasterKeyAccess(ServerPlayerEntity player, ServerWorld world, boolean train) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Role role = game.getRole(player);
        if (role == Noellesroles.JESTER) {
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(player);
            if (jester != null && jester.inPsychoMode) {
                return true;
            }
        }
        if (holdsItem(player, ModItems.MASTER_KEY)) {
            return true;
        }
        if (!holdsItem(player, ModItems.NEUTRAL_MASTER_KEY)) {
            return false;
        }
        // NoellesRoles' own key roles open train doors and key-locked room doors. / NoellesRoles 自己的钥匙职业
        // 可开列车门与上锁的房间门。
        if (role == Noellesroles.VULTURE || role == Noellesroles.PATHOGEN || role == Noellesroles.TAOTIE) {
            return true;
        }
        boolean corruptCop = CorruptCopRules.isCorruptCop(role) || CoronerService.hasCorruptCopDisguise(player);
        // The Corrupt Cop keeps his small doors from the NoellesRoles listener and the kit's any-neutral rule covers
        // train doors. / 黑警的小门来自 NoellesRoles 监听，列车门来自职业强化的任意中立规则。
        if (corruptCop) {
            return true;
        }
        if (train) {
            boolean neutralKeyUser = CorruptCopRules.isNeutralKeyRole(role, SparkFactionApi::isNeutralAligned)
                    || CoronerService.hasNeutralDisguise(player)
                    || InsiderParticipation.isInsider(player)
                    || SphinxHaoParticipation.isSphinxHao(player)
                    || KokoParticipation.isKoko(player)
                    || CriminalReasonerRuntime.isReasoner(player);
            return neutralKeyUser;
        }
        // Key-locked room doors: the Insider-style listeners cover the same four SparkDLC roles; neutral-aligned
        // roles get them from the kit only on train doors. / 上锁的房间门：内应式监听覆盖同样的四个 SparkDLC 职业；
        // 中立对齐身份只在列车门上得到职业强化的覆盖。
        return InsiderParticipation.isInsider(player)
                || SphinxHaoParticipation.isSphinxHao(player)
                || KokoParticipation.isKoko(player)
                || CriminalReasonerRuntime.isReasoner(player);
    }

    /** Wathe's room-key rule: the first lore line of some carried key equals the door's key name. / Wathe 房间钥匙规则：身上某把钥匙的首行 lore 与门钥匙名一致。 */
    private static boolean hasMatchingRoomKey(PlayerEntity player, String keyName) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isOf(WatheItems.KEY)) {
                continue;
            }
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            if (lore == null || lore.lines().isEmpty()) {
                continue;
            }
            Text first = lore.lines().getFirst();
            if (first.getString().equals(keyName)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSpareKeyWithPoints(PlayerEntity player, int cost) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.spareKey()) && SpareKeyItem.remaining(stack) >= cost) {
                return true;
            }
        }
        return false;
    }

    private static boolean holdsItem(PlayerEntity player, net.minecraft.item.Item item) {
        return player.getInventory().contains(stack -> stack.isOf(item));
    }

    /** The door entity of the leaf's lower half, the one every interaction reads. / 门扇下半的方块实体，所有交互读取的都是它。 */
    private static @Nullable DoorBlockEntity doorEntity(ServerWorld world, BlockPos pos, BlockState state) {
        BlockPos lower = pos;
        if (state.contains(SmallDoorBlock.HALF)
                && state.get(SmallDoorBlock.HALF) == net.minecraft.block.enums.DoubleBlockHalf.UPPER) {
            lower = pos.down();
        }
        if (world.getBlockEntity(lower) instanceof DoorBlockEntity door) {
            return door;
        }
        if (world.getBlockEntity(pos) instanceof DoorBlockEntity door) {
            return door;
        }
        return null;
    }

    /**
     * A small fingerprint of what decides this player's door access, folded into the navigation context key: roles
     * are stable public information, so the bits cover identity classes plus inventory possession of every key kind.
     * 决定该玩家门权限的小型指纹，并入导航上下文键：身份是稳定的公开信息，因此这些位覆盖身份类别与各类钥匙的持有情况。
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
        java.util.TreeSet<String> keyNames = new java.util.TreeSet<>();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isOf(WatheItems.KEY)) {
                continue;
            }
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            if (lore != null && !lore.lines().isEmpty()) {
                keyNames.add(lore.lines().getFirst().getString());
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

    /** Door cooldowns are deliberately not part of the fingerprint: they expire on their own within seconds. / 门钥匙冷却刻意不进指纹：它们几秒内自行结束。 */
    public static boolean isSmallDoorLeaf(Block block) {
        return block instanceof SmallDoorBlock;
    }

    /** For tests and debugging: the wathe door entity behind a leaf position, or null. / 测试与调试用：门板位置背后的 Wathe 门实体，没有则为 null。 */
    public static @Nullable DoorBlockEntity entity(ServerWorld world, BlockPos pos) {
        return doorEntity(world, pos, world.getBlockState(pos));
    }

    /** For tests: whether any carried key unlocks this exact door. / 测试用：身上是否有钥匙能开这扇具体的门。 */
    public static boolean hasRoomKeyFor(PlayerEntity player, String keyName) {
        return hasMatchingRoomKey(player, keyName);
    }
}
