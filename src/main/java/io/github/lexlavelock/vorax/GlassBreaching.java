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
        if(!direction.getAxis().isHorizontal()||hit.getLocation().distanceTo(from)>1.65)return null;
        AABB body=hunter.getBoundingBox();
        Direction.Axis tangent=direction.getAxis()==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X;
        double minT=(tangent==Direction.Axis.X?body.minX:body.minZ)-.10;
        double maxT=(tangent==Direction.Axis.X?body.maxX:body.maxZ)+.10;
        int minTBlock=Mth.floor(minT+1.0e-5);
        int maxTBlock=Mth.floor(maxT-1.0e-5);
        int minY=Mth.floor(body.minY+1.0e-4);
        int maxY=Mth.floor(body.maxY+.12);
        int width=maxTBlock-minTBlock+1,height=maxY-minY+1;
        if(width<=0||height<=0||(long)width*height>48)return null;

        ArrayList<BlockPos> blocks=new ArrayList<>();
        int firstAxis=direction.getAxis()==Direction.Axis.X?first.getX():first.getZ();
        int directionStep=direction.getAxisDirection().getStep();
        int farLayer=firstAxis;
        int layers=0;
        for(int depth=0;depth<4;depth++){
            int axis=firstAxis+directionStep*depth;
            boolean hasGlass=false;
            for(int y=minY;y<=maxY;y++){
                for(int t=minTBlock;t<=maxTBlock;t++){
                    BlockPos pos=direction.getAxis()==Direction.Axis.X
                        ?new BlockPos(axis,y,t):new BlockPos(t,y,axis);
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

        double halfDepth=direction.getAxis()==Direction.Axis.X?body.getXsize()*.5:body.getZsize()*.5;
        double plane=direction.getAxis()==Direction.Axis.X
            ?(direction.getStepX()>0?farLayer+1:farLayer)
            :(direction.getStepZ()>0?farLayer+1:farLayer);
        double current=direction.getAxis()==Direction.Axis.X?hunter.getX():hunter.getZ();
        double exitCenter=plane+directionStep*(halfDepth+.08);
        double offset=exitCenter-current;
        Vec3 movement=direction.getAxis()==Direction.Axis.X?new Vec3(offset,0,0):new Vec3(0,0,offset);
        AABB exit=body.move(movement);
        if(!WorldCollision.noBlockCollision(level,hunter,exit)||level.containsAnyLiquid(exit))return null;
        return new Plan(direction,List.copyOf(blocks),exit);
    }

    static boolean destroy(Hunter hunter,ServerLevel level,Plan plan){
        for(BlockPos pos:plan.blocks()){
            BlockState state=level.getBlockState(pos);
            if(!state.is(BREACHABLE_GLASS)||!ForgeEventFactory.onEntityDestroyBlock(hunter,pos,state))return false;
        }
        for(BlockPos pos:plan.blocks()){
            BlockState state=level.getBlockState(pos);
            Vec3 center=Vec3.atCenterOf(pos);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                net.minecraft.core.particles.ParticleTypes.BLOCK,state),
                center.x,center.y,center.z,12,.28,.28,.28,.12);
            level.playSound(null,pos,state.getSoundType(level,pos,hunter).getBreakSound(),
                net.minecraft.sounds.SoundSource.BLOCKS,.9f,.88f);
            if(!level.destroyBlock(pos,true,hunter))return false;
        }
        return true;
    }
}
