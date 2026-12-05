package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

/**
 * The Judge's sentence (attacker side): the attacker is sentenced for 600 ticks in a Judge round of the two players,
 * through the component's saved form; its knife attack is voided in both modes and the sentence stands. {@link #close}
 * puts back the Judge state it found.
 * 法官的判决（攻击方）：通过组件的存档形式，在由这两名玩家组成的法官回合中判处攻击者 600 刻；其小刀攻击在两种模式下都被判无效，判决
 * 仍在。{@link #close} 恢复它看到的法官状态。
 */
public final class JudgeSentenceParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity attacker;
    private @Nullable ServerWorld world;
    private @Nullable NbtCompound before;

    @Override
    public Identifier protection() {
        return JudgeKillAttribution.SENTENCE_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the sentence binds the attacker");
        this.attacker = attacker;
        world = victim.getServerWorld();
        JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(world);
        if (before == null) {
            before = new NbtCompound();
            judge.writeToNbt(before, world.getRegistryManager());
        }
        NbtCompound tag = new NbtCompound();
        tag.putUuid("Match", UUID.nameUUIDFromBytes("sparkdlc-gametest-parity-judge".getBytes(StandardCharsets.UTF_8)));
        tag.putInt("OpeningParticipants", 2);
        NbtList players = new NbtList();
        NbtCompound sentenced = new NbtCompound();
        sentenced.putUuid("Player", attacker.getUuid());
        sentenced.putLong("SentenceExpiry", world.getTime() + 600L);
        players.add(sentenced);
        NbtCompound other = new NbtCompound();
        other.putUuid("Player", victim.getUuid());
        other.putLong("SentenceExpiry", 0L);
        players.add(other);
        tag.put("Players", players);
        judge.readFromNbt(tag, world.getRegistryManager());
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return attacker != null && JudgeWorldComponent.KEY.get(victim.getServerWorld()).isSentenced(attacker.getUuid());
    }

    @Override
    public void close() {
        if (world != null && before != null) {
            JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(world);
            judge.readFromNbt(before, world.getRegistryManager());
            judge.sync();
        }
        before = null;
    }
}
