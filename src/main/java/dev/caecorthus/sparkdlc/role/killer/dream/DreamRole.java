package dev.caecorthus.sparkdlc.role.killer.dream;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.item.lethalmark.LethalMarks;
import dev.caecorthus.sparkdlc.item.roundbow.RoundBowItem;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import com.mojang.authlib.properties.PropertyMap;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.util.NonlethalMeleeHit;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 巨幕 Dream, a killer: the Dream bow and poison arrows, the Dream axe (two hits on one victim within 30 s kill; three
 * axe kills within 60 s put it on a 60 s cooldown; every accepted swing knocks the victim back like a vanilla melee
 * hit), the Dream pearl, brewed potions and the shop mask (45 s in which the axe sets no cooldown of its own and kills
 * in one hit, a masked bow kill starts a 2 s bow cooldown, a poison arrow per three masked kills, mask music for the
 * world; its start clears the bow and axe cooldowns once the opening cooldown is over, while a cooldown still running
 * holds them, masked or not). Every Dream starts the round with the bow and axe on a 45 s opening cooldown, set on the
 * player at round start and set again when he rejoins, since vanilla keeps no item cooldown across a relog. Per-player
 * state is server-only, keyed by UUID and kept for the round: a round end, a reset or a new role drops it, while a
 * disconnect only takes the mask off (before vanilla saves the leaver), so a Dream who comes back alive in the same
 * round (a reconnect grace such as the Vendetta's) keeps the axe kill window, brewed strength and the rest of the
 * opening cooldown. The bow and the axe are items, never bound to the role (AGENTS.md): any holder playing and alive in
 * an active round uses them by the same rules (the axe's two-hit window and its three-kills cooldown are the axe's);
 * the mask, the brew, the strength, the opening cooldown and the mask kills are the role's. Each arrow and each killing
 * axe blow is one attack of the attack core (owner ruling 2, 2026-12-03): the kill in classic mode, damage on the
 * body-health pool ({@code RoundBowItem.ARROW_DAMAGE}, {@link #AXE_DAMAGE}); the first axe hit only marks, in both
 * modes.
 * 巨幕，杀手：巨幕之弓与毒箭、巨幕之斧（30 秒内对同一目标两次命中即击杀；60 秒内三次斧杀后斧进入 60 秒冷却；每次被受理的
 * 挥砍都像原版近战命中一样击退目标）、巨幕珍珠、调制药水与商店面具（45 秒内斧自身不再进入冷却且一击必杀，戴面具用弓击杀后
 * 弓冷却 2 秒，戴面具每击杀三人得一支毒箭，并向全世界播放面具音乐；开局冷却结束后，戴上面具会清除弓与斧的冷却，而仍在进行的
 * 冷却无论是否戴面具都会生效）。每名巨幕开局时弓与斧有 45 秒开局冷却，在回合开始时设在该玩家身上，重新加入时再次设置，因为
 * 原版不会在重新登录后保留物品冷却。逐玩家状态只在服务端，按 UUID 保存并在本回合内保留：回合结束、重置或新职业会丢弃它，断线
 * 只会摘下面具（在原版保存离开者之前），因此在同一回合内存活回来的巨幕（例如复仇者的重连宽限）保留斧杀窗口、药水力量与剩余的
 * 开局冷却。弓与斧是物品，永不绑定职业（AGENTS.md）：进行中对局里任何在局存活的持有者都按同样的规则使用它们（斧的两击窗口与三杀
 * 冷却属于斧）；面具、调制、力量、开局冷却与面具击杀属于职业。每一箭与每一次致命的斧击都是攻击核心的一次攻击（所有者裁决 2，
 * 2026-12-03）：原模式下为击杀，部位血量池上为伤害（{@code RoundBowItem.ARROW_DAMAGE}、{@link #AXE_DAMAGE}）；斧的第一击在两种
 * 模式下都只做标记。
 */
public final class DreamRole {
    /**
     * The brewed strength as a pierce floor of the protections. Not saved, not on the wire.
     * 药水力量作为保护登记表中的一条穿透下限。不保存，也不上线路。
     */
    public static final Identifier STRENGTH_PIERCE = SparkDLC.id("dream_strength");

    /**
     * The Dream axe's killing blow on the body-health pool, vanilla points (owner ruling 2, 2026-12-03, "给一个伤害吧":
     * 9.0, as the tactical tomahawk), on the part the swinger's look strikes. With health mode off it kills outright, as
     * always. / 巨幕之斧致命的那一下在部位血量池上的伤害，原版点数（所有者裁决 2，2026-12-03，「给一个伤害吧」：9.0，与战术斧相同），
     * 落在挥斧者视线击中的部位。血量模式关闭时仍一如既往直接击杀。
     */
    public static final float AXE_DAMAGE = 9.0F;

    public static final Identifier ID = SparkDLC.id("dream");
    public static final Identifier AXE_DEATH = SparkDLC.id("dream_axe");
    public static final Identifier ARROW_DEATH = SparkDLC.id("poison_arrow");
    public static final Identifier BREW = SparkDLC.id("dream_brew");
    /** Owner 2026-12-12: "制造药水价格下调至25". / 所有者 2026-12-12：「制造药水价格下调至25」。 */
    public static final int BREW_COST = 25;
    private static final int MASKED_BOW_KILL_COOLDOWN_TICKS = 2 * 20;
    private static final String MASK_MARKER = "sparkdlc:dream_mask";
    private static final int OPENING_WEAPON_COOLDOWN_TICKS = 45 * 20;
    /** The axe's pair window: a second hit within it kills. / 斧的成对窗口：窗口内的第二击致命。 */
    private static final int AXE_PAIR_WINDOW_TICKS = 30 * 20;
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Set<ServerWorld> PLAYING_MASK_MUSIC = new HashSet<>();

    private static final class State {
        long openingWeaponsUntil;
        final Map<UUID, Long> axeHits = new HashMap<>();
        final ArrayDeque<Long> axeKills = new ArrayDeque<>();
        long maskUntil;
        long strengthUntil;
        int maskKills;
        ItemStack replacedHead = ItemStack.EMPTY;
    }

    private DreamRole() {}

    public static void register() {
        // Next-hit sight: the axe's open pair windows outline their marked victims for whoever struck the first hit.
        // 下一击透视：斧的成对窗口未结束时，打出第一击的人会看到被标记者的描边。
        LethalMarks.registerSource(DreamRole::pendingAxeVictims);
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (hand == net.minecraft.util.Hand.MAIN_HAND && player.getMainHandStack().isOf(SparkDlcItems.dreamAxe())
                    && target instanceof PlayerEntity victim) {
                DreamAxeItem.attack(player, victim);
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                reset(serverPlayer);
                if (role != null && ID.equals(role.identifier())) {
                    STATES.put(player.getUuid(), new State());
                    player.giveItemStack(SparkDlcItems.dreamBow().getDefaultStack());
                }
            }
        });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) {
                for (ServerPlayerEntity player : server.getPlayers()) {
                    if (!isDream(player)) continue;
                    State state = STATES.computeIfAbsent(player.getUuid(), ignored -> new State());
                    state.openingWeaponsUntil = server.getTime() + OPENING_WEAPON_COOLDOWN_TICKS;
                    applyOpeningWeaponCooldowns(player, state);
                }
            }
        });
        ResetPlayer.EVENT.register(DreamRole::reset);
        // Vanilla does not save item cooldowns, so a Dream who rejoins gets the rest of his opening cooldown back.
        // 原版不保存物品冷却，因此重新加入的巨幕会补回剩余的开局冷却。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            State state = STATES.get(player.getUuid());
            if (state != null && isDream(player)) applyOpeningWeaponCooldowns(player, state);
        });
        // Only the mask ends, before vanilla saves the leaver, so the mask head never comes back on the next login; the
        // rest of the state stays for the round. / 只结束面具，且在原版保存离开者之前，使面具头颅不会在下次登录时回来；
        // 其余状态在本回合内保留。
        ServerDisconnectCleanup.register((player, server) -> {
            State state = STATES.get(player.getUuid());
            if (state != null) endMask(player, state);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            STATES.clear();
            PLAYING_MASK_MUSIC.clear();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                sendMaskMusic(handler.player, shouldPlayMusic(handler.player.getServerWorld())));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            syncMaskMusic(origin);
            sendMaskMusic(player, shouldPlayMusic(destination));
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) {
                server.getPlayers().forEach(DreamRole::reset);
                // A Dream who left during the round and never came back. / 回合中离开且未再回来的巨幕。
                STATES.keySet().removeIf(id -> server.getServer().getPlayerManager().getPlayer(id) == null);
            }
        });
        BuildShopEntries.EVENT.register((player, context) -> {
            if (!isDream(player)) return;
            context.getEntries().removeIf(entry -> !entry.id().equals("lockpick"));
            context.addEntry(new ShopEntry.Builder("sparkdlc:dream_axe", SparkDlcItems.dreamAxe().getDefaultStack(),
                    100, ShopEntry.Type.WEAPON).build());
            context.addEntry(new ShopEntry.Builder("sparkdlc:dream_pearl", SparkDlcItems.dreamPearl().getDefaultStack(),
                    50, ShopEntry.Type.TOOL).stock(1).build());
            context.addEntry(new ShopEntry.Builder("sparkdlc:dream_mask", createMask(), 350, ShopEntry.Type.TOOL)
                    .cooldown(6000).onBuy(playerBuyer -> playerBuyer instanceof ServerPlayerEntity buyer
                            && startMask(buyer)).build());
            context.addEntry(new ShopEntry.Builder("sparkdlc:poison_arrow", SparkDlcItems.poisonArrow().getDefaultStack(),
                    75, ShopEntry.Type.WEAPON).build());
        });
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayerEntity player : world.getPlayers()) {
                State state = STATES.get(player.getUuid());
                if (state != null && (!isActive(player)
                        || state.maskUntil != 0 && world.getTime() >= state.maskUntil)) {
                    endMask(player, state);
                }
            }
            syncMaskMusic(world);
        });
    }

    public static boolean isDream(PlayerEntity player) {
        var role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return role != null && ID.equals(role.identifier());
    }

    static boolean isActive(PlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && isDream(player) && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    public static boolean masked(PlayerEntity player) {
        if (player.getWorld().isClient) return isMask(player.getEquippedStack(EquipmentSlot.HEAD));
        State state = STATES.get(player.getUuid());
        return state != null && state.maskUntil > player.getWorld().getTime();
    }

    public static boolean strengthActive(ServerPlayerEntity player) {
        State state = STATES.get(player.getUuid());
        return isActive(player) && state != null && state.strengthUntil > player.getWorld().getTime();
    }

    /**
     * Registers the brewed strength as a pierce floor of the attack core ({@link #strengthPierce}). Called once, from
     * {@code SparkDLC#registerProtections}.
     * 把药水力量注册为攻击核心的一条穿透下限（{@link #strengthPierce}）。只由 {@code SparkDLC#registerProtections} 调用一次。
     */
    public static void registerHitPierce() {
        Protections.registerPierceFloor(STRENGTH_PIERCE, DreamRole::strengthPierce);
    }

    /**
     * The brewed strength (owner ruling 4, 2026-12-03, "ok"): while it lasts, every attack the Dream makes on another
     * player that is not a forced kill pierces at least one absorbing shield layer, in both damage modes: the floor
     * raises the attack's one pierce budget, which the protections spend by the same arithmetic in classic mode as on
     * the pool, so the Otherworld shield and the Two-Faced curtain give one layer to it there too. It used to be a
     * one-layer pierce scope around each of his classic kills, a wrap of the kill call retired on 2026-12-03. An AXMC
     * round he fires is the round's attack ({@code UsecShieldPierce.isScoped}): it carries the round's own pierce,
     * which is never below this floor, and the floor stays out of it.
     * 药水力量（所有者裁决 4，2026-12-03，「ok」）：持续期间，巨幕对其他玩家发起的每一次非强制击杀的攻击，在两种伤害模式下都至少
     * 击穿一层吸收型护盾：该下限提升攻击唯一的穿透额度，各项保护在原模式下与在血量池上以同样的算术花费它，因此里世界护盾与双面
     * 谢幕在原模式下同样为它让出一层。它原先是包住他每次原模式击杀的一层穿透作用域，即击杀调用上的一个包装，已于 2026-12-03 退役。
     * 他射出的 AXMC 子弹是该子弹的攻击（{@code UsecShieldPierce.isScoped}）：它带着子弹自身的穿透，从不低于本下限，下限不介入其中。
     */
    static int strengthPierce(Attack attack) {
        ServerPlayerEntity killer = attack.killer();
        ServerPlayerEntity victim = attack.victim();
        if (attack.forced() || killer == null || killer == victim || !strengthActive(killer)
                || UsecShieldPierce.isScoped(victim, killer, attack.deathReason())) {
            return 0;
        }
        return 1;
    }

    static void grantStrength(ServerPlayerEntity player) {
        STATES.computeIfAbsent(player.getUuid(), ignored -> new State()).strengthUntil = player.getWorld().getTime() + 600;
    }

    private static void applyOpeningWeaponCooldowns(ServerPlayerEntity player, State state) {
        int remaining = (int) Math.clamp(state.openingWeaponsUntil - player.getWorld().getTime(),
                0L, OPENING_WEAPON_COOLDOWN_TICKS);
        if (remaining == 0) return;
        ExactItemCooldowns.setPastModifiers(player, SparkDlcItems.dreamAxe(), remaining);
        ExactItemCooldowns.setPastModifiers(player, SparkDlcItems.dreamBow(), remaining);
    }

    private static ItemStack createMask() {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponentTypes.PROFILE, new ProfileComponent(Optional.of("Dream"), Optional.empty(), new PropertyMap()));
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, head, tag -> tag.putBoolean(MASK_MARKER, true));
        head.set(DataComponentTypes.CUSTOM_NAME, Text.translatable("item.sparkdlc.dream_mask"));
        return head;
    }

    public static boolean isMask(ItemStack stack) {
        return stack.isOf(Items.PLAYER_HEAD)
                && stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt().getBoolean(MASK_MARKER);
    }

    private static boolean startMask(ServerPlayerEntity player) {
        if (!isActive(player) || masked(player)) return false;
        State state = STATES.computeIfAbsent(player.getUuid(), ignored -> new State());
        state.replacedHead = player.getEquippedStack(EquipmentSlot.HEAD).copy();
        state.maskUntil = player.getWorld().getTime() + 900;
        ItemStack head = createMask();
        player.equipStack(EquipmentSlot.HEAD, head);
        ProfileComponent profile = head.get(DataComponentTypes.PROFILE);
        if (profile != null) profile.getFuture().thenAccept(resolved -> player.getServer().execute(() -> {
            ItemStack equipped = player.getEquippedStack(EquipmentSlot.HEAD);
            if (masked(player) && isMask(equipped)) {
                ItemStack updated = equipped.copy();
                updated.set(DataComponentTypes.PROFILE, resolved);
                player.equipStack(EquipmentSlot.HEAD, updated);
            }
        }));
        state.maskKills = 0;
        state.axeHits.clear();
        state.axeKills.clear();
        if (player.getWorld().getTime() >= state.openingWeaponsUntil) {
            player.getItemCooldownManager().remove(SparkDlcItems.dreamAxe());
            player.getItemCooldownManager().remove(SparkDlcItems.dreamBow());
        }
        player.getItemCooldownManager().remove(SparkDlcItems.dreamPearl());
        syncMaskMusic(player.getServerWorld());
        return true;
    }

    private static void endMask(ServerPlayerEntity player, State state) {
        if (state.maskUntil == 0) return;
        state.maskUntil = 0;
        ItemStack head = player.getEquippedStack(EquipmentSlot.HEAD);
        if (isMask(head)) {
            player.equipStack(EquipmentSlot.HEAD, state.replacedHead);
        } else if (!state.replacedHead.isEmpty()) {
            player.getInventory().offerOrDrop(state.replacedHead);
        }
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (isMask(player.getInventory().getStack(slot))) player.getInventory().removeStack(slot);
        }
        state.replacedHead = ItemStack.EMPTY;
        syncMaskMusic(player.getServerWorld());
    }

    /** A real psycho and the purchased mask share one track. Neither grants the other effect.
     * 疯魔与商店面具共用一条配乐，互不授予对方的能力。 */
    public static boolean shouldPlayMusic(ServerWorld world) {
        return world.getPlayers().stream().anyMatch(player -> isActive(player)
                && (masked(player) || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0));
    }

    private static void syncMaskMusic(ServerWorld world) {
        boolean playing = shouldPlayMusic(world);
        boolean changed = playing ? PLAYING_MASK_MUSIC.add(world) : PLAYING_MASK_MUSIC.remove(world);
        if (changed) {
            for (ServerPlayerEntity listener : world.getPlayers()) sendMaskMusic(listener, playing);
        }
    }

    private static void sendMaskMusic(ServerPlayerEntity recipient, boolean playing) {
        if (recipient.networkHandler != null && ServerPlayNetworking.canSend(recipient, DreamMaskMusicS2CPacket.ID)) {
            ServerPlayNetworking.send(recipient, new DreamMaskMusicS2CPacket(playing));
        }
    }

    private static void reset(ServerPlayerEntity player) {
        State state = STATES.remove(player.getUuid());
        if (state != null) endMask(player, state);
    }

    /**
     * Whether {@code holder} may use the Dream bow or axe on a player now: any holder playing and alive in an active
     * round; no role is read (AGENTS.md). / {@code holder} 此刻能否对玩家使用巨幕之弓或斧：进行中对局里任何在局存活的持有者；
     * 不读取职业（AGENTS.md）。
     */
    private static boolean wields(ServerPlayerEntity holder) {
        return GameWorldComponent.KEY.get(holder.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(holder);
    }

    /**
     * A poison arrow of the Dream bow shot by {@code shooter} strikes {@code victim}: a bow still cooling down (the
     * opening cooldown, a masked kill's 2 s, a forced one) answers nothing, masked or not (PR #28); otherwise the bow's
     * 15 s cooldown is paid at the hit (none while masked), whatever then becomes of it, and the arrow is one attack of
     * the attack core: the kill
     * in classic mode; on the pool {@code RoundBowItem.ARROW_DAMAGE} on the part {@code arrow}'s flight enters, through
     * armour, killing only a lethal pool (owner ruling 2, 2026-12-03). A protected victim makes it a no-op.
     * {@code shooter} 用巨幕之弓射出的毒箭命中 {@code victim}：仍在冷却的弓（开局冷却、面具击杀后的 2 秒、被强制的冷却）无论是否戴
     * 面具都不作答（PR #28）；否则弓的 15 秒冷却在命中时支付（戴面具时没有），无论之后结局如何；这一箭是
     * 攻击核心的一次攻击：原模式下为击杀；血量池上对 {@code arrow} 的飞行轨迹进入的部位经护甲造成 {@code RoundBowItem.ARROW_DAMAGE}，
     * 只有血量池致死才击杀（所有者裁决 2，2026-12-03）。受保护的受害者使这一箭无效。
     */
    public static void arrowHit(ServerPlayerEntity shooter, ServerPlayerEntity victim, PersistentProjectileEntity arrow) {
        if (!wields(shooter) || shooter == victim
                || !VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(shooter, victim)) {
            return;
        }
        if (shooter.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamBow())) return;
        if (!masked(shooter)) shooter.getItemCooldownManager().set(SparkDlcItems.dreamBow(), 300);
        if (!canDamage(shooter, victim, ARROW_DEATH)) return;
        ServerWorld world = victim.getServerWorld();
        Attacks.strike(BodyHit
                .of(victim, world.getDamageSources().arrow(arrow, shooter), shooter, ARROW_DEATH)
                .onProjectile(arrow.getPos(), arrow.getVelocity(), RoundBowItem.ARROW_DAMAGE)
                .build(), () -> GameFunctions.killPlayer(victim, true, shooter, ARROW_DEATH));
    }

    /**
     * A charged swing of the Dream axe by {@code shooter} at {@code victim}; true when the axe answered it. Two hits on
     * one victim within 30 s kill; a masked holder's every hit kills. The first hit of a pair only marks the victim, in
     * both damage modes; the killing hit is one attack of the attack core (owner ruling 2, 2026-12-03): the kill in
     * classic mode, {@link #AXE_DAMAGE} on the part the swinger's look strikes on the pool, killing only a lethal pool.
     * Three axe kills by an unmasked holder within 60 s put the axe on a 60 s cooldown: what the axe owes for a kill,
     * declared on the attack, so a wound that bleeds the victim out counts too (owner ruling 5).
     * {@code shooter} 对 {@code victim} 挥出的一次蓄满的巨幕之斧；斧作答时为 true。30 秒内对同一目标两次命中即击杀；戴面具的持有者
     * 每一击都致命。一对命中中的第一击在两种伤害模式下都只标记目标；致命的一击是攻击核心的一次攻击（所有者裁决 2，2026-12-03）：
     * 原模式下为击杀，血量池上对挥斧者视线击中的部位造成 {@link #AXE_DAMAGE}，只有血量池致死才击杀。未戴面具的持有者 60 秒内三次
     * 斧杀会让斧进入 60 秒冷却：这是斧为击杀欠下的东西，声明在攻击上，因此让受害者流血而死的伤口同样计数（所有者裁决 5）。
     */
    static boolean axeHit(ServerPlayerEntity shooter, ServerPlayerEntity victim) {
        if (!wields(shooter) || shooter == victim || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || !canDamage(shooter, victim, AXE_DEATH)) return false;
        State state = STATES.computeIfAbsent(shooter.getUuid(), ignored -> new State());
        if (shooter.getItemCooldownManager().isCoolingDown(SparkDlcItems.dreamAxe())) return false;
        NonlethalMeleeHit.apply(shooter, victim);
        long now = shooter.getWorld().getTime();
        Long first = state.axeHits.remove(victim.getUuid());
        if (!masked(shooter) && (first == null || now - first > AXE_PAIR_WINDOW_TICKS)) {
            state.axeHits.put(victim.getUuid(), now);
        } else {
            ServerWorld world = victim.getServerWorld();
            Attacks.strike(BodyHit
                    .of(victim, world.getDamageSources().playerAttack(shooter), shooter, AXE_DEATH)
                    .onLook(shooter, AXE_DAMAGE)
                    .whenVictimDies(() -> axeKill(shooter, victim))
                    .build(), () -> GameFunctions.killPlayer(victim, true, shooter, AXE_DEATH));
        }
        return true;
    }

    /**
     * The players {@code shooter} marked with a first axe hit whose 30 s window is open at {@code now}: the axe's own
     * state, whoever holds it ({@link LethalMarks}). A masked holder marks nobody (every hit kills; the mask's start
     * clears the marks). / {@code shooter} 用斧的第一击标记、且 30 秒窗口在 {@code now} 仍未结束的玩家：斧自身的状态，不论持有者
     * 是谁（{@link LethalMarks}）。戴面具的持有者不标记任何人（每一击都致命；面具生效时清空标记）。
     */
    static List<UUID> pendingAxeVictims(ServerPlayerEntity shooter, long now) {
        State state = STATES.get(shooter.getUuid());
        if (state == null || state.axeHits.isEmpty()) return List.of();
        return state.axeHits.entrySet().stream().filter(hit -> now - hit.getValue() <= AXE_PAIR_WINDOW_TICKS)
                .map(Map.Entry::getKey).toList();
    }

    private static boolean canDamage(ServerPlayerEntity shooter, ServerPlayerEntity victim, Identifier action) {
        return SparkFactionApi.canAffectPlayer(shooter, victim, action, GameWorldComponent.KEY.get(shooter.getWorld()));
    }

    /**
     * An axe kill of {@code shooter}, unmasked, whose death holds: the third within 60 s puts the axe on a 60 s
     * cooldown. / {@code shooter} 一次未戴面具、死亡成立的斧杀：60 秒内的第三次让斧进入 60 秒冷却。
     */
    private static void axeKill(ServerPlayerEntity shooter, ServerPlayerEntity victim) {
        if (masked(shooter) || SparkTraitsApi.isLastStandDeathIntercepted(victim)) return;
        State state = STATES.computeIfAbsent(shooter.getUuid(), ignored -> new State());
        long now = shooter.getWorld().getTime();
        while (!state.axeKills.isEmpty() && now - state.axeKills.getFirst() > 1200) state.axeKills.removeFirst();
        state.axeKills.addLast(now);
        if (state.axeKills.size() == 3) {
            state.axeKills.clear();
            shooter.getItemCooldownManager().set(SparkDlcItems.dreamAxe(), 1200);
        }
    }

    /**
     * A confirmed kill by {@code shooter} (any weapon, {@code reason} the death cause's weapon): a masked Dream gets a
     * poison arrow for every third, and a 2 s bow cooldown for a bow kill. The axe's own kill count is the axe's ({@code axeHit}). / {@code shooter} 的一次确认击杀（任何
     * 武器，{@code reason} 为死因的武器）：戴面具的巨幕每三次获得一支毒箭，用弓击杀时弓冷却 2 秒。斧自身的击杀计数属于斧（{@code axeHit}）。
     */
    public static void confirmedKill(ServerPlayerEntity shooter, Identifier reason) {
        State state = STATES.get(shooter.getUuid());
        if (state == null || !isDream(shooter) || !masked(shooter)) return;
        if (ARROW_DEATH.equals(reason)) {
            // A masked bow kill starts a 2 s bow cooldown (PR #26); reason is the cause's weapon, so a bleed-out counts.
            // 戴面具用弓击杀后弓冷却 2 秒（PR #26）；reason 为死因的武器，因此失血而死同样计入。
            shooter.getItemCooldownManager().set(SparkDlcItems.dreamBow(), MASKED_BOW_KILL_COOLDOWN_TICKS);
        }
        if (++state.maskKills == 3) {
            state.maskKills = 0;
            shooter.getInventory().offerOrDrop(SparkDlcItems.poisonArrow().getDefaultStack());
        }
    }

    public static boolean brew(ServerPlayerEntity player) {
        if (!isActive(player)) return false;
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        if (shop.getBalance() < BREW_COST) return false;
        Item[] potions = { SparkDlcItems.dreamSpeedPotion(), SparkDlcItems.dreamStrengthPotion(),
                SparkDlcItems.dreamInvisibilityPotion(), SparkDlcItems.dreamHastePotion() };
        if (!LimitedInventoryDelivery.insertInShownSlot(player,
                potions[player.getRandom().nextInt(potions.length)].getDefaultStack())) {
            return false;
        }
        shop.addToBalance(-BREW_COST);
        return true;
    }
}
