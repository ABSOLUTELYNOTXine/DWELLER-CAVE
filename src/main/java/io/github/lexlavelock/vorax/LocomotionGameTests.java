package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * End-to-end server locomotion checks. These exercise the real Hunter controller,
 * root movement and support-face transitions instead of testing route geometry alone.
 */
@GameTestHolder(Vorax.ID)
public final class LocomotionGameTests {
    private static final org.slf4j.Logger LOGGER =
        org.slf4j.LoggerFactory.getLogger(LocomotionGameTests.class);

    private LocomotionGameTests(){}

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace=Vorax.ID,template="empty",
        timeoutTicks=320,batch="raymond_locomotion_wall")
    public static void hunterTraversesFloorWallCeiling(GameTestHelper helper){
        // The room uses the same supported topology as the route test, but the
        // Hunter must physically execute every edge in the route.
        for(int x=1;x<=5;x++){
            for(int z=1;z<=9;z++){
                for(int y=2;y<=5;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++){
            for(int z=1;z<=9;z++)
                helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());
        }

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,5));
        BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
        BlockPos end=helper.absolutePos(new BlockPos(3,5,5));
        boolean[] wallSeen={false};
        boolean[] ceilingSeen={false};
        boolean[] compactRootOnWall={false};
        boolean[] reachedCeiling={false};
        StringBuilder movementTrace=new StringBuilder();

        // Let the Hunter receive several server AI ticks for its one-time no-target
        // initialization before installing the deterministic route under test.
        helper.runAtTickTime(20,()->{
            Surface graph=new Surface(helper.getLevel());
            Surface.Route route=graph.find(start,end,false,512);
            require(route.reached()&&!route.steps().isEmpty(),
                "The locomotion test route must be reachable before the Hunter starts.");
            boolean floor=false,wall=false,ceiling=false;
            for(Surface.Step step:route.steps()){
                int support=graph.support(step.pos());
                require((support&(1<<step.face().ordinal()))!=0,
                    "Every movement edge must retain its support face: "+step);
                floor|=step.face()==Direction.DOWN;
                wall|=step.face()==Direction.EAST;
                ceiling|=step.face()==Direction.UP;
            }
            require(floor&&wall&&ceiling,
                "The chosen route must include floor, east wall and ceiling support.");
            hunter.approach(route);
            require(hunter.hasLocomotionGoal(end),
                "Hunter must retain the requested test route after initialization: "+hunter.locomotionDebug());
        });

        for(int tick=30;tick<=250;tick+=5){
            final int sampleTick=tick;
            helper.runAtTickTime(sampleTick,()->{
                Direction support=hunter.side();
                if(support==Direction.EAST){
                    wallSeen[0]=true;
                    if(hunter.getBbHeight()<=.9f)compactRootOnWall[0]=true;
                }
                if(support==Direction.UP){
                    ceilingSeen[0]=true;
                    if(hunter.position().distanceTo(Vec3.atBottomCenterOf(end))<1.25)
                        reachedCeiling[0]=true;
                }
                if(sampleTick%10==0)movementTrace.append(" t=").append(sampleTick)
                    .append(" pos=").append(hunter.position())
                    .append(" side=").append(support)
                    .append(" action=").append(hunter.action())
                    .append(" onGround=").append(hunter.onGround())
                    .append(" liquid=").append(helper.getLevel().containsAnyLiquid(hunter.getBoundingBox()))
                    .append(" {").append(hunter.locomotionDebug()).append("}");
            });
        }

        helper.runAtTickTime(280,()->{
            Vec3 destination=Vec3.atBottomCenterOf(end);
            double remaining=hunter.position().distanceTo(destination);
            String state=hunter.report()+" pos="+hunter.position()+
                " side="+hunter.side()+" remaining="+remaining+
                " wallSeen="+wallSeen[0]+" ceilingSeen="+ceilingSeen[0]+
                " reachedCeiling="+reachedCeiling[0]+" trace="+movementTrace;
            require(wallSeen[0],
                "The live controller must actually enter the east-wall support frame; "+state);
            require(compactRootOnWall[0],
                "The server root collider must shrink to the wall posture; "+state);
            require(ceilingSeen[0]&&reachedCeiling[0],
                "The live controller must transition onto the ceiling and reach the destination; "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTraversesFloorWallCeiling");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace=Vorax.ID,template="empty",
        timeoutTicks=300,batch="raymond_locomotion_jump")
    public static void hunterExecutesObstacleJump(GameTestHelper helper){
        // A sealed one-block barrier prevents the ordinary floor route from
        // bypassing the obstruction around either side.
        for(int x=1;x<=10;x++){
            for(int z=1;z<=11;z++){
                for(int y=2;y<=5;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++){
            for(int i=0;i<=12;i++){
                helper.setBlock(new BlockPos(0,y,i),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(11,y,i),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(i,y,0),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(i,y,12),Blocks.STONE.defaultBlockState());
            }
        }
        for(int z=1;z<=11;z++)
            helper.setBlock(new BlockPos(4,2,z),Blocks.STONE.defaultBlockState());

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,6));
        BlockPos start=helper.absolutePos(new BlockPos(2,2,6));
        BlockPos end=helper.absolutePos(new BlockPos(8,2,6));
        boolean[] sawJump={false};
        boolean[] reachedBeyondBarrier={false};
        boolean[] landedBeyondBarrier={false};
        double[] bestRemaining={Double.POSITIVE_INFINITY};
        StringBuilder movementTrace=new StringBuilder();

        // Let the Hunter receive several server AI ticks for its one-time no-target
        // initialization before installing the deterministic route under test.
        helper.runAtTickTime(20,()->{
            Surface graph=new Surface(helper.getLevel());
            Surface.Route route=graph.find(start,end,false,1024);
            require(route.reached()&&!route.steps().isEmpty(),
                "The route around the barrier must be connected before movement starts.");
            hunter.approach(route);
            require(hunter.hasLocomotionGoal(end),
                "Hunter must retain the requested jump-test route after initialization: "+hunter.locomotionDebug());
        });

        for(int tick=30;tick<=240;tick++){
            final int sampleTick=tick;
            helper.runAtTickTime(sampleTick,()->{
                if(hunter.action()==Hunter.OBSTACLE_JUMP)sawJump[0]=true;
                double distance=hunter.position().distanceTo(Vec3.atBottomCenterOf(end));
                bestRemaining[0]=Math.min(bestRemaining[0],distance);
                if(distance<1.75&&hunter.position().x>5.2)reachedBeyondBarrier[0]=true;
                if(sawJump[0]&&hunter.action()!=Hunter.OBSTACLE_JUMP&&
                    hunter.side()==Direction.DOWN&&hunter.position().x>5.2&&
                    new Surface(helper.getLevel()).floor(hunter.blockPosition()))
                    landedBeyondBarrier[0]=true;
                if(sampleTick<=80&&sampleTick%2==0||hunter.action()==Hunter.OBSTACLE_JUMP)
                    movementTrace.append(" t=").append(sampleTick)
                        .append(" pos=").append(hunter.position())
                        .append(" side=").append(hunter.side())
                        .append(" action=").append(hunter.action())
                        .append(" {").append(hunter.locomotionDebug()).append("}")
                        .append(" jump={").append(hunter.obstacleJumpDebug()).append("}");
            });
        }

        helper.runAtTickTime(260,()->{
            Vec3 destination=Vec3.atBottomCenterOf(end);
            double remaining=hunter.position().distanceTo(destination);
            String state=hunter.report()+" pos="+hunter.position()+
                " side="+hunter.side()+" remaining="+remaining+
                " sawJump="+sawJump[0]+" action="+hunter.action()+
                " bestRemaining="+bestRemaining[0]+" reachedBeyond="+reachedBeyondBarrier[0]+
                " landedBeyond="+landedBeyondBarrier[0]+" trace="+movementTrace;
            require(sawJump[0],
                "The live controller must enter its validated obstacle-jump state; "+state);
            require(hunter.action()!=Hunter.OBSTACLE_JUMP,
                "The obstacle jump must leave its airborne state and recover; "+state);
            require(landedBeyondBarrier[0],
                "The Hunter must complete the jump and land beyond the barrier on floor support; "+state);
            require(reachedBeyondBarrier[0]&&bestRemaining[0]<1.75,
                "The Hunter must reach the destination after the jump before wandering away; "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterExecutesObstacleJump");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace=Vorax.ID,template="empty",
        timeoutTicks=80,batch="raymond_head_collision")
    public static void hunterHeadCollisionUsesSolvedAnatomy(GameTestHelper helper){
        for(int x=0;x<=8;x++)for(int z=0;z<=8;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=7;y++)
                helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        helper.runAtTickTime(2,()->{
            AnatomyPose anatomy=hunter.bodyPose().anatomy();
            // Move far enough that the obstacle is beyond the entire initial
            // muzzle / bridge assembly, then sweep through it during this tick.
            Vec3 translation=anatomy.frame().forward().scale(2.0);
            Vec3 midpoint=anatomy.require(AnatomyRegion.SKULL).worldCenter()
                .add(translation.scale(.5));
            BlockPos obstacle=BlockPos.containing(midpoint);
            helper.getLevel().setBlock(obstacle,Blocks.STONE.defaultBlockState(),3);
            require(helper.getLevel().getBlockState(obstacle).is(Blocks.STONE),
                "The collision obstacle must be placed at the absolute swept-head coordinates: "+obstacle);

            AABB obstacleBounds=new AABB(obstacle);
            boolean directHeadHit=anatomy.sweptHeadIntersects(translation,obstacleBounds);
            AABB sweptBounds=anatomy.sweptHeadBounds(translation).orElseThrow();
            StringBuilder shapeTrace=new StringBuilder();
            int[] shapeCount={0},boxCount={0};
            for(var shape:helper.getLevel().getBlockCollisions(hunter,sweptBounds)){
                shapeCount[0]++;
                shape.forAllBoxes((minX,minY,minZ,maxX,maxY,maxZ)->{
                    boxCount[0]++;
                    shapeTrace.append(" [").append(minX).append(',').append(minY).append(',')
                        .append(minZ).append(" -> ").append(maxX).append(',').append(maxY).append(',')
                        .append(maxZ).append(']');
                });
            }
            boolean worldClear=AnatomyCollision.headPathClear(helper.getLevel(),hunter,anatomy,translation);
            require(!worldClear,
                "The world query must reject a block crossed by the solved head assembly; "+
                    "obstacle="+obstacle+" obstacleBounds="+obstacleBounds+
                    " skull="+anatomy.require(AnatomyRegion.SKULL).worldCenter()+
                    " skullOrientation="+anatomy.require(AnatomyRegion.SKULL).worldOrientation()+
                    " directHeadHit="+directHeadHit+" sweptBounds="+sweptBounds+
                    " shapes="+shapeCount[0]+" boxes="+boxCount[0]+" shapeTrace="+shapeTrace);
            Vec3 clipped=AnatomyCollision.clipTranslation(helper.getLevel(),hunter,anatomy,translation);
            require(clipped.lengthSqr()<translation.lengthSqr()&&clipped.dot(translation)>0,
                "the head collider must shorten a blocked translation without discarding all forward travel");
            Vec3 startPosition=hunter.position();
            Vec3 blockedMovement=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,anatomy,translation);
            require(blockedMovement.lengthSqr()<translation.lengthSqr()&&blockedMovement.dot(translation)>0,
                "the logical root must stop at the clipped head path instead of the old full-body AABB");
            require(!hunter.noPhysics,
                "the root must leave its temporary no-physics movement window immediately");
            require(Math.abs(hunter.getBoundingBox().getYsize()-hunter.getBbHeight())<1.0e-6&&
                    Math.abs(hunter.getBoundingBox().getXsize()-hunter.getBbWidth())<1.0e-6,
                "the entity's full logical dimensions must be restored after the collision-free root move");

            helper.getLevel().setBlock(obstacle,Blocks.AIR.defaultBlockState(),3);
            require(AnatomyCollision.headPathClear(helper.getLevel(),hunter,anatomy,translation),
                "The same head translation must be clear after removing the obstacle.");
            hunter.setPos(startPosition.x,startPosition.y,startPosition.z);
            AnatomyPose clearPose=hunter.bodyPose().anatomy();
            Vec3 unobstructed=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,clearPose,translation);
            require(unobstructed.distanceTo(translation)<1.0e-8,
                "an unobstructed head translation must retain its full displacement");

            AnatomyPose.PartPose torso=anatomy.require(AnatomyRegion.TORSO);
            Vec3 torsoTranslation=anatomy.frame().forward().scale(.8);
            Vec3 torsoMidpoint=torso.worldCenter().add(torsoTranslation.scale(.5));
            AABB torsoObstacle=new AABB(torsoMidpoint.x-.025,torsoMidpoint.y-.025,torsoMidpoint.z-.025,
                torsoMidpoint.x+.025,torsoMidpoint.y+.025,torsoMidpoint.z+.025);
            require(AnatomyGeometry.sweptIntersectsAabb(torso.geometry(),torso.worldCenter(),
                    torso.worldCenter().add(torsoTranslation),torso.worldOrientation(),torsoObstacle),
                "the articulated torso may geometrically cross the block");
            require(!anatomy.sweptHeadIntersects(torsoTranslation,torsoObstacle)&&
                    anatomy.headPathClear(torsoTranslation,java.util.List.of(torsoObstacle)),
                "the torso must not be included in the hard head collider");
            require(AnatomyCollision.clipTranslation(helper.getLevel(),hunter,anatomy,torsoTranslation)
                    .distanceTo(torsoTranslation)<1.0e-8,
                "torso-only geometry must not shorten root movement");
            require(AnatomyPose.worldCollisionRegions().stream().noneMatch(region->
                    region==AnatomyRegion.NECK||region==AnatomyRegion.TORSO||region==AnatomyRegion.WAIST),
                "The world query must not add neck or torso to the solid head assembly.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterHeadCollisionUsesSolvedAnatomy");
            helper.succeed();
        });
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new IllegalStateException(message);
    }
}
