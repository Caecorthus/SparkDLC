/*
 * Derived from StarRailExpress MaChenXuRoleData (tickTricks, tickWail, finishEcho, executeParasite) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostClock;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffects;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a ghost art leaves running after its cast, kept up once per server tick for WHOEVER cast it: the Shroud's
 * time, the Echo's return window, the Wail's aura, the Parasites and the forced movements. It is a service of its own
 * and not part of the Sack Ghost's ticker, because an art works for any holder (iron rule) and a holder who is no
 * Sack Ghost has no role ticker. It alone counts {@code SHROUD_REMAINING} and {@code ECHO_REMAINING} down. A holder's
 * timers stand still while {@link SackGhostClock#paused} says so for that holder (safe time, time stop), and
 * everything a holder has running ends when the holder stops being a living participant of an ACTIVE round, dies,
 * disconnects or is reset ({@link #clear}). Server thread only.
 * 诡物施放后仍在进行的效果，为任何施放者每服务端刻维护一次：隐身的时间、回响的返回窗口、怨声的光环、寄生与强制位移。它是独立的服务，
 * 不属于布袋鬼的计时器，因为诡物谁持有都能用（铁令），而不是布袋鬼的持有者没有职业计时器。只有它给 {@code SHROUD_REMAINING} 与
 * {@code ECHO_REMAINING} 倒数。{@link SackGhostClock#paused} 对某持有者为真（安全时间、时停）时其计时停走；持有者不再是 ACTIVE 对局
 * 中存活的参与者、死亡、断线或被重置（{@link #clear}）时，其进行中的一切都结束。仅服务端线程。
 */
public final class GhostArtUpkeep {
    /** One Parasite: who cast it and how long it still lasts. / 一个寄生：施放者与剩余时间。 */
    private record Parasite(UUID caster, int remaining) {
    }

    /** By victim, in casting order: a player carries at most one Parasite. / 以受害者为键，按施放顺序：每人至多一个寄生。 */
    private static final Map<UUID, Parasite> PARASITES = new LinkedHashMap<>();
    /** The stack a pending Echo was cast from, by holder; only compared by identity. / 待返回回响所用的物品堆，仅按引用比较。 */
    private static final Map<UUID, ItemStack> ECHO_STACKS = new HashMap<>();
    private static boolean registered;

    private GhostArtUpkeep() {
    }

    /**
     * Idempotent; called by {@link GhostArtFeature#register}, whose death listener calls {@link #clear} for a player
     * who really died. / 幂等；由 {@link GhostArtFeature#register} 调用，后者的死亡监听器会为真正死亡的玩家调用 {@link #clear}。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(GhostArtUpkeep::tick);
        ServerDisconnectCleanup.register((player, server) -> clear(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            PARASITES.clear();
            ECHO_STACKS.clear();
            GhostArtMotions.clearAll();
            GhostArtShroud.clearAll();
            GhostArtEffigy.clearAll();
        });
    }

    /**
     * One server tick of everything the arts have running (what {@code END_SERVER_TICK} calls): each holder's Shroud,
     * Echo and Wail, then the forced movements, then the Parasites. / 诡物进行中的一切的一个服务端刻（{@code END_SERVER_TICK}
     * 调用的方法）：每名持有者的隐身、回响与怨声，然后是强制位移，最后是寄生。
     */
    public static void tick(MinecraftServer server) {
        for (ServerPlayerEntity holder : List.copyOf(server.getPlayerManager().getPlayerList())) {
            SackGhostComponent state = SackGhostComponent.KEY.get(holder);
            if (state.shroudRemaining() <= 0 && state.wailRemaining() <= 0 && state.echoOrigin() == null) {
                continue;
            }
            if (!GhostArtCasting.CASTER.test(holder)) {
                clear(holder);
                continue;
            }
            GhostArtShroud.keepHidden(holder, state);
            if (state.echoOrigin() != null && state.echoWorld() != holder.getWorld().getRegistryKey()) {
                finishEcho(holder);
            }
            // The holder's client counts the Shroud and the Echo down by itself between syncs: tell it when the clock
            // stands (the role's ticker does this only for a Sack Ghost, with the same answer).
            // 持有者的客户端在两次同步之间自行给隐身与回响倒数：时钟停走时要告诉它（职业计时器只为布袋鬼这样做，答案相同）。
            boolean paused = SackGhostClock.paused(holder);
            state.setClockPaused(paused);
            if (paused) {
                continue;
            }
            GhostArtShroud.tick(holder, state);
            if (state.echoOrigin() != null && (state.echoRemaining() <= 0
                    || state.tickDown(SackGhostComponent.Counter.ECHO_REMAINING))) {
                finishEcho(holder);
            }
            tickWail(holder, state);
        }
        GhostArtMotions.tick(server);
        tickParasites(server);
    }

