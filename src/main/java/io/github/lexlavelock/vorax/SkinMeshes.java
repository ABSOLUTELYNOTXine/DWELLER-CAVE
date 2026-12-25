package io.github.lexlavelock.vorax;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/** Client mesh objects instantiated from the shared model-part catalogue. */
final class SkinMeshes {
    private SkinMeshes(){}

    static final class Part {
        final String id;
        final ModelPart.Cube mesh;
        final double w,h,d;
        final int textureU,textureV;

        Part(AnatomyModelCatalog.Definition definition){
            if(definition.renderKind()!=AnatomyModelCatalog.RenderKind.CUBOID)
                throw new IllegalArgumentException("Model part is not a cuboid mesh: "+definition.id());
            id=definition.id();
            textureU=(int)definition.textureU();
            textureV=(int)definition.textureV();
            AnatomyGeometry.Shape shape=definition.geometry();
            mesh=new ModelPart.Cube(textureU,textureV,
                (float)(-shape.widthTexels()/2),(float)(-shape.heightTexels()/2),(float)(-shape.depthTexels()/2),
                (float)shape.widthTexels(),(float)shape.heightTexels(),(float)shape.depthTexels(),
                0,0,0,false,128,64,
                shape.depthTexels()==0?EnumSet.of(Direction.SOUTH):EnumSet.allOf(Direction.class));
            w=shape.width();h=shape.height();d=shape.depth();
        }

        Part(int u,int v,AnatomyGeometry.Shape shape){
            id=null;textureU=u;textureV=v;
            mesh=new ModelPart.Cube(u,v,
                (float)(-shape.widthTexels()/2),(float)(-shape.heightTexels()/2),(float)(-shape.depthTexels()/2),
                (float)shape.widthTexels(),(float)shape.heightTexels(),(float)shape.depthTexels(),
                0,0,0,false,128,64,
                shape.depthTexels()==0?EnumSet.of(Direction.SOUTH):EnumSet.allOf(Direction.class));
            w=shape.width();h=shape.height();d=shape.depth();
        }
    }

    private static final Map<String,Part> BY_ID=createMeshes();

    private static Map<String,Part> createMeshes(){
        LinkedHashMap<String,Part> result=new LinkedHashMap<>();
        for(AnatomyModelCatalog.Definition definition:AnatomyModelCatalog.definitions()){
            if(definition.renderKind()==AnatomyModelCatalog.RenderKind.CUBOID)
                result.put(definition.id(),new Part(definition));
        }
        return Map.copyOf(result);
    }

    static Part mesh(String id){
        Part part=BY_ID.get(id);
        if(part==null)throw new IllegalArgumentException("No cuboid renderer mesh for model part: "+id);
        return part;
    }

    static Part mesh(AnatomyGeometry.Shape shape){
        return mesh(AnatomyModelCatalog.meshForGeometry(shape).id());
    }

    static final float TEXEL=AnatomyGeometry.TEXEL,PLANT=Hunter.PAD_LIFT;
    static final float EYE_RADIUS=(float)(AnatomyModelCatalog.mesh("left_eye").geometry().width()*.5);
    static final float SOCKET_X=2*TEXEL,SOCKET_Y=.5f*TEXEL;
    static final float PAN=.5f*TEXEL,TILT=.125f*TEXEL;

    static final Part HEAD=mesh("skull"),MUZZLE=mesh("muzzle"),BRIDGE=mesh("bridge"),JAW=mesh("jaw"),
        MOUTH=mesh("mouth"),FRINGE=mesh("fringe"),TUFT=mesh("tuft"),WAIST=mesh("waist"),
        BODY=mesh("torso"),NECK=mesh("neck"),THIGH=mesh("left_thigh"),SHIN=mesh("left_shin"),
        ARM=mesh("left_upper_arm"),FOREARM=mesh("left_forearm"),PALM=mesh("left_palm"),
        FOOT=mesh("left_foot"),CLAW=mesh("left_foot_claw_center"),
        SHORT_CLAW=mesh("left_foot_claw_left"),INNER_TOOTH=mesh("throat_tooth_0"),
        UPPER_FRONT=mesh("upper_front_teeth"),UPPER_SIDE=mesh("upper_left_side_teeth"),
        LOWER_FRONT=mesh("lower_front_teeth"),LOWER_SIDE=mesh("lower_left_side_teeth");
}
