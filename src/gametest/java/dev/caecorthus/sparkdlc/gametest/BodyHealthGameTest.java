package dev.caecorthus.sparkdlc.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.world.GameMode;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The body-health pool on a running server: the stored values of a player (defaults, clamping, restore, saved names),
 * the player's own maxima and the heal API (with the pure rules that weigh by those maxima), and the server-wide switch
 * with its command. Nothing here deals damage through the service: damage, the hook that turns vanilla damage into it
 * and the deaths it causes are covered by {@link BodyDamageGameTest}.
 * 运行中的服务器上的部位血量池：玩家的存储数值（默认值、限幅、恢复、存档键名），玩家自身的上限与治疗 API（以及按这些上限加权
 * 的纯规则），以及全服开关及其命令。这里不经由服务造成任何伤害：伤害、把原版伤害转为部位伤害的钩子及其造成的死亡由
 * {@link BodyDamageGameTest} 覆盖。
 */
public final class BodyHealthGameTest implements FabricGameTest {
    /**
     * Every part starts full, a write is clamped to the part's range, {@code restoreAll} fills every part, and the
     * saved form holds one PascalCase key per damaged part only: a missing key is full health, an out-of-range saved
     * value is clamped on load.
     * 每个部位初始满血，写入会被限制在该部位的范围内，{@code restoreAll} 补满所有部位；存档形式只为受损部位各保存一个
     * PascalCase 键：缺失的键即满血，越界的存档值在读取时被限幅。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBodyHealthPoolStartsFullClampsAndRestores(TestContext context) {
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        check(BodyHealthRules.TOTAL_MAX == 480, "total maximum: " + BodyHealthRules.TOTAL_MAX);
        for (BodyPart part : BodyPart.values()) {
            check(body.health(part) == part.maxHealth(), part.id() + " starts at " + body.health(part));
        }
        check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "a fresh pool totals " + body.totalHealth());
        NbtCompound full = new NbtCompound();
        body.writeToNbt(full, registries);
        check(full.isEmpty(), "a full pool saves nothing: " + full);

        body.setHealth(BodyPart.HEAD, -5);
        body.setHealth(BodyPart.CHEST, 999);
        body.setHealth(BodyPart.LEFT_ARM, 12);
        check(body.health(BodyPart.HEAD) == 0, "a negative head value is stored as " + body.health(BodyPart.HEAD));
        check(body.health(BodyPart.CHEST) == BodyPart.CHEST.maxHealth(),
                "a chest value above the maximum is stored as " + body.health(BodyPart.CHEST));
        check(body.health(BodyPart.LEFT_ARM) == 12, "left arm: " + body.health(BodyPart.LEFT_ARM));
        int expectedTotal = BodyHealthRules.TOTAL_MAX - BodyPart.HEAD.maxHealth() - (BodyPart.LEFT_ARM.maxHealth() - 12);
        check(body.totalHealth() == expectedTotal, "total after damage: " + body.totalHealth());

        NbtCompound saved = new NbtCompound();
        body.writeToNbt(saved, registries);
        check(saved.getKeys().equals(Set.of("Head", "LeftArm")) && saved.getInt("Head") == 0
                && saved.getInt("LeftArm") == 12, "a damaged pool saves its damaged parts only: " + saved);

        body.restoreAll();
        check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "total after restoreAll: " + body.totalHealth());
        body.readFromNbt(saved, registries);
        check(body.health(BodyPart.HEAD) == 0 && body.health(BodyPart.LEFT_ARM) == 12
                && body.health(BodyPart.CHEST) == BodyPart.CHEST.maxHealth(), "the saved pool loads back: " + saved);

        NbtCompound outOfRange = new NbtCompound();
        outOfRange.putInt("Head", 999);
        outOfRange.putInt("RightLeg", -3);
        body.readFromNbt(outOfRange, registries);
        check(body.health(BodyPart.HEAD) == BodyPart.HEAD.maxHealth() && body.health(BodyPart.RIGHT_LEG) == 0
                && body.health(BodyPart.LEFT_ARM) == BodyPart.LEFT_ARM.maxHealth(),
                "out-of-range saved values are clamped and missing keys are full");
        body.readFromNbt(new NbtCompound(), registries);
        check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "an empty save is a full pool: " + body.totalHealth());
        context.complete();
    }

    /**
     * A player's maximum per part starts at the base, is set within {@code 1..base × MAX_SCALE} by {@code setMaxHealth}
     * (health follows it down, never up), bounds {@code setHealth} and {@code heal} ({@code heal} returns what it added and
     * does not refuse a destroyed part), comes back by {@code restoreMaxHealth} (health not raised) and by
     * {@code restoreAll} (health filled). The save writes a {@code Max} key only for a maximum below its base and a
     * health key only for a health below its maximum; a save without {@code Max} keys reads every maximum as the base.
     * The sync packet carries the nine healths first and the nine maxima after them.
     * 玩家每个部位的上限初始为基础上限，{@code setMaxHealth} 在 {@code 1..基础上限 × MAX_SCALE} 内设置它（血量随之向下、从不向上），它约束
     * {@code setHealth} 与 {@code heal}（{@code heal} 返回实际增加量，且不拒绝已打废的部位），{@code restoreMaxHealth} 恢复上限
     * （不提高血量），{@code restoreAll} 恢复上限并补满血量。存档只为低于基础上限的上限写 {@code Max} 键、只为低于上限的血量写
     * 血量键；没有 {@code Max} 键的存档把每个上限都读作基础上限。同步包先写九个血量，再写九个上限。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlayersMaximumIsLoweredHealedSavedSyncedAndRestored(TestContext context) {
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        for (BodyPart part : BodyPart.values()) {
            check(body.maxHealth(part) == part.maxHealth(), part.id() + " maximum starts at " + body.maxHealth(part));
        }
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax())
                        && body.totalMaxHealth() == BodyHealthRules.TOTAL_MAX,
                "a fresh pool has the base maxima: " + Arrays.toString(body.maxSnapshot()));

        body.setMaxHealth(BodyPart.LEFT_ARM, 30);
        check(body.maxHealth(BodyPart.LEFT_ARM) == 30 && body.health(BodyPart.LEFT_ARM) == 30,
                "a lowered maximum takes the health down with it: " + body.health(BodyPart.LEFT_ARM));
        check(body.totalMaxHealth() == 450 && body.totalHealth() == 450, "the whole pool shrinks to 450");
        body.setHealth(BodyPart.LEFT_ARM, 999);
        check(body.health(BodyPart.LEFT_ARM) == 30, "setHealth stops at the lowered maximum");
        body.setMaxHealth(BodyPart.LEFT_ARM, 0);
        check(body.maxHealth(BodyPart.LEFT_ARM) == 1 && body.health(BodyPart.LEFT_ARM) == 1,
                "a maximum is never below 1: " + body.maxHealth(BodyPart.LEFT_ARM));
        body.setMaxHealth(BodyPart.LEFT_ARM, 9999);
        check(body.maxHealth(BodyPart.LEFT_ARM) == 60 * BodyHealthRules.MAX_SCALE && body.health(BodyPart.LEFT_ARM) == 1,
                "a maximum is never above base x MAX_SCALE, and raising it does not heal");
        body.setMaxHealth(BodyPart.LEFT_ARM, 60);
        check(body.heal(BodyPart.LEFT_ARM, 100) == 59 && body.health(BodyPart.LEFT_ARM) == 60,
                "a heal stops at the maximum and returns what it added");
        check(body.heal(BodyPart.LEFT_ARM, 5) == 0 && body.heal(BodyPart.HEAD, 5) == 0, "a full part heals nothing");
        check(body.heal(BodyPart.CHEST, 0) == 0 && body.heal(BodyPart.CHEST, -3) == 0, "no heal for 0 or less");
        body.setMaxHealth(BodyPart.LEFT_ARM, 30);
        body.setHealth(BodyPart.RIGHT_LEG, 0);
        check(body.heal(BodyPart.RIGHT_LEG, 10) == 10 && body.health(BodyPart.RIGHT_LEG) == 10,
                "heal does not refuse a destroyed part");
        body.setMaxHealth(BodyPart.ABDOMEN, 50);
        body.setHealth(BodyPart.ABDOMEN, 20);

        NbtCompound saved = new NbtCompound();
        body.writeToNbt(saved, registries);
        check(saved.getKeys().equals(Set.of("MaxLeftArm", "LeftArm", "RightLeg", "Abdomen", "MaxAbdomen"))
                && saved.getInt("MaxLeftArm") == 30 && saved.getInt("LeftArm") == 30 && saved.getInt("RightLeg") == 10
                && saved.getInt("Abdomen") == 20 && saved.getInt("MaxAbdomen") == 50,
                "every health and maximum below the base is saved, a part full at a lowered maximum too: " + saved);

        RegistryByteBuf packet = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        body.writeSyncPacket(packet, null);
        RegistryByteBuf layout = new RegistryByteBuf(packet.copy(), context.getWorld().getRegistryManager());
        int[] wire = new int[18];
        for (int i = 0; i < wire.length; i++) {
            wire[i] = layout.readVarInt();
        }
        check(Arrays.equals(wire, new int[] {35, 85, 20, 30, 60, 65, 10, 20, 20, 35, 85, 50, 30, 60, 65, 65, 20, 20})
                && layout.readableBytes() == 0,
                "the packet is nine healths then nine maxima: " + Arrays.toString(wire));
        BodyHealthComponent mirror = BodyHealthComponent.KEY.get(context.createMockPlayer(GameMode.SURVIVAL));
        mirror.applySyncPacket(packet);
        check(Arrays.equals(mirror.snapshot(), body.snapshot()) && Arrays.equals(mirror.maxSnapshot(), body.maxSnapshot()),
                "the client reads back the healths and the maxima: " + Arrays.toString(mirror.maxSnapshot()));

        body.restoreMaxHealth();
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax()) && body.health(BodyPart.LEFT_ARM) == 30
                && body.health(BodyPart.ABDOMEN) == 20, "restoreMaxHealth restores the maxima and heals nothing");
        body.setMaxHealth(BodyPart.LEFT_ARM, 30);
        body.restoreAll();
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax())
                        && body.totalHealth() == BodyHealthRules.TOTAL_MAX,
                "restoreAll restores the maxima and fills every part");
        NbtCompound full = new NbtCompound();
        body.writeToNbt(full, registries);
        check(full.isEmpty(), "a full pool at its base maxima saves nothing: " + full);

        body.readFromNbt(saved, registries);
        check(body.maxHealth(BodyPart.LEFT_ARM) == 30 && body.health(BodyPart.LEFT_ARM) == 30
                && body.maxHealth(BodyPart.ABDOMEN) == 50 && body.health(BodyPart.ABDOMEN) == 20
                && body.maxHealth(BodyPart.RIGHT_LEG) == 65 && body.health(BodyPart.RIGHT_LEG) == 10,
                "the saved maxima and healths load back, a missing health key is the base");
        NbtCompound lowerNoHealth = new NbtCompound();
        lowerNoHealth.putInt("MaxLeftArm", 30);
        body.readFromNbt(lowerNoHealth, registries);
        check(body.maxHealth(BodyPart.LEFT_ARM) == 30 && body.health(BodyPart.LEFT_ARM) == 30,
                "a missing health key under a lowered maximum is the base clamped to that maximum");
        NbtCompound old = new NbtCompound();
        old.putInt("LeftArm", 12);
        body.readFromNbt(old, registries);
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax()) && body.health(BodyPart.LEFT_ARM) == 12,
                "a save from before the maxima reads every maximum as the base");
        NbtCompound outOfRange = new NbtCompound();
        outOfRange.putInt("MaxHead", 0);
        outOfRange.putInt("Head", 999);
        outOfRange.putInt("MaxChest", 9999);
        body.readFromNbt(outOfRange, registries);
        check(body.maxHealth(BodyPart.HEAD) == 1 && body.health(BodyPart.HEAD) == 1
                && body.maxHealth(BodyPart.CHEST) == 850 && body.health(BodyPart.CHEST) == 85,
                "saved maxima are clamped to 1..base x MAX_SCALE and the health to the maximum");
        body.restoreAll();
        context.complete();
    }

    /**
     * The pure rules weigh by the maxima they are given: with every maximum at its base they are the rules without
     * maxima (what every existing test checks), and with a lowered arm the whole-body shares, the overflow, the
     * rollback and the vanilla cap follow the lowered maximum. The base-max helpers stay as they were.
     * 纯规则按传入的上限加权：所有上限均为基础上限时与不带上限的规则完全一致（现有测试检查的正是这种情形）；手臂上限降低后，
     * 全身份额、溢出、回滚与原版伤害封顶都按降低后的上限计算。按基础上限的辅助方法保持原样。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDamageRulesWeighByTheGivenMaxima(TestContext context) {
        Set<BodyPart> every = EnumSet.allOf(BodyPart.class);
        int[] base = BodyHealthRules.baseMax();
        check(Arrays.equals(base, new int[] {35, 85, 70, 60, 60, 65, 65, 20, 20}) && BodyHealthRules.total(base) == 480,
                "the base maxima: " + Arrays.toString(base));
        float[] unarmored = new float[base.length];
        Arrays.fill(unarmored, 1.0F);
        for (Set<BodyPart> targets : List.of(every, EnumSet.of(BodyPart.LEFT_ARM),
                EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG))) {
            for (int damage = 0; damage <= 460; damage += 23) {
                int[] plain = {35, 40, 0, 60, 7, 65, 1, 20, 0};
                int[] weighed = plain.clone();
                int a = BodyDamageRules.apply(plain, targets, damage);
                int b = BodyDamageRules.apply(weighed, base, targets, damage, unarmored);
                check(a == b && Arrays.equals(plain, weighed), "at the base maxima " + damage + " on " + targets
                        + " lands the same: " + Arrays.toString(plain) + " / " + Arrays.toString(weighed));
            }
        }

        int[] lowered = {35, 85, 70, 30, 60, 65, 65, 20, 20};
        check(Arrays.equals(BodyDamageRules.targetShares(lowered.clone(), every, 41),
                        new int[] {3, 7, 6, 5, 5, 6, 5, 2, 2}),
                "41 over the whole body by the base maxima");
        check(Arrays.equals(BodyDamageRules.targetShares(lowered.clone(), lowered, every, 41),
                new int[] {3, 8, 6, 3, 5, 6, 6, 2, 2}), "41 over the whole body by a 30-point left arm");
        int[] pool = lowered.clone();
        check(BodyDamageRules.apply(pool, lowered, EnumSet.of(BodyPart.LEFT_LEG), 106, unarmored) == 106
                && Arrays.equals(pool, new int[] {31, 76, 62, 27, 54, 0, 58, 18, 18}),
                "the overflow of a destroyed leg is weighed by the lowered maxima: " + Arrays.toString(pool));
        int[] each = lowered.clone();
        check(BodyDamageRules.applyEach(each, lowered, new int[] {0, 0, 0, 0, 0, 106, 0, 0, 0}, unarmored) == 106
                && Arrays.equals(each, new int[] {31, 76, 62, 27, 54, 0, 58, 18, 18}),
                "applyEach overflows the same way");
        check(Arrays.equals(BodyDamageRules.rolledBack(new int[] {0, 90, 70, 60, 60, 65, 65, 20, 20}, lowered),
                new int[] {1, 85, 70, 30, 60, 65, 65, 20, 20}),
                "a rollback stays within the current maxima, vitals at 1");
        check(BodyDamageRules.fromVanilla(1000.0F, 450) == 450 && BodyDamageRules.fromVanilla(1.0F, 450) == 10
                && BodyDamageRules.fromVanilla(0.0F, 450) == 0 && BodyDamageRules.fromVanilla(1000.0F) == 480,
                "vanilla damage is capped at the player's whole pool");

        check(BodyHealthRules.clampMax(BodyPart.LEFT_ARM, 0) == 1 && BodyHealthRules.clampMax(BodyPart.LEFT_ARM, 9999) == 600
                && BodyHealthRules.clamp(BodyPart.LEFT_ARM, 61) == 60 && BodyHealthRules.clampTo(30, 61) == 30
                && BodyHealthRules.isInRange(BodyPart.LEFT_ARM, 60) && !BodyHealthRules.isWithin(30, 31),
                "the clamps: base maximum by part, current maximum by value");
        for (Map.Entry<int[], Integer> heal : Map.of(new int[] {27, 30, 10}, 3, new int[] {0, 30, 5}, 5,
                new int[] {30, 30, 5}, 0, new int[] {5, 30, -1}, 0).entrySet()) {
            int[] given = heal.getKey();
            check(BodyHealthRules.healed(given[0], given[1], given[2]) == heal.getValue(),
                    "healed" + Arrays.toString(given) + " = " + heal.getValue());
        }
        context.complete();
    }

    /**
     * The switch is read the same way through the world and through the server scoreboard, {@code on} / {@code off}
     * change it, and a save without the key reads as off, as a fresh server switch and a client copy start; an on
     * saved below {@code Version} 2 (none, or 1 from while the default was on) also reads as off, one saved with
     * {@code Version} 2 stays on.
     * {@code set} checks the part and the highest range a part may have ({@code base × MAX_SCALE}) before it resolves
     * the selector, 0 for a vital part (head, chest) included (each target's own maximum is checked after): a lethal pool on a living player is no value to set; with nobody online a valid {@code set} or
     * {@code reset} stops at the empty selector.
     * 开关经由世界读取与经由服务器计分板读取的结果一致，{@code on} / {@code off} 会修改它，没有该键的存档按关闭读取，
     * 与全新服务端开关及客户端副本的初始值一致；{@code Version} 低于 2（没有该键，或默认开启期间写下的 1）时保存的开启
     * 也按关闭读取，以 {@code Version} 2 保存的开启保持开启。
     * {@code set} 在解析选择器之前先校验部位以及部位可能拥有的最高范围（{@code 基础上限 × MAX_SCALE}），包括要害部位（头部、
     * 胸部）不得为 0（之后再校验每个目标自己的上限）：存活玩家的致死血量池不是
     * 可以设置的值；没有玩家在线时，合法的 {@code set} 或 {@code reset} 会停在空选择器上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theHealthModeSwitchAndItsCommand(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();
        HealthModeComponent mode = HealthModeComponent.KEY.get(server.getScoreboard());
        boolean before = mode.isEnabled();
        try {
            check(failureOf(dispatcher, "sparkdlc healthMode off", source) == null, "healthMode off runs");
            check(!mode.isEnabled() && !HealthModeComponent.isEnabled(world), "healthMode off turns the mode off");
            NbtCompound saved = new NbtCompound();
            mode.writeToNbt(saved, registries);
            check(saved.contains("Enabled") && !saved.getBoolean("Enabled") && saved.getInt("Version") == 2,
                    "the switch is saved as Enabled with Version 2: " + saved);
            check(failureOf(dispatcher, "sparkdlc healthMode on", source) == null, "healthMode on runs");
            check(mode.isEnabled() && HealthModeComponent.isEnabled(world), "healthMode on turns the mode on");
            NbtCompound savedOn = new NbtCompound();
            mode.writeToNbt(savedOn, registries);
            check(savedOn.getBoolean("Enabled") && savedOn.getInt("Version") == 2,
                    "an on switch is saved as Enabled with Version 2: " + savedOn);
            check(failureOf(dispatcher, "sparkdlc healthMode", source) == null, "healthMode reports its state");
            mode.readFromNbt(saved, registries);
            check(!mode.isEnabled(), "a saved off switch loads as off");
            mode.readFromNbt(savedOn, registries);
            check(mode.isEnabled(), "an on switch saved with Version 2 loads as on");
            mode.readFromNbt(new NbtCompound(), registries);
            check(!mode.isEnabled(), "a save without the key reads as off (the default since 2026-12-07)");
            // Each old save is read over an on switch, so the check sees the read itself turn it off.
            // 每个旧存档都在开关为开启时读取，使检查看到的是读取本身把它关闭。
            NbtCompound unversionedOn = new NbtCompound();
            unversionedOn.putBoolean("Enabled", true);
            mode.readFromNbt(savedOn, registries);
            mode.readFromNbt(unversionedOn, registries);
            check(!mode.isEnabled(), "an on switch saved without Version loads as off");
            NbtCompound versionOneOn = unversionedOn.copy();
            versionOneOn.putInt("Version", 1);
            mode.readFromNbt(savedOn, registries);
            mode.readFromNbt(versionOneOn, registries);
            check(!mode.isEnabled(), "an on switch saved with Version 1 (default on) loads as off");
            check(!new HealthModeComponent(server.getScoreboard(), server).isEnabled(),
                    "a fresh server switch starts off");
            check(!new HealthModeComponent(server.getScoreboard(), null).isEnabled(),
                    "a client copy starts off until the first sync");
        } finally {
            mode.setEnabled(before);
        }

        for (String command : List.of(
                "sparkdlc healthMode set @a head 1", "sparkdlc healthMode set @a head 35",
                "sparkdlc healthMode set @a head 36", "sparkdlc healthMode set @a head 350",
                "sparkdlc healthMode set @a chest 1", "sparkdlc healthMode set @a chest 85",
                "sparkdlc healthMode set @a abdomen 0", "sparkdlc healthMode set @a abdomen 70",
                "sparkdlc healthMode set @a left_leg 0",
                "sparkdlc healthMode set @a left_arm 60", "sparkdlc healthMode set @a right_arm 60",
                "sparkdlc healthMode set @a left_leg 65", "sparkdlc healthMode set @a right_leg 65",
                "sparkdlc healthMode reset @a")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() != EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' should be valid and stop at the empty player selector,"
                        + " but: " + (failure == null ? "it ran" : failure.getMessage()));
            }
        }
        for (String command : List.of(
                "sparkdlc healthMode set @a head 351", "sparkdlc healthMode set @a chest 851",
                "sparkdlc healthMode set @a left_arm 601", "sparkdlc healthMode set @a head -1",
                "sparkdlc healthMode set @a head 0", "sparkdlc healthMode set @a chest 0",
                "sparkdlc healthMode set @a nose 1", "sparkdlc healthMode set @a HEAD 1")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() == EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' names no part, a value outside the part's range or 0"
                        + " for a vital part and must be rejected before the selector");
            }
        }
        context.complete();
    }

    private static CommandSyntaxException failureOf(CommandDispatcher<ServerCommandSource> dispatcher, String command,
            ServerCommandSource source) {
        try {
            dispatcher.execute(command, source);
            return null;
        } catch (CommandSyntaxException failure) {
            return failure;
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
