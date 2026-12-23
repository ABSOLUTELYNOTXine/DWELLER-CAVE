package io.github.lexlavelock.vorax;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Bounded acoustic propagation through loaded, collision-free cave cells.
 * Each Noise caches its field and shares it among all Hunters hearing that event.
 */
final class CaveAcoustics {
    private CaveAcoustics(){}

    static final class Field {
        private final Long2IntOpenHashMap distance;
        private Field(Long2IntOpenHashMap distance){this.distance=distance;}
        boolean contains(BlockPos position){return distance.containsKey(position.asLong());}
        int size(){return distance.size();}
    }

    static Field flood(Level level,Vec3 source,int range,int budget){
        int maxSteps=Math.max(1,Math.min(80,range));
        int maxNodes=Math.max(64,Math.min(8192,budget));
        Long2IntOpenHashMap distance=new Long2IntOpenHashMap(Math.min(maxNodes,1024));
        distance.defaultReturnValue(-1);
        ArrayDeque<BlockPos> queue=new ArrayDeque<>();
        BlockPos start=BlockPos.containing(source);
        if(passable(level,start)){
            distance.put(start.asLong(),0);
            queue.add(start);
        }else{
            for(Direction direction:Direction.values()){
                BlockPos adjacent=start.relative(direction);
                if(passable(level,adjacent)&&!distance.containsKey(adjacent.asLong())){
                    distance.put(adjacent.asLong(),0);
                    queue.addLast(adjacent);
                }
            }
        }
        int expanded=0;
        double radiusSq=(maxSteps+2.0)*(maxSteps+2.0);
        while(!queue.isEmpty()&&expanded<maxNodes){
            BlockPos current=queue.removeFirst();
            expanded++;
            int nextCost=distance.get(current.asLong())+1;
            if(nextCost>maxSteps)continue;
            for(Direction direction:Direction.values()){
                BlockPos next=current.relative(direction);
                if(next.distToCenterSqr(source.x,source.y,source.z)>radiusSq||
                    !passable(level,next))continue;
                long key=next.asLong();
                if(distance.containsKey(key))continue;
                distance.put(key,nextCost);
                queue.addLast(next);
            }
        }
        return new Field(distance);
    }

    private static boolean passable(Level level,BlockPos position){
        return level.isInWorldBounds(position)&&level.hasChunkAt(position)&&
            level.getBlockState(position).getCollisionShape(level,position).isEmpty();
    }
}
