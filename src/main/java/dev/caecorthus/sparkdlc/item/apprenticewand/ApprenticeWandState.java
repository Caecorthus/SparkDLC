package dev.caecorthus.sparkdlc.item.apprenticewand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;

/**
 * Frozen contract: everything the Apprentice Wand knows, stored on the wand stack as the synced, persistent data
 * component {@code sparkdlc:apprentice_wand}. The state belongs to the item, never to a role (iron rule "items are never
 * bound to a role"): whoever holds the wand casts with its mana and its unlocked spells. The compact constructor
 * normalises any input (mana clamped to 0..{@link ApprenticeWandRules#MAX_MANA}, the Fireball always unlocked, the
 * selection moved to an unlocked spell), so decoded or hand-written components are always valid. Pure and side-neutral:
 * the server writes it, the client only reads it (HUD) or predicts the spell switch.
 * 冻结契约：见习法杖的全部状态，以同步且持久化的数据组件 {@code sparkdlc:apprentice_wand} 存放在法杖物品上。状态属于物品，
 * 从不属于职业（铁令“物品永远不绑定角色”）：谁持有法杖，谁就用它的魔力和已解锁法术施法。紧凑构造器会规整任何输入（魔力限制在
 * 0..{@link ApprenticeWandRules#MAX_MANA}，火球术始终已解锁，选中项移到已解锁的法术上），因此解码或手写的组件始终有效。
 * 纯数据、两端通用：服务端写入，客户端只读（HUD）或预测法术切换。
 *
 * @param mana         current mana / 当前魔力
 * @param unlockedMask bit {@code spell.ordinal()} set when the spell is unlocked / 法术已解锁时置位
 * @param selected     ordinal of the selected spell / 选中法术的序号
 */
public record ApprenticeWandState(int mana, int unlockedMask, int selected) {
    /** Declared before {@link #INITIAL}, whose constructor masks with it. / 声明在 INITIAL 之前，其构造器要用它做掩码。 */
    private static final int ALL_SPELLS = (1 << WandSpell.count()) - 1;

    /** A fresh wand: full mana, only the Fireball. / 新法杖：满魔力，只有火球术。 */
    public static final ApprenticeWandState INITIAL =
            new ApprenticeWandState(ApprenticeWandRules.MAX_MANA, WandSpell.FIREBALL.bit(), WandSpell.FIREBALL.ordinal());

    /** Persistent codec: {@code {mana, unlocked, selected}}, all optional. / 持久化编解码：三个字段都可省略。 */
    public static final Codec<ApprenticeWandState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("mana", INITIAL.mana()).forGetter(ApprenticeWandState::mana),
            Codec.INT.optionalFieldOf("unlocked", INITIAL.unlockedMask()).forGetter(ApprenticeWandState::unlockedMask),
            Codec.INT.optionalFieldOf("selected", INITIAL.selected()).forGetter(ApprenticeWandState::selected)
    ).apply(instance, ApprenticeWandState::new));

    /** Network codec: three var-ints. / 网络编解码：三个 var-int。 */
    public static final PacketCodec<ByteBuf, ApprenticeWandState> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, ApprenticeWandState::mana,
            PacketCodecs.VAR_INT, ApprenticeWandState::unlockedMask,
            PacketCodecs.VAR_INT, ApprenticeWandState::selected,
            ApprenticeWandState::new
    );

    public ApprenticeWandState {
        mana = Math.max(0, Math.min(ApprenticeWandRules.MAX_MANA, mana));
        unlockedMask = (unlockedMask & ALL_SPELLS) | WandSpell.FIREBALL.bit();
        if (selected < 0 || selected >= WandSpell.count() || (unlockedMask & (1 << selected)) == 0) {
            selected = WandSpell.FIREBALL.ordinal();
        }
    }

    public WandSpell selectedSpell() {
        return WandSpell.byOrdinal(selected);
    }

    public boolean isUnlocked(WandSpell spell) {
        return (unlockedMask & spell.bit()) != 0;
    }

    public boolean canAfford(WandSpell spell) {
        return mana >= spell.manaCost();
    }

    public ApprenticeWandState withMana(int newMana) {
        return new ApprenticeWandState(newMana, unlockedMask, selected);
    }

    /** Mana after a cast of {@code spell}; callers check {@link #canAfford} first. / 施放后的状态，调用方先检查 canAfford。 */
    public ApprenticeWandState spend(WandSpell spell) {
        return withMana(mana - spell.manaCost());
    }

    /** Regeneration step, capped at the maximum. / 一次回复，封顶。 */
    public ApprenticeWandState regenerate() {
        return withMana(mana + ApprenticeWandRules.REGEN_AMOUNT);
    }

    public ApprenticeWandState unlock(WandSpell spell) {
        return new ApprenticeWandState(mana, unlockedMask | spell.bit(), selected);
    }

    /**
     * The next unlocked spell after the selected one, wrapping around; the same state when only one is unlocked.
     * 选中项之后的下一个已解锁法术（循环）；只解锁了一个时返回原状态。
     */
    public ApprenticeWandState cycle() {
        int count = WandSpell.count();
        for (int step = 1; step <= count; step++) {
            int candidate = (selected + step) % count;
            if ((unlockedMask & (1 << candidate)) != 0) {
                return new ApprenticeWandState(mana, unlockedMask, candidate);
            }
        }
        return this;
    }
}
