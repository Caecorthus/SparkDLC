package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditSelection;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRoomDoorC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/**
 * The world interaction of picking: while a pick is armed (the editor screen closed itself for it), clicks in the
 * world write the two corners and the finish key completes the capture. Area picks take the corners; position picks
 * take where the player stands with the direction they face — the redesign's "pos1/pos2 与脚下朝向拾取". Every
 * captured click is swallowed, so arming never breaks a block or places one by accident.
 * 取点的世界交互：取点预备期间（编辑界面为此自行关闭），世界中的点击写入两个角，完成键结束捕获。区域取点用角点；位置取点用
 * 玩家站定位置与其脚下朝向——即重设计的“pos1/pos2 与脚下朝向拾取”。每次捕获的点击都被吞掉，因此取点从不会意外地
 * 破坏或放置方块。
 */
public final class MapEditPicking {
    private MapEditPicking() {
    }

    public static boolean armed() {
        return MapEditClientState.armedPick() != null;
    }

    /**
     * Left click: the first corner of an area pick. Returns true when the click was consumed and the attack must
     * not happen.
     * 左键：区域取点的第一个角。返回 true 表示点击已被消费，攻击不得发生。
     */
    public static boolean onAttack(MinecraftClient client) {
        MapEditPickTarget target = MapEditClientState.armedPick();
        if (target == null || client.player == null || client.currentScreen != null) {
            return false;
        }
        if (!target.areaPick()) {
            return true;
        }
        BlockPos pos = lookPos(client);
        if (pos == null) {
            return true;
        }
        MapEditClientState.setSelectionCorner(true, pos);
        hint(client, "pos1", pos);
        return true;
    }

    /**
     * Right click: the second corner of an area pick. Returns true when the click was consumed and the item use
     * must not happen.
     * 右键：区域取点的第二个角。返回 true 表示点击已被消费，物品使用不得发生。
     */
    public static boolean onUse(MinecraftClient client) {
        MapEditPickTarget target = MapEditClientState.armedPick();
        if (target == null || client.player == null || client.currentScreen != null) {
            return false;
        }
        if (target instanceof MapEditPickTarget.RoomDoor door) {
            captureRoomDoor(client, door);
            return true;
        }
        if (!target.areaPick()) {
            return true;
        }
        BlockPos pos = lookPos(client);
        if (pos == null) {
            return true;
        }
        MapEditClientState.setSelectionCorner(false, pos);
        hint(client, "pos2", pos);
        return true;
    }

    /**
     * The finish key: completes whatever pick is armed — a position pick captures the stand-still pose right here,
     * an area pick needs both corners first — and reopens the editor where it was. Without an armed pick nothing
     * happens, so the key stays free for everything else.
     * 完成键：结束当前预备的取点——位置取点就地捕获站定姿态，区域取点先要求两个角——并把界面重开在原处。没有预备的取点时
     * 什么都不发生，按键对其他一切保持空闲。
     */
    public static void onFinishKey(MinecraftClient client) {
        MapEditPickTarget target = MapEditClientState.armedPick();
        if (target == null || client.player == null || client.currentScreen != null) {
            return;
        }
        if (target instanceof MapEditPickTarget.RoomDoor door) {
            captureRoomDoor(client, door);
            return;
        }
        ClientPlayerEntity player = client.player;
        // The corners mean nothing outside the world they belong to: a lobby area captured inside an editing copy
        // would paste the copy's coordinates over the overworld's. Only the world where the capture happens knows
        // the difference, so the refusal lives here and nowhere else.
        // 角点在所属世界之外毫无意义：在编辑副本内捕获的大厅区域会把副本的坐标盖到主世界上。只有捕获发生的世界知道
        // 这种差别，因此拒绝逻辑只存在于此处。
        boolean lobbyTarget = target.scope() == MapEditPickTarget.Scope.LOBBY;
        boolean inOverworld = player.getWorld().getRegistryKey() == net.minecraft.world.World.OVERWORLD;
        if (lobbyTarget ? !inOverworld : !MapEditClientState.inSessionWorld(player.getWorld().getRegistryKey())) {
            player.sendMessage(Text.translatable(lobbyTarget
                    ? "screen.sparkdlc.mapedit.pick.need_lobby_world"
                    : "screen.sparkdlc.mapedit.pick.need_copy_world"), true);
            return;
        }
        if (target.areaPick()) {
            MapEditSelection selection = MapEditClientState.selection();
            Box box = selection.toBox();
            if (box == null) {
                player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.pick.need_both_corners"), true);
                return;
            }
            MapEditClientState.applyAreaCapture(box);
        } else {
            MapEditClientState.applyStandCapture(player.getPos(), player.getYaw(), player.getPitch());
        }
        player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.pick.captured"), true);
        MapEditClientState.setDrawerWanted(true);
        client.setScreen(MapEditScreen.reopen());
    }

