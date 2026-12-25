package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Shared geometry and transforms for independently rendered facial components. */
final class AnatomyMeshCatalog {
    private static final double TEXEL=AnatomyGeometry.TEXEL;
    private static final double SOCKET_X=2*TEXEL;
    private static final double SOCKET_Y=.5*TEXEL;
    private static final double EYE_DEPTH=.3343;

    record Component(String id,String parentId,AnatomyGeometry.Shape geometry,
                     Vec3 offsetFromSkull,Quaternionf orientationFromSkull,
                     boolean cutout,boolean eye){
        Component{
            if(id==null||id.isBlank()||parentId==null||geometry==null||
                offsetFromSkull==null||orientationFromSkull==null)
                throw new IllegalArgumentException("Incomplete anatomy mesh component");
            if(!Double.isFinite(offsetFromSkull.x)||!Double.isFinite(offsetFromSkull.y)||
                !Double.isFinite(offsetFromSkull.z))
                throw new IllegalArgumentException("Non-finite anatomy mesh offset");
            orientationFromSkull=new Quaternionf(orientationFromSkull).normalize();
        }
        @Override public Quaternionf orientationFromSkull(){
            return new Quaternionf(orientationFromSkull);
        }
    }

    record AppendageComponent(String id,String parentId,int padIndex,
                              AnatomyGeometry.Shape geometry,Vec3 offsetFromPad,
                              Quaternionf orientationFromPad){
        AppendageComponent{
            if(id==null||id.isBlank()||parentId==null||padIndex<0||padIndex>3||
                geometry==null||offsetFromPad==null||orientationFromPad==null)
                throw new IllegalArgumentException("Incomplete appendage mesh component");
            orientationFromPad=new Quaternionf(orientationFromPad).normalize();
        }
        @Override public Quaternionf orientationFromPad(){
            return new Quaternionf(orientationFromPad);
        }
    }

    private static final List<AppendageComponent> APPENDAGE_NAILS=createAppendageNails();
    private static final java.util.Map<String,Boolean> FACE_LAYERS=createFaceLayers();

    private static java.util.Map<String,Boolean> createFaceLayers(){
        java.util.Map<String,Boolean> result=new java.util.LinkedHashMap<>();
        for(Component component:face(.065,.16))
            result.put(component.id(),component.cutout()||component.eye());
        return java.util.Map.copyOf(result);
    }

    private AnatomyMeshCatalog(){}

    static boolean isReserved(String id){
        if(id==null)return false;
        for(Component component:face(.065,.16))if(component.id().equals(id))return true;
        for(AppendageComponent component:appendageNails())
            if(component.id().equals(id))return true;
        return false;
    }

    static Component muzzle(){
        return new Component("muzzle","skull",AnatomyGeometry.MUZZLE,
            new Vec3(0,-2.0/12.0,7.0/12.0),new Quaternionf(),false,false);
    }

    static Component bridge(){
        Quaternionf slope=new Quaternionf().rotationX((float)Math.atan2(2.0,6.0));
        Vec3 offset=new Vec3(0,-1.0/12.0,10.0/12.0).add(
            rotate(slope,new Vec3(0,-1.0/12.0,-3.5/12.0)));
        return new Component("bridge","skull",AnatomyGeometry.BRIDGE,
            offset,slope,false,false);
    }

    static Component jaw(double gape){
        if(!Double.isFinite(gape)||gape<0||gape>1.2)
            throw new IllegalArgumentException("Invalid articulated jaw pose");
        Quaternionf fullJaw=new Quaternionf().rotationX((float)gape);
        Vec3 jawMeshOffset=new Vec3(0,-1.0/12.0,5.5/12.0);
        return new Component("jaw","skull",AnatomyGeometry.JAW,
            jawPivot().add(rotate(fullJaw,jawMeshOffset)),fullJaw,false,false);
    }

    private static Vec3 jawPivot(){
        return new Vec3(0,-3.0/12.0,-2.0/12.0);
    }

