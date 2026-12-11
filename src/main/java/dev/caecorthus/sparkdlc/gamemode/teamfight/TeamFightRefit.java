package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.EndRefitC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenRefitS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.RefitApplyC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.RefitInstallC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.StartRefitC2SPayload;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Refitting a loadout gun in TACZ's own refit screen (owner 2026-12-05). Server only.
 * <p>
 * The refit screen works on the gun in the player's hand, so for the time it is open the server lends a preview gun
 * ({@link TaczGuns#refitPreviewGun}): unlocked, empty, and with every attachment marked as one TACZ gives nothing back
 * for. {@link #start} stores the loadout like a save and puts the preview gun into the selected hotbar slot, or an
 * empty one that it then selects, or in place of the held stack, which is kept in the player's saved
 * {@link TeamFightLoadoutComponent} meanwhile. {@link #install} is a click in the screen's list of everything the
 * catalog offers; taking an attachment off is TACZ's own unload message; {@link #apply} replaces the preview gun by
 * a preset or refit code, possibly another gun of the same place. {@link #end} reads the attachments off the
 * preview gun into the stored loadout, through the same sanitizing as a save, takes the gun back, returns the held
 * stack and opens the loadout screen again.
 * <p>
 * A refit is allowed in a world without a Wathe game, to a spectator at any time (owner 2026-12-06) and, in a team
 * fight round, to a living Operator during the truce. It never outlives that: a session also ends, keeping the attachments when the preview gun is still there, at
 * the end of the server tick in which its player died, the condition stopped holding, the preview gun left its slot
 * (it is then removed wherever it went) or five minutes passed; when its player leaves; and when any Wathe game
 * starts, right before Wathe empties the inventories ({@code ON_GAME_START} precedes
 * {@code GameFunctions.baseInitialize}). Wathe's player reset empties the inventory, so it drops the session and the
 * kept stack with it. A join removes preview guns and returns a stack a crash left in the component.
 * <p>
 * 在 TACZ 自己的改枪界面中改装配装里的枪（所有者 2026-12-05）。仅服务端。
 * <p>
 * 改枪界面操作的是玩家手中的枪，因此界面打开期间由服务端借出一把预览枪（{@link TaczGuns#refitPreviewGun}）：未上锁、无弹药，且每个
 * 配件都带有标记，TACZ 卸下它们时不返还任何东西。{@link #start} 像保存一样存下配装，并把预览枪放进选中的快捷栏位；该栏位非空时放进
 * 一个空的快捷栏位并选中它；都没有时顶替手持的物品堆，后者暂存在玩家存档的 {@link TeamFightLoadoutComponent} 中。{@link #install}
 * 对应在界面“目录提供的全部配件”列表中的一次点击；卸下配件走 TACZ 自己的卸载消息；{@link #apply} 按改枪方案或改枪码替换预览枪，
 * 也可以换成同一位置的另一把枪。{@link #end} 把预览枪上的配件读入已保存的配装
 * （与保存经过同样的校正），收回预览枪，归还手持的物品堆，并重新打开配装界面。
 * <p>
 * 所在世界没有 Wathe 对局时可以改装；旁观者随时可以改装（所有者 2026-12-06）；团队战对局中，存活的干员在非交战时间内可以改装。改装不会超出这一范围：玩家死亡、上述条件不再
 * 成立、预览枪离开其栏位（此时无论它去了哪里都会被清除）或超过五分钟时，会话在该服务端刻结束时结束（预览枪还在时保留配件）；玩家
 * 离开时结束；任何 Wathe 对局开始时也会结束，且恰在 Wathe 清空物品栏之前（{@code ON_GAME_START} 先于
 * {@code GameFunctions.baseInitialize}）。Wathe 重置玩家时会清空物品栏，因此会话与暂存的物品堆随之丢弃。玩家加入时会清除预览枪，
 * 并归还崩溃后留在组件里的物品堆。
 */
public final class TeamFightRefit {
    private static final int MAX_TICKS = 5 * 60 * 20;
    // How far around its player a preview gun that left the inventory is looked for.
    // 预览枪离开物品栏后，在玩家周围多大范围内寻找它。
    private static final double STRAY_RANGE = 8.0;

    // Server thread only. / 仅服务端线程访问。
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    /**
     * One open refit: the hotbar slot of the preview gun, the slot that was selected before when the refit selected
     * another one (else -1), which gun of the loadout it is, and the server tick it began at.
     * 一次进行中的改装：预览枪所在的快捷栏位、改装改选了栏位时原先选中的栏位（否则为 -1）、它是配装中的哪把枪，以及开始时的服务端刻。
     */
    private record Session(MinecraftServer server, int slot, int selectedBefore, boolean secondary, Identifier gunId,
                           int startTick) {
    }

    private TeamFightRefit() {
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(OpenRefitS2CPayload.ID, OpenRefitS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StartRefitC2SPayload.ID, StartRefitC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StartRefitC2SPayload.ID, (payload, context) ->
                start(context.player(), payload.loadout(), payload.secondary()));
        PayloadTypeRegistry.playC2S().register(RefitInstallC2SPayload.ID, RefitInstallC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RefitInstallC2SPayload.ID, (payload, context) ->
                install(context.player(), payload.slot(), payload.attachment()));
        PayloadTypeRegistry.playC2S().register(RefitApplyC2SPayload.ID, RefitApplyC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RefitApplyC2SPayload.ID, (payload, context) ->
                apply(context.player(), payload.choice()));
        PayloadTypeRegistry.playC2S().register(EndRefitC2SPayload.ID, EndRefitC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EndRefitC2SPayload.ID, (payload, context) ->
                end(context.player()));

        ServerTickEvents.END_SERVER_TICK.register(TeamFightRefit::tick);
        // On the server thread and before the leaver is saved, so the saved inventory holds no preview gun.
        // 在服务端线程上、且先于离开者存档执行，因此存档的物品栏里不会有预览枪。
        ServerDisconnectCleanup.register((player, server) -> finish(player, false, false));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> recover(handler.getPlayer()));
        // Wathe empties the inventory of everyone who plays right after this event, whatever the mode.
        // 无论什么模式，Wathe 都会在这个事件之后立即清空所有参与者的物品栏。
        GameEvents.ON_GAME_START.register(mode -> finishAll());
        ResetPlayer.EVENT.register(TeamFightRefit::forget);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
    }

    /**
     * The loadout screen's refit button. Refused with a chat line where a refit is not allowed, and silently without
     * TACZ or when the loadout has no gun the catalog grants in that place.
     * 配装界面的“改装”按钮。不允许改装时以一行聊天消息拒绝；没有 TACZ，或配装在该位置没有目录准许的枪时，静默拒绝。
     */
    static void start(ServerPlayerEntity player, Loadout wish, boolean secondary) {
        // A refit the client never closed ends first; the player hears of the new one only.
        // 客户端始终没有关闭的上一次改装先行结束；玩家只会收到新一次改装的提示。
        finish(player, false, false);
        returnStash(player);
        if (!TaczGuns.isLoaded()) {
            return;
        }
        if (!player.isAlive() || !allowed(player)) {
            player.sendMessage(Text.translatable("message.sparkdlc.team_fight.refit_unavailable")
                    .formatted(Formatting.RED), false);
            return;
        }
        Loadout granted = TeamFightLoadouts.sanitize(wish, TeamFightLoadouts.catalog(),
                TeamFightSettingsComponent.get(player.server).armorSets());
        GunChoice choice = (secondary ? granted.secondary() : granted.primary()).orElse(null);
        if (choice == null) {
            return;
        }
        ItemStack preview = TaczGuns.refitPreviewGun(choice.gunId(), choice.attachmentsByName(),
                player.getRegistryManager());
        if (preview.isEmpty()) {
            return;
        }
        // In the truce this hands the kit out anew, so the hotbar is looked at only afterwards.
        // 非交战时间内这一步会重新发放装备，因此之后才查看快捷栏。
        TeamFightService.storeLoadout(player, wish);

        PlayerInventory inventory = player.getInventory();
        int selected = inventory.selectedSlot;
        int slot = selected;
        if (!inventory.getStack(selected).isEmpty()) {
            for (int candidate = 0; candidate < PlayerInventory.getHotbarSize(); candidate++) {
                if (inventory.getStack(candidate).isEmpty()) {
                    slot = candidate;
                    break;
                }
            }
        }
        if (slot != selected) {
            inventory.selectedSlot = slot;
            player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(slot));
        } else if (!inventory.getStack(slot).isEmpty()) {
            TeamFightLoadoutComponent.KEY.get(player).stashForRefit(slot, inventory.removeStack(slot));
        }
        inventory.setStack(slot, preview);
        SESSIONS.put(player.getUuid(), new Session(player.server, slot, slot == selected ? -1 : selected, secondary,
                choice.gunId(), player.server.getTicks()));
        // The client must hold the gun before it is told to open the screen. / 客户端必须先拿到枪，再被告知打开界面。
        player.playerScreenHandler.sendContentUpdates();
        ServerPlayNetworking.send(player, new OpenRefitS2CPayload(secondary));
    }

    /**
     * A click in the refit screen's list: {@code attachment} goes onto the preview gun in {@code slot} when the
     * catalog lists that pair for the gun, replacing what is there. Nothing is consumed and nothing handed back.
     * 改枪界面列表中的一次点击：目录为这把枪列出该组合时，把 {@code attachment} 装到预览枪的 {@code slot} 槽，替换原有配件。
     * 不消耗任何东西，也不返还任何东西。
     */
    static void install(ServerPlayerEntity player, GunSlot slot, Identifier attachment) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            return;
        }
        ItemStack gun = player.getInventory().getStack(session.slot());
        if (!TaczGuns.isRefitPreview(gun)) {
            return;
        }
        GunCatalog catalog = TeamFightLoadouts.catalog();
        GunCatalog.GunEntry entry = catalog.gun(session.gunId());
        if (entry == null || !catalog.allows(entry, slot, attachment)) {
            return;
        }
        if (TaczGuns.installVirtual(gun, attachment, player.getRegistryManager())) {
            TaczGuns.refitChanged(player, gun);
        }
    }

    /**
     * A refit preset or refit code applied in the screen (owner 2026-12-09): the preview gun is replaced by one built
     * from {@code wish}, every slot at once. The gun may change to another the catalog grants in the same place
     * (primary or secondary), and the loadout then takes that gun when the refit ends; attachments the catalog does
     * not offer that gun are dropped, as a save drops them. Ignored without a session, for a gun of the other place
     * or one the catalog does not list.
     * 在界面中应用改枪方案或改枪码（所有者 2026-12-09）：预览枪被替换为按 {@code wish} 构建的一把，所有槽位一次到位。枪可以换成目录在
     * 同一位置（主武器或副武器）准许的另一把，改装结束时配装便采用这把枪；目录没有为该枪提供的配件会被去掉，与保存时相同。没有会话、
     * 枪属于另一位置或目录未列出该枪时忽略。
     */
    static void apply(ServerPlayerEntity player, GunChoice wish) {
        Session session = SESSIONS.get(player.getUuid());
        if (session == null) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        if (!TaczGuns.isRefitPreview(inventory.getStack(session.slot()))) {
            return;
        }
        GunChoice granted = TeamFightLoadouts.sanitizeGun(wish, TeamFightLoadouts.catalog(), session.secondary())
                .orElse(null);
        if (granted == null) {
            return;
        }
        ItemStack preview = TaczGuns.refitPreviewGun(granted.gunId(), granted.attachmentsByName(),
                player.getRegistryManager());
        if (preview.isEmpty()) {
            return;
        }
        inventory.setStack(session.slot(), preview);
        if (!granted.gunId().equals(session.gunId())) {
            SESSIONS.put(player.getUuid(), new Session(session.server(), session.slot(), session.selectedBefore(),
                    session.secondary(), granted.gunId(), session.startTick()));
        }
        TaczGuns.refitChanged(player, preview);
    }

    /** The refit screen closed. / 改枪界面已关闭。 */
    static void end(ServerPlayerEntity player) {
        finish(player, true, true);
    }

    /**
     * Ends {@code player}'s refit, if one is open, as closing the screen does, but without opening the loadout
     * screen again: the round starts over and the kit is about to be handed out anew.
     * 结束 {@code player} 进行中的改装（若有），效果与关闭界面相同，但不再重新打开配装界面：回合即将重新开始，装备马上要重新发放。
     */
    static void close(ServerPlayerEntity player) {
        finish(player, true, false);
    }

    /**
     * Ends {@code player}'s session, if any. With the preview gun still in its slot the attachments on it become the
     * loadout's, through the same path as a save; {@code tell} is its one chat line. Otherwise the gun is removed
     * wherever it went and the loadout stays as {@link #start} stored it.
     * 结束 {@code player} 的会话（若有）。预览枪仍在其栏位时，枪上的配件经由与保存相同的路径成为配装的配件；{@code tell} 决定是否
     * 发出那唯一的一行聊天提示。否则无论预览枪去了哪里都将其清除，配装保持 {@link #start} 保存时的样子。
     */
    private static void finish(ServerPlayerEntity player, boolean tell, boolean reopen) {
        Session session = SESSIONS.remove(player.getUuid());
        if (session == null) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack gun = inventory.getStack(session.slot());
        boolean intact = TaczGuns.isRefitPreview(gun);
        Map<GunSlot, Identifier> fitted = new EnumMap<>(GunSlot.class);
        if (intact) {
            TaczGuns.attachmentsOf(gun).forEach((name, id) -> {
                GunSlot slot = GunSlot.byName(name);
                if (slot != null) {
                    fitted.put(slot, id);
                }
            });
            inventory.setStack(session.slot(), ItemStack.EMPTY);
        } else {
            purge(player);
        }
        // Before the loadout is stored: in the truce that takes the whole kit back and hands it out anew, and a kit
        // item returned after it would be a second one.
        // 必须在保存配装之前：非交战时间内保存会收回整套装备并重新发放，在那之后才归还的装备物品就成了多出来的一件。
        returnStash(player);
        if (session.selectedBefore() >= 0 && inventory.selectedSlot == session.slot()) {
            inventory.selectedSlot = session.selectedBefore();
            player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(session.selectedBefore()));
        }
        if (intact) {
            Loadout stored = TeamFightService.loadoutOf(player);
            Optional<GunChoice> choice = Optional.of(new GunChoice(session.gunId(), fitted));
            boolean applied = TeamFightService.storeLoadout(player,
                    session.secondary() ? stored.withSecondary(choice) : stored.withPrimary(choice));
            if (tell) {
                TeamFightService.tellLoadoutStored(player, applied);
            }
        }
        player.playerScreenHandler.sendContentUpdates();
        if (reopen) {
            TeamFightService.openLoadout(player);
        }
    }

    private static void finishAll() {
        for (UUID id : List.copyOf(SESSIONS.keySet())) {
            Session session = SESSIONS.get(id);
            ServerPlayerEntity player = session == null ? null : session.server().getPlayerManager().getPlayer(id);
            if (player == null) {
                SESSIONS.remove(id);
            } else {
                finish(player, true, false);
            }
        }
    }

    private static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        int now = server.getTicks();
        for (UUID id : List.copyOf(SESSIONS.keySet())) {
            Session session = SESSIONS.get(id);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (session == null || player == null) {
                // Not online: what the saved inventory and component still hold is settled when the player joins.
                // 玩家不在线：存档的物品栏与组件里还留着的东西在其加入时处理。
                SESSIONS.remove(id);
            } else if (!player.isAlive() || now - session.startTick() > MAX_TICKS || !allowed(player)
                    || !TaczGuns.isRefitPreview(player.getInventory().getStack(session.slot()))) {
                finish(player, true, false);
            }
        }
    }

    // No Wathe game in the player's world, the truce of a team fight round the player fights in, or a spectator
    // (owner 2026-12-06): somebody watching a round, dead or never in it, fits the guns of the next one.
    // 玩家所在世界没有 Wathe 对局、玩家正参与的团队战对局处于非交战时间，或玩家是旁观者（所有者 2026-12-06）：正在观战的人，
    // 无论是已阵亡还是从未参战，都可以为下一局改装枪械。
    private static boolean allowed(ServerPlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE
                || player.isSpectator()
                || TeamFightService.fightsInTruce(player);
    }

    /**
     * Gives the stack a refit moved out of the way back: into its slot, else anywhere, else at the player's feet. A
     * dead player gets it at their feet, where the rest of their inventory went. Does nothing when no stack is kept.
     * 归还改装时挪开的物品堆：放回原栏位，否则放进任意空位，再否则丢在玩家脚下。玩家已死亡时直接丢在脚下，其物品栏的其余部分也在那里。
     * 没有暂存物品堆时不做任何事。
     */
    static void returnStash(ServerPlayerEntity player) {
        TeamFightLoadoutComponent component = TeamFightLoadoutComponent.KEY.get(player);
        int slot = component.refitStashSlot();
        ItemStack stash = component.takeRefitStash();
        if (stash.isEmpty()) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        if (!player.isAlive()) {
            player.dropItem(stash, false);
        } else if (slot >= 0 && slot < inventory.size() && inventory.getStack(slot).isEmpty()) {
            inventory.setStack(slot, stash);
        } else if (!inventory.insertStack(stash)) {
            player.dropItem(stash, false);
        }
    }

    // A preview gun is only ever lent: one that got out of its slot (moved, thrown, dropped on death) is removed.
    // 预览枪只是借出的：离开了自己栏位的预览枪（被移动、丢出或死亡掉落）一律清除。
    private static void purge(ServerPlayerEntity player) {
        clearPreviewGuns(player.getInventory());
        ScreenHandler handler = player.currentScreenHandler;
        if (TaczGuns.isRefitPreview(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
        }
        player.getWorld().getEntitiesByClass(ItemEntity.class, player.getBoundingBox().expand(STRAY_RANGE),
                item -> TaczGuns.isRefitPreview(item.getStack())).forEach(ItemEntity::discard);
    }

    private static void clearPreviewGuns(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (TaczGuns.isRefitPreview(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
            }
        }
    }

    // A server that stopped in the middle of a refit saved the preview gun in the inventory and the stack it
    // replaced in the component.
    // 在改装中途停止的服务器会把预览枪存进物品栏，把被它顶替的物品堆存进组件。
    private static void recover(ServerPlayerEntity player) {
        SESSIONS.remove(player.getUuid());
        clearPreviewGuns(player.getInventory());
        returnStash(player);
    }

    // Wathe's reset has just emptied the inventory, the preview gun with it; the stack kept aside goes the same way.
    // Wathe 的重置刚刚清空了物品栏，预览枪也在其中；暂存在一旁的物品堆同样丢弃。
    private static void forget(ServerPlayerEntity player) {
        SESSIONS.remove(player.getUuid());
        TeamFightLoadoutComponent.KEY.get(player).takeRefitStash();
    }
}
