package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Server-authoritative registry for procedural anatomy geometry. */
final class AnatomyPartRegistry {
    static final String ROOT="root";
    private static final String SAVE_KEY="parts";
    private static final int MAX_PARTS=64;
    private static final double MAX_LOCAL_OFFSET=16.0;
    private static final double MIN_QUATERNION_LENGTH_SQUARED=1.0e-12;

    record Definition(
        String id,
        String parentId,
        AnatomyGeometry.Shape geometry,
        Vec3 localOffset,
        Quaternionf localOrientation,
        boolean hittable,
        boolean worldCollidable,
        int textureU,
        int textureV
    ){
        Definition{
            if(!validId(id)||ROOT.equals(id)||AnatomyModelCatalog.contains(id))
                throw new IllegalArgumentException("Invalid or reserved procedural anatomy part id");
            if(!validParentId(parentId))
                throw new IllegalArgumentException("Invalid procedural anatomy parent id");
            if(geometry==null||localOffset==null||!finiteOffset(localOffset))
                throw new IllegalArgumentException("Invalid procedural anatomy geometry or offset");
            if(textureU<0||textureU>127||textureV<0||textureV>63)
                throw new IllegalArgumentException("Procedural anatomy texture origin is outside the atlas");
            if(worldCollidable&&geometry.depth()<=0)
                throw new IllegalArgumentException("A world-collidable anatomy part must have volume");
            localOrientation=normalized(localOrientation);
        }

        @Override public Quaternionf localOrientation(){
            return new Quaternionf(localOrientation);
        }
    }

    private final LinkedHashMap<String,Definition> definitions=new LinkedHashMap<>();

    void register(Definition definition){
        if(definition==null)throw new IllegalArgumentException("Missing procedural anatomy definition");
        if(definitions.size()>=MAX_PARTS)
            throw new IllegalStateException("Procedural anatomy part limit exceeded");
        if(definitions.containsKey(definition.id()))
            throw new IllegalStateException("Procedural anatomy part already registered: "+definition.id());
        requireParent(definition.parentId());
        requireHeadCollisionScope(definition,definitions);
        definitions.put(definition.id(),definition);
    }

    void update(Definition definition){
        if(definition==null||!definitions.containsKey(definition.id()))
            throw new IllegalArgumentException("Cannot update an unregistered procedural anatomy part");
        requireParent(definition.parentId());
        Map<String,Definition> candidate=new LinkedHashMap<>(definitions);
        candidate.put(definition.id(),definition);
        requireAcyclicParentChain(definition.id(),candidate);
        for(Definition part:candidate.values())
            requireHeadCollisionScope(part,candidate);
        definitions.put(definition.id(),definition);
    }

    boolean remove(String id){
        if(!definitions.containsKey(id))return false;
        Set<String> removed=new LinkedHashSet<>();
        removed.add(id);
        boolean changed;
        do{
            changed=false;
            for(Definition definition:definitions.values())
                if(!removed.contains(definition.id())&&removed.contains(definition.parentId())){
                    removed.add(definition.id());
                    changed=true;
                }
        }while(changed);
        removed.forEach(definitions::remove);
        return true;
    }

    List<Definition> ordered(){
        List<Definition> result=new ArrayList<>(definitions.size());
        Set<String> resolved=new LinkedHashSet<>();
        int remaining=definitions.size()+1;
        while(result.size()<definitions.size()&&remaining-->0){
            boolean progress=false;
            for(Definition definition:definitions.values()){
                if(resolved.contains(definition.id()))continue;
                String parent=definition.parentId();
                if(ROOT.equals(parent)||AnatomyModelCatalog.contains(parent)||resolved.contains(parent)){
                    result.add(definition);
                    resolved.add(definition.id());
                    progress=true;
                }
            }
            if(!progress)break;
        }
        if(result.size()!=definitions.size())
            throw new IllegalStateException("Procedural anatomy registry contains an unresolved parent cycle");
        return List.copyOf(result);
    }

    Definition get(String id){return definitions.get(id);}
    int size(){return definitions.size();}
    Map<String,Definition> definitions(){return Map.copyOf(definitions);}

    void clear(){definitions.clear();}

    CompoundTag encode(){
        CompoundTag result=new CompoundTag();
        ListTag parts=new ListTag();
        for(Definition definition:ordered()){
            CompoundTag item=new CompoundTag();
            item.putString("id",definition.id());
            item.putString("parent",definition.parentId());
            item.putDouble("width",definition.geometry().widthTexels());
            item.putDouble("height",definition.geometry().heightTexels());
            item.putDouble("depth",definition.geometry().depthTexels());
            item.putDouble("x",definition.localOffset().x);
            item.putDouble("y",definition.localOffset().y);
            item.putDouble("z",definition.localOffset().z);
            Quaternionf q=definition.localOrientation();
            item.putFloat("qx",q.x);
            item.putFloat("qy",q.y);
            item.putFloat("qz",q.z);
            item.putFloat("qw",q.w);
            item.putBoolean("hit",definition.hittable());
            item.putBoolean("solid",definition.worldCollidable());
            item.putInt("u",definition.textureU());
            item.putInt("v",definition.textureV());
            parts.add(item);
        }
        result.put(SAVE_KEY,parts);
        return result;
    }

