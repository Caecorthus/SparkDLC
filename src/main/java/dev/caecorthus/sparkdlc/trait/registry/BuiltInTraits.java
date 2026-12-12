package dev.caecorthus.sparkdlc.trait.registry;

import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceTrait;
import dev.caecorthus.sparkdlc.trait.global.CautiousTrait;
import dev.caecorthus.sparkdlc.trait.global.ChildishTrait;
import dev.caecorthus.sparkdlc.trait.global.EconomyTrait;
import dev.caecorthus.sparkdlc.trait.global.ExcellentPhysiqueTrait;
import dev.caecorthus.sparkdlc.trait.global.FastHandsTrait;
import dev.caecorthus.sparkdlc.trait.global.RefugeeTrait;
import dev.caecorthus.sparkdlc.trait.global.SensitiveTrait;
import dev.caecorthus.sparkdlc.trait.global.SnowballTrait;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.caecorthus.sparkdlc.trait.global.PreparefullTrait;
import dev.caecorthus.sparkdlc.trait.global.SteadyTrait;
import dev.caecorthus.sparkdlc.trait.global.SpiritSleuthTrait;
import dev.caecorthus.sparkdlc.trait.global.TaskMasterTrait;
import dev.caecorthus.sparkdlc.trait.global.WellSuppliedTrait;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.civilian.godsmission.GodsMissionTrait;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorTrait;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.global.pig.PigTrait;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits;

/**
 * Registers the built-in trait definitions.
 * 注册内置的天赋定义。
 */
public final class BuiltInTraits {
    private BuiltInTraits() {
    }

    public static void register() {
        TraitRegistry.register(new LastStandTrait());
        TraitRegistry.register(new JesterTrait());
        TraitRegistry.register(new ConscienceTrait());
        TraitRegistry.register(new ImpostorTrait());
        TraitRegistry.register(new CautiousTrait());
        TraitRegistry.register(new TaskMasterTrait());
        TraitRegistry.register(new FastHandsTrait());
        TraitRegistry.register(new ChildishTrait());
        TraitRegistry.register(new PigTrait());
        TraitRegistry.register(new SteadyTrait());
        TraitRegistry.register(new ExcellentPhysiqueTrait());
        TraitRegistry.register(new SpiritSleuthTrait());
        TraitRegistry.register(new SnowballTrait());
        TraitRegistry.register(new WellSuppliedTrait());
        TraitRegistry.register(new EconomyTrait());
        TraitRegistry.register(new SensitiveTrait());
        TraitRegistry.register(new StandsFirmTrait());
        TraitRegistry.register(new PreparefullTrait());
        CivilianTraits.register();
        // Keep Refugee in its original draw order. / 难民改为全局词条后仍保留原抽取顺序。
        TraitRegistry.register(new RefugeeTrait());
        // God's Mission: hidden, unique, the Time Keeper's only; never a slot candidate, rolled once per round by
        // TraitAssignmentService.rollGodsMission. / 神的使命：隐藏、唯一、仅计时员；从不作为槽位候选，由
        // TraitAssignmentService.rollGodsMission 每局掷一次。
        TraitRegistry.register(new GodsMissionTrait());
        PoliceTraits.register();
        KillerTraits.register();
    }
}
