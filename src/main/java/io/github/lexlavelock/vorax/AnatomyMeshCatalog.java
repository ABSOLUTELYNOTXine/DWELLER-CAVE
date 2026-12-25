package io.github.lexlavelock.vorax;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Articulation transforms and render-layer metadata for built-in model parts. */
final class AnatomyMeshCatalog {
    private static final double TEXEL=AnatomyGeometry.TEXEL;
    private static final double SOCKET_X=2*TEXEL;
    private static final double SOCKET_Y=.5*TEXEL;
    private static final double EYE_DEPTH=.3343;

    record Component(String id,Vec3 offsetFromSkull,Quaternionf orientationFromSkull,
                     boolean cutout){
        Component{
            if(id==null||id.isBlank()||offsetFromSkull==null||orientationFromSkull==null)
                throw new IllegalArgumentException("Incomplete anatomy mesh component");
            AnatomyModelCatalog.mesh(id);
            if(!Double.isFinite(offsetFromSkull.x)||!Double.isFinite(offsetFromSkull.y)||
                !Double.isFinite(offsetFromSkull.z))
                throw new IllegalArgumentException("Non-finite anatomy mesh offset");
            orientationFromSkull=new Quaternionf(orientationFromSkull).normalize();
        }
        @Override public Quaternionf orientationFromSkull(){
            return new Quaternionf(orientationFromSkull);
        }
        String parentId(){return AnatomyModelCatalog.mesh(id).parentId();}
        AnatomyGeometry.Shape geometry(){return AnatomyModelCatalog.mesh(id).geometry();}
        boolean eye(){
            return AnatomyModelCatalog.mesh(id).renderKind()==AnatomyModelCatalog.RenderKind.EYE_QUAD;
        }
    }

    record AppendageComponent(String id,int padIndex,Vec3 offsetFromPad,
                              Quaternionf orientationFromPad){
        AppendageComponent{
            if(id==null||id.isBlank()||padIndex<0||padIndex>3||
                offsetFromPad==null||orientationFromPad==null)
                throw new IllegalArgumentException("Incomplete appendage mesh component");
            AnatomyModelCatalog.Definition definition=AnatomyModelCatalog.mesh(id);
            String expectedParent=switch(padIndex){
                case 0 -> "left_foot";
                case 1 -> "right_foot";
                case 2 -> "left_palm";
                case 3 -> "right_palm";
                default -> throw new IllegalArgumentException("Invalid appendage pad index: "+padIndex);
            };
            if(definition.primaryRegion()||!expectedParent.equals(definition.parentId())||
                    definition.renderKind()!=AnatomyModelCatalog.RenderKind.CUBOID)
                throw new IllegalArgumentException("Appendage mesh hierarchy disagrees with the canonical definition: "+id);
            orientationFromPad=new Quaternionf(orientationFromPad).normalize();
        }
        @Override public Quaternionf orientationFromPad(){
            return new Quaternionf(orientationFromPad);
        }
        String parentId(){return AnatomyModelCatalog.mesh(id).parentId();}
        AnatomyGeometry.Shape geometry(){return AnatomyModelCatalog.mesh(id).geometry();}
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
        return AnatomyModelCatalog.isDetail(id);
    }

    static Component muzzle(){
        return new Component("muzzle",new Vec3(0,-2.0/12.0,7.0/12.0),
            new Quaternionf(),false);
    }

    static Component bridge(){
        Quaternionf slope=new Quaternionf().rotationX((float)Math.atan2(2.0,6.0));
        Vec3 offset=new Vec3(0,-1.0/12.0,10.0/12.0).add(
            rotate(slope,new Vec3(0,-1.0/12.0,-3.5/12.0)));
        return new Component("bridge",offset,slope,false);
    }

