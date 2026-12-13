/*
 * A lottery machine pair, re-created on the copper blocks (cut_copper below, chiseled_copper
 * above) that replace the historical noellesroles:lottery_machine. The archived block entity is
 * the machine's whole prize table: a shop list of entries whose weight steers the draw, plus
 * drawCost and drawCurrency of one draw — 4 minigame tokens in the sewer, 3 in the hotel.
 * The per-entry price/currency fields of the archive are vending leftovers the draw never
 * consults; the drawCost/drawCurrency pair is what a draw pays.
 *
 * 一台抽奖机，在替代历史 noellesroles:lottery_machine 的铜块（下层 cut_copper、上层
 * chiseled_copper）上重建。归档方块实体是机器的全部奖池：shop 条目列表，weight 决定抽选，
 * 另加单抽的 drawCost 与 drawCurrency——下水道为 4 枚小游戏代币，酒店为 3 枚。归档中逐条目的
 * price/currency 字段是售货遗留，抽奖从不查阅；支付只看 drawCost/drawCurrency 这对字段。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

/**
 * One lottery machine of one round. Every prize entry is kept verbatim in {@code rawEntries} and
 * parsed once at construction: entries whose item id resolves in the live registries are
 * drawable with their archived weight, entries that name items no loaded mod provides are
 * honestly skipped — and as the source world was played on mods this one does not carry, a
 * trainmurdermystery id first retries as its wathe namesake before giving up. Nothing about the
 * machine persists: cooldowns and the absence of any archived playthrough counter are
 * per-instance memory, so each round's machine starts fresh and the template data is never
 * written.
 * <p>
 * 一局中的一台抽奖机。每条奖品在 {@code rawEntries} 中逐字保留，并在构造时解析一次：物品 ID 能在
 * 实时注册表中解析的条目按归档权重参与抽选，指向未加载模组物品的条目被如实跳过——又由于源世界
 * 游玩时依赖本模组未携带的模组，trainmurdermystery 的 ID 会先按 wathe 同名重试再放弃。机器无任何
 * 持久状态：冷却与不存在的归档游玩计数都只是实例内存，因此每局的机器从零开始，模板数据从不写回。
 */
final class SceneLotteryMachine {
    /** Minimum ticks between two draws of one machine. / 同一台机器两次抽奖的最小间隔（tick）。 */
    static final long COOLDOWN_TICKS = 40;

    private final ServerWorld world;
    private final BlockPos lower;
    private final int drawCost;
    private final String drawCurrency;
    private final List<NbtCompound> rawEntries = new ArrayList<>();
    private final List<ItemStack> prizes = new ArrayList<>();
    private final List<Integer> weights = new ArrayList<>();
    private int totalWeight;
    private long cooldownUntil = Long.MIN_VALUE;

    private SceneLotteryMachine(ServerWorld world, BlockPos lower, NbtCompound entity) {
        this.world = world;
        this.lower = lower;
        this.drawCost = Math.max(0, entity.getInt("drawCost"));
        this.drawCurrency = entity.getString("drawCurrency");
        NbtList shop = entity.getList("shop", NbtElement.COMPOUND_TYPE);
        for (NbtElement element : shop) {
            if (!(element instanceof NbtCompound entry)) {
                continue;
            }
            // Deep copies before any parsing, mirroring the vending machine adaptation: the
            // archived table round-trips byte-faithful whatever the runtime makes of it.
            // 解析之前深拷贝，与售货机适配层一致：无论运行时如何处置，归档奖表都按字节忠实往返。
            rawEntries.add(entry.copy());
            ItemStack stack = parsePrize(entry);
            int weight = entry.getInt("weight");
            if (stack.isEmpty() || weight <= 0) {
                continue;
            }
            prizes.add(stack);
            weights.add(weight);
            totalWeight += weight;
        }
    }

