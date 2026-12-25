package io.github.lexlavelock.vorax;

import java.util.List;

/** Stable logical identities for the nineteen primary model parts. */
enum AnatomyRegion {
    TORSO("torso"), WAIST("waist"), NECK("neck"), SKULL("skull"),
    MUZZLE("muzzle"), BRIDGE("bridge"), JAW("jaw"),
    LEFT_UPPER_ARM("left_upper_arm"), LEFT_FOREARM("left_forearm"), LEFT_PALM("left_palm"),
    RIGHT_UPPER_ARM("right_upper_arm"), RIGHT_FOREARM("right_forearm"), RIGHT_PALM("right_palm"),
    LEFT_THIGH("left_thigh"), LEFT_SHIN("left_shin"), LEFT_FOOT("left_foot"),
    RIGHT_THIGH("right_thigh"), RIGHT_SHIN("right_shin"), RIGHT_FOOT("right_foot");

    private static final List<AnatomyRegion> ALL=List.of(values());
    private final AnatomyModelCatalog.Definition definition;

    AnatomyRegion(String key){definition=AnatomyModelCatalog.primary(key);}
    String key(){return definition.id();}
    AnatomyGeometry.Shape geometry(){return definition.geometry();}
    boolean worldCollidable(){return definition.worldCollidable();}
    AnatomyRegion parent(){return fromKey(definition.parentId());}

    boolean isDescendantOf(AnatomyRegion ancestor){
        if(ancestor==null)return false;
        AnatomyRegion current=parent();
        int remaining=ALL.size();
        while(current!=null&&remaining-->0){
            if(current==ancestor)return true;
            current=current.parent();
        }
        return false;
    }

    int depth(){
        int result=0,remaining=ALL.size();
        for(AnatomyRegion current=parent();current!=null&&remaining-->0;current=current.parent())
            result++;
        return result;
    }

    static AnatomyRegion fromKey(String key){
        if(key==null)return null;
        for(AnatomyRegion candidate:ALL)if(candidate.key().equals(key))return candidate;
        return null;
    }

    static List<AnatomyRegion> all(){return ALL;}
}
