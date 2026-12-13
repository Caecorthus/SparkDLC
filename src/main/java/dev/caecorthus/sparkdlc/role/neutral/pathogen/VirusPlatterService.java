package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The Pathogen's Virus on a food platter or drink tray (owner 2026-12-12: 「病毒现在可以放进餐盘里，下一个拿吃喝的人吃了有
 * 病毒的食物会感染病毒（可以被毒理看到，其他人都不行）」). Right-clicking a platter that holds something with a Virus
 * lays it on the platter (one Virus per platter; the Virus is spent). The next item anyone takes from it carries the
 * Virus away ({@link SparkDlcDataComponents#VIRUS_SOURCE}, like Wathe's poisoner), and whoever eats or drinks that item
 * becomes a carrier exactly as if the Virus had been used on them ({@link VirusService#infectFromFood}). Only the
 * Toxicologist sees a laced platter (green dust, {@code client.mixin.role.neutral.pathogen}). Every take path ends in
 * Wathe's {@code FoodPlatterBlock.onUse}, whose whole-method wrapper reports the taken stack here.
 * 病原体的病毒放进餐盘或饮品托盘（所有者 2026-12-12）。手持病毒右键有东西的餐盘，把病毒放进餐盘（每个餐盘一份；病毒用掉）。
 * 之后任何人从中拿走的下一件物品把病毒带走（{@link SparkDlcDataComponents#VIRUS_SOURCE}，与 Wathe 的下毒者相同），吃喝这件
 * 物品的人与被直接使用病毒一样成为带毒者（{@link VirusService#infectFromFood}）。只有毒理学家看得到放了病毒的餐盘（绿色
 * 微粒，{@code client.mixin.role.neutral.pathogen}）。每一种拿取方式都在 Wathe 的 {@code FoodPlatterBlock.onUse} 中结束，
 * 包裹整个方法的 mixin 把拿到的物品报告到这里。
 */
public final class VirusPlatterService {
    /** Laced platters in loaded chunks, for the round cleanup; the plate NBT stays the authority. / 已加载的放了病毒的餐盘。 */
    private static final Set<VirusPlatterAccess> LACED_PLATTERS = Collections.newSetFromMap(
            Collections.synchronizedMap(new WeakHashMap<>())
    );

    private VirusPlatterService() {
    }

    /**
     * Server only: {@code user} right-clicked the platter at {@code pos} with {@code stack}, a Virus. True when the
     * Virus went onto the platter (the stack is then decremented here).
     * 仅服务端：{@code user} 手持病毒 {@code stack} 右键了 {@code pos} 处的餐盘。病毒放进餐盘时返回 true（此处扣除一支）。
     */
    public static boolean lace(ServerPlayerEntity user, ItemStack stack, BlockPos pos) {
        if (!(user.getWorld().getBlockEntity(pos) instanceof BeveragePlateBlockEntity plate)
                || !(plate instanceof VirusPlatterAccess virus)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        UUID match = activeMatchId();
        boolean living = match != null
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && SparkPlayers.isLivingParticipant(user);
        PathogenRules.PlatterVerdict verdict = PathogenRules.platterVerdict(
                living,
                SwallowedPlayerComponent.isPlayerSwallowed(user),
                plate.getStoredItems().isEmpty(),
                virus.sparkdlc$isVirusLaced()
        );
        switch (verdict) {
            // The already-laced refusal reads like any other: only the Toxicologist may know a platter is laced.
            // 已放病毒的拒绝与其他拒绝看起来一样：只有毒理学家可以知道餐盘里有病毒。
            case UNAVAILABLE, ALREADY_LACED -> {
                user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_unavailable"), true);
                return false;
            }
            case EMPTY -> {
                user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_platter_empty"), true);
                return false;
            }
            case OK -> {
            }
        }
        if (!virus.sparkdlc$laceVirus(user.getUuid(), match)) {
            return false;
        }
        Identifier itemId = Registries.ITEM.getId(stack.getItem());
        stack.decrementUnlessCreative(1, user);
        // To the user alone, like Wathe's poison vial. / 只播给使用者，与 Wathe 的毒药瓶相同。
        user.playSoundToPlayer(SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 0.5F, 1.0F);
        user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_platter_applied"), true);
        NbtCompound extra = new NbtCompound();
        GameRecordManager.putBlockPos(extra, "pos", pos);
        GameRecordManager.recordItemUse(user, itemId, null, extra);
        return true;
    }

    /**
     * Server only: {@code taker} took {@code acquired} from {@code plate}. A Virus on the platter goes onto the item.
     * 仅服务端：{@code taker} 从 {@code plate} 拿走了 {@code acquired}。餐盘上的病毒转到这件物品上。
     */
    public static void onTake(PlayerEntity taker, ItemStack acquired, BlockEntity plate) {
        if (taker.getWorld().isClient() || acquired.isEmpty() || !(plate instanceof VirusPlatterAccess virus)) {
            return;
        }
        UUID lacer = virus.sparkdlc$takeVirus(activeMatchId());
        if (lacer != null) {
            acquired.set(SparkDlcDataComponents.VIRUS_SOURCE, lacer.toString());
        }
    }

    /**
     * Server only: {@code eater} is eating or drinking {@code stack} (Wathe's {@code PoisonUtils.applyFoodPoison}). A
     * Virus on it is spent whatever happens, and makes the eater a carrier when the rules allow.
     * 仅服务端：{@code eater} 正在吃喝 {@code stack}（Wathe 的 {@code PoisonUtils.applyFoodPoison}）。物品上的病毒无论如何都会
     * 用掉；规则允许时使食用者成为带毒者。
     */
    public static void onEat(PlayerEntity eater, ItemStack stack) {
        String source = stack.getOrDefault(SparkDlcDataComponents.VIRUS_SOURCE, null);
        if (source == null || eater.getWorld().isClient()) {
            return;
        }
        stack.remove(SparkDlcDataComponents.VIRUS_SOURCE);
        UUID lacer = parseUuid(source);
        if (lacer != null && eater instanceof ServerPlayerEntity serverEater) {
            VirusService.infectFromFood(serverEater, lacer);
        }
    }

    /** Round start and end: no Virus outlives its round. / 开局与局末：病毒不会留到下一局。 */
    public static void clearLoadedPlates() {
        ArrayList<VirusPlatterAccess> snapshot;
        synchronized (LACED_PLATTERS) {
            snapshot = new ArrayList<>(LACED_PLATTERS);
            LACED_PLATTERS.clear();
        }
        snapshot.forEach(VirusPlatterAccess::sparkdlc$clearVirus);
    }

    public static void track(VirusPlatterAccess plate) {
        LACED_PLATTERS.add(plate);
    }

    public static void untrack(VirusPlatterAccess plate) {
        LACED_PLATTERS.remove(plate);
    }

    /** The match a Virus belongs to; {@code null} outside a recorded match. / 病毒所属的对局；不在记录中的对局时为 {@code null}。 */
    public static @Nullable UUID activeMatchId() {
        GameRecordManager.MatchRecord match = GameRecordManager.getCurrentMatch();
        return GameRecordManager.hasActiveMatch() && match != null ? match.getMatchId() : null;
    }

    private static @Nullable UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