    // ---- Echo / 回响 ----

    /** Whether {@code holder} has an Echo to return along. / {@code holder} 是否有可返回的回响。 */
    public static boolean echoPending(ServerPlayerEntity holder) {
        SackGhostComponent state = SackGhostComponent.KEY.get(holder);
        return state.echoOrigin() != null && state.echoRemaining() > 0;
    }

    static void beginEcho(ServerPlayerEntity holder, SackGhostComponent state, Vec3d origin, ItemStack stack,
                          boolean consumes) {
        state.setEcho(origin, holder.getWorld().getRegistryKey(), consumes);
        state.setEchoRemaining(SackGhostRules.ECHO_WINDOW_TICKS);
        ECHO_STACKS.put(holder.getUuid(), stack);
    }

    /**
     * Ends {@code holder}'s pending Echo (return, timeout, world change, the substitute death, any clear): the
     * afterimage is cancelled, the consumption rolled at the first cast is settled, and the Echo item starts what is
     * left of its 25 s cooldown counted from the first cast. No-op without a pending Echo.
     * 结束 {@code holder} 待返回的回响（返回、超时、换世界、替死、任何清理）：取消残影、结算第一次施放时掷出的消耗，并让回响物品开始
     * 从第一次施放起算的 25 秒冷却的剩余部分。没有待返回的回响时无操作。
     *
     * <p>The cooldown starts here and not at the first cast because vanilla never uses an item on cooldown, and the
     * return is a use of the item. No token marks the casting stack (arts carry no binding data): the remembered
     * stack is consumed if the holder still has that very object, else any Echo art of the holder, as the stacks are
     * interchangeable.
     * 冷却在这里而不是第一次施放时开始，因为原版从不使用冷却中的物品，而返回正是对该物品的一次使用。没有令牌标记施放所用的物品堆（诡物
     * 不带绑定数据）：持有者仍持有记下的那个对象时消耗它，否则消耗持有者任意一件回响诡物，因为它们可以互换。</p>
     */
    public static void finishEcho(ServerPlayerEntity holder) {
        SackGhostComponent state = SackGhostComponent.KEY.get(holder);
        ItemStack remembered = ECHO_STACKS.remove(holder.getUuid());
        Vec3d origin = state.echoOrigin();
        if (origin == null) {
            return;
        }
        int elapsed = SackGhostRules.ECHO_WINDOW_TICKS - state.echoRemaining();
        if (state.echoWorld() == holder.getWorld().getRegistryKey()) {
            SackGhostEffects.send(holder.getServerWorld(), SackGhostEffect.ECHO_DEPART, origin, 0, holder.getId());
        }
        boolean consumes = state.echoConsumes();
        state.clearEcho();
        state.setEchoRemaining(0);
        if (consumes) {
            consumeEcho(holder, remembered);
        }
        holder.getItemCooldownManager().set(SparkDlcItems.ghostArt(GhostArt.ECHO),
                Math.max(1, SackGhostRules.ART_COOLDOWN_TICKS - Math.max(0, elapsed)));
    }

