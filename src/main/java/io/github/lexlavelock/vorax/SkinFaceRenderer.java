package io.github.lexlavelock.vorax;

import static io.github.lexlavelock.vorax.SkinMeshes.*;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class SkinFaceRenderer {
    private final Skin skin;

    SkinFaceRenderer(Skin skin){
        this.skin=skin;
    }

    private static AnatomyPose.PartTransform requirePart(AnatomyPose anatomy,String id){
        return anatomy.part(id).orElseThrow(
            ()->new IllegalStateException("Missing solved model part: "+id));
    }

    private static Vec3 offsetFromSkull(AnatomyPose anatomy,String id){
        AnatomyPose.PartTransform skull=requirePart(anatomy,"skull");
        AnatomyPose.PartTransform part=requirePart(anatomy,id);
        Vec3 offset=part.resolvedLocalCenter().subtract(skull.resolvedLocalCenter());
        Vector3f local=new Vector3f((float)offset.x,(float)offset.y,(float)offset.z);
        skull.localOrientation().invert().transform(local);
        return new Vec3(local.x,local.y,local.z);
    }

    private static Quaternionf orientationFromSkull(AnatomyPose anatomy,String id){
        AnatomyPose.PartTransform skull=requirePart(anatomy,"skull");
        return skull.localOrientation().invert()
            .mul(requirePart(anatomy,id).localOrientation()).normalize();
    }

    private void transformFromSkull(AnatomyPose anatomy,String id){
        Vec3 offset=offsetFromSkull(anatomy,id);
        skin.matrix.translate(offset.x,offset.y,offset.z);
        skin.matrix.mulPose(orientationFromSkull(anatomy,id));
    }

    private void renderComponent(AnatomyPose anatomy,String id,boolean measure){
        if(AnatomyModelCatalog.mesh(id).renderKind()==AnatomyModelCatalog.RenderKind.EYE_QUAD)return;
        skin.matrix.pushPose();
        transformFromSkull(anatomy,id);
        skin.meshRenderer.fixed(SkinMeshes.mesh(id),measure);
        skin.matrix.popPose();
    }

    private void renderGroup(AnatomyPose anatomy,List<AnatomyMeshCatalog.Component> parts,
                             String prefix,boolean measure){
        for(AnatomyMeshCatalog.Component part:parts)
            if(part.id().startsWith(prefix))renderComponent(anatomy,part.id(),measure);
    }

    void renderEyes(PoseStack outer,AnatomyPose anatomy,
                    List<AnatomyMeshCatalog.Component> parts){
        for(AnatomyMeshCatalog.Component part:parts){
            if(!part.eye())continue;
            Vec3 offset=offsetFromSkull(anatomy,part.id());
            Quaternionf orientation=orientationFromSkull(anatomy,part.id());
            outer.pushPose();
            outer.translate(offset.x,offset.y,offset.z);
            outer.mulPose(orientation);
            skin.meshRenderer.eyeCentered(outer.last());
            outer.popPose();
        }
    }

    void render(MultiBufferSource source,Hunter hunter,SkinMotion motion,
                AnatomyPose anatomy,List<AnatomyMeshCatalog.Component> parts){
        boolean measure=source==null;
        skin.meshRenderer.fixed(HEAD,measure);

        renderComponent(anatomy,"muzzle",measure);
        if(Rig.VERIFY&&!measure){
            skin.matrix.pushPose();
            transformFromSkull(anatomy,"muzzle");
            motion.rig.snout.set(skin.matrix.last().pose());
            skin.matrix.popPose();
        }

        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(anatomy,parts,"upper_",measure);

        renderComponent(anatomy,"bridge",measure);

        if(Rig.VERIFY&&!measure){
            skin.matrix.pushPose();
            transformFromSkull(anatomy,"mouth");
            motion.rig.hinge.set(skin.matrix.last().pose());
            skin.matrix.popPose();
        }
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        renderComponent(anatomy,"mouth",measure);
        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(anatomy,parts,"throat_tooth_",measure);

        skin.matrix.pushPose();
        transformFromSkull(anatomy,"jaw");
        if(!measure)skin.buffer=source.getBuffer(RenderType.entitySolid(Skin.HIDE));
        skin.meshRenderer.fixed(JAW,measure);
        if(Rig.VERIFY&&!measure)motion.rig.measuredJaw(skin.matrix.last().pose());
        if(!measure)ClientEffects.lip(hunter,motion,skin.matrix.last().pose());
        skin.matrix.popPose();

        if(!measure)skin.buffer=source.getBuffer(RenderType.entityCutoutNoCull(Skin.HIDE));
        renderGroup(anatomy,parts,"lower_",measure);
        renderComponent(anatomy,"fringe",measure);
        renderComponent(anatomy,"tuft",measure);
    }
}
