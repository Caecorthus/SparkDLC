package dev.caecorthus.sparkdlc.health;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;

/**
 * Stable contract: the value of the item data component {@code sparkdlc:body_armor}, the armour a worn piece gives
 * the body parts its equipment slot covers ({@link BodyArmorSlot}). Both numbers are per-item <em>base</em> values
 * of a piece at full durability, not vanilla armour points: the slot's coefficients turn them into what the armour
 * formula takes, and the durability left scales them ({@link BodyDamageRules#passThrough}). Only this component
 * counts: a stack without it protects nothing, whatever its vanilla armour attributes say. Persistent and synced; a
 * negative or NaN number is read as 0.
 * 稳定契约：物品数据组件 {@code sparkdlc:body_armor} 的值，即一件穿戴物为其装备槽所覆盖的部位（{@link BodyArmorSlot}）提供的
 * 护甲。两个数都是该物品满耐久时的<em>基础</em>值，不是原版护甲点数：由槽位系数换算成护甲公式所用的数值，并按剩余耐久缩放
 * （{@link BodyDamageRules#passThrough}）。只认这个组件：不带它的物品堆不提供任何防护，无论其原版护甲属性如何。持久化并同步；
 * 负数或 NaN 按 0 读取。
 */
public record BodyArmor(float armor, float toughness) {
    public static final Codec<BodyArmor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("armor").forGetter(BodyArmor::armor),
            Codec.FLOAT.optionalFieldOf("toughness", 0.0F).forGetter(BodyArmor::toughness)
    ).apply(instance, BodyArmor::new));

    public static final PacketCodec<ByteBuf, BodyArmor> PACKET_CODEC = PacketCodec.tuple(
            PacketCodecs.FLOAT, BodyArmor::armor,
            PacketCodecs.FLOAT, BodyArmor::toughness,
            BodyArmor::new
    );

    public BodyArmor {
        armor = armor > 0.0F ? armor : 0.0F;
        toughness = toughness > 0.0F ? toughness : 0.0F;
    }
}
