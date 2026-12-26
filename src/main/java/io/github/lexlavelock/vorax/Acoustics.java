package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Server-side propagation for one recorded sound. No room scan or client data. */
final class Acoustics {
    private Acoustics(){}

    private static BlockHitResult trace(Hunter h,Vec3 from,Vec3 to){
        return h.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,h));
    }

    private static boolean around(Hunter h,Vec3 a,Vec3 turn,Vec3 b,double range){
        return a.distanceTo(turn)+turn.distanceTo(b)+3<=range
            &&Encounter.clear(h.level(),a,turn,h)&&Encounter.clear(h.level(),turn,b,h);
    }

    static boolean reaches(Hunter h,Encounter.Noise sound){
        Vec3 end=sound.point();
        double range=sound.range(),distance=h.position().distanceToSqr(end);
        if(distance>range*range)return false;
        if(sound.edit()&&distance<=24*24)return true;
        Vec3 start=h.position().add(0,Math.min(.65,h.getEyeHeight()),0);
        BlockHitResult hit=trace(h,start,end);
        if(hit.getType()==HitResult.Type.MISS||Encounter.clear(h.level(),h.getEyePosition(),end,h))return true;
        double span=start.distanceTo(end);
        if(range>=30&&range!=Encounter.WALK_RANGE&&span<=range*.52){
            BlockHitResult back=trace(h,end,start);
            if(back.getType()==HitResult.Type.BLOCK){
                if(hit.getBlockPos().equals(back.getBlockPos()))return true;
                if(sound.digging()&&span+8*hit.getLocation().distanceTo(back.getLocation())<=range)return true;
            }
        }
        if(span+3>range)return false;
        double height=(start.y+end.y)*.5;
        if(around(h,start,new Vec3(start.x,height,end.z),end,range)
            ||around(h,start,new Vec3(end.x,height,start.z),end,range))return true;
        Vec3 side=new Vec3(start.z-end.z,0,end.x-start.x).normalize();
        Vec3 corner=hit.getLocation().add(start.subtract(end).normalize().scale(.28));
        for(int sign=1;sign<=3;sign+=2){
            Vec3 offset=side.scale(sign+.25);
            if(around(h,start,corner.add(offset),end,range)
                ||around(h,start,corner.subtract(offset),end,range))return true;
        }
        if(range<27||span>range*.82)return false;
        Surface surface=new Surface(h.level());
        BlockPos destination=BlockPos.containing(end);
        if(!surface.open(destination))return false;
        BlockHitResult floor=trace(h,end,end.add(0,-2,0));
        if(floor.getType()==HitResult.Type.BLOCK)
            destination=BlockPos.containing(floor.getLocation().add(0,.01,0));
        Surface.Route route=surface.find(h.blockPosition(),destination,false,
            sound.digging()?136:range<=Encounter.WALK_RANGE?72:112);
        return route.reached()&&route.cost()+4<=range;
    }
}