    private static void consumeEcho(ServerPlayerEntity holder, @Nullable ItemStack remembered) {
        PlayerInventory inventory = holder.getInventory();
        ItemStack any = null;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (GhostArtGuards.artOf(stack) != GhostArt.ECHO) {
                continue;
            }
            if (stack == remembered) {
                any = stack;
                break;
            }
            if (any == null) {
                any = stack;
            }
        }
        if (any == null && GhostArtGuards.artOf(holder.currentScreenHandler.getCursorStack()) == GhostArt.ECHO) {
            any = holder.currentScreenHandler.getCursorStack();
        }
        if (any != null) {
            any.decrement(1);
            inventory.markDirty();
        }
    }

    // ---- Wail / 怨声 ----

    private static void tickWail(ServerPlayerEntity holder, SackGhostComponent state) {
        int remaining = state.wailRemaining();
        if (remaining <= 0) {
            return;
        }
        ServerWorld world = holder.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // Ticks since the cast, 1..100: a pulse on every 20th. / 施放以来的刻数 1..100：每第 20 刻一次脉冲。
        int elapsed = SackGhostRules.WAIL_DURATION_TICKS - remaining + 1;
        boolean pulse = elapsed % SackGhostRules.WAIL_PULSE_INTERVAL_TICKS == 0;
        double radiusSquared = SackGhostRules.WAIL_RADIUS * SackGhostRules.WAIL_RADIUS;
        Map<UUID, Integer> exposure = state.wailExposure();
        Set<UUID> exposed = new HashSet<>();
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (!SackGhostTargets.artTarget(holder, target, game, GhostArt.WAIL)
                    || holder.squaredDistanceTo(target) > radiusSquared || !holder.canSee(target)) {
                continue;
            }
            exposed.add(target.getUuid());
            int ticks = exposure.merge(target.getUuid(), 1, Integer::sum);
            if ((ticks - 1) % SackGhostRules.WAIL_SLOW_INTERVAL_TICKS == 0) {
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, SackGhostRules.WAIL_SLOW_TICKS,
                        SackGhostRules.wailSlowAmplifier(ticks), false, false, true));
            }
            if (pulse) {
                GhostArtCasting.drain(holder, target, GhostArt.WAIL.baseSan());
            }
        }
        // Leaving the area or the holder's sight starts the exposure over. / 离开范围或持有者的视线后，暴露时间从头计。
        exposure.keySet().retainAll(exposed);
        state.setWailRemaining(remaining - 1);
    }

    // ---- Parasite / 寄生 ----

    /** Whether {@code target} carries a Parasite, whoever cast it. / {@code target} 身上是否有寄生，不论谁施放。 */
    public static boolean isParasitized(ServerPlayerEntity target) {
        return PARASITES.containsKey(target.getUuid());
    }

    static void startParasite(ServerPlayerEntity caster, ServerPlayerEntity target) {
        PARASITES.put(target.getUuid(), new Parasite(caster.getUuid(), SackGhostRules.PARASITE_DURATION_TICKS));
        SackGhostVictimComponent.KEY.get(target).setParasiteTicks(SackGhostRules.PARASITE_DURATION_TICKS);
        if (shouldExecute(caster, target)) {
            execute(caster, target);
        }
    }

    /**
     * The execution rule: the victim has real mood and it is 0 or less, or it feeds the Parasite with its virtual
     * health ({@link #feedsVirtually}) and that is used up. Any other victim without real mood is never executed
     * (nothing was drained from it).
     * 处决规则：受害者有真实心情值且不高于 0，或以虚拟血量供寄生吸取（{@link #feedsVirtually}）且已耗尽。其他没有真实心情值的受害者
     * 永不被处决（没有被削减过）。
     */
    private static boolean shouldExecute(ServerPlayerEntity caster, ServerPlayerEntity victim) {
        return feedsVirtually(victim)
                ? SackGhostComponent.KEY.get(caster).virtualHealth(victim.getUuid()) <= 0
                : SackGhostMood.hasRealMood(victim) && SackGhostRules.isEmptyMood(SackGhostMood.mood(victim));
    }

    /**
     * Whether a Parasite drains {@code victim}'s virtual health, the pool the realm melee uses, in place of its SAN:
     * the Operators of a Rain-Prayer Village have no sanity, and the Parasite does nothing else to its victim.
     * 寄生是否改为吸取 {@code victim} 的虚拟血量（里世界近战所用的那一池）而非 SAN：祈雨村的干员没有心情值，而寄生对受害者别无其他效果。
     */
    static boolean feedsVirtually(ServerPlayerEntity victim) {
        return !SackGhostMood.hasRealMood(victim)
                && RainVillageRoundComponent.KEY.get(victim.getWorld()).isMember(victim);
    }

    private static void pulseParasite(ServerPlayerEntity caster, ServerPlayerEntity victim) {
        if (feedsVirtually(victim)) {
            SackGhostComponent.KEY.get(caster).damageVirtualHealth(victim.getUuid(),
                    SackGhostRules.toVirtualDamage(GhostArt.PARASITE.baseSan()));
        } else {
            GhostArtCasting.drain(caster, victim, GhostArt.PARASITE.baseSan());
        }
    }

    private static void tickParasites(MinecraftServer server) {
        if (PARASITES.isEmpty()) {
            return;
        }
        // A kill may clear other entries through the death hook: walk a snapshot of the keys.
        // 击杀可能经死亡钩子清掉其他条目：遍历键的快照。
        for (UUID id : new ArrayList<>(PARASITES.keySet())) {
            Parasite parasite = PARASITES.get(id);
            if (parasite == null) {
                continue;
            }
            ServerPlayerEntity victim = server.getPlayerManager().getPlayer(id);
            if (victim == null) {
                PARASITES.remove(id);
                continue;
            }
            ServerPlayerEntity caster = server.getPlayerManager().getPlayer(parasite.caster);
            if (caster == null || !GhostArtCasting.CASTER.test(caster) || !SackGhostTargets.artTarget(caster, victim,
                    GameWorldComponent.KEY.get(victim.getWorld()), GhostArt.PARASITE)) {
                endParasite(victim, true);
                continue;
            }
            SackGhostVictimComponent mark = SackGhostVictimComponent.KEY.get(victim);
            if (SackGhostClock.paused(caster)) {
                // The victim's own count runs on the server tick: hold it at what is really left.
                // 受害者自身的计数按服务端刻走：把它按住在真实剩余值上。
                if (mark.parasiteTicks() != parasite.remaining) {
                    mark.setParasiteTicks(parasite.remaining);
                }
                continue;
            }
            int left = parasite.remaining - 1;
            if (left % SackGhostRules.PARASITE_PULSE_INTERVAL_TICKS == 0) {
                pulseParasite(caster, victim);
            }
            if (shouldExecute(caster, victim)) {
                execute(caster, victim);
            } else if (left <= 0) {
                endParasite(victim, true);
            } else {
                PARASITES.put(id, new Parasite(parasite.caster, left));
                if (mark.parasiteTicks() != left) {
                    mark.setParasiteTicks(left);
                }
            }
        }
    }

    /**
     * The Parasite's kill: ONE attack of whoever cast it, with reason {@code sparkdlc:sack_ghost_parasite}, outright
     * in both damage modes and at pierce 0, so shields, immunities and death-savers answer it. The Parasite is gone
     * first, whatever becomes of the attack (a shield that stops it does not face it again next tick).
     * 寄生的击杀：施放者的一次攻击，死因 {@code sparkdlc:sack_ghost_parasite}，两种伤害模式下都是直接击杀、穿透为 0，因此护盾、免疫与
     * 保命都会对它作答。无论攻击结局如何，寄生都先行消失（挡下它的护盾不会在下一刻再次面对它）。
     */
    private static void execute(ServerPlayerEntity caster, ServerPlayerEntity victim) {
        endParasite(victim, false);
        ServerWorld world = victim.getServerWorld();
        GhostArtCasting.sound(world, victim.getPos(), SoundEvents.PARTICLE_SOUL_ESCAPE.value(), SoundCategory.HOSTILE,
                0.6F, 0.55F);
        DamageSource source = world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, null, caster);
        BodyHit hit = BodyHit.of(victim, source, caster, SparkDlcDeathReasons.SACK_GHOST_PARASITE)
                .onEachPart(new float[dev.caecorthus.sparkdlc.health.BodyPart.values().length])
                .outright()
                .build();
        Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, caster,
                SparkDlcDeathReasons.SACK_GHOST_PARASITE));
    }

    /**
     * Removes the Parasite on {@code victim}: its books, the victim's own mark and the world effect; {@code tell}
     * shows the victim that it is over. / 移除 {@code victim} 身上的寄生：账目、受害者自身的标记与世界特效；{@code tell} 为真时提示
     * 受害者寄生已结束。
     */
    private static void endParasite(ServerPlayerEntity victim, boolean tell) {
        Parasite parasite = PARASITES.remove(victim.getUuid());
        if (parasite == null) {
            return;
        }
        SackGhostVictimComponent.KEY.get(victim).setParasiteTicks(0);
        ServerPlayerEntity caster = victim.getServer().getPlayerManager().getPlayer(parasite.caster);
        SackGhostEffects.send(victim.getServerWorld(), SackGhostEffect.PARASITE, victim.getPos(), 0, victim.getId(),
                caster == null ? -1.0F : caster.getId());
        if (tell) {
            victim.sendMessage(Text.translatable(GhostArtCasting.PARASITE_ENDED_KEY).formatted(Formatting.GRAY), true);
        }
    }

    // ---- Clear / 清理 ----

    /**
     * Ends everything the arts have running for or on {@code player}: the Shroud (its cooldown starts), a pending
     * Echo (settled), the Wail, the Parasites the player cast and the one the player carries, the movements the
     * player causes or undergoes, and the player's effigy. Called on a real death, a disconnect, when the player
     * stops being a living participant, and by {@code SackGhostService.reset} (role assignment, Wathe's reset, round
     * end). / 结束诡物为 {@code player} 或在其身上进行的一切：隐身（开始冷却）、待返回的回响（结算）、怨声、其施放的寄生与其身上的
     * 寄生、其造成或承受的位移，以及其草人。在真正死亡、断线、不再是存活参与者时调用，也由 {@code SackGhostService.reset}
     * （身份分配、Wathe 重置、回合结束）调用。
     */
    public static void clear(ServerPlayerEntity player) {
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        UUID uuid = player.getUuid();
        if (SackGhostForms.has(player, SackGhostFormComponent.SHROUD) || state.shroudRemaining() > 0) {
            SackGhostForms.breakShroud(player);
        }
        GhostArtShroud.forget(uuid);
        finishEcho(player);
        ECHO_STACKS.remove(uuid);
        if (state.wailRemaining() > 0) {
            state.setWailRemaining(0);
            SackGhostEffects.send(player.getServerWorld(), SackGhostEffect.WAIL, player.getPos(), 0, player.getId(),
                    (float) SackGhostRules.WAIL_RADIUS);
        }
        endParasite(player, false);
        for (UUID id : new ArrayList<>(PARASITES.keySet())) {
            Parasite parasite = PARASITES.get(id);
            if (parasite == null || !parasite.caster.equals(uuid)) {
                continue;
            }
            ServerPlayerEntity victim = player.getServer().getPlayerManager().getPlayer(id);
            if (victim == null) {
                PARASITES.remove(id);
            } else {
                endParasite(victim, true);
            }
        }
        GhostArtMotions.clear(player);
        GhostArtEffigy.discardOwnedBy(player);
    }
}
