/*
 * Derived from StarRailExpress BarbarianRoleData (startBerserk, finishBerserk, the Speed renewal) and BarbarianRole
 * (onPsychoGiveItem, onPsychoOver) at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeItem;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Barbarian's berserk form (魔了形态, owner 2026-12-09): {@link BarbarianRules#BERSERK_TICKS} of Wathe's psycho mode
 * without a bat, with the Barbarian Blade in hand, Speed V and no psycho armour, and a death when it runs out. Server
 * only. {@link BarbarianProtection} starts it; nothing else does.
 *
 * <p><b>Start.</b> A psycho that already runs is taken over first: a Depression psycho ends the way a survivor leaves
 * it (its stash comes back), any other one is stopped. Then Wathe's {@code startPsycho(VISIBLE_QUIET)} runs inside the
 * batless scope ({@link #isStartingBatless}, read by {@code BarbarianPsychoMixin}), the psycho timer is set to the
 * form's length and the armour to 0 (Wathe's psycho armour is a shield and would absorb the next attack; the form's
 * rule is that the next attack kills). The blade goes into a free hotbar slot, else into the selected slot, whose stack
 * moves to the hidden main inventory (then the off hand, then the floor; never deleted). Wathe's own hotbar lock
 * (no slot change during a psycho unless to a bat) then keeps the server's selection on the blade.</p>
 *
 * <p><b>While it runs</b> (end of every server tick, for the players in the form only): the blade is put back into
 * the main hand if a screen moved it within the hotbar, and Speed V is renewed if something took it.</p>
 *
 * <p><b>End.</b> The form is over when its psycho is: the timer ran out, or Wathe's {@code killPlayer} stopped it on the
 * way to a death. This is settled at the end of the server tick, never inside the psycho's own stop: a player who is
 * then still a living Barbarian of an ACTIVE round dies of {@link SparkDlcDeathReasons#BARBARIAN_BERSERK_END} (forced,
 * no killer, trait-terminal; a death of the role's own rule, listed in {@code gradle/verify/damage-parity.gradle}); one
 * held in spectator mode (swallowed, inside a Rift Gate) dies on the first tick back. A real death clears the form in
 * {@code KillPlayer.AFTER} before that, so it never kills twice and the real death keeps its reason; a role change, a
 * reset and the round end clear it without a death. Clearing takes back the blade the form granted (one stack; the
 * blade's own rule deletes every blade of a dead holder), removes the form's own Speed and zeroes the component.</p>
 *
 * 野人的魔了形态（所有者 2026-12-09）：{@link BarbarianRules#BERSERK_TICKS} 的 Wathe 疯魔——没有球棒、手持野人利刃、速度 V、没有
 * 疯魔护甲，形态结束即死亡。仅服务端。只有 {@link BarbarianProtection} 会开始它。
 *
 * <p><b>开始。</b>已在进行的疯魔先被接管：抑郁疯魔按幸存者退出的方式结束（暂存的背包归还），其他疯魔直接停止。随后在无球棒作用域内
 * （{@link #isStartingBatless}，由 {@code BarbarianPsychoMixin} 读取）执行 Wathe 的 {@code startPsycho(VISIBLE_QUIET)}，把疯魔
 * 计时设为形态时长、护甲设为 0（Wathe 的疯魔护甲是一层护盾，会吸收下一次攻击；而形态的规则是下一次攻击致死）。利刃放入快捷栏空位，
 * 否则放入当前选中格，原物品移入隐藏的主背包（其次副手，再次掉落在地；绝不删除）。此后 Wathe 自身的快捷栏锁（疯魔期间只能切到
 * 球棒）让服务端的选中格停在利刃上。</p>
 *
 * <p><b>进行中</b>（每个服务器刻末，只针对处于形态中的玩家）：若界面操作把利刃在快捷栏内移走，把主手放回利刃；速度 V 被移除时
 * 重新给予。</p>
 *
 * <p><b>结束。</b>疯魔结束即形态结束：计时到点，或 Wathe 的 {@code killPlayer} 在通往死亡的路上停止了它。结算放在服务器刻末，绝不在
 * 疯魔自身的停止过程中：届时仍是 ACTIVE 回合中存活野人的玩家死于 {@link SparkDlcDeathReasons#BARBARIAN_BERSERK_END}（强制、没有
 * 击杀者、词条终结死因；职业自身规则造成的死亡，列于 {@code gradle/verify/damage-parity.gradle}）；被留在旁观模式的（被吞下、在
 * 裂隙门内）在回来的第一刻死亡。真正的死亡会先在 {@code KillPlayer.AFTER} 中清除形态，因此绝不会杀两次，真正的死亡保留其死因；
 * 身份变更、重置与回合结束则不带死亡地清除形态。清除时收回形态发放的利刃（一把；利刃自身的规则会删除死者身上的所有利刃）、移除
 * 形态自己的速度并把组件清零。</p>
 */