    static AnatomyPartRegistry decode(CompoundTag packed){
        AnatomyPartRegistry registry=new AnatomyPartRegistry();
        if(packed==null||!packed.contains(SAVE_KEY,Tag.TAG_LIST))return registry;
        ListTag list=packed.getList(SAVE_KEY,Tag.TAG_COMPOUND);
        List<Definition> pending=new ArrayList<>();
        for(int i=0;i<list.size()&&pending.size()<MAX_PARTS;i++){
            CompoundTag item=list.getCompound(i);
            try{
                AnatomyGeometry.Shape shape=new AnatomyGeometry.Shape(
                    item.getDouble("width"),item.getDouble("height"),item.getDouble("depth"));
                Definition definition=new Definition(
                    item.getString("id"),item.getString("parent"),shape,
                    new Vec3(item.getDouble("x"),item.getDouble("y"),item.getDouble("z")),
                    new Quaternionf(item.getFloat("qx"),item.getFloat("qy"),
                        item.getFloat("qz"),item.getFloat("qw")),
                    item.getBoolean("hit"),item.getBoolean("solid"),
                    item.getInt("u"),item.getInt("v"));
                if(!containsId(pending,definition.id()))pending.add(definition);
            }catch(IllegalArgumentException ignored){
                // Invalid persisted entries are excluded from the authoritative registry.
            }
        }
        int remaining=pending.size()+1;
        while(!pending.isEmpty()&&remaining-->0){
            boolean progress=false;
            for(int i=0;i<pending.size();){
                Definition definition=pending.get(i);
                if(registry.hasParent(definition.parentId())){
                    try{registry.register(definition);}catch(IllegalArgumentException|IllegalStateException ignored){}
                    pending.remove(i);
                    progress=true;
                }else i++;
            }
            if(!progress)break;
        }
        return registry;
    }

    private boolean hasParent(String parent){
        return ROOT.equals(parent)||AnatomyModelCatalog.contains(parent)||definitions.containsKey(parent);
    }

    private void requireParent(String parent){
        if(!hasParent(parent))
            throw new IllegalArgumentException("Unknown procedural anatomy parent: "+parent);
    }

    private static void requireAcyclicParentChain(String id,Map<String,Definition> parts){
        Set<String> visited=new LinkedHashSet<>();
        String parent=parts.get(id).parentId();
        int remaining=MAX_PARTS+AnatomyModelCatalog.definitions().size()+1;
        while(!ROOT.equals(parent)&&remaining-->0){
            if(!visited.add(parent)||parent.equals(id))
                throw new IllegalArgumentException("Procedural anatomy parent cycle: "+id);
            AnatomyModelCatalog.Definition builtIn=AnatomyModelCatalog.find(parent);
            if(builtIn!=null){
                parent=builtIn.parentId();
                continue;
            }
            Definition ancestor=parts.get(parent);
            if(ancestor==null)
                throw new IllegalArgumentException("Unknown procedural anatomy parent: "+parent);
            parent=ancestor.parentId();
        }
        if(!ROOT.equals(parent))
            throw new IllegalArgumentException("Procedural anatomy parent chain did not resolve: "+id);
    }

    private static void requireHeadCollisionScope(
            Definition definition,Map<String,Definition> parts){
        if(!definition.worldCollidable())return;
        String parent=definition.parentId();
        int remaining=MAX_PARTS+AnatomyModelCatalog.definitions().size()+1;
        while(parent!=null&&remaining-->0){
            AnatomyRegion region=AnatomyRegion.fromKey(parent);
            if(region!=null){
                if(region.worldCollidable())return;
                break;
            }
            AnatomyModelCatalog.Definition builtIn=AnatomyModelCatalog.find(parent);
            if(builtIn!=null){
                parent=builtIn.parentId();
                continue;
            }
            Definition ancestor=parts.get(parent);
            if(ancestor==null)break;
            parent=ancestor.parentId();
        }
        throw new IllegalArgumentException(
            "World-collidable procedural anatomy must be attached beneath the skull");
    }

    private static boolean containsId(List<Definition> definitions,String id){
        for(Definition definition:definitions)if(definition.id().equals(id))return true;
        return false;
    }

    private static boolean validId(String id){
        if(id==null||id.isBlank()||id.length()>64)return false;
        if(!isIdCharacter(id.charAt(0),true))return false;
        for(int i=1;i<id.length();i++)if(!isIdCharacter(id.charAt(i),false))return false;
        return true;
    }

    private static boolean validParentId(String id){
        return ROOT.equals(id)||AnatomyModelCatalog.contains(id)||validId(id);
    }

    private static boolean isIdCharacter(char c,boolean first){
        return c>='a'&&c<='z'||c>='0'&&c<='9'||
            !first&&(c=='_'||c=='-'||c=='/'||c=='.');
    }

    private static boolean finiteOffset(Vec3 value){
        return Double.isFinite(value.x)&&Double.isFinite(value.y)&&Double.isFinite(value.z)&&
            Math.abs(value.x)<=MAX_LOCAL_OFFSET&&Math.abs(value.y)<=MAX_LOCAL_OFFSET&&
            Math.abs(value.z)<=MAX_LOCAL_OFFSET;
    }

    private static Quaternionf normalized(Quaternionf value){
        if(value==null||!Float.isFinite(value.x)||!Float.isFinite(value.y)||
            !Float.isFinite(value.z)||!Float.isFinite(value.w))
            throw new IllegalArgumentException("Non-finite procedural anatomy orientation");
        float length=value.lengthSquared();
        if(!Float.isFinite(length)||length<MIN_QUATERNION_LENGTH_SQUARED)
            throw new IllegalArgumentException("Degenerate procedural anatomy orientation");
        return new Quaternionf(value).normalize();
    }

    static final class Cache{
        private CompoundTag previous;
        private AnatomyPartRegistry decoded=new AnatomyPartRegistry();

        AnatomyPartRegistry get(CompoundTag tag){
            CompoundTag owned=tag==null?new CompoundTag():tag.copy();
            if(previous==null||!previous.equals(owned)){
                previous=owned;
                decoded=AnatomyPartRegistry.decode(owned);
            }
            return decoded;
        }
    }
}
