package dev.caecorthus.sparkdlc.health.medical;

/**
 * Implemented by every medical item class: how both sides recognise a medical stack
 * ({@code stack.getItem() instanceof MedicalItem}) and which of the fifteen kinds it is, with no lookup by name. A
 * medical item has {@code maxDamage = kind.uses()}; its damage is the uses spent ({@link MedicalTreatments#usesLeft}).
 * 每个医疗物品类都实现它：两端据此识别医疗物品堆（{@code stack.getItem() instanceof MedicalItem}）及其属于十五种中的哪一种，
 * 不按名字查找。医疗物品的 {@code maxDamage = kind.uses()}；其损耗即已用掉的次数（{@link MedicalTreatments#usesLeft}）。
 */
public interface MedicalItem {
    MedicalKind medicalKind();
}