    /**
     * Parses one entry's item, with the historical-mod fallback: a trainmurdermystery id that
     * resolves nowhere is tried once more as wathe's item of the same path, the rename the
     * upstream mod itself went through. 解析条目的物品，带历史模组回退：无法解析的
     * trainmurdermystery ID 会按上游模组自身经历过的改名，以 wathe 同名物品再试一次。
     */
    private ItemStack parsePrize(NbtCompound entry) {
        if (!entry.contains("item", NbtElement.COMPOUND_TYPE)) {
            return ItemStack.EMPTY;
        }
        NbtCompound item = entry.getCompound("item");
        ItemStack stack = ItemStack.fromNbtOrEmpty(world.getRegistryManager(), item);
        if (stack.isEmpty() && item.getString("id").startsWith("trainmurdermystery:")) {
            NbtCompound renamed = item.copy();
            renamed.putString("id", "wathe:" + item.getString("id").substring("trainmurdermystery:".length()));
            Identifier renamedId = Identifier.tryParse(renamed.getString("id"));
            if (renamedId != null && Registries.ITEM.containsId(renamedId)) {
                stack = ItemStack.fromNbtOrEmpty(world.getRegistryManager(), renamed);
            }
        }
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        // Purchase-time sanitizing, the same clamp the vending adaptation applies.
        // 交付时夹紧，与售货适配层相同的处理。
        stack.setCount(MathHelper.clamp(stack.getCount(), 1, stack.getMaxCount()));
        return stack;
    }

    static SceneLotteryMachine parse(ServerWorld world, BlockPos lower, NbtCompound marker) {
        return new SceneLotteryMachine(world, lower, marker.getCompound("originalEntity"));
    }

    /** Weighted pick over the drawable prizes; empty pool answers EMPTY. / 在可抽奖品上按权重抽取；空奖池返回 EMPTY。 */
    ItemStack pick(Random random) {
        if (totalWeight <= 0) {
            return ItemStack.EMPTY;
        }
        int roll = random.nextInt(totalWeight);
        for (int index = 0; index < prizes.size(); index++) {
            roll -= weights.get(index);
            if (roll < 0) {
                return prizes.get(index).copy();
            }
        }
        return prizes.get(prizes.size() - 1).copy();
    }

    /**
     * One draw: refuses an empty prize pool, an unconfigured or unsupported currency, a thin
     * purse and a full inventory honestly, charging nothing in any of those cases. The charge
     * rides the same atomic seam the vending machines use — minigame tokens through the task
     * service, anything else through vending payment — and runs only when the prize actually
     * lands in the player's shown slots. 一次抽奖：如实拒绝空奖池、未配置或不支持的货币、余额
     * 不足与背包已满，这些情形分文不扣。扣费走与售货机相同的原子 seam——小游戏代币经任务服务，
     * 其余货币经售货支付——且只在奖品真正落入玩家可见栏位时才发生。
     */
    boolean use(ServerPlayerEntity player) {
        if (totalWeight <= 0) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.lottery_empty")
                    .formatted(Formatting.RED), true);
            return true;
        }
        if (world.getTime() < cooldownUntil) {
            // Silent throttle: the draw is consumed, the machine just is not ready yet.
            // 静默节流：交互被消耗，只是机器尚未准备好。
            return true;
        }
        boolean tokenCurrency = "minigame_token".equals(drawCurrency);
        VendingCurrency currency = SceneCommerce.mapCurrency(drawCurrency);
        if (currency == null && !tokenCurrency) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.lottery_unsupported", drawCurrency)
                    .formatted(Formatting.RED), true);
            return true;
        }
        ItemStack prize = pick(world.random);
        boolean paid;
        if (tokenCurrency) {
            paid = MapTaskService.payTokens(player, drawCost,
                    () -> LimitedInventoryDelivery.insertInShownSlot(player, prize));
        } else {
            paid = VendingPayment.pay(player, currency, drawCost,
                    () -> LimitedInventoryDelivery.insertInShownSlot(player, prize));
        }
        if (!paid) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.cannot_buy")
                    .formatted(Formatting.RED), true);
            return true;
        }
        cooldownUntil = world.getTime() + COOLDOWN_TICKS;
        player.playSoundToPlayer(SoundEvents.BLOCK_DISPENSER_DISPENSE, SoundCategory.BLOCKS, 0.8F, 1.2F);
        player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.lottery_won", prize.getName())
                .formatted(Formatting.GREEN), true);
        return true;
    }

}