    static Component jaw(double gape){
        if(!Double.isFinite(gape)||gape<0||gape>1.2)
            throw new IllegalArgumentException("Invalid articulated jaw pose");
        Quaternionf fullJaw=new Quaternionf().rotationX((float)gape);
        Vec3 jawMeshOffset=new Vec3(0,-1.0/12.0,5.5/12.0);
        return new Component("jaw",jawPivot().add(rotate(fullJaw,jawMeshOffset)),fullJaw,false);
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
        AnatomyGeometry.Shape upperFront=geometry("upper_front_teeth");
        AnatomyGeometry.Shape upperSide=geometry("upper_left_side_teeth");

        add(result,"upper_front_teeth",
            muzzle.add(0,-(TEXEL+upperFront.height()*.5),3*TEXEL),
            new Quaternionf(),true);
        for(int sign:new int[]{-1,1})
            add(result,sign<0?"upper_left_side_teeth":"upper_right_side_teeth",
                muzzle.add(sign*upperWidth*TEXEL,-(TEXEL+upperSide.height()*.5),0),
                new Quaternionf().rotationY((float)(-Math.PI*.5)),true);

        Quaternionf halfJaw=new Quaternionf().rotationX((float)(gape*.5));
        AnatomyGeometry.Shape mouthShape=geometry("mouth");
        Vec3 mouthOffset=jawPivot().add(rotate(halfJaw,new Vec3(0,0,(1+.49*gape)/12.0)));
        add(result,"mouth",mouthOffset,halfJaw,false);

        for(int edge=0;edge<4;edge++){
            Quaternionf radial=new Quaternionf().rotationZ((float)(Math.PI*.5*edge));
            Quaternionf toothJoint=new Quaternionf().rotationX((float)(Math.PI*.5));
            Vec3 toothLocal=rotate(radial,new Vec3(-.5*TEXEL,TEXEL,
                mouthShape.depth()*.5+TEXEL*.5));
            add(result,"throat_tooth_"+edge,mouthOffset.add(rotate(halfJaw,toothLocal)),
                new Quaternionf(halfJaw).mul(radial).mul(toothJoint),true);
        }

        Component jaw=jaw(gape);
        Quaternionf fullJaw=jaw.orientationFromSkull();
        Vec3 jawOffset=jaw.offsetFromSkull();
        AnatomyGeometry.Shape lowerFront=geometry("lower_front_teeth");
        AnatomyGeometry.Shape lowerSide=geometry("lower_left_side_teeth");
        add(result,"lower_front_teeth",
            jawOffset.add(rotate(fullJaw,new Vec3(0,TEXEL+lowerFront.height()*.5,5.5*TEXEL))),
            fullJaw,true);
        for(int sign:new int[]{-1,1})
            add(result,sign<0?"lower_left_side_teeth":"lower_right_side_teeth",
                jawOffset.add(rotate(fullJaw,new Vec3(sign*lowerWidth*TEXEL,
                    TEXEL+lowerSide.height()*.5,0))),
                new Quaternionf(fullJaw).rotateY((float)(-Math.PI*.5)),true);

        Quaternionf fringeRotation=new Quaternionf().rotationX((float)fringeAngle);
        Vec3 fringeOffset=jawOffset.add(rotate(fullJaw,
            new Vec3(0,-.6/12.0,4.25/12.0).add(
                rotate(fringeRotation,new Vec3(0,-2.0/12.0,0)))));
        Quaternionf fringeOrientation=new Quaternionf(fullJaw).mul(fringeRotation).normalize();
        add(result,"fringe",fringeOffset,fringeOrientation,true);
        Vec3 tuftOffset=fringeOffset.add(rotate(fringeOrientation,new Vec3(.18/12.0,0,-.6/12.0)));
        Quaternionf tuftOrientation=new Quaternionf(fringeOrientation)
            .rotateY((float)(Math.PI*.5)).normalize();
        add(result,"tuft",tuftOffset,tuftOrientation,true);

        add(result,"left_eye",new Vec3(-SOCKET_X,SOCKET_Y,EYE_DEPTH),new Quaternionf(),false);
        add(result,"right_eye",new Vec3(SOCKET_X,SOCKET_Y,EYE_DEPTH),new Quaternionf(),false);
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
        String[] pads={"left_foot","right_foot","left_palm","right_palm"};
        for(int padIndex=0;padIndex<pads.length;padIndex++){
            boolean hand=padIndex>=2;
            AnatomyGeometry.Shape pad=geometry(pads[padIndex]);
            double front=(hand?pad.height():pad.depth())*.5;
            double top=(hand?pad.depth():pad.height())*.5;
            for(int digit=-1;digit<=1;digit++){
                String side=digit<0?"left":digit>0?"right":"center";
                String id=pads[padIndex]+"_claw_"+side;
                AnatomyGeometry.Shape claw=geometry(id);
                double x=hand
                    ?digit==0?(padIndex==2?-.5:.5):1.5*digit
                    :digit;
                Vec3 offset=new Vec3(0,top,front).add(rotate(nailOrientation,
                    new Vec3(x*TEXEL,-claw.height()*.5,0)));
                result.add(new AppendageComponent(id,padIndex,offset,nailOrientation));
            }
        }
        return List.copyOf(result);
    }

    private static AnatomyGeometry.Shape geometry(String id){
        return AnatomyModelCatalog.mesh(id).geometry();
    }

    private static void add(List<Component> result,String id,Vec3 offset,
                            Quaternionf orientation,boolean cutout){
        result.add(new Component(id,offset,orientation,cutout));
    }

    static Vec3 rotate(Quaternionf rotation,Vec3 value){
        org.joml.Vector3f transformed=rotation.transform(new org.joml.Vector3f(
            (float)value.x,(float)value.y,(float)value.z));
        return new Vec3(transformed.x,transformed.y,transformed.z);
    }
}
