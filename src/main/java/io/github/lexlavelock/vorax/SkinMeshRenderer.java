package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.SkinMeshes.*;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Submits solved mesh transforms and eye quads; owns no pose or clearance state. */
final class SkinMeshRenderer {
    private final Skin skin;

    SkinMeshRenderer(Skin skin){
        this.skin=skin;
    }

    void fixed(Part part,boolean measure){
        var transform=skin.matrix.last().pose();
        if(measure){
            skin.clearance.include(transform,part.w,part.h,part.d+(part==HEAD?.0021:0));
        }else{
            skin.outer.pushPose();
            skin.outer.mulPoseMatrix(transform);
            skin.outer.scale(16f/12f,16f/12f,16f/12f);
            part.mesh.compile(skin.outer.last(),skin.buffer,skin.light,skin.overlay,1f,1f,1f,1f);
            skin.outer.popPose();
        }
    }

    // One opaque quad per eye, flush to the same constrained face. A tiny
    // depth bias avoids coplanar flicker. There are no side faces or halos.
    void eye(PoseStack.Pose pose,float x,float y){
        final float radius=EYE_RADIUS;
        eyeCorner(pose,x-radius,y-radius);
        eyeCorner(pose,x+radius,y-radius);
        eyeCorner(pose,x+radius,y+radius);
        eyeCorner(pose,x-radius,y+radius);
    }

    private void eyeCorner(PoseStack.Pose pose,float x,float y){
        skin.buffer.vertex(pose.pose(),x,y,.3343f).color(255,255,255,255)
            .uv(37.5f/128f,49.5f/64f)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(LightTexture.FULL_BRIGHT)
            .normal(pose.normal(),0,1,0)
            .endVertex();
    }
}
