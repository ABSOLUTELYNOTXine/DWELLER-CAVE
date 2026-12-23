package io.github.lexlavelock.vorax;

import java.util.List;

/**
 * Stable logical identity, mesh geometry and parent hierarchy for anatomical
 * regions. AnatomyPose publishes transforms only when the corresponding
 * server-side segment has a solved position and orientation; catalogue entries
 * alone never manufacture fallback hitboxes.
 */
enum AnatomyRegion {
    TORSO("torso",AnatomyGeometry.BODY,null),
    WAIST("waist",AnatomyGeometry.WAIST,TORSO),
    NECK("neck",AnatomyGeometry.NECK,TORSO),
    SKULL("skull",AnatomyGeometry.HEAD,NECK),
    MUZZLE("muzzle",AnatomyGeometry.MUZZLE,SKULL),
    BRIDGE("bridge",AnatomyGeometry.BRIDGE,SKULL),
    JAW("jaw",AnatomyGeometry.JAW,SKULL),

    LEFT_UPPER_ARM("left_upper_arm",AnatomyGeometry.ARM,TORSO),
    LEFT_FOREARM("left_forearm",AnatomyGeometry.FOREARM,LEFT_UPPER_ARM),
    LEFT_PALM("left_palm",AnatomyGeometry.PALM,LEFT_FOREARM),
    RIGHT_UPPER_ARM("right_upper_arm",AnatomyGeometry.ARM,TORSO),
    RIGHT_FOREARM("right_forearm",AnatomyGeometry.FOREARM,RIGHT_UPPER_ARM),
    RIGHT_PALM("right_palm",AnatomyGeometry.PALM,RIGHT_FOREARM),

    LEFT_THIGH("left_thigh",AnatomyGeometry.THIGH,WAIST),
    LEFT_SHIN("left_shin",AnatomyGeometry.SHIN,LEFT_THIGH),
    LEFT_FOOT("left_foot",AnatomyGeometry.FOOT,LEFT_SHIN),
    RIGHT_THIGH("right_thigh",AnatomyGeometry.THIGH,WAIST),
    RIGHT_SHIN("right_shin",AnatomyGeometry.SHIN,RIGHT_THIGH),
    RIGHT_FOOT("right_foot",AnatomyGeometry.FOOT,RIGHT_SHIN);

    private static final List<AnatomyRegion> ALL=List.of(values());

    private final String key;
    private final AnatomyGeometry.Shape geometry;
    private final AnatomyRegion parent;

    AnatomyRegion(String key,AnatomyGeometry.Shape geometry,AnatomyRegion parent){
        this.key=key;
        this.geometry=geometry;
        this.parent=parent;
    }

    String key(){return key;}
    AnatomyGeometry.Shape geometry(){return geometry;}
    AnatomyRegion parent(){return parent;}

    boolean isDescendantOf(AnatomyRegion ancestor){
        if(ancestor==null)return false;
        AnatomyRegion current=parent;
        int remaining=ALL.size();
        while(current!=null&&remaining-->0){
            if(current==ancestor)return true;
            current=current.parent;
        }
        return false;
    }

    int depth(){
        int result=0,remaining=ALL.size();
        for(AnatomyRegion current=parent;current!=null&&remaining-->0;current=current.parent)
            result++;
        return result;
    }

    static AnatomyRegion fromKey(String key){
        if(key==null)return null;
        for(AnatomyRegion region:ALL)if(region.key.equals(key))return region;
        return null;
    }

    static List<AnatomyRegion> all(){return ALL;}
}
