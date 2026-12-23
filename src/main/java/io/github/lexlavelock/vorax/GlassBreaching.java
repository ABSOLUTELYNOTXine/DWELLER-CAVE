package io.github.lexlavelock.vorax;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.ForgeEventFactory;

/** Plans a body-sized opening through a glass-only wall section. */
final class GlassBreaching {
    static final TagKey<Block> BREACHABLE_GLASS=TagKey.create(
        Registries.BLOCK,new ResourceLocation(Vorax.ID,"breachable_glass"));

    record Plan(Direction direction,List<BlockPos> blocks,AABB exitBounds){}

    private GlassBreaching(){}

    static Plan plan(Hunter hunter,ServerLevel level,BlockPos destination){
        if(!Vorax.BREAK.get()||!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)||
            !ForgeEventFactory.getMobGriefingEvent(level,hunter))return null;
        Vec3 from=hunter.position().add(0,Math.max(.28,hunter.getBbHeight()*.45),0);
        Vec3 to=Vec3.atCenterOf(destination);
        if(from.distanceToSqr(to)<.04)return null;
        BlockHitResult hit=level.clip(new ClipContext(from,to,
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hunter));
        if(hit.getType()!=HitResult.Type.BLOCK)return null;

        BlockPos first=hit.getBlockPos();
        Direction direction=hit.getDirection().getOpposite();
        if(hit.getLocation().distanceTo(from)>1.65)return null;
        AABB body=hunter.getBoundingBox();
        Direction.Axis normal=direction.getAxis();
        Direction.Axis tangent=normal==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X;
        Direction.Axis cross=normal==Direction.Axis.Y?Direction.Axis.Z:Direction.Axis.Y;
        double minT=axisMin(body,tangent)-.025;
        double maxT=axisMax(body,tangent)+.025;
        double crossPadding=cross==Direction.Axis.Y?0:.025;
        double minC=axisMin(body,cross)-crossPadding;
        double maxC=axisMax(body,cross)+(cross==Direction.Axis.Y?.12:.025);
        int minTBlock=Mth.floor(minT+1.0e-5);
        int maxTBlock=Mth.floor(maxT-1.0e-5);
        int minCBlock=Mth.floor(minC+1.0e-4);
        int maxCBlock=Mth.floor(maxC-1.0e-5);
        int width=maxTBlock-minTBlock+1,height=maxCBlock-minCBlock+1;
        if(width<=0||height<=0||(long)width*height>48)return null;

        ArrayList<BlockPos> blocks=new ArrayList<>();
        int firstAxis=axisBlock(first,normal);
        int directionStep=direction.getAxisDirection().getStep();
        int farLayer=firstAxis;
        int layers=0;
        int maxDepth=TraversalGeometry.glassDepthLayers(body,normal);
        for(int depth=0;depth<maxDepth;depth++){
            int axis=firstAxis+directionStep*depth;
            boolean hasGlass=false;
            for(int c=minCBlock;c<=maxCBlock;c++){
                for(int t=minTBlock;t<=maxTBlock;t++){
                    BlockPos pos=compose(normal,axis,tangent,t,cross,c);
                    BlockState state=level.getBlockState(pos);
                    if(state.isAir()||state.getCollisionShape(level,pos).isEmpty())continue;
                    if(!state.is(BREACHABLE_GLASS)||state.hasBlockEntity()||
                        !state.getFluidState().isEmpty()||state.getDestroySpeed(level,pos)<0||
                        !state.canEntityDestroy(level,pos,hunter))return null;
                    hasGlass=true;
                    blocks.add(pos.immutable());
                }
            }
            if(!hasGlass)break;
            layers++;
            farLayer=axis;
        }
        if(layers==0||blocks.size()>48||!blocks.contains(first))return null;

        double halfDepth=axisSize(body,normal)*.5;
        double plane=directionStep>0?farLayer+1:farLayer;
        double current=axisMin(body,normal)+halfDepth;
        double exitCenter=plane+directionStep*(halfDepth+.08);
        double offset=exitCenter-current;
        Vec3 movement=axisVector(normal,offset);
        AABB exit=body.move(movement);
        if(!WorldCollision.noBlockCollision(level,hunter,exit)||level.containsAnyLiquid(exit))return null;
        return new Plan(direction,List.copyOf(blocks),exit);
    }

    private static double axisMin(AABB box,Direction.Axis axis){
        return switch(axis){case X->box.minX;case Y->box.minY;case Z->box.minZ;};
    }
    private static double axisMax(AABB box,Direction.Axis axis){
        return switch(axis){case X->box.maxX;case Y->box.maxY;case Z->box.maxZ;};
    }
    private static double axisSize(AABB box,Direction.Axis axis){
        return axisMax(box,axis)-axisMin(box,axis);
    }
    private static int axisBlock(BlockPos pos,Direction.Axis axis){
        return switch(axis){case X->pos.getX();case Y->pos.getY();case Z->pos.getZ();};
    }
    private static double axisValue(Vec3 pos,Direction.Axis axis){
        return switch(axis){case X->pos.x;case Y->pos.y;case Z->pos.z;};
    }
    private static Vec3 axisVector(Direction.Axis axis,double offset){
        return switch(axis){case X->new Vec3(offset,0,0);case Y->new Vec3(0,offset,0);case Z->new Vec3(0,0,offset);};
    }
    private static BlockPos compose(Direction.Axis normal,int n,Direction.Axis tangent,int t,
                                    Direction.Axis cross,int c){
        int x=normal==Direction.Axis.X?n:tangent==Direction.Axis.X?t:c;
        int y=normal==Direction.Axis.Y?n:tangent==Direction.Axis.Y?t:c;
        int z=normal==Direction.Axis.Z?n:tangent==Direction.Axis.Z?t:c;
        return new BlockPos(x,y,z);
    }

    static boolean destroyOne(Hunter hunter,ServerLevel level,BlockPos pos){
        BlockState state=level.getBlockState(pos);
        if(!state.is(BREACHABLE_GLASS)||state.hasBlockEntity()||
            !state.getFluidState().isEmpty()||state.getDestroySpeed(level,pos)<0||
            !state.canEntityDestroy(level,pos,hunter)||
            !ForgeEventFactory.onEntityDestroyBlock(hunter,pos,state))return false;
        Vec3 center=Vec3.atCenterOf(pos);
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
            net.minecraft.core.particles.ParticleTypes.BLOCK,state),
            center.x,center.y,center.z,12,.28,.28,.28,.12);
        level.playSound(null,pos,state.getSoundType(level,pos,hunter).getBreakSound(),
            net.minecraft.sounds.SoundSource.BLOCKS,.9f,.88f);
        return level.destroyBlock(pos,true,hunter);
    }

    static boolean exitClear(Hunter hunter,ServerLevel level,Plan plan){
        return WorldCollision.noBlockCollision(level,hunter,plan.exitBounds())&&
            !level.containsAnyLiquid(plan.exitBounds());
    }
}
