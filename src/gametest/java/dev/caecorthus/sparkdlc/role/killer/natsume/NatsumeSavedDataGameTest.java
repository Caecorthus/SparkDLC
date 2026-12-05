package dev.caecorthus.sparkdlc.role.killer.natsume;

import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

import java.util.UUID;

/**
 * 夏目安安's saved data: the purple tasks are written as a list of Wathe {@code PlayerMoodComponent.Task} constant
 * names; the single purple task of the PR #21 rework (a name, or the int ordinal its earliest builds wrote) still reads
 * as a one-bit mask, and an unknown or out-of-range value reads as none. Both cooldown ready ticks survive a relog; a
 * hypnosis window (and its purple-on-end flag) never does. A detached component instance is used, so no live player
 * state changes (a sync it triggers sends the fake player's attached component, which nothing reads).
 * 夏目安安的存档数据：紫色任务写为 Wathe {@code PlayerMoodComponent.Task} 常量名的列表；PR #21 重做的单个紫色任务（常量名，
 * 或其最早版本写入的整数序号）仍读作只有一位的掩码，未知或越界的值视为没有。两个冷却就绪刻在重新登录后保留；催眠窗口（及其
 * 结束时发放紫色任务的标志）从不保留。使用独立的组件实例，因此不改变任何在线玩家状态（它触发的同步发送的是假玩家身上挂载的
 * 组件，无人读取）。
 */
public final class NatsumeSavedDataGameTest implements FabricGameTest {
    private static int bit(PlayerMoodComponent.Task task) {
        return 1 << task.ordinal();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void purpleTasksSaveByName(TestContext test) {
        ServerWorld world = test.getWorld();
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "natsume-saved-data"));
        var lookup = world.getRegistryManager();
        NatsumeComponent component = new NatsumeComponent(player);

        NbtCompound byNames = new NbtCompound();
        NbtList names = new NbtList();
        names.add(NbtString.of(PlayerMoodComponent.Task.EAT.name()));
        names.add(NbtString.of(PlayerMoodComponent.Task.SLEEP.name()));
        names.add(NbtString.of("NOT_A_TASK"));
        byNames.put(NatsumeComponent.PURPLE_TASKS, names);
        component.readFromNbt(byNames, lookup);
        test.assertEquals(bit(PlayerMoodComponent.Task.EAT) | bit(PlayerMoodComponent.Task.SLEEP),
                component.purpleMask(), "saved names read back; an unknown name is skipped");
        test.assertTrue(component.hasPurple(PlayerMoodComponent.Task.EAT), "EAT is purple");
        test.assertFalse(component.hasPurple(PlayerMoodComponent.Task.DRINK), "DRINK is not purple");

        NbtCompound written = new NbtCompound();
        component.writeToNbt(written, lookup);
        test.assertTrue(written.contains(NatsumeComponent.PURPLE_TASKS, NbtElement.LIST_TYPE),
                "the purple tasks are written as a list");
        NbtList writtenNames = written.getList(NatsumeComponent.PURPLE_TASKS, NbtElement.STRING_TYPE);
        test.assertEquals(2, writtenNames.size(), "one name per purple task");
        test.assertFalse(written.contains(NatsumeComponent.LEGACY_PURPLE_TASK), "the legacy key is never written");

        NbtCompound legacyName = new NbtCompound();
        legacyName.putString(NatsumeComponent.LEGACY_PURPLE_TASK, PlayerMoodComponent.Task.EAT.name());
        legacyName.putLong("PurpleUntil", 400L);
        component.readFromNbt(legacyName, lookup);
        test.assertEquals(bit(PlayerMoodComponent.Task.EAT), component.purpleMask(),
                "the PR #21 single purple task reads as a one-bit mask");

        NbtCompound legacyOrdinal = new NbtCompound();
        legacyOrdinal.putInt(NatsumeComponent.LEGACY_PURPLE_TASK, PlayerMoodComponent.Task.DRINK.ordinal());
        component.readFromNbt(legacyOrdinal, lookup);
        test.assertEquals(bit(PlayerMoodComponent.Task.DRINK), component.purpleMask(), "an int ordinal still reads");

        NbtCompound unknownName = new NbtCompound();
        unknownName.putString(NatsumeComponent.LEGACY_PURPLE_TASK, "NOT_A_TASK");
        component.readFromNbt(unknownName, lookup);
        test.assertEquals(0, component.purpleMask(), "an unknown legacy name reads as none");

        NbtCompound badOrdinal = new NbtCompound();
        badOrdinal.putInt(NatsumeComponent.LEGACY_PURPLE_TASK, PlayerMoodComponent.Task.values().length);
        component.readFromNbt(badOrdinal, lookup);
        test.assertEquals(0, component.purpleMask(), "an out-of-range legacy ordinal reads as none");

        component.readFromNbt(new NbtCompound(), lookup);
        test.assertFalse(component.hasAnyPurple(), "no key reads as none");
        NbtCompound empty = new NbtCompound();
        component.writeToNbt(empty, lookup);
        test.assertFalse(empty.contains(NatsumeComponent.PURPLE_TASKS), "no purple task writes no key");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void cooldownsSurviveRelogButHypnosisDoesNot(TestContext test) {
        ServerWorld world = test.getWorld();
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "natsume-saved-cooldowns"));
        var lookup = world.getRegistryManager();
        NatsumeComponent component = new NatsumeComponent(player);
        long now = world.getTime();
        component.startHypnosis(null, world.getRegistryKey(), now + 200L, now, true, true);
        test.assertTrue(component.hasHypnosis() && component.purpleOnEnd(), "the window and its flag are set");

        NbtCompound saved = new NbtCompound();
        saved.putLong(NatsumeComponent.COOLDOWN_READY_TICK, 1234L);
        saved.putLong(NatsumeComponent.FANGS_COOLDOWN_READY_TICK, 5678L);
        saved.putInt("HypnosisCharges", 2);
        component.readFromNbt(saved, lookup);
        test.assertEquals(1234L, component.cooldownReadyTick(), "the hypnosis ready tick survives a relog");
        test.assertEquals(5678L, component.fangsCooldownReadyTick(), "the Book Fangs ready tick survives a relog");
        test.assertEquals(2, component.charges(), "charges survive a relog");
        test.assertFalse(component.hasHypnosis(), "a relog never resumes a hypnosis");
        test.assertFalse(component.isHypnotised(), "nothing is shown as hypnotised after a relog");
        test.assertFalse(component.purpleOnEnd(), "the purple-on-end flag does not survive without its window");

        NbtCompound written = new NbtCompound();
        component.writeToNbt(written, lookup);
        test.assertEquals(1234L, written.getLong(NatsumeComponent.COOLDOWN_READY_TICK), "the hypnosis tick is written");
        test.assertEquals(5678L, written.getLong(NatsumeComponent.FANGS_COOLDOWN_READY_TICK),
                "the Book Fangs tick is written");
        test.complete();
    }
}
