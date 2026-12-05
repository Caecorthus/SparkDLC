package dev.caecorthus.sparkdlc.health.medical;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * What the three medical item families share (owner 2026-12-01): one kind, its uses as vanilla durability
 * ({@code maxDamage = kind.uses()}, one per stack; {@link MedicalTreatments} spends them and the last point removes
 * the item), the tooltip, and the up-front answer to "would a use do something now". Whoever holds the item may use
 * it: no role is asked. The families are {@link InstantMedicalItem}, {@link TimedMedicalItem} and
 * {@link MedkitItem}; the inventory use of every family is {@link MedicalSessions}.
 *
 * 三类医疗物品的共同部分（所有者 2026-12-01）：一个种类、以原版耐久表示的次数（{@code maxDamage = kind.uses()}，每组一个；由
 * {@link MedicalTreatments} 扣除，用掉最后一点即移除物品）、提示文本，以及“现在使用是否会起作用”的预先判定。谁拿到都能用：不询问
 * 任何职业。三类分别是 {@link InstantMedicalItem}、{@link TimedMedicalItem} 与 {@link MedkitItem}；各类在背包中的使用见
 * {@link MedicalSessions}。
 */
public abstract class AbstractMedicalItem extends Item implements MedicalItem {
    private final MedicalKind kind;

    protected AbstractMedicalItem(MedicalKind kind) {
        super(new Item.Settings().maxCount(1).maxDamage(kind.uses()));
        this.kind = kind;
    }

    @Override
    public final MedicalKind medicalKind() {
        return kind;
    }

    /**
     * Whether a right-click use of {@code stack} (no part: the item picks its target, or acts on the whole body) would
     * do something. The server answers with {@link MedicalTreatments#checkHandUse}, which says a refusal on the action
     * bar (not for the held use key's repeat right after an outcome);
     * the user's own client answers the same pure {@link MedicalRules#check} from its own synced state, so it neither
     * swings nor raises the item for a use the server will refuse (the interaction packet is sent either way, so the
     * server still says why). The item cooldown is refused by vanilla before {@code use} runs.
     * 右键使用 {@code stack}（不指定部位：物品自选目标，或作用于全身）是否会起作用。服务端用
     * {@link MedicalTreatments#checkHandUse} 回答，被拒绝时在动作栏说明（紧接在结果之后、按住使用键产生的重复除外）；使用者自己的客户端用自身已同步的状态回答同一个纯逻辑 {@link MedicalRules#check}，因此不会为
     * 服务端将拒绝的使用挥手或举起物品（交互数据包照常发送，服务端仍会说明原因）。物品冷却由原版在 {@code use} 之前拒绝。
     */
    protected final MedicalCheck readiness(PlayerEntity user, ItemStack stack) {
        if (user instanceof ServerPlayerEntity player) {
            return MedicalTreatments.checkHandUse(player, stack, kind);
        }
        return MedicalRules.check(kind, MedicalBodyState.of(user), null, MedicalTreatments.usesLeft(stack, kind));
    }

    /**
     * One treatment per player (owner 2026-12-01): a hand use that passed {@link #readiness} ends the use the player
     * runs from the inventory, silently, as a second inventory click replaces the first
     * ({@link MedicalSessions#cancel}); {@link MedicalSessions#start} ends a hand use the same way. Every family calls
     * it right before its use takes effect. Nothing on a client.
     * 每名玩家同时只有一次治疗（所有者 2026-12-01）：通过了 {@link #readiness} 的手持使用会静默结束玩家在背包中进行的使用，与第二次
     * 背包点击替换第一次一致（{@link MedicalSessions#cancel}）；{@link MedicalSessions#start} 以同样方式结束手持使用。各类物品都在
     * 使用生效之前调用它。客户端上不做任何事。
     */
    protected final void beginHandUse(PlayerEntity user) {
        if (user instanceof ServerPlayerEntity player) {
            MedicalSessions.cancel(player);
        }
    }

    /**
     * Fabric seam: a use spent on the held stack (a medkit spends every second) must not replay the equip animation.
     * Fabric 接缝：在手持物品堆上扣除次数（急救包每秒扣除）不得让其重播换手动画。
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        // Stack data only: the creative search index builds tooltips off-thread with no player.
        // 只读物品堆数据：创造模式搜索索引会在后台线程、无玩家时构建提示文本。
        tooltip.add(Text.translatable(getTranslationKey() + ".tooltip").formatted(Formatting.GRAY));
        tooltip.add(useLine().formatted(Formatting.DARK_GRAY));
        if (kind.uses() > 1) {
            tooltip.add(Text.translatable("item.sparkdlc.medical.tooltip.uses",
                    MedicalTreatments.usesLeft(stack, kind), kind.uses()).formatted(Formatting.DARK_GRAY));
        }
        tooltip.add(Text.translatable("item.sparkdlc.medical.tooltip.inventory").formatted(Formatting.DARK_GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.medical.tooltip.health_mode").formatted(Formatting.DARK_GRAY));
        super.appendTooltip(stack, context, tooltip, type);
    }

    /** How the item is used in hand. / 手持时如何使用。 */
    private MutableText useLine() {
        if (kind.instant()) {
            return Text.translatable("item.sparkdlc.medical.tooltip.instant");
        }
        if (kind.continuous()) {
            return Text.translatable("item.sparkdlc.medical.tooltip.continuous");
        }
        return Text.translatable("item.sparkdlc.medical.tooltip.hold", kind.useTicks() / 20);
    }
}