    private static void captureRoomDoor(MinecraftClient client, MapEditPickTarget.RoomDoor target) {
        var map = MapEditClientState.sessionMap();
        if (client.world == null || map == null || !MapEditClientState.inSessionWorld(client.world.getRegistryKey())) {
            cancel(client);
            return;
        }
        if (MapEditClientState.revision() != target.revision() || MapEditClientState.dirty() || !MapEditClientState.canSave()) {
            client.player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door.stale"), true);
            cancel(client);
            return;
        }
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            client.player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door.invalid_door"), true);
            return;
        }
        if (!ClientPlayNetworking.canSend(MapEditRoomDoorC2SPacket.ID)) {
            cancel(client);
            return;
        }
        ClientPlayNetworking.send(new MapEditRoomDoorC2SPacket(map, client.world.getRegistryKey().getValue(),
                target.revision(), target.roomIndex(), hit.getBlockPos(), target.bind()));
        cancel(client);
    }

    public static boolean cancel(MinecraftClient client) {
            if (!armed()) return false;
            MapEditClientState.disarmPick();
            MapEditClientState.setDrawerWanted(true);
        client.setScreen(MapEditScreen.reopen());
            return true;
        }

        public static void renderHint(net.minecraft.client.gui.DrawContext draw, Text finishKey) {
            MinecraftClient client = MinecraftClient.getInstance();
            var target = MapEditClientState.armedPick();
            if (target == null || client.currentScreen != null || client.player == null) return;
            double zoom = MapEditDrawContext.guiZoom();
            int canvasWidth = (int) Math.ceil(draw.getScaledWindowWidth() * zoom);
            if (zoom != 1) draw = new MapEditDrawContext(draw, zoom);
            int w = Math.min(360, canvasWidth - 16);
            int x = (canvasWidth - w) / 2, y = 12;
            draw.fill(x, y, x + w, y + 54, 0xE8141413);
            draw.drawBorder(x, y, w, 54, 0xFFD97757);
            String key = "screen.sparkdlc.mapedit.workbench.";
            Text label = Text.translatable("screen.sparkdlc.mapedit.field." + target.fieldKey());
            draw.drawText(client.textRenderer, label, x + 8, y + 7, 0xFFFFC3A8, false);
            Text help = target instanceof MapEditPickTarget.RoomDoor
                    ? Text.translatable("screen.sparkdlc.mapedit.room_door.pick")
                    : Text.translatable(key + (target.areaPick() ? "pick_area_hint" : "pick_pose_hint"));
            draw.drawText(client.textRenderer, help, x + 8, y + 20, 0xFFFAF9F5, false);
            draw.drawText(client.textRenderer, Text.translatable(key + "pick_finish_hint", finishKey), x + 8, y + 34, 0xFFB0AEA5, false);
            if (target.areaPick()) {
                var selection = MapEditClientState.selection();
                String first = selection.pos1() == null ? "—" : selection.pos1().toShortString();
                String second = selection.pos2() == null ? "—" : selection.pos2().toShortString();
                draw.drawCenteredTextWithShadow(client.textRenderer, Text.translatable(key + "pick_progress", first, second),
                        canvasWidth / 2, y + 62, 0xFFFFC3A8);
            }
        }

    /** The clicked block, or the block the feet stand in when the crosshair hits nothing. / 点中的方块；准星没有命中时取脚下所在的方块。 */
    static BlockPos lookPos(MinecraftClient client) {
        HitResult hit = client.crosshairTarget;
        if (hit instanceof BlockHitResult blockHit && hit.getType() != HitResult.Type.MISS) {
            return blockHit.getBlockPos();
        }
        return client.player == null ? null : client.player.getBlockPos();
    }

    private static void hint(MinecraftClient client, String corner, BlockPos pos) {
        if (client.player != null) {
            client.player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.pick.corner",
                    Text.translatable("screen.sparkdlc.mapedit.pick." + corner),
                    pos.getX(), pos.getY(), pos.getZ()), true);
        }
    }
}
