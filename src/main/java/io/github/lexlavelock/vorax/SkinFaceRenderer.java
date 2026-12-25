package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.SkinMeshes.*;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

/** Renders facial mesh parts from the same component transforms used by AnatomyPose. */
final class SkinFaceRenderer {
    private final Skin skin;

    SkinFaceRenderer(Skin skin){
        this.skin=skin;
    }

    private static AnatomyMeshCatalog.Component component(
            List<AnatomyMeshCatalog.Component> parts,String id){
        return parts.stream().filter(part->part.id().equals(id)).findFirst()
            .orElseThrow(()->new IllegalStateException("Missing face mesh component: "+id));
    }

    private void renderComponent(AnatomyMeshCatalog.Component component,boolean measure){
        if(component.eye())return;
        Vec3 offset=component.offsetFromSkull();
        skin.matrix.pushPose();
        skin.matrix.translate(offset.x,offset.y,offset.z);
        skin.matrix.mulPose(component.orientationFromSkull());
        skin.meshRenderer.fixed(SkinMeshes.mesh(component.geometry()),measure);
        skin.matrix.popPose();
    }

    private void renderGroup(List<AnatomyMeshCatalog.Component> parts,
                             String prefix,boolean measure){
        for(AnatomyMeshCatalog.Component part:parts)
            if(part.id().startsWith(prefix))renderComponent(part,measure);
    }

    void renderEyes(PoseStack outer,List<AnatomyMeshCatalog.Component> parts){
        for(AnatomyMeshCatalog.Component part:parts){
            if(!part.eye())continue;
            Vec3 offset=part.offsetFromSkull();
            outer.pushPose();
            outer.translate(offset.x,offset.y,offset.z);
            outer.mulPose(part.orientationFromSkull());
            skin.meshRenderer.eyeCentered(outer.last());
            outer.popPose();
        }
    }

    void render(float gape,float fringeAngle,MultiBufferSource source,Hunter hunter,
                SkinMotion motion,List<AnatomyMeshCatalog.Component> parts){
        boolean measure=source==null;
        skin.meshRenderer.fixed(HEAD,measure);

        AnatomyMeshCatalog.Component muzzle=AnatomyMeshCatalog.muzzle();
        skin.matrix.pushPose();
        skin.matrix.translate(muzzle.offsetFromSkull().x,muzzle.offsetFromSkull().y,
            muzzle.offsetFromSkull().z);
        skin.matrix.mulPose(muzzle.orientationFromSkull());
        skin.meshRenderer.fixed(SkinMeshes.mesh(muzzle.geometry()),measure);
        if(Rig.VERIFY&&!measure)motion.rig.snout.set(skin.matrix.last().pose());
        skin.matrix.popPose();

        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(parts,"upper_",measure);

        AnatomyMeshCatalog.Component bridge=AnatomyMeshCatalog.bridge();
        renderComponent(bridge,measure);

        AnatomyMeshCatalog.Component mouth=component(parts,"mouth");
        if(Rig.VERIFY&&!measure){
            Vec3 offset=mouth.offsetFromSkull();
            skin.matrix.pushPose();
            skin.matrix.translate(offset.x,offset.y,offset.z);
            skin.matrix.mulPose(mouth.orientationFromSkull());
            motion.rig.hinge.set(skin.matrix.last().pose());
            skin.matrix.popPose();
        }
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        renderComponent(mouth,measure);
        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(parts,"throat_tooth_",measure);

        AnatomyMeshCatalog.Component jaw=AnatomyMeshCatalog.jaw(gape);
        Vec3 jawOffset=jaw.offsetFromSkull();
        skin.matrix.pushPose();
        skin.matrix.translate(jawOffset.x,jawOffset.y,jawOffset.z);
        skin.matrix.mulPose(jaw.orientationFromSkull());
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        skin.meshRenderer.fixed(SkinMeshes.mesh(jaw.geometry()),measure);
        if(Rig.VERIFY&&!measure)motion.rig.measuredJaw(skin.matrix.last().pose());
        if(!measure)ClientEffects.lip(hunter,motion,skin.matrix.last().pose());
        skin.matrix.popPose();

        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(parts,"lower_",measure);
        renderComponent(component(parts,"fringe"),measure);
        renderComponent(component(parts,"tuft"),measure);
    }
}
