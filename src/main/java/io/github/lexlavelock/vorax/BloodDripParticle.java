package io.github.lexlavelock.vorax;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

final class BloodDripParticle extends TextureSheetParticle {
    private final SpriteSet sprites;

    private BloodDripParticle(ClientLevel level,double x,double y,double z,
                              double xSpeed,double ySpeed,double zSpeed,SpriteSet sprites){
        super(level,x,y,z,xSpeed,ySpeed,zSpeed);
        this.sprites=sprites;
        this.gravity=.72f;
        this.friction=.82f;
        this.quadSize=.035f+this.random.nextFloat()*.018f;
        this.lifetime=10+this.random.nextInt(6);
        this.alpha=.94f;
        this.rCol=.58f;
        this.gCol=.018f;
        this.bCol=.032f;
        this.hasPhysics=true;
        this.setSpriteFromAge(sprites);
    }

    @Override public void tick(){
        super.tick();
        if(!this.removed)this.setSpriteFromAge(sprites);
    }

    @Override public ParticleRenderType getRenderType(){
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        Provider(SpriteSet sprites){this.sprites=sprites;}

        @Override public Particle createParticle(SimpleParticleType type,ClientLevel level,
                double x,double y,double z,double xSpeed,double ySpeed,double zSpeed){
            return new BloodDripParticle(level,x,y,z,xSpeed,ySpeed,zSpeed,sprites);
        }
    }
}
