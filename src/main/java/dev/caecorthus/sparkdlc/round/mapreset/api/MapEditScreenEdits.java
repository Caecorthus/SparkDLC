package dev.caecorthus.sparkdlc.round.mapreset.api;

import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Contract seam for a feature whose own packet changes the world when a player confirms a screen (the vending
 * machine's goods, the neon pillar's blink settings). Such a change arrives outside the interaction manager's ledger
 * scope, and later than the click that opened the screen: a co-editor's Save in between would save that click's mark
 * away, and the change itself would then be dropped when the editor leaves. Outside an editing copy both members do
 * nothing (one volatile read).
 * 功能自己的数据包在玩家确认界面时改动世界（售货机的货品、霓虹灯柱的闪烁设置）所用的契约接缝。这类改动发生在交互管理器的账本
 * 作用域之外，并且晚于打开界面的那次点击：其间若有协作编辑者保存，那次点击的标记就被存掉了，改动本身会在编辑者离开时被丢弃。
 * 不在编辑副本内时，两个成员都不做任何事（一次 volatile 读取）。
 */
public final class MapEditScreenEdits {
    /** An open attribution; closing it records what changed. / 一段开启的归属；关闭时记录发生的改动。 */
    public interface Edit extends AutoCloseable {
        @Override
        void close();
    }

    private static final Edit NONE = () -> { };

    private MapEditScreenEdits() {
    }

    /**
     * The player changed the copy they stand in: it has unsaved work. Call where the change is applied.
     * 玩家改动了所在的副本：它有未保存的工作。在应用改动之处调用。
     */
    public static void count(ServerPlayerEntity player) {
        SlimeMapEdits.markPlayerEdit(player);
    }

    /**
     * Attributes the block writes made until the returned edit is closed to the player, as the interaction manager
     * does for a click: they count as unsaved work and enter the player's personal undo list. A block entity changed
     * in place is reported through {@link MapEditBlockEdits#beforeBlockEntityEdit} inside it. Use in a
     * try-with-resources.
     * 把直到返回的编辑关闭为止所做的方块写入归属给该玩家，与交互管理器对一次点击所做的相同：它们计为未保存工作，并进入该玩家的
     * 个人撤销列表。原地修改的方块实体在其中通过 {@link MapEditBlockEdits#beforeBlockEntityEdit} 报告。请配合
     * try-with-resources 使用。
     */
    public static Edit begin(ServerPlayerEntity player) {
        if (!SlimeMapEdits.isEditingCopy(player.getWorld())) return NONE;
        MapEditChangeLedger.Scope scope = MapEditChangeLedger.begin(player);
        return scope::close;
    }
}
