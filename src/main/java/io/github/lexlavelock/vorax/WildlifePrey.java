package io.github.lexlavelock.vorax;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.npc.Villager;

/** Eligibility for cave wildlife; deliberately separate from player capture and combat. */
final class WildlifePrey {
    private WildlifePrey(){}

    static boolean supports(EntityType<?> type){
        return type==EntityType.VILLAGER||type==EntityType.COW||type==EntityType.SHEEP;
    }

    static boolean eligible(Hunter hunter,LivingEntity candidate){
        if(candidate==null||!supports(candidate.getType())||!candidate.isAlive()||
            candidate.isRemoved()||candidate.level()!=hunter.level()||
            candidate.isInvulnerable()||candidate.isInvisible()||candidate.isOnFire()||
            candidate.isInWater()||candidate.isPassenger()||candidate.isVehicle()||
            candidate.hasCustomName()||hunter.isAlliedTo(candidate))return false;
        if(candidate instanceof AgeableMob ageable&&ageable.isBaby())return false;
        return hunter.level() instanceof ServerLevel level&&Forage.dark(level,candidate.blockPosition());
    }

    static float biteDamage(float attackDamage){
        return Math.max(3.0f,attackDamage*.45f);
    }
}
