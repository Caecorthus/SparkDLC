package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.client.hud.topleft.*;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

/** Owner-synced task rows appended at the existing task-list seam. */
public final class MapTaskHud {
    private MapTaskHud() { }
    public static boolean occupiesRow(PlayerEntity player) {
        return player!=null && SparkDlcServerConnection.isConfirmedServer() && !player.isSpectator()
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()==GameWorldComponent.GameStatus.ACTIVE
                && (MapTaskPlayerComponent.KEY.get(player).taskId()!=null || MapTaskPlayerComponent.KEY.get(player).tokens()>0);
    }
    public static TaskListTail renderAfterLayout(PlayerEntity player,TextRenderer text,DrawContext context,float delta,TaskListTail tail) {
        if (!occupiesRow(player)) return tail;
        var task=MapTaskPlayerComponent.KEY.get(player);
        if (task.taskId()!=null) {
            String type=task.scene().replace("minigame:","minigame.");
            tail=row(context,text,tail,Text.translatable("hud.sparkdlc.map_tasks."+type,task.progress()));
        }
        if (task.tokens()>0) tail=row(context,text,tail,Text.translatable("hud.sparkdlc.map_tasks.tokens",task.tokens()));
        return tail;
    }
    private static TaskListTail row(DrawContext context,TextRenderer renderer,TaskListTail tail,Text text) {
        var layout=TopLeftHud.layout(); float offset=tail.nextOffset();
        context.getMatrices().push(); context.getMatrices().translate(0,TopLeftHudLayout.ROW_PITCH*offset,0);
        int right=context.drawTextWithShadow(renderer,text,layout.taskX(),layout.firstTaskY(),0xFFE0CC86);
        context.getMatrices().pop(); TopLeftHud.rowShown(1); TopLeftHud.rowDrawn(right);
        return tail.then(offset,text);
    }
}