public final class BarbarianBerserkService {
    /** The player whose psycho this service is starting right now; server thread. / 本服务此刻正在为其开始疯魔的玩家；服务端线程。 */
    private static final ThreadLocal<PlayerEntity> STARTING_BATLESS = new ThreadLocal<>();
    /** Players whose form runs (or waits for its end to be settled); server thread only. / 形态进行中（或等待结算结束）的玩家；仅服务端线程。 */
    private static final Set<UUID> RUNNING = new LinkedHashSet<>();
    private static boolean registered;

    private BarbarianBerserkService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Any role assignment ends a running form without a death: the form belongs to the role it started under.
        // 任何身份分配都会不带死亡地结束进行中的形态：形态属于开始它时的那个身份。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                clear(serverPlayer);
            }
        });
        ResetPlayer.EVENT.register(BarbarianBerserkService::clear);
        // A real death in the form: cleanup only, the death keeps its reason. / 形态中的真实死亡：只做清理，死亡保留其死因。
        KillPlayer.AFTER.register((victim, killer, reason) -> clear(victim));
        ServerTickEvents.END_SERVER_TICK.register(BarbarianBerserkService::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearAll(world.getServer()));
        // A form survives a relog in the component and the psycho's own NBT; the world clock went on meanwhile, so
        // the owner's end tick is set again from the psycho time that is left.
        // 形态经组件与疯魔自身的 NBT 在重新登录后保留；其间世界时钟继续走，因此按剩余的疯魔时间重新设置本人的结束刻。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> resume(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RUNNING.clear());
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.BARBARIAN_BERSERK_END));
    }

    /**
     * Whether {@code player}'s form runs or still waits for its end to be settled. Server side; the client reads
     * {@link BarbarianComponent#isBerserk()}. / {@code player} 的形态是否在进行或仍在等待结算结束。服务端使用；客户端读取
     * {@link BarbarianComponent#isBerserk()}。
     */
    public static boolean inForm(PlayerEntity player) {
        return BarbarianComponent.KEY.get(player).berserkEndTick() != 0L;
    }

    /**
     * Whether this service is starting {@code owner}'s psycho right now, which gets no bat
     * ({@code BarbarianPsychoMixin}). / 本服务此刻是否正在开始 {@code owner} 的疯魔——这次疯魔不发球棒
     * （{@code BarbarianPsychoMixin}）。
     */
    public static boolean isStartingBatless(PlayerEntity owner) {
        return owner != null && STARTING_BATLESS.get() == owner;
    }

    /** Starts the form of {@code player} (see the class comment). / 开始 {@code player} 的形态（见类注释）。 */
    static void start(ServerPlayerEntity player) {
        // Take over a psycho that already runs, before the form is marked: its end is not the form's.
        // 在标记形态之前接管已在进行的疯魔：它的结束不是形态的结束。
        SparkTraitsApi.endDepressionPsycho(player);
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            psycho.stopPsycho();
        }
        PlayerEntity outer = STARTING_BATLESS.get();
        STARTING_BATLESS.set(player);
        try {
            psycho.startPsycho(PsychoType.VISIBLE_QUIET);
        } finally {
            if (outer == null) {
                STARTING_BATLESS.remove();
            } else {
                STARTING_BATLESS.set(outer);
            }
        }
        // After ON_PSYCHO_START, so no listener's scaling of the timer or the armour survives. No armour: Wathe's
        // psycho armour is a shield, and the next attack on the form kills.
        // 在 ON_PSYCHO_START 之后设置，监听器对计时或护甲的缩放都不保留。没有护甲：Wathe 的疯魔护甲是一层护盾，而形态中的下一次
        // 攻击致死。
        psycho.setArmour(0);
        psycho.setPsychoTicks(BarbarianRules.BERSERK_TICKS);
        BarbarianComponent.KEY.get(player)
                .setBerserkEndTick(player.getServerWorld().getTime() + BarbarianRules.BERSERK_TICKS);
        RUNNING.add(player.getUuid());
        grantBlade(player);
        applySpeed(player, BarbarianRules.BERSERK_TICKS);
        player.getServerWorld().playSound(null, player.getBlockPos(), SoundEvents.ENTITY_RAVAGER_ROAR,
                SoundCategory.PLAYERS, 1.0F, 0.9F);
        player.sendMessage(Text.translatable("message.sparkdlc.barbarian.berserk")
                .formatted(Formatting.DARK_RED, Formatting.BOLD), true);
    }

    /**
     * Server only: ends the form of {@code player} without a death (a role change, a reset, the round end, a real
     * death's cleanup); nothing when none runs. The component is zeroed first, so the psycho stop below is not read as
     * the form running out. / 仅服务端：不带死亡地结束 {@code player} 的形态（身份变更、重置、回合结束、真实死亡后的清理）；
     * 没有形态时不做任何事。先把组件清零，下方停止疯魔才不会被当作形态到时。
     */
    public static void clear(ServerPlayerEntity player) {
        if (!inForm(player)) {
            return;
        }
        BarbarianComponent.KEY.get(player).setBerserkEndTick(0L);
        RUNNING.remove(player.getUuid());
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        // Only a psycho that still runs is stopped: Wathe's killPlayer or reset may have stopped it already, and a
        // second stop would take another player's psychosActive count (its type is back to PUBLIC).
        // 只停止仍在进行的疯魔：Wathe 的 killPlayer 或重置可能已经停止了它，再停一次会扣掉其他玩家的 psychosActive 计数
        // （其类型已回到 PUBLIC）。
        if (psycho.getPsychoTicks() > 0) {
            psycho.stopPsycho();
            psycho.sync();
        }
        takeBackBlade(player);
        removeOwnSpeed(player);
    }

    /**
     * End of the server tick: keeps every running form (blade in hand, Speed V) and settles the ones whose psycho is
     * over (see the class comment). / 服务器刻末：维持每个进行中的形态（手持利刃、速度 V），并结算疯魔已结束的形态（见类注释）。
     */
    static void tick(MinecraftServer server) {
        if (RUNNING.isEmpty()) {
            return;
        }
        List<UUID> running = new ArrayList<>(RUNNING);
        for (UUID uuid : running) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null) {
                // Offline: the form waits in the component and resumes on join. / 离线：形态留在组件中，加入时恢复。
                RUNNING.remove(uuid);
                continue;
            }
            if (!inForm(player)) {
                RUNNING.remove(uuid);
                continue;
            }
            int psychoTicks = PlayerPsychoComponent.KEY.get(player).getPsychoTicks();
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            boolean livingBarbarian = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && BarbarianRules.isBarbarian(game.getRole(player))
                    && GameFunctions.isPlayerPlayingAndAlive(player);
            if (psychoTicks > 0) {
                if (livingBarbarian && SparkPlayers.isLivingParticipant(player)
                        && !SparkTraitsApi.isDepressionPsychoActive(player)) {
                    holdBlade(player);
                    applySpeed(player, psychoTicks);
                }
                continue;
            }
            if (!livingBarbarian) {
                clear(player);
            } else if (SparkPlayers.isLivingParticipant(player)) {
                expire(player);
            }
            // Else alive but held in spectator mode: the form waits and ends on the first tick back.
            // 否则是活着但被留在旁观模式：形态等待，在回来的第一刻结束。
        }
    }

    /** The form ran out: cleanup, the message, then the death. / 形态到时：清理、提示，然后死亡。 */
    private static void expire(ServerPlayerEntity player) {
        clear(player);
        player.sendMessage(Text.translatable("message.sparkdlc.barbarian.berserk_end")
                .formatted(Formatting.DARK_RED), true);
        GameFunctions.killPlayer(player, true, null, SparkDlcDeathReasons.BARBARIAN_BERSERK_END, true);
    }

    private static void clearAll(@Nullable MinecraftServer server) {
        if (server != null) {
            for (UUID uuid : new ArrayList<>(RUNNING)) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
                if (player != null) {
                    clear(player);
                }
            }
        }
        RUNNING.clear();
    }

    /** Rejoin and rewind both restore the form from NBT, not its server tick membership or absolute deadline.
     * 重连与回溯都会从 NBT 恢复形态，但还需重新加入刻末结算，并按剩余时间校正结束刻。 */
    public static void resume(ServerPlayerEntity player) {
        if (!inForm(player)) {
            RUNNING.remove(player.getUuid());
            return;
        }
        RUNNING.add(player.getUuid());
        int psychoTicks = PlayerPsychoComponent.KEY.get(player).getPsychoTicks();
        if (psychoTicks > 0) {
            BarbarianComponent.KEY.get(player).setBerserkEndTick(player.getServerWorld().getTime() + psychoTicks);
        }
    }

    /**
     * Puts one Barbarian Blade into the hotbar and selects it: a free hotbar slot, else the selected slot, whose stack
     * is kept (hidden main inventory, else the empty off hand, else dropped at the player's feet).
     * 把一把野人利刃放入快捷栏并选中：优先快捷栏空位，否则当前选中格，原物品保留（隐藏的主背包，其次空着的副手，否则掉落在脚下）。
     */
    private static void grantBlade(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int slot = -1;
        if (PlayerInventory.isValidHotbarIndex(inventory.selectedSlot)
                && inventory.getStack(inventory.selectedSlot).isEmpty()) {
            slot = inventory.selectedSlot;
        }
        for (int hotbar = 0; slot < 0 && hotbar < PlayerInventory.getHotbarSize(); hotbar++) {
            if (inventory.getStack(hotbar).isEmpty()) {
                slot = hotbar;
            }
        }
        if (slot < 0) {
            slot = PlayerInventory.isValidHotbarIndex(inventory.selectedSlot) ? inventory.selectedSlot : 0;
            ItemStack displaced = inventory.getStack(slot);
            inventory.setStack(slot, ItemStack.EMPTY);
            keepDisplaced(player, displaced);
        }
        inventory.setStack(slot, new ItemStack(SparkDlcItems.barbarianKnife()));
        select(player, slot);
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }

    private static void keepDisplaced(ServerPlayerEntity player, ItemStack displaced) {
        PlayerInventory inventory = player.getInventory();
        for (int main = PlayerInventory.getHotbarSize(); main < inventory.main.size(); main++) {
            if (inventory.main.get(main).isEmpty()) {
                inventory.main.set(main, displaced);
                return;
            }
        }
        if (inventory.offHand.get(0).isEmpty()) {
            inventory.offHand.set(0, displaced);
            return;
        }
        player.dropItem(displaced, false, true);
    }

    /**
     * The blade stays in the main hand: when the selected slot holds none but another hotbar slot does (a screen
     * moved it), that slot is selected. Wathe's hotbar lock refuses the client's own slot changes during a psycho.
     * 利刃保持在主手：选中格没有利刃而快捷栏其他格有时（界面操作移动了它），选中那一格。疯魔期间客户端自己的切格由 Wathe 的
     * 快捷栏锁拒绝。
     */
    private static void holdBlade(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        if (BarbarianKnifeItem.isBlade(inventory.getMainHandStack())) {
            return;
        }
        for (int hotbar = 0; hotbar < PlayerInventory.getHotbarSize(); hotbar++) {
            if (BarbarianKnifeItem.isBlade(inventory.getStack(hotbar))) {
                select(player, hotbar);
                return;
            }
        }
    }

    /** The server's selected slot does not sync by itself. / 服务端的选中格不会自行同步。 */
    private static void select(ServerPlayerEntity player, int slot) {
        player.getInventory().selectedSlot = slot;
        player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(slot));
    }

    /** Takes back the one blade the form granted: the held one first. / 收回形态发放的那一把利刃：优先手中的那把。 */
    private static void takeBackBlade(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int slot = BarbarianKnifeItem.isBlade(inventory.getMainHandStack()) ? inventory.selectedSlot : -1;
        for (int index = 0; slot < 0 && index < inventory.size(); index++) {
            if (BarbarianKnifeItem.isBlade(inventory.getStack(index))) {
                slot = index;
            }
        }
        if (slot >= 0) {
            inventory.setStack(slot, ItemStack.EMPTY);
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }

    /**
     * Speed V for what is left of the form, shown as an icon without particles; an equal or stronger Speed that is
     * already there is left alone, so the effect packet is sent only when something took the form's layer.
     * 形态剩余时间内的速度 V，显示图标、没有粒子；已有同级或更强的速度时不动它，因此只有形态的这一层被拿走时才发送效果数据包。
     */
    private static void applySpeed(ServerPlayerEntity player, int ticks) {
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed != null && speed.getAmplifier() >= BarbarianRules.BERSERK_SPEED_AMPLIFIER) {
            return;
        }
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, ticks,
                BarbarianRules.BERSERK_SPEED_AMPLIFIER, false, false, true));
    }

    /**
     * Removes the form's own Speed layer and nothing else: the visible layer must be the form's (its level, no
     * particles, not ambient). / 只移除形态自己的那层速度：当前显示的这一层必须是形态的（同等级、无粒子、非环境效果）。
     */
    private static void removeOwnSpeed(ServerPlayerEntity player) {
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed != null && speed.getAmplifier() == BarbarianRules.BERSERK_SPEED_AMPLIFIER
                && !speed.shouldShowParticles() && !speed.isAmbient()) {
            player.removeStatusEffect(StatusEffects.SPEED);
        }
    }
}
