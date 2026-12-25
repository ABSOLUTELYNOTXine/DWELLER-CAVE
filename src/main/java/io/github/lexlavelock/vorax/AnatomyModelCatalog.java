package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Canonical model-part identity, hierarchy, geometry and atlas metadata. */
final class AnatomyModelCatalog {
    enum RenderKind { CUBOID, EYE_QUAD }

    record Definition(String id,String parentId,AnatomyGeometry.Shape geometry,
                      float textureU,float textureV,boolean hittable,boolean worldCollidable,
                      boolean primaryRegion,RenderKind renderKind) {
        Definition {
            if(id==null||id.isBlank()||parentId==null||parentId.isBlank()||
                    geometry==null||renderKind==null)
                throw new IllegalArgumentException("Incomplete model-part definition");
            if(!Float.isFinite(textureU)||!Float.isFinite(textureV)||
                    textureU<0||textureU>=128||textureV<0||textureV>=64)
                throw new IllegalArgumentException("Model-part UV origin is outside the atlas: "+id);
            if(renderKind==RenderKind.CUBOID&&
                    (textureU!=(int)textureU||textureV!=(int)textureV))
                throw new IllegalArgumentException("Cuboid atlas origins must use whole texels: "+id);
            if(renderKind==RenderKind.EYE_QUAD&&geometry.depth()!=0)
                throw new IllegalArgumentException("A planar eye must not have cuboid depth: "+id);
            if(worldCollidable&&(!hittable||geometry.depth()<=0))
                throw new IllegalArgumentException("A world collider must be a hittable volume: "+id);
        }
    }

    private static final String ROOT="root";
    private static final List<Definition> DEFINITIONS=createDefinitions();
    private static final Map<String,Definition> BY_ID=indexById();
    private static final Map<String,List<Definition>> BY_PARENT=indexByParent();
    private static final List<Definition> PRIMARY=DEFINITIONS.stream()
        .filter(Definition::primaryRegion).toList();
    private static final Map<AnatomyGeometry.Shape,Definition> BY_GEOMETRY=indexByGeometry();

    private AnatomyModelCatalog(){}

    private static List<Definition> createDefinitions(){
        ArrayList<Definition> parts=new ArrayList<>(46);
        add(parts,"torso",ROOT,AnatomyGeometry.BODY,64,0,true);
        add(parts,"waist","torso",AnatomyGeometry.WAIST,44,17,true);
        add(parts,"neck","torso",AnatomyGeometry.NECK,96,0,true);
        add(parts,"skull","neck",AnatomyGeometry.HEAD,0,0,true,true);
        add(parts,"muzzle","skull",AnatomyGeometry.MUZZLE,0,56,true,true);
        add(parts,"bridge","skull",AnatomyGeometry.BRIDGE,22,55,true,true);
        add(parts,"jaw","skull",AnatomyGeometry.JAW,0,17,true,true);
        add(parts,"left_upper_arm","torso",AnatomyGeometry.ARM,92,16,true);
        add(parts,"left_forearm","left_upper_arm",AnatomyGeometry.FOREARM,108,16,true);
        add(parts,"left_palm","left_forearm",AnatomyGeometry.PALM,0,48,true);
        add(parts,"right_upper_arm","torso",AnatomyGeometry.ARM,92,16,true);
        add(parts,"right_forearm","right_upper_arm",AnatomyGeometry.FOREARM,108,16,true);
        add(parts,"right_palm","right_forearm",AnatomyGeometry.PALM,0,48,true);
        add(parts,"left_thigh","waist",AnatomyGeometry.THIGH,64,16,true);
        add(parts,"left_shin","left_thigh",AnatomyGeometry.SHIN,80,16,true);
        add(parts,"left_foot","left_shin",AnatomyGeometry.FOOT,44,48,true);
        add(parts,"right_thigh","waist",AnatomyGeometry.THIGH,64,16,true);
        add(parts,"right_shin","right_thigh",AnatomyGeometry.SHIN,80,16,true);
        add(parts,"right_foot","right_shin",AnatomyGeometry.FOOT,44,48,true);

        add(parts,"upper_front_teeth","muzzle",AnatomyGeometry.UPPER_FRONT,59,41,false);
        add(parts,"upper_left_side_teeth","muzzle",AnatomyGeometry.UPPER_SIDE,64,41,false);
        add(parts,"upper_right_side_teeth","muzzle",AnatomyGeometry.UPPER_SIDE,64,41,false);
        add(parts,"mouth","skull",AnatomyGeometry.MOUTH,22,48,false);
        for(int edge=0;edge<4;edge++)
            add(parts,"throat_tooth_"+edge,"mouth",AnatomyGeometry.INNER_TOOTH,97,40,false);
        add(parts,"lower_front_teeth","jaw",AnatomyGeometry.LOWER_FRONT,72,40,false);
        add(parts,"lower_left_side_teeth","jaw",AnatomyGeometry.LOWER_SIDE,72,40,false);
        add(parts,"lower_right_side_teeth","jaw",AnatomyGeometry.LOWER_SIDE,72,40,false);
        add(parts,"fringe","jaw",AnatomyGeometry.FRINGE,44,59,false);
        add(parts,"tuft","fringe",AnatomyGeometry.TUFT,55,59,false);
        addEye(parts,"left_eye","skull");
        addEye(parts,"right_eye","skull");

        String[] pads={"left_foot","right_foot","left_palm","right_palm"};
        for(String pad:pads){
            for(int digit=-1;digit<=1;digit++){
                String side=digit<0?"left":digit>0?"right":"center";
                boolean center=digit==0;
                add(parts,pad+"_claw_"+side,pad,
                    center?AnatomyGeometry.CLAW:AnatomyGeometry.SHORT_CLAW,
                    center?55:56,40,false);
            }
        }
        validateDefinitions(parts);
        return List.copyOf(parts);
    }

