package io.github.lexlavelock.vorax;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;

/** Small, persistent familiarity records. Familiarity never grants ownership or obedience. */
final class SocialMemory {
    private static final int LIMIT=8;
    private static final int MAX_FAMILIARITY=100;
    private static final int DOOR_LIMIT=8;
    private static final class Memory {
        int familiarity;
        long lastSeen;
        long lastThreat;
        final LinkedHashSet<Long> doors=new LinkedHashSet<>();
    }

    private final LinkedHashMap<UUID,Memory> entries=new LinkedHashMap<>();

    void observe(ServerPlayer player,long gameTime,boolean calm){
        observe(player.getUUID(),gameTime,calm);
    }

    void observe(UUID player,long gameTime,boolean calm){
        Memory memory=entries.computeIfAbsent(player,id->new Memory());
        memory.lastSeen=gameTime;
        if(calm)memory.familiarity=Math.min(MAX_FAMILIARITY,memory.familiarity+1);
        trim();
    }

    void threatened(UUID player,long gameTime){
        Memory memory=entries.computeIfAbsent(player,id->new Memory());
        memory.lastThreat=gameTime;
        memory.familiarity=Math.max(0,memory.familiarity-28);
        trim();
    }

    void rememberDoor(UUID player,BlockPos pos,long gameTime){
        Memory memory=entries.computeIfAbsent(player,id->new Memory());
        memory.lastSeen=Math.max(memory.lastSeen,gameTime);
        memory.doors.remove(pos.asLong());
        memory.doors.add(pos.asLong());
        while(memory.doors.size()>DOOR_LIMIT){
            Iterator<Long> iterator=memory.doors.iterator();
            iterator.next();
            iterator.remove();
        }
        trim();
    }

    boolean knowsDoor(UUID player,BlockPos pos){
        Memory memory=entries.get(player);
        return memory!=null&&memory.doors.contains(pos.asLong());
    }

    void forgetDoor(BlockPos pos){
        long key=pos.asLong();
        for(Memory memory:entries.values())memory.doors.remove(key);
    }

    int doorCount(UUID player){
        Memory memory=entries.get(player);
        return memory==null?0:memory.doors.size();
    }

    int familiarity(UUID player){
        Memory memory=entries.get(player);
        return memory==null?0:memory.familiarity;
    }

    boolean familiar(UUID player){
        return familiarity(player)>=35;
    }

    boolean bonded(UUID player){
        return familiarity(player)>=75;
    }

    private void trim(){
        while(entries.size()>LIMIT){
            UUID oldest=null;
            long oldestTime=Long.MAX_VALUE;
            for(var entry:entries.entrySet()){
                if(entry.getValue().lastSeen<oldestTime){
                    oldestTime=entry.getValue().lastSeen;
                    oldest=entry.getKey();
                }
            }
            if(oldest==null)break;
            entries.remove(oldest);
        }
    }

    void save(CompoundTag root){
        ListTag list=new ListTag();
        for(var entry:entries.entrySet()){
            CompoundTag item=new CompoundTag();
            item.putUUID("Player",entry.getKey());
            item.putInt("Familiarity",entry.getValue().familiarity);
            item.putLong("LastSeen",entry.getValue().lastSeen);
            item.putLong("LastThreat",entry.getValue().lastThreat);
            ListTag doors=new ListTag();
            for(long pos:entry.getValue().doors)doors.add(LongTag.valueOf(pos));
            item.put("Doors",doors);
            list.add(item);
        }
        root.put("RaymondSocialMemory",list);
    }

    void load(CompoundTag root){
        entries.clear();
        if(!root.contains("RaymondSocialMemory",Tag.TAG_LIST))return;
        ListTag list=root.getList("RaymondSocialMemory",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(list.size(),LIMIT);i++){
            CompoundTag item=list.getCompound(i);
            if(!item.hasUUID("Player"))continue;
            Memory memory=new Memory();
            memory.familiarity=Math.max(0,Math.min(MAX_FAMILIARITY,item.getInt("Familiarity")));
            memory.lastSeen=Math.max(0,item.getLong("LastSeen"));
            memory.lastThreat=Math.max(0,item.getLong("LastThreat"));
            if(item.contains("Doors",Tag.TAG_LIST)){
                ListTag doors=item.getList("Doors",Tag.TAG_LONG);
                for(int door=0;door<Math.min(doors.size(),DOOR_LIMIT);door++)
                    memory.doors.add(((LongTag)doors.get(door)).getAsLong());
            }
            entries.put(item.getUUID("Player"),memory);
        }
    }
}
