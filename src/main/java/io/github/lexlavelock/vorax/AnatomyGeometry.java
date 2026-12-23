package io.github.lexlavelock.vorax;

import java.util.List;

/**
 * Client-independent dimensions for every authored anatomical mesh.
 * Sizes are stored on the same 12-pixel-per-block grid used by the skin atlas.
 * Rendering UVs stay in Skin.Part; collision and server anatomy share these
 * dimensions without loading any client renderer classes.
 */
final class AnatomyGeometry {
    static final float TEXEL=1.0f/12.0f;

    record Shape(int widthTexels,int heightTexels,int depthTexels) {
        Shape {
            if(widthTexels<=0||heightTexels<=0||depthTexels<0)
                throw new IllegalArgumentException("Invalid anatomical mesh dimensions");
        }
        double width(){return widthTexels*TEXEL;}
        double height(){return heightTexels*TEXEL;}
        double depth(){return depthTexels*TEXEL;}
    }

    static final Shape HEAD=new Shape(8,6,8);
    static final Shape MUZZLE=new Shape(5,2,6);
    static final Shape BRIDGE=new Shape(3,2,7);
    static final Shape JAW=new Shape(5,2,11);
    static final Shape MOUTH=new Shape(4,4,2);
    static final Shape FRINGE=new Shape(5,4,0);
    static final Shape TUFT=new Shape(3,4,0);
    static final Shape WAIST=new Shape(6,6,4);
    static final Shape BODY=new Shape(10,9,5);
    static final Shape NECK=new Shape(4,5,4);
    static final Shape THIGH=new Shape(4,13,4);
    static final Shape SHIN=new Shape(3,14,3);
    static final Shape ARM=new Shape(4,14,4);
    static final Shape FOREARM=new Shape(3,16,3);
    static final Shape PALM=new Shape(4,4,3);
    static final Shape FOOT=new Shape(3,3,5);
    static final Shape CLAW=new Shape(1,3,0);
    static final Shape SHORT_CLAW=new Shape(1,2,0);
    static final Shape INNER_TOOTH=new Shape(1,1,0);
    static final Shape UPPER_FRONT=new Shape(5,1,0);
    static final Shape UPPER_SIDE=new Shape(6,1,0);
    static final Shape LOWER_FRONT=new Shape(5,1,0);
    static final Shape LOWER_SIDE=new Shape(11,2,0);

    private static final List<Shape> ALL=List.of(
        HEAD,MUZZLE,BRIDGE,JAW,MOUTH,FRINGE,TUFT,WAIST,BODY,NECK,
        THIGH,SHIN,ARM,FOREARM,PALM,FOOT,CLAW,SHORT_CLAW,INNER_TOOTH,
        UPPER_FRONT,UPPER_SIDE,LOWER_FRONT,LOWER_SIDE);

    private AnatomyGeometry(){}

    static List<Shape> all(){return ALL;}
}
