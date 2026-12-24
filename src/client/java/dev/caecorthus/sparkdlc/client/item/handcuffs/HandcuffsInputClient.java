package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsInputRules.Key;
import dev.caecorthus.sparkdlc.client.mixin.input.SelectedSlotFlushInvoker;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickC2SPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The cuffed local player's hands ({@link HandcuffsInputRules}), behind {@code HandcuffsKeyBindingMixin}: the attack
 * key, the use key, the nine hotbar keys (the hotbar wheel hands its pick to vanilla as one press of such a key, so it
 * is covered), pick-item, swap-hands and drop read as released, and a queued press is consumed, not replayed when the
 * cuffs come off. Every reader of those keys sees the same answer: vanilla's {@code handleInputEvents}, the left-click
 * weapons that wrap its {@code wasPressed} calls, and the features that poll {@code isPressed} themselves (sabotage
 * channels, the CQCM mask). The use key is sampled before it is hidden: sneaking and holding it starts an escape,
 * standing shows the hint.
 *
 * <p>An item in use when the cuffs go on is put down each tick before vanilla reads the keys, by
 * {@code clearActiveItem} and never {@code stopUsingItem}: the released use key would otherwise make vanilla release
 * the item, which fires a bow and makes Wathe's knife send its stab.</p>
 *
 * <p>The local clicker's right-click at a player is guarded too ({@link #guardClick}): the selected slot goes first,
 * and a held use key never undoes its own cuffing or take-off.</p>
 *
 * 被铐本地玩家的双手（{@link HandcuffsInputRules}），位于 {@code HandcuffsKeyBindingMixin} 之后：攻击键、使用键、九个快捷栏数字键
 * （快捷栏轮盘把选择以按下一次数字键的形式交给原版，因此同样受约束）、选取物品、换手与丢弃读作未按下，排队的按下被消耗，手铐取下
 * 时不会补发。读取这些按键的各处看到的是同一个答案：原版的 {@code handleInputEvents}、包装其 {@code wasPressed} 调用的左键武器，
 * 以及自行查询 {@code isPressed} 的功能（破坏引导、CQCM 面具）。在使用键被隐藏之前读取它：蹲下按住使用键挣脱，
 * 站立时显示提示。
 *
 * <p>戴上手铐时正在使用的物品，会在每刻原版读取按键之前被放下，用的是 {@code clearActiveItem} 而绝不是 {@code stopUsingItem}：
 * 否则被松开的使用键会让原版释放该物品，弓会射出，Wathe 的刀会发出刺击。</p>
 *
 * <p>本地点击者对玩家的右键也受守卫（{@link #guardClick}）：先发送选中的栏位，按住的使用键也绝不撤销自己刚完成的戴上或取下。</p>
 */
public final class HandcuffsInputClient {
    /** The status description doubles as the hint. / 状态描述同时用作提示。 */
    private static final String HINT_KEY = "effect.sparkdlc.handcuffed.description";
    /**
     * The local clicker's guard on a right-click at a player, before {@link HandcuffsService#TAKE_OFF_PHASE}.
     * 本地点击者对玩家右键的守卫，排在 {@link HandcuffsService#TAKE_OFF_PHASE} 之前。
     */
    private static final Identifier CLICK_GUARD_PHASE = SparkDLC.id("handcuffs_click_guard");
    private static final int NO_TARGET = -1;
    private static boolean useHeld;
    private static int escapeTicks;
    /** Do not fire a held weapon as the cuffs break. / 挣脱时不能让按住的右键触发武器。 */
    private static boolean consumeUntilRelease;
    private static int hintCooldownTicks;
    /** The use key was pressed (not repeated) this tick. / 本刻按下了使用键（而非按住重复）。 */
    private static boolean freshUse;
    /** The player the held use key last reached, and whether they wore the cuffs then. / 按住的使用键上次够到的玩家，及其当时是否戴着手铐。 */
    private static int heldTarget = NO_TARGET;
    private static boolean heldTargetCuffed;

    private HandcuffsInputClient() {
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HandcuffLockpickS2CPacket.ID, (packet, context) -> {
            ClientPlayerEntity player = context.player();
            if (packet.status() == HandcuffLockpickS2CPacket.CLOCK && escapeTicks > 0 && Handcuffs.isCuffed(player)) {
                int seconds = (HandcuffsRules.ESCAPE_TICKS - packet.elapsed()) / 20;
                player.sendMessage(Text.translatable("message.sparkdlc.handcuffs.escaping", seconds), true);
            }
        });
        ClientTickEvents.START_CLIENT_TICK.register(HandcuffsInputClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(HandcuffsInputClient::tickEscape);
        UseEntityCallback.EVENT.addPhaseOrdering(CLICK_GUARD_PHASE, HandcuffsService.TAKE_OFF_PHASE);
        UseEntityCallback.EVENT.register(CLICK_GUARD_PHASE, HandcuffsInputClient::guardClick);
    }

    /**
     * Client only, the local player's right-click at a player. First the selected slot is sent: Fabric sends the
     * take-off's packet itself, without vanilla's slot sync, so a slot picked this tick would reach the server after
     * the click. Then a held use key, which vanilla repeats every four ticks, does not undo what it did: once the
     * player it keeps reaching has been cuffed or freed, the repeats with an empty hand or the cuffs fail until the key
     * is pressed again, so the cuffs do not go on and off while the button is held.
     * 仅客户端：本地玩家对某个玩家的右键。先发送选中的栏位：取下手铐的数据包由 Fabric 自己发送，不经原版的栏位同步，本刻刚选的栏位
     * 否则会晚于点击到达服务端。然后，按住的使用键（原版每四刻重复一次）不会撤销自己刚做的事：它持续够到的那名玩家一旦被铐上或被
     * 解开，空手或拿着手铐的重复都会失败，直到再次按下该键；因此按住按键时手铐不会反复戴上又取下。
     */
    private static ActionResult guardClick(PlayerEntity player, World world, Hand hand, Entity entity,
                                           @Nullable EntityHitResult hit) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!world.isClient() || player != client.player || !(entity instanceof PlayerEntity target)) {
            return ActionResult.PASS;
        }
        ((SelectedSlotFlushInvoker) client.interactionManager).sparkdlc$flushSelectedSlot();
        boolean cuffed = Handcuffs.isCuffed(target);
        if (freshUse || target.getId() != heldTarget) {
            heldTarget = target.getId();
            heldTargetCuffed = cuffed;
            return ActionResult.PASS;
        }
        ItemStack held = player.getMainHandStack();
        return cuffed != heldTargetCuffed && (held.isEmpty() || held.isOf(SparkDlcItems.handcuffs()))
                ? ActionResult.FAIL : ActionResult.PASS;
    }

    /**
     * {@code KeyBinding#isPressed} RETURN. Key bindings are polled many times a frame, also off the client thread
     * (the instinct key): a released key leaves after one field read, a player without cuffs after one component read.
     * {@code KeyBinding#isPressed} 的 RETURN。按键每帧被查询多次，也会在客户端线程之外被查询（本能键）：未按下的按键读一个字段即
     * 返回，没戴手铐的玩家读一次组件即返回。
     */
    public static boolean held(KeyBinding key, boolean pressed) {
        if (!pressed) {
            if (consumeUntilRelease && key == MinecraftClient.getInstance().options.useKey) {
                consumeUntilRelease = false;
            }
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (key == client.options.useKey) {
            if (Handcuffs.isCuffed(client.player)) {
                useHeld = true;
                return false;
            }
            return !consumeUntilRelease;
        }
        return !Handcuffs.isCuffed(client.player) || !HandcuffsInputRules.releases(kind(client.options, key));
    }

    /**
     * {@code KeyBinding#wasPressed} RETURN: the original has already taken the press off the queue.
     * {@code KeyBinding#wasPressed} 的 RETURN：原方法已把这次按下从队列中取走。
     */
    public static boolean clicked(KeyBinding key, boolean pressed) {
        if (!pressed) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (key == client.options.useKey) {
            freshUse = true;
            heldTarget = NO_TARGET;
        }
        if (consumeUntilRelease && key == client.options.useKey) {
            return false;
        }
        return !Handcuffs.isCuffed(client.player) || !HandcuffsInputRules.releases(kind(client.options, key));
    }

    private static void tickEscape(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (!Handcuffs.isCuffed(player)) {
            escapeTicks = 0;
            if (player == null) {
                consumeUntilRelease = false;
            }
            return;
        }
        // Poll once after vanilla has sent sneak. held() sees the key before hiding it; a HEAD veto never reaches it.
        // 等原版发出潜行状态再查询一次。held() 在隐藏按键前读取它；在 HEAD 被拦截时不会读到按下。
        useHeld = false;
        client.options.useKey.isPressed();
        HandcuffsInputRules.UsePress action = HandcuffsInputRules.usePress(useHeld, client.currentScreen != null,
                player.isSneaking(), freshUse && hintCooldownTicks == 0);
        if (action == HandcuffsInputRules.UsePress.ESCAPE) {
            consumeUntilRelease = true;
            if (escapeTicks++ % HandcuffsRules.HOLD_INTERVAL_TICKS == 0) {
                ClientPlayNetworking.send(HandcuffLockpickC2SPacket.holding(true));
            }
            return;
        }
        if (escapeTicks > 0) {
            escapeTicks = 0;
            ClientPlayNetworking.send(HandcuffLockpickC2SPacket.holding(false));
            player.sendMessage(Text.translatable(HINT_KEY), true);
        } else if (action == HandcuffsInputRules.UsePress.HINT) {
            hintCooldownTicks = HandcuffsInputRules.HINT_INTERVAL_TICKS;
            player.sendMessage(Text.translatable(HINT_KEY), true);
        }
    }

    private static void tick(MinecraftClient client) {
        freshUse = false;
        if (hintCooldownTicks > 0) {
            hintCooldownTicks--;
        }
        ClientPlayerEntity player = client.player;
        if (Handcuffs.isCuffed(player) && player.isUsingItem()) {
            player.clearActiveItem();
        }
    }

    private static Key kind(GameOptions options, KeyBinding key) {
        if (key == options.attackKey) {
            return Key.ATTACK;
        }
        if (key == options.useKey) {
            return Key.USE;
        }
        if (key == options.pickItemKey) {
            return Key.PICK_ITEM;
        }
        if (key == options.swapHandsKey) {
            return Key.SWAP_HANDS;
        }
        if (key == options.dropKey) {
            return Key.DROP;
        }
        for (KeyBinding hotbarKey : options.hotbarKeys) {
            if (key == hotbarKey) {
                return Key.HOTBAR;
            }
        }
        return Key.OTHER;
    }
}