    static List<Component> face(double gape,double fringeAngle){
        if(!Double.isFinite(gape)||gape<0||gape>1.12||
            !Double.isFinite(fringeAngle)||fringeAngle<0||fringeAngle>1.55)
            throw new IllegalArgumentException("Invalid articulated face pose");
        ArrayList<Component> result=new ArrayList<>(15);
        Vec3 muzzle=muzzle().offsetFromSkull();
        double upperWidth=2.5+1.0/64.0,lowerWidth=2.5-1.0/64.0;

        add(result,"upper_front_teeth","muzzle",AnatomyGeometry.UPPER_FRONT,
            muzzle.add(0,-(TEXEL+AnatomyGeometry.UPPER_FRONT.height()*.5),3*TEXEL),
            new Quaternionf(),true,false);
        for(int sign:new int[]{-1,1})
            add(result,sign<0?"upper_left_side_teeth":"upper_right_side_teeth","muzzle",
                AnatomyGeometry.UPPER_SIDE,
                muzzle.add(sign*upperWidth*TEXEL,-(TEXEL+AnatomyGeometry.UPPER_SIDE.height()*.5),0),
                new Quaternionf().rotationY((float)(-Math.PI*.5)),true,false);

        Quaternionf halfJaw=new Quaternionf().rotationX((float)(gape*.5));
        Vec3 jawPivot=jawPivot();
        Vec3 mouthOffset=jawPivot.add(rotate(halfJaw,new Vec3(0,0,(1+.49*gape)/12.0)));
        add(result,"mouth","skull",AnatomyGeometry.MOUTH,mouthOffset,halfJaw,false,false);

        for(int edge=0;edge<4;edge++){
            Quaternionf radial=new Quaternionf().rotationZ((float)(Math.PI*.5*edge));
            Quaternionf toothJoint=new Quaternionf().rotationX((float)(Math.PI*.5));
            Vec3 toothLocal=rotate(radial,new Vec3(-.5*TEXEL,TEXEL,
                AnatomyGeometry.MOUTH.depth()*.5+TEXEL*.5));
            add(result,"throat_tooth_"+edge,"mouth",AnatomyGeometry.INNER_TOOTH,
                mouthOffset.add(rotate(halfJaw,toothLocal)),
                new Quaternionf(halfJaw).mul(radial).mul(toothJoint),true,false);
        }

        Component jaw=jaw(gape);
        Quaternionf fullJaw=jaw.orientationFromSkull();
        Vec3 jawOffset=jaw.offsetFromSkull();
        add(result,"lower_front_teeth","jaw",AnatomyGeometry.LOWER_FRONT,
            jawOffset.add(rotate(fullJaw,new Vec3(0,
                TEXEL+AnatomyGeometry.LOWER_FRONT.height()*.5,5.5*TEXEL))),
            fullJaw,true,false);
        for(int sign:new int[]{-1,1})
            add(result,sign<0?"lower_left_side_teeth":"lower_right_side_teeth","jaw",
                AnatomyGeometry.LOWER_SIDE,
                jawOffset.add(rotate(fullJaw,new Vec3(sign*lowerWidth*TEXEL,
                    TEXEL+AnatomyGeometry.LOWER_SIDE.height()*.5,0))),
                new Quaternionf(fullJaw).rotateY((float)(-Math.PI*.5)),true,false);

        Quaternionf fringeRotation=new Quaternionf().rotationX((float)fringeAngle);
        Vec3 fringeOffset=jawOffset.add(rotate(fullJaw,
            new Vec3(0,-.6/12.0,4.25/12.0).add(
                rotate(fringeRotation,new Vec3(0,-2.0/12.0,0)))));
        Quaternionf fringeOrientation=new Quaternionf(fullJaw).mul(fringeRotation).normalize();
        add(result,"fringe","jaw",AnatomyGeometry.FRINGE,
            fringeOffset,fringeOrientation,true,false);
        Vec3 tuftOffset=fringeOffset.add(rotate(fringeOrientation,new Vec3(.18/12.0,0,-.6/12.0)));
        Quaternionf tuftOrientation=new Quaternionf(fringeOrientation)
            .rotateY((float)(Math.PI*.5)).normalize();
        add(result,"tuft","fringe",AnatomyGeometry.TUFT,tuftOffset,tuftOrientation,true,false);

        add(result,"left_eye","skull",AnatomyGeometry.EYE,
            new Vec3(-SOCKET_X,SOCKET_Y,EYE_DEPTH),new Quaternionf(),false,true);
        add(result,"right_eye","skull",AnatomyGeometry.EYE,
            new Vec3(SOCKET_X,SOCKET_Y,EYE_DEPTH),new Quaternionf(),false,true);
        return List.copyOf(result);
    }

    static boolean isFaceComponent(String id){
        return id!=null&&FACE_LAYERS.containsKey(id);
    }

    static boolean isOverlay(String id){
        return id!=null&&Boolean.TRUE.equals(FACE_LAYERS.get(id));
    }

    static List<AppendageComponent> appendageNails(){
        return APPENDAGE_NAILS;
    }

    private static List<AppendageComponent> createAppendageNails(){
        ArrayList<AppendageComponent> result=new ArrayList<>(12);
        Quaternionf nailOrientation=new Quaternionf().rotationX((float)(-Math.PI*.5));
        String[] parents={"left_foot","right_foot","left_palm","right_palm"};
        for(int padIndex=0;padIndex<parents.length;padIndex++){
            boolean hand=padIndex>=2;
            double front=(hand?AnatomyGeometry.PALM.height():AnatomyGeometry.FOOT.depth())*.5;
            double top=(hand?AnatomyGeometry.PALM.depth():AnatomyGeometry.FOOT.height())*.5;
            for(int digit=-1;digit<=1;digit++){
                AnatomyGeometry.Shape geometry=digit==0
                    ?AnatomyGeometry.CLAW:AnatomyGeometry.SHORT_CLAW;
                double x=hand
                    ?digit==0?(padIndex==2?-.5:.5):1.5*digit
                    :digit;
                Vec3 offset=new Vec3(0,top,front).add(rotate(nailOrientation,
                    new Vec3(x*TEXEL,-geometry.height()*.5,0)));
                String name=digit<0?"left":digit>0?"right":"center";
                result.add(new AppendageComponent(
                    parents[padIndex]+"_claw_"+name,parents[padIndex],padIndex,
                    geometry,offset,nailOrientation));
            }
        }
        return List.copyOf(result);
    }

    private static void add(List<Component> result,String id,String parent,
                            AnatomyGeometry.Shape geometry,Vec3 offset,
                            Quaternionf orientation,boolean cutout,boolean eye){
        result.add(new Component(id,parent,geometry,offset,orientation,cutout,eye));
    }

    static Vec3 rotate(Quaternionf rotation,Vec3 value){
        org.joml.Vector3f transformed=rotation.transform(new org.joml.Vector3f(
            (float)value.x,(float)value.y,(float)value.z));
        return new Vec3(transformed.x,transformed.y,transformed.z);
    }
}
