package io.github.lexlavelock.vorax;

import java.util.EnumSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/** UV-bearing client meshes mapped to the shared, client-independent anatomy dimensions. */
final class SkinMeshes {
    private SkinMeshes(){}

        record Part(ModelPart.Cube mesh,double w,double h,double d){
            Part(int u,int v,AnatomyGeometry.Shape shape){
                this(new ModelPart.Cube(u,v,
                    -shape.widthTexels()/2f,-shape.heightTexels()/2f,-shape.depthTexels()/2f,
                    shape.widthTexels(),shape.heightTexels(),shape.depthTexels(),0,0,0,false,128,64,
                    shape.depthTexels()==0?EnumSet.of(Direction.SOUTH):EnumSet.allOf(Direction.class)),
                    shape.width(),shape.height(),shape.depth());
            }
        }
        /** Resolve shared geometry identity to the UV-bearing client mesh. */
        static Part mesh(AnatomyGeometry.Shape shape){
            if(shape==AnatomyGeometry.HEAD)return HEAD;
            if(shape==AnatomyGeometry.MUZZLE)return MUZZLE;
            if(shape==AnatomyGeometry.BRIDGE)return BRIDGE;
            if(shape==AnatomyGeometry.JAW)return JAW;
            if(shape==AnatomyGeometry.MOUTH)return MOUTH;
            if(shape==AnatomyGeometry.FRINGE)return FRINGE;
            if(shape==AnatomyGeometry.TUFT)return TUFT;
            if(shape==AnatomyGeometry.WAIST)return WAIST;
            if(shape==AnatomyGeometry.BODY)return BODY;
            if(shape==AnatomyGeometry.NECK)return NECK;
            if(shape==AnatomyGeometry.THIGH)return THIGH;
            if(shape==AnatomyGeometry.SHIN)return SHIN;
            if(shape==AnatomyGeometry.ARM)return ARM;
            if(shape==AnatomyGeometry.FOREARM)return FOREARM;
            if(shape==AnatomyGeometry.PALM)return PALM;
            if(shape==AnatomyGeometry.FOOT)return FOOT;
            if(shape==AnatomyGeometry.CLAW)return CLAW;
            if(shape==AnatomyGeometry.SHORT_CLAW)return SHORT_CLAW;
            if(shape==AnatomyGeometry.INNER_TOOTH)return INNER_TOOTH;
            if(shape==AnatomyGeometry.UPPER_FRONT)return UPPER_FRONT;
            if(shape==AnatomyGeometry.UPPER_SIDE)return UPPER_SIDE;
            if(shape==AnatomyGeometry.LOWER_FRONT)return LOWER_FRONT;
            if(shape==AnatomyGeometry.LOWER_SIDE)return LOWER_SIDE;
            throw new IllegalArgumentException("Unknown anatomy geometry shape");
        }
        // The face has two 2x1 texel sockets centred two texels off the
        // midline. Leave 1/4 texel at the sides and 1/8 above and below
        // the gaze even at maximum deflection. The quad has no side faces.
        static final float TEXEL=AnatomyGeometry.TEXEL, PLANT=Hunter.PAD_LIFT;
        static final float EYE_RADIUS=TEXEL*.25f,SOCKET_X=2*TEXEL,SOCKET_Y=.5f*TEXEL;
        static final float PAN=.5f*TEXEL,TILT=.125f*TEXEL;
        static final Part HEAD=new Part(0,0,AnatomyGeometry.HEAD),
            MUZZLE=new Part(0,56,AnatomyGeometry.MUZZLE),
            BRIDGE=new Part(22,55,AnatomyGeometry.BRIDGE),
            JAW=new Part(0,17,AnatomyGeometry.JAW), MOUTH=new Part(22,48,AnatomyGeometry.MOUTH),
            FRINGE=new Part(44,59,AnatomyGeometry.FRINGE), TUFT=new Part(55,59,AnatomyGeometry.TUFT),
            WAIST=new Part(44,17,AnatomyGeometry.WAIST),
            BODY=new Part(64,0,AnatomyGeometry.BODY), NECK=new Part(96,0,AnatomyGeometry.NECK),
            THIGH=new Part(64,16,AnatomyGeometry.THIGH), SHIN=new Part(80,16,AnatomyGeometry.SHIN),
            ARM=new Part(92,16,AnatomyGeometry.ARM), FOREARM=new Part(108,16,AnatomyGeometry.FOREARM),
            PALM=new Part(0,48,AnatomyGeometry.PALM), FOOT=new Part(44,48,AnatomyGeometry.FOOT),
            CLAW=new Part(55,40,AnatomyGeometry.CLAW), SHORT_CLAW=new Part(56,40,AnatomyGeometry.SHORT_CLAW),
            INNER_TOOTH=new Part(97,40,AnatomyGeometry.INNER_TOOTH);
        // SOUTH alone provides a two-sided cutout. Each strip covers the
        // exact columns of its gum. The lower strips travel with the jaw hinge.
        static final Part UPPER_FRONT=new Part(59,41,AnatomyGeometry.UPPER_FRONT),
            UPPER_SIDE=new Part(64,41,AnatomyGeometry.UPPER_SIDE),
            LOWER_FRONT=new Part(72,40,AnatomyGeometry.LOWER_FRONT),
            LOWER_SIDE=new Part(72,40,AnatomyGeometry.LOWER_SIDE);
}
