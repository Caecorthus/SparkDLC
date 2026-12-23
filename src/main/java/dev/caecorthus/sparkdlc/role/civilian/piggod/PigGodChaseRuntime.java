package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Owns Pig Chase freeze, psycho, sound, and active-window ticking.
 * 负责皮革噶追杀的冻结、疯魔、声音和生效窗口 tick。
 */
public final class PigGodChaseRuntime {
    private PigGodChaseRuntime() {
    }

    public static void begin(
            ServerPlayerEntity player,
            WitchPlayerComponent component,
            int freezeTicks,
            int chaseTicks
    ) {
        PigChaseWindow window = component.pigChase();
        window.begin(freezeTicks, chaseTicks, player.getX(), player.getY(), player.getZ());
        if (PigGodRules.shouldStartChaseImmediately(freezeTicks, chaseTicks)) {
            startChase(player, window);
        }
        component.sync();
    }

    public static void tick(ServerPlayerEntity player, WitchPlayerComponent component) {
        PigChaseWindow window = component.pigChase();
        if (!window.hasWindow()) {
            return;
        }
        if (!PigGodRules.isPigGod(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            clear(player, component);
            return;
        }

        int activeBeforeTick = window.effectiveWindowTicks();
        boolean shouldSync = tickActiveState(player, window);
        if (activeBeforeTick > 0 && window.effectiveWindowTicks() == 0) {
            component.startDeferredCooldownNow();
            shouldSync = true;
        }
        if (shouldSync) {
            component.sync();
        }
    }

    /** A chase can borrow an existing psycho without owning its shield. / 追杀也能沿用已有的疯魔，此时护盾不属于追杀。 */
    public static boolean ownsPsychoShield(ServerPlayerEntity player) {
        PigChaseWindow window = WitchPlayerComponent.KEY.get(player).pigChase();
        return window.isChasing() && window.ownsPsycho()
                && PigGodRules.isPigGod(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    public static void clear(ServerPlayerEntity player, WitchPlayerComponent component) {
        PigChaseWindow window = component.pigChase();
        if (window.effectiveWindowTicks() <= 0 && !window.ownsPsycho()) {
            return;
        }
        window.music().stop(player);
        clearPsycho(player, window);
        window.clear();
        component.sync();
    }

    public static void stopSoundBeforeComponentReset(
            ServerPlayerEntity player,
            WitchPlayerComponent component
    ) {
        PigChaseWindow window = component.pigChase();
        if (window.effectiveWindowTicks() > 0 || window.ownsPsycho()) {
            window.music().stop(player);
        }
    }

    public static void clearPsychoBeforeComponentReset(
            ServerPlayerEntity player,
            WitchPlayerComponent component
    ) {
        clearPsycho(player, component.pigChase());
    }

    private static boolean tickActiveState(ServerPlayerEntity player, PigChaseWindow window) {
        if (window.isFreezing()) {
            holdFreeze(player, window);
            int remaining = window.decrementFreezeTicks();
            if (remaining == 0) {
                startChase(player, window);
                return true;
            }
            return remaining % 20 == 0;
        }
        if (window.isQueued()) {
            startChase(player, window);
            return true;
        }
        if (!window.isChasing()) {
            return false;
        }

        int remaining = window.decrementChaseTicks();
        if (remaining == 0) {
            window.music().stop(player);
            clearPsycho(player, window);
            return true;
        }
        window.music().tick(player, remaining);
        return remaining % 20 == 0;
    }

    private static void startChase(ServerPlayerEntity player, PigChaseWindow window) {
        int chaseTicks = window.startQueuedChase();
        if (chaseTicks <= 0) {
            return;
        }

        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        boolean ownsPsycho = window.ownsPsycho();
        if (psycho.getPsychoTicks() <= 0) {
            ownsPsycho = psycho.startPsycho(PsychoType.VISIBLE_QUIET);
        }
        if (!ownsPsycho && psycho.getPsychoTicks() <= 0) {
            window.cancelChase();
            return;
        }
        window.setOwnsPsycho(ownsPsycho);
        // startPsycho gives the chase its one layer. Leave another source's armour alone.
        // startPsycho 自带的那一层就是追杀护盾。其他来源的疯魔护盾保持原样。
        psycho.setPsychoTicks(chaseTicks);
        window.music().start(player, chaseTicks);
        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.SPEED,
                chaseTicks,
                PigGodRules.SPEED_AMPLIFIER,
                false,
                false,
                true
        ));
    }

    private static void clearPsycho(ServerPlayerEntity player, PigChaseWindow window) {
        if (!window.ownsPsycho()) {
            return;
        }
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            psycho.stopPsycho();
        }
        window.setOwnsPsycho(false);
    }

    private static void holdFreeze(ServerPlayerEntity player, PigChaseWindow window) {
        player.teleport(window.freezeX(), window.freezeY(), window.freezeZ(), false);
        player.setVelocity(0, 0, 0);
        player.velocityModified = true;
    }
}
