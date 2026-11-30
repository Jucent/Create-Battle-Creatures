package net.jucent.createbattlecreatures.parrot;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import java.util.function.Predicate;

public final class Interception {
    public static boolean flying(LivingEntity entity){
        String id=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        return classify(id,tag->entity.getType().is(TagKey.create(Registries.ENTITY_TYPE,ResourceLocation.parse(tag))),
            entity instanceof FlyingMob||entity instanceof Mob mob&&(mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation||mob.getMoveControl() instanceof net.minecraft.world.entity.ai.control.FlyingMoveControl),
            entity instanceof FlyingAnimal animal&&animal.isFlying(),entity.isFallFlying())
            ||entity instanceof Mob&&hovering(entity.getGravity(),entity.onGround(),entity.isInWaterOrBubble()||entity.isInLava(),entity.isPassenger(),entity.hasEffect(MobEffects.LEVITATION));
    }
    public static boolean classify(String id,Predicate<String> tag,boolean flyingMob,boolean flyingAnimal,boolean gliding){
        var c=ParrotRules.config;return c.flyingEntities().contains(id)||c.flyingTags().stream().anyMatch(tag)||flyingMob||flyingAnimal||gliding;
    }

    public static boolean hovering(double gravity,boolean grounded,boolean inLiquid,boolean passenger,boolean levitating){
        return Double.isFinite(gravity)&&gravity<=0&&!grounded&&!inLiquid&&!passenger&&!levitating;
    }
    public static Vec3 intercept(Vec3 position,Vec3 target,Vec3 velocity,double speed,double leadTicks){
        double t=Math.min(leadTicks,position.distanceTo(target)/Math.max(.05,speed));
        double length=velocity.length();if(length>1.5)velocity=velocity.scale(1.5/length);
        return target.add(velocity.scale(t));
    }
    public static Vec3 approach(Vec3 position,Vec3 target,Vec3 velocity,int side,ParrotRules.Config c){
        Vec3 predicted=intercept(position,target,velocity,c.combatSpeed(),c.leadTicks());
        Vec3 away=position.subtract(predicted);if(away.horizontalDistanceSqr()<.001)away=new Vec3(1,0,0);
        away=new Vec3(away.x,0,away.z).normalize();
        double distance=position.distanceTo(target);
        Vec3 tangent=new Vec3(-away.z,0,away.x).scale(side*c.standoffDistance()*.6);
        return predicted.add(away.scale(c.standoffDistance())).add(distance<c.standoffDistance()*1.6?tangent:Vec3.ZERO);
    }
    public static float turn(float current,float wanted,double maximum){return current+(float)Mth.clamp(Mth.wrapDegrees(wanted-current),-maximum,maximum);}

    public static float headTurn(Vec3 offset,Vec3 relativeVelocity){
        double rate=Math.toDegrees(Math.atan2(offset.cross(relativeVelocity).length(),Math.max(.01,offset.lengthSqr())));
        return Double.isFinite(rate)?(float)Mth.clamp(10+rate,10,40):10;
    }
    public static boolean holds(double distance,ParrotRules.Config c){return distance>=c.standoffDistance()*.7&&distance<=Math.max(c.standoffDistance()*1.6,c.range()*.65);}
    public static Vec3 trackingVelocity(Vec3 position,Vec3 target,Vec3 targetVelocity,int side,ParrotRules.Config c){
        Vec3 away=position.subtract(target);double distance=away.length();
        Vec3 radial=distance<.001?new Vec3(1,0,0):away.scale(1/distance);
        Vec3 tangent=new Vec3(-radial.z,0,radial.x);if(tangent.lengthSqr()<.001)tangent=new Vec3(1,0,0);
        Vec3 desired=targetVelocity.add(radial.scale((c.standoffDistance()-distance)*.04)).add(tangent.normalize().scale(side*c.combatSpeed()*.18));
        double speed=desired.length(),limit=c.combatSpeed()*.65;return speed>limit?desired.scale(limit/speed):desired;
    }
    public static Vec3 accelerate(Vec3 current,Vec3 desired,double maximum,double speed){
        Vec3 delta=desired.subtract(current);double d=delta.length();if(d>maximum)delta=delta.scale(maximum/d);
        Vec3 next=current.add(delta);double n=next.length();return n>speed?next.scale(speed/n):next;
    }
}
