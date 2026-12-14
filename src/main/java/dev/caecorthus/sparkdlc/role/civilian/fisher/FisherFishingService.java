package dev.caecorthus.sparkdlc.role.civilian.fisher;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;

/** Server-authoritative fishing on a Wathe drink tray. / 服务端权威的饮料托盘钓鱼。 */
public final class FisherFishingService {
    private static final Identifier FISHING_PHASE = SparkDLC.id("fisher_fishing");
    private static boolean registered;

    private FisherFishingService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Stun and Seeker's session/device phases precede DEFAULT; Wraith, Last Stand and Wathe guards use DEFAULT.
        // 眩晕与搜寻者会话/设备阶段先于 DEFAULT；冤魂、背水一战及 Wathe 的门槛位于 DEFAULT。
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, FISHING_PHASE);
        UseBlockCallback.EVENT.register(FISHING_PHASE, FisherFishingService::interact);
        FisherReplayFormatters.register();
    }

    private static ActionResult interact(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND || !player.getMainHandStack().isOf(SparkDlcItems.fishingRod())
                || player.isSpectator()
                || !(world.getBlockEntity(hit.getBlockPos()) instanceof BeveragePlateBlockEntity tray)
                || !tray.isDrink()) {
            return ActionResult.PASS;
        }
        // Fabric 0.7.13 sends this packet only for SUCCESS. The owner accepts one swing (ordinary tray use also
        // swings); outcomes stay server-only, and server CONSUME never adds a second swing.
        // Fabric 0.7.13 只为 SUCCESS 发包。所有者接受一次挥手（普通取饮料也挥手）；服务端独占结果，CONSUME 不再挥手。
        if (world.isClient()) {
            return ActionResult.SUCCESS;
        }
        if (player instanceof ServerPlayerEntity fisher) {
            fish(fisher, hit);
        }
        return ActionResult.CONSUME;
    }

    /**
     * One cast by whoever holds the rod ({@code fisher} is the caster, an Angler or not). Owner 2026-11-30: use never
     * reads the role, like every other Angler item; the living-participant gate, the rod cooldown, the bait and the
     * catch slot are unchanged, and the catch (item or tray pufferfish) goes to the caster.
     * 持竿者的一次抛竿（{@code fisher} 即抛竿者，不论是否为钓鱼佬）。所有者 2026-11-30：使用从不读取职业，与钓鱼佬的
     * 其他物品一致；存活参与者门槛、鱼竿冷却、鱼饵与渔获栏位不变，渔获（物品或托盘河豚）归抛竿者。
     */
    private static void fish(ServerPlayerEntity fisher, BlockHitResult hit) {
        if (!FisherParticipants.isLivingParticipant(fisher)
                || fisher.getItemCooldownManager().isCoolingDown(SparkDlcItems.fishingRod())) {
            return;
        }
        ItemStack bait = FisherInventory.findBait(fisher.getInventory());
        if (bait.isEmpty()) {
            fisher.sendMessage(Text.translatable("message.sparkdlc.fisher.no_bait"), true);
            return;
        }

        // Capacity must not depend on the catch, or a full hotbar can filter the random outcomes for free.
        // 容量不得依赖渔获种类，否则满快捷栏可以免费筛选随机结果。
        int slot = FisherInventory.catchSlot(fisher.getInventory().main, bait);
        if (slot < 0) {
            fisher.getItemCooldownManager().set(SparkDlcItems.fishingRod(), FisherRules.ROD_COOLDOWN_TICKS);
            fisher.sendMessage(Text.translatable("message.sparkdlc.fisher.inventory_full"), true);
            return;
        }
        // Owner 2026-12-14: ten bait casts in a row without a Swordfish or Glimmerfish make the next one of them. Counted
        // per caster, only for casts that spend bait (a full-inventory refusal above spends none and counts nothing).
        // 所有者 2026-12-14：连续十次用鱼饵没钓到剑鱼或灵光鱼，下一竿必出其一。按抛竿者计，只算花掉鱼饵的抛竿
        // （上面背包满的拒绝不花鱼饵，也不计数）。
        int dryCasts = FisherCatchPity.dryCasts(fisher.getUuid());
        boolean guaranteed = dryCasts >= FisherRules.RARE_PITY_DRY_CASTS;
        FisherCatch caught = FisherCatchTable.roll(fisher.getServerWorld().random, dryCasts);
        FisherCatchPity.record(fisher.getUuid(), caught);
        bait.decrement(1);
        if (caught.givesItem()) {
            // Owner 2026-12-14: a catch joins the same fish already in a shown slot first; the reserved slot is only the
            // fallback, so the room asked before the roll stays the same for every catch.
            // 所有者 2026-12-14：渔获先并入显示栏位中已有的同种鱼；预留栏位只作后备，因此抽奖前要求的空位对任何渔获都不变。
            ItemStack fish = catchStack(caught);
            if (!LimitedInventoryDelivery.topUpShownStacks(fisher, fish)) {
                FisherInventory.deliver(fisher.getInventory().main, slot, fish);
            }
        } else if (caught == FisherCatch.PUFFERFISH) {
            FisherPufferfishService.spawnAt(fisher.getServerWorld(), hit.getBlockPos(), fisher);
        }
        fisher.getItemCooldownManager().set(SparkDlcItems.fishingRod(), FisherRules.ROD_COOLDOWN_TICKS);
        FisherInventory.sync(fisher);
        fisher.sendMessage(feedback(caught, guaranteed), true);
        fisher.playSoundToPlayer(SoundEvents.ENTITY_FISHING_BOBBER_SPLASH, SoundCategory.PLAYERS, 1f, 1f);
        fisher.playSoundToPlayer(SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.PLAYERS, 1f, 1f);
        NbtCompound extra = new NbtCompound();
        extra.putString("catch", caught.name());
        GameRecordManager.recordItemUse(fisher, FisherRules.FISHING_ROD_ID, null, extra);
    }

    /**
     * The caster's private action-bar line. Owner 2026-12-14: a guaranteed cast says so.
     * 抛竿者私有的动作栏提示。所有者 2026-12-14：保底的那一竿会说明是保底。
     */
    private static Text feedback(FisherCatch caught, boolean guaranteed) {
        Text name = Text.translatable(caught.translationKey());
        if (guaranteed) {
            return Text.translatable("message.sparkdlc.fisher.caught_guaranteed", name);
        }
        return switch (caught) {
            case SKUNK -> Text.translatable("message.sparkdlc.fisher.skunk");
            case PUFFERFISH -> Text.translatable("message.sparkdlc.fisher.pufferfish");
            default -> Text.translatable("message.sparkdlc.fisher.caught", name);
        };
    }

    static ItemStack catchStack(FisherCatch caught) {
        return switch (caught) {
            case SALMON -> SparkDlcItems.salmon().getDefaultStack();
            case COD -> SparkDlcItems.cod().getDefaultStack();
            case CLOWNFISH -> SparkDlcItems.clownfish().getDefaultStack();
            case GOLDFISH -> SparkDlcItems.goldfish().getDefaultStack();
            case GLIMMERFISH -> SparkDlcItems.glimmerfish().getDefaultStack();
            case KEY_FISH -> SparkDlcItems.keyFish().getDefaultStack();
            case SWORDFISH -> SparkDlcItems.swordfish().getDefaultStack();
            case PUFFERFISH, SKUNK -> ItemStack.EMPTY;
        };
    }
}
