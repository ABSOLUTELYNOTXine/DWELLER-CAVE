package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.SkinMeshes.*;

import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Builds the rigid head assembly from the face pose already solved by Skin. */
final class SkinFaceRenderer {
    private static final float BRIDGE_SLOPE=(float)Math.atan2(2,6);
    private final Skin skin;

    SkinFaceRenderer(Skin skin){
        this.skin=skin;
    }

    private void teeth(boolean upper,boolean measure){
        // The current origin is at the centre of the corresponding cuboid.
        // A 1/64 texel normal offset separates overlapping planes when the
        // bite closes. No offsets along the row or across the gum seam.
        Part front=upper?UPPER_FRONT:LOWER_FRONT;
        Part side=upper?UPPER_SIDE:LOWER_SIDE;
        double width=2.5+(upper?1:-1)/64.;
        int up=upper?-1:1;
        skin.matrix.pushPose();
        skin.matrix.translate(0,up*(TEXEL+front.h*.5),(upper?3:5.5)*TEXEL);
        skin.meshRenderer.fixed(front,measure);
        skin.matrix.popPose();
        for(int sign:Skin.SIDES){
            skin.matrix.pushPose();
            skin.matrix.translate(sign*width*TEXEL,up*(TEXEL+side.h*.5),0);
            skin.matrix.mulPose(Axis.YP.rotationDegrees(-90));
            skin.meshRenderer.fixed(side,measure);
            skin.matrix.popPose();
        }
    }

    private void throatTeeth(boolean measure){
        // One flat tooth per edge. Each starts on the dark opening and
        // projects a single pixel along local +Z. No front caps or folds.
        for(int edge=0;edge<4;edge++){
            skin.matrix.pushPose();
            skin.matrix.mulPose(Axis.ZP.rotationDegrees(90*edge));
            skin.matrix.translate(-.5*TEXEL,TEXEL,MOUTH.d/2+TEXEL/2);
            skin.matrix.mulPose(Axis.XP.rotationDegrees(90));
            skin.meshRenderer.fixed(INNER_TOOTH,measure);
            skin.matrix.popPose();
        }
    }

    void render(float gape,float fall,MultiBufferSource source,Hunter hunter,SkinMotion motion){
        boolean measure=source==null;
        skin.meshRenderer.fixed(HEAD,measure);

        skin.matrix.pushPose();
        skin.matrix.translate(0,-2/12.,7/12.);
        skin.meshRenderer.fixed(MUZZLE,measure);
        if(Rig.VERIFY&&!measure)motion.rig.snout.set(skin.matrix.last().pose());
        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        teeth(true,measure);
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        skin.matrix.popPose();

        skin.matrix.pushPose();
        skin.matrix.translate(0,-1/12.,10/12.);
        skin.matrix.mulPose(Axis.XP.rotation(BRIDGE_SLOPE));
        skin.matrix.translate(0,-1/12.,-3.5/12.);
        skin.meshRenderer.fixed(BRIDGE,measure);
        skin.matrix.popPose();

        skin.matrix.pushPose();
        skin.matrix.translate(0,-3/12.,-2/12.);
        skin.matrix.mulPose(Axis.XP.rotation(gape*.5f));
        skin.matrix.pushPose();
        skin.matrix.translate(0,0,(1+.49*gape)/12.);
        skin.meshRenderer.fixed(MOUTH,measure);
        if(Rig.VERIFY&&!measure)motion.rig.hinge.set(skin.matrix.last().pose());
        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        throatTeeth(measure);
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        skin.matrix.popPose();

        skin.matrix.mulPose(Axis.XP.rotation(gape*.5f));
        skin.matrix.translate(0,-1/12.,5.5/12.);
        skin.meshRenderer.fixed(JAW,measure);
        if(Rig.VERIFY&&!measure)motion.rig.measuredJaw(skin.matrix.last().pose());
        if(!measure)ClientEffects.lip(hunter,motion,skin.matrix.last().pose());

        // The chin cutouts share the rigid jaw / throat clearance calculation.
        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        teeth(false,measure);
        skin.matrix.translate(0,-.6/12.,4.25/12.);
        skin.matrix.mulPose(Axis.XP.rotation(fall));
        skin.matrix.translate(0,-2/12.,0);
        skin.meshRenderer.fixed(FRINGE,measure);
        skin.matrix.translate(.18/12.,0,-.6/12.);
        skin.matrix.mulPose(Axis.YP.rotationDegrees(90));
        skin.meshRenderer.fixed(TUFT,measure);
        skin.matrix.popPose();
    }
}