    private static void add(List<Definition> parts,String id,String parent,
                            AnatomyGeometry.Shape geometry,int u,int v,boolean primary){
        add(parts,id,parent,geometry,u,v,primary,false);
    }

    private static void add(List<Definition> parts,String id,String parent,
                            AnatomyGeometry.Shape geometry,int u,int v,
                            boolean primary,boolean worldCollidable){
        parts.add(new Definition(id,parent,geometry,u,v,true,worldCollidable,primary,RenderKind.CUBOID));
    }

    private static void addEye(List<Definition> parts,String id,String parent){
        parts.add(new Definition(id,parent,AnatomyGeometry.EYE,37.5f,49.5f,
            true,false,false,RenderKind.EYE_QUAD));
    }

    private static void validateDefinitions(List<Definition> parts){
        LinkedHashMap<String,Definition> byId=new LinkedHashMap<>();
        for(Definition definition:parts){
            if(byId.putIfAbsent(definition.id(),definition)!=null)
                throw new IllegalStateException("Duplicate model-part definition: "+definition.id());
        }
        for(Definition definition:parts){
            if(!"root".equals(definition.parentId())&&!byId.containsKey(definition.parentId()))
                throw new IllegalStateException("Unknown model-part parent for "+definition.id()+": "+definition.parentId());
            if(definition.primaryRegion()&&
                    (definition.id().startsWith("upper_")||definition.id().startsWith("lower_")))
                throw new IllegalStateException("Invalid primary/detail classification: "+definition.id());
            String ancestorId=definition.parentId();
            int remaining=parts.size()+1;
            while(!"root".equals(ancestorId)&&remaining-->0){
                Definition ancestor=byId.get(ancestorId);
                if(ancestor==null)
                    throw new IllegalStateException("Unresolved model-part hierarchy for "+definition.id());
                ancestorId=ancestor.parentId();
            }
            if(!"root".equals(ancestorId))
                throw new IllegalStateException("Cyclic model-part hierarchy: "+definition.id());
        }
        long primaryCount=parts.stream().filter(Definition::primaryRegion).count();
        if(primaryCount!=19)throw new IllegalStateException(
            "The primary anatomy model must define exactly nineteen stable regions, got "+primaryCount);
        java.util.Set<String> solidParts=parts.stream().filter(Definition::worldCollidable)
            .map(Definition::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        if(!solidParts.equals(java.util.Set.of("skull","muzzle","bridge","jaw")))
            throw new IllegalStateException("Only the four built-in head regions may block world movement: "+solidParts);
    }

    private static Map<String,Definition> indexById(){
        LinkedHashMap<String,Definition> result=new LinkedHashMap<>();
        for(Definition definition:DEFINITIONS)result.put(definition.id(),definition);
        return Collections.unmodifiableMap(result);
    }

    private static Map<String,List<Definition>> indexByParent(){
        LinkedHashMap<String,List<Definition>> mutable=new LinkedHashMap<>();
        for(Definition definition:DEFINITIONS)
            mutable.computeIfAbsent(definition.parentId(),ignored->new ArrayList<>()).add(definition);
        LinkedHashMap<String,List<Definition>> immutable=new LinkedHashMap<>();
        mutable.forEach((parent,children)->immutable.put(parent,List.copyOf(children)));
        return Collections.unmodifiableMap(immutable);
    }

    private static Map<AnatomyGeometry.Shape,Definition> indexByGeometry(){
        IdentityHashMap<AnatomyGeometry.Shape,Definition> result=new IdentityHashMap<>();
        for(Definition definition:DEFINITIONS){
            if(definition.renderKind()!=RenderKind.CUBOID)continue;
            Definition previous=result.putIfAbsent(definition.geometry(),definition);
            if(previous!=null&&(previous.textureU()!=definition.textureU()||
                    previous.textureV()!=definition.textureV()))
                throw new IllegalStateException("One shared geometry has conflicting UV definitions: "+
                    previous.id()+" / "+definition.id());
        }
        return Collections.unmodifiableMap(result);
    }

    static List<Definition> definitions(){return DEFINITIONS;}
    static List<Definition> primaryDefinitions(){return PRIMARY;}
    static List<Definition> children(String parentId){
        return BY_PARENT.getOrDefault(parentId,List.of());
    }

    static Definition primary(String id){
        Definition definition=BY_ID.get(id);
        if(definition==null||!definition.primaryRegion())
            throw new IllegalArgumentException("Unknown primary anatomy region: "+id);
        return definition;
    }

    static Definition mesh(String id){
        Definition definition=BY_ID.get(id);
        if(definition==null)throw new IllegalArgumentException("Unknown model-part id: "+id);
        return definition;
    }

    static Definition find(String id){return id==null?null:BY_ID.get(id);}
    static boolean contains(String id){return id!=null&&BY_ID.containsKey(id);}

    static Definition meshForGeometry(AnatomyGeometry.Shape geometry){
        Definition definition=BY_GEOMETRY.get(geometry);
        if(definition==null)
            throw new IllegalArgumentException("No cuboid model-part definition for geometry: "+geometry);
        return definition;
    }

    static boolean isDetail(String id){
        Definition definition=BY_ID.get(id);
        return definition!=null&&!definition.primaryRegion();
    }
}
