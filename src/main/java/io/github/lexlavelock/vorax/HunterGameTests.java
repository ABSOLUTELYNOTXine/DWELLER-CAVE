package io.github.lexlavelock.vorax;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side integration coverage for anatomical hit geometry, measured open-gap jumps,
 * synchronized procedural poses and ordinary creature behavior.
 */
@GameTestHolder(Vorax.ID)
public final class HunterGameTests {
    private static final org.slf4j.Logger LOGGER =
        org.slf4j.LoggerFactory.getLogger(HunterGameTests.class);

    private HunterGameTests() {}

    private record SurfaceRayResult(AnatomyPose.RayHit hit,String trace) {}

    private static Vec3 localCenter(AnatomyPose.PartTransform part){
        if(part instanceof AnatomyPose.PartPose region)return region.resolvedLocalCenter();
        if(part instanceof AnatomyPose.DynamicPartPose mesh)return mesh.resolvedLocalCenter();
        throw new IllegalArgumentException("Unsupported anatomy transform: "+part.id());
    }

    private static org.joml.Quaternionf localOrientation(AnatomyPose.PartTransform part){
        if(part instanceof AnatomyPose.PartPose region)return region.localOrientation();
        if(part instanceof AnatomyPose.DynamicPartPose mesh)return mesh.localOrientation();
        throw new IllegalArgumentException("Unsupported anatomy transform: "+part.id());
    }

    private static Vec3 parentRelativeOffset(
            AnatomyPose pose,AnatomyPose.PartTransform part){
        AnatomyPose.PartTransform parent=pose.part(part.parentId()).orElseThrow();
        Vec3 offset=localCenter(part).subtract(localCenter(parent));
        org.joml.Vector3f local=new org.joml.Vector3f(
            (float)offset.x,(float)offset.y,(float)offset.z);
        localOrientation(parent).invert().transform(local);
        return new Vec3(local.x,local.y,local.z);
    }

    private static org.joml.Quaternionf parentRelativeOrientation(
            AnatomyPose pose,AnatomyPose.PartTransform part){
        AnatomyPose.PartTransform parent=pose.part(part.parentId()).orElseThrow();
        return localOrientation(parent).invert()
            .mul(localOrientation(part)).normalize();
    }

    private static SurfaceRayResult nearestSurfaceHit(
            AnatomyPose pose,AnatomyPose.PartTransform part){
        AnatomyGeometry.Shape shape=part.geometry();
        double[] half={shape.width()*.5,shape.height()*.5,shape.depth()*.5};
        org.joml.Quaternionf orientation=part.worldOrientation();
        org.joml.Vector3f[] localAxes={
            new org.joml.Vector3f(1,0,0),
            new org.joml.Vector3f(0,1,0),
            new org.joml.Vector3f(0,0,1)
        };
        StringBuilder trace=new StringBuilder();
        for(int axisIndex=0;axisIndex<3;axisIndex++){
            org.joml.Vector3f transformed=orientation.transform(localAxes[axisIndex]);
            Vec3 axis=new Vec3(transformed.x,transformed.y,transformed.z).normalize();
            double reach=Math.max(half[axisIndex],.015)+.0125;
            for(int sign:new int[]{1,-1}){
                Vec3 start=part.worldCenter().add(axis.scale(reach*sign));
                Vec3 end=part.worldCenter().subtract(axis.scale(reach*sign));
                AnatomyPose.RayHit hit=pose.rayPick(start,end).orElse(null);
                if(trace.length()>0)trace.append(", ");
                trace.append(axisIndex).append(sign>0?"+":"-").append("=")
                    .append(hit==null?"none":hit.partId());
                if(hit!=null&&part.id().equals(hit.partId()))
                    return new SurfaceRayResult(hit,trace.toString());
            }
        }
        return new SurfaceRayResult(null,trace.toString());
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 110)
    public static void gapJumpPlannerAcceptsOnlyTwoThroughNineBlockOpenGaps(GameTestHelper helper) {
        int[] widths = {1, 2, 9, 10};
        int[] lanes = {2, 5, 8, 11};
        int floorY=140;

        // Load every chunk touched by the fixture before changing blocks.
        // GameTest templates may sit at a chunk edge; writes into an
        // unavailable neighboring chunk are not part of a valid gap fixture.
        for(int x=0;x<=18;x++)for(int z=1;z<=16;z++)
            helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(x,floorY,z)));

        for(int i=0;i<widths.length;i++){
            int width=widths[i], lane=lanes[i];
            for(int z=lane-1;z<=lane+1;z++){
                for(int x=0;x<=3;x++)
                    helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
                for(int x=4+width;x<=18;x++)
                    helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
                // The empty template does not clear natural terrain outside
                // its footprint. Remove the entire tested gap below the ledge
                // so underground stone cannot silently bridge the opening.
                for(int x=4;x<4+width;x++)
                    for(int y=floorY-7;y<=floorY;y++)
                        helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
                // The empty GameTest template retains surrounding cave
                // terrain. Clear the swept head flight corridor so this
                // boundary test measures the gap, not unrelated cave roofs.
                for(int x=0;x<=18;x++)
                    for(int y=floorY+1;y<=floorY+7;y++)
                        helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
        }

        // Complete every support placement first, then clear every gap in a
        // second pass. This makes the fixture independent of overlapping
        // transformed structure coordinates from later test lanes.
        for(int i=0;i<widths.length;i++){
            int width=widths[i],lane=lanes[i];
            for(int z=lane-1;z<=lane+1;z++)
                for(int x=4;x<4+width;x++)
                    for(int y=floorY-7;y<=floorY;y++){
                        BlockPos world=helper.absolutePos(new BlockPos(x,y,z));
                        helper.getLevel().setBlock(world,Blocks.AIR.defaultBlockState(),3);
                    }
        }

        int narrowLandingLane=14;
        for(int z=narrowLandingLane-1;z<=narrowLandingLane+1;z++){
            for(int x=0;x<=3;x++)
                helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
            for(int x=4;x<=18;x++)
                for(int y=floorY-7;y<=floorY;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            for(int x=0;x<=18;x++)
                for(int y=floorY+1;y<=floorY+7;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        helper.setBlock(new BlockPos(6,floorY,narrowLandingLane),
            Blocks.CACTUS.defaultBlockState());

        helper.runAtTickTime(1,()->{
            for(int i=0;i<widths.length;i++){
                int width=widths[i], lane=lanes[i];
                Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,floorY+1,lane));
                hunter.setNoAi(true);
                hunter.setNoGravity(true);
                hunter.setYRot(-90.0F);
                hunter.setYHeadRot(-90.0F);
                hunter.setOnGround(true);

                require(Math.abs(ObstacleJump.landingFootprintRadius(hunter)-
                        hunter.getBbWidth()*.5)<1.0e-9,
                    "Gap landing must use the full current entity width, not a reduced visual sample radius.");

                for(int x=4;x<4+width;x++){
                    BlockPos column=helper.absolutePos(new BlockPos(x,floorY+1,lane));
                    double residualSupport=hunter.supportingSurfaceY(
                        column.getX()+.5,column.getZ()+.5,hunter.getY());
                    require(helper.getLevel().getBlockState(column.below()).isAir(),
                        "Gap support cell was not actually cleared: width="+width+
                            ", lane="+lane+", localX="+x+", world="+column.below()+
                            ", state="+helper.getLevel().getBlockState(column.below()));
                    require(!Double.isFinite(residualSupport),
                        "The "+width+"-block fixture contains unintended support at local x="+x+
                        ", lane="+lane+", worldColumn="+column+
                        ", supportY="+residualSupport+
                        ", block="+helper.getLevel().getBlockState(column.below()));
                }

                BlockPos destination=helper.absolutePos(new BlockPos(17,floorY+1,lane));
                ObstacleJump.Result attempt=ObstacleJump.findDetailed(hunter,destination);
                boolean inRange=width>=2&&width<=9;
                if(inRange){
                    require(attempt.plan()!=null,
                        width+"-block gap must be jumpable: "+attempt.rejection());
                    require(attempt.plan().gapWidth()>=2.0&&attempt.plan().gapWidth()<=9.0,
                        "Accepted gap width must stay strictly inside the inclusive 2–9 block range: "+
                            attempt.plan().gapWidth());
                    require(Math.abs(attempt.plan().gapWidth()-width)<1.0e-5,
                        "Measured unsupported distance must equal the actual "+width+
                            "-block gap: "+attempt.plan().gapWidth()+
                            ", takeoff="+attempt.plan().takeoffEdge()+
                            ", landing="+attempt.plan().landingCell()+
                            ", planner="+attempt.rejection());
                    require(attempt.plan().flightTime()>=3&&attempt.plan().flightTime()<=24,
                        "The accepted gap needs a finite bounded ballistic flight.");
                    require(attempt.plan().apex()<=1.60&&attempt.plan().apex()>0,
                        "The gap arc must stay inside the bounded apex.");
                }else{
                    require(attempt.plan()==null,
                        width+"-block gap must not trigger a jump: "+attempt.plan());
                }
            }
            Hunter narrowLanding=helper.spawn(Vorax.TYPE.get(),
                new BlockPos(3,floorY+1,narrowLandingLane));
            narrowLanding.setNoAi(true);
            narrowLanding.setNoGravity(true);
            narrowLanding.setYRot(-90.0F);
            narrowLanding.setYHeadRot(-90.0F);
            narrowLanding.setOnGround(true);
            BlockPos narrowCenter=helper.absolutePos(
                new BlockPos(6,floorY+1,narrowLandingLane));
            double centerSupport=narrowLanding.supportingSurfaceY(
                narrowCenter.getX()+.55,narrowCenter.getZ()+.5,narrowLanding.getY());
            BlockPos narrowSupportCell=BlockPos.containing(
                narrowCenter.getX()+.55,narrowLanding.getY(),narrowCenter.getZ()+.5);
            require(Double.isFinite(centerSupport)&&
                    Math.abs(centerSupport-narrowLanding.getY())<=.45,
                "The narrow landing fixture must support the landing center before testing its footprint: "+
                    "supportY="+centerSupport+" feetY="+narrowLanding.getY()+
                    " block="+helper.getLevel().getBlockState(narrowSupportCell)+
                    " collision="+helper.getLevel().getBlockState(narrowSupportCell)
                        .getCollisionShape(helper.getLevel(),narrowSupportCell));
            ObstacleJump.Result narrowAttempt=ObstacleJump.findDetailed(narrowLanding,
                helper.absolutePos(new BlockPos(17,floorY+1,narrowLandingLane)));
            require(narrowAttempt.plan()==null&&
                    "landing-platform-does-not-support-the-full-footprint".equals(narrowAttempt.rejection()),
                "A 2-block gap with only a narrow central chain must be rejected by the full-width landing test: "+
                    narrowAttempt.rejection());

            LOGGER.info("VORAX_GAMETEST_PASS: gapJumpPlannerAcceptsOnlyTwoThroughNineBlockOpenGaps");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 60)
    public static void gapJumpRejectsGapWithHeadObstruction(GameTestHelper helper) {
        for(int x=0;x<=14;x++)for(int z=2;z<=10;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        for(int x=4;x<=6;x++){
            for(int y=-3;y<=1;y++)for(int z=2;z<=10;z++)
                helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            // This overhang intersects the actual head trajectory, not
            // merely the soft torso volume below the head.
            for(int y=4;y<=5;y++)for(int z=2;z<=10;z++)
                helper.setBlock(new BlockPos(x,y,z),Blocks.STONE.defaultBlockState());
        }

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,2,6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        hunter.setYRot(-90.0F);
        hunter.setYHeadRot(-90.0F);
        hunter.setOnGround(true);
        BlockPos destination=helper.absolutePos(new BlockPos(13,2,6));

        helper.runAtTickTime(1,()->{
            ObstacleJump.Result solidAttempt=ObstacleJump.findDetailed(hunter,destination);
            require(solidAttempt.plan()==null,
                "A gap whose head trajectory is physically blocked must not be jumpable: "+
                    solidAttempt.plan());

            for(int x=4;x<=6;x++)
                for(int y=4;y<=5;y++)
                    for(int z=2;z<=10;z++)
                        helper.setBlock(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());
            ObstacleJump.Result fluidAttempt=ObstacleJump.findDetailed(hunter,destination);
            require(fluidAttempt.plan()==null&&
                    fluidAttempt.rejection().contains("condition=fluid-border-or-unloaded"),
                "A gap whose swept head geometry crosses water must reject every ballistic arc: "+
                    fluidAttempt.rejection());

            LOGGER.info("VORAX_GAMETEST_PASS: gapJumpRejectsFluidFilledHeadTrajectory");
            LOGGER.info("VORAX_GAMETEST_PASS: gapJumpRejectsSolidObstaclesInsteadOfTreatingThemAsPits");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.gapflight.two", timeoutTicks = 110)
    public static void hunterExecutesGapJumpAcrossTwoBlockGap(GameTestHelper helper) {
        executeGapJumpFlight(helper,2);
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.gapflight.nine", timeoutTicks = 110)
    public static void hunterExecutesGapJumpAcrossNineBlockGap(GameTestHelper helper) {
        executeGapJumpFlight(helper,9);
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.gapjump.automatic", timeoutTicks = 240)
    public static void hunterAutomaticallyStartsGapJumpDuringHunt(GameTestHelper helper) {
        int floorY=40;
        for(int x=0;x<=14;x++){
            for(int z=2;z<=10;z++){
                if(x<=3||x>=6)
                    helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
                else
                    for(int y=floorY-8;y<=floorY;y++)
                        helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
                for(int y=floorY+1;y<=floorY+8;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
        }
        sealHuntTestCorridor(helper);
        BlockPos corridorProbe=helper.absolutePos(new BlockPos(3,floorY+3,7));
        require(helper.getLevel().getFluidState(corridorProbe).isEmpty(),
            "The sealed HUNT corridor must not allow boundary fluid to flow into the open chase lane.");
        Surface sealedSurface=new Surface(helper.getLevel());
        BlockPos northEdge=helper.absolutePos(new BlockPos(3,floorY+1,2));
        require((sealedSurface.support(northEdge)&(1<<net.minecraft.core.Direction.NORTH.ordinal()))==0,
            "The corridor boundary must block passage without becoming a wall-walking support route.");

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,floorY+1,6));
        BlockPos preyPosition=helper.absolutePos(new BlockPos(10,floorY+1,6));
        ServerPlayer prey=createHuntTestPlayer(helper,preyPosition);
        hunter.setYRot(-90.0F);
        hunter.setYHeadRot(-90.0F);
        hunter.prepare(prey);
        hunter.setTemperament(BehaviorProfile.ORDINARY);
        hunter.stage(Hunter.Phase.HUNT);

        Surface.Route ordinaryRoute=new Surface(helper.getLevel()).find(
            hunter.blockPosition(),prey.blockPosition(),false,Vorax.BUDGET.get());
        require(!ordinaryRoute.reached(),
            "The hunt fixture must have no ordinary Surface route across the two-block gap: "+
                ordinaryRoute.steps());

        boolean[] startedByAi={false};
        helper.onEachTick(()->{
            if(hunter.action()==Hunter.OBSTACLE_JUMP)startedByAi[0]=true;
        });
        helper.runAtTickTime(220,()->{
            String diagnostics="An ordinary HUNT chase must start the ballistic gap action after repeated Surface failures and head-clearance recovery; "+
                "phase="+hunter.report()+", target="+hunter.getTarget()+
                ", position="+hunter.position()+", player="+prey.position()+
                ", locomotion="+hunter.locomotionDebug();
            helper.getLevel().removePlayerImmediately(
                prey,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            require(startedByAi[0],diagnostics);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterAutomaticallyStartsGapJumpDuringHunt");
            helper.succeed();
        });
    }

    private static void sealHuntTestCorridor(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        int minY=level.getMinBuildHeight(),maxY=level.getMaxBuildHeight();
        for(int x=-1;x<=15;x++){
            BlockPos north=helper.absolutePos(new BlockPos(x,0,1));
            BlockPos south=helper.absolutePos(new BlockPos(x,0,10));
            level.getChunkAt(north);
            level.getChunkAt(south);
            for(int y=minY;y<maxY;y++){
                level.setBlock(new BlockPos(north.getX(),y,north.getZ()),
                    Blocks.GLASS_PANE.defaultBlockState(),2);
                level.setBlock(new BlockPos(south.getX(),y,south.getZ()),
                    Blocks.GLASS_PANE.defaultBlockState(),2);
            }
        }
        for(int z=2;z<=9;z++){
            BlockPos west=helper.absolutePos(new BlockPos(-1,0,z));
            BlockPos east=helper.absolutePos(new BlockPos(15,0,z));
            level.getChunkAt(west);
            level.getChunkAt(east);
            for(int y=minY;y<maxY;y++){
                level.setBlock(new BlockPos(west.getX(),y,west.getZ()),
                    Blocks.GLASS_PANE.defaultBlockState(),2);
                level.setBlock(new BlockPos(east.getX(),y,east.getZ()),
                    Blocks.GLASS_PANE.defaultBlockState(),2);
            }
        }
    }

    private static ServerPlayer createHuntTestPlayer(GameTestHelper helper,BlockPos position) {
        ServerLevel level=helper.getLevel();
        ServerPlayer player=new ServerPlayer(level.getServer(),level,
            new GameProfile(UUID.randomUUID(),"hunter-gap-test-player"));
        Connection connection=new Connection(PacketFlow.SERVERBOUND);
        @SuppressWarnings("unused")
        EmbeddedChannel channel=new EmbeddedChannel(connection);
        ServerGamePacketListenerImpl listener=new ServerGamePacketListenerImpl(
            level.getServer(),connection,player);
        player.connection=listener;
        connection.setListener(listener);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(position.getX()+.5,position.getY(),position.getZ()+.5);
        player.setYRot(-90.0F);
        level.addNewPlayer(player);
        return player;
    }

    private static void executeGapJumpFlight(GameTestHelper helper,int gapWidth) {
        int farStart=4+gapWidth;
        int destinationX=farStart+4;
        for(int x=0;x<=3;x++)for(int z=2;z<=10;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        for(int x=farStart;x<=destinationX+2;x++)
            for(int z=2;z<=10;z++)
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        for(int x=4;x<=destinationX+2;x++)
            for(int y=2;y<=8;y++)
                for(int z=2;z<=10;z++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=4;x<farStart;x++)
            for(int y=-3;y<=1;y++)
                for(int z=2;z<=10;z++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,2,6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        BlockPos destination=helper.absolutePos(new BlockPos(destinationX,2,6));
        boolean[] started={false},sawJump={false},sawLanding={false};
        boolean[] throwWhileAirborne={false},prematureExit={false},landedOnBlock={false};
        StringBuilder startDiagnostics=new StringBuilder();
        double[] startY={Double.NaN};
        BlockPos farPlatformCell=helper.absolutePos(new BlockPos(farStart,2,6));
        double farPlatformX=farPlatformCell.getX();
        double[] highestY={Double.NEGATIVE_INFINITY},furthestX={hunter.getX()};
        StringBuilder trace=new StringBuilder();

        helper.onEachTick(()->{
            if(!started[0]){
                if(hunter.tickCount>=2){
                    hunter.setNoAi(false);
                    hunter.setYRot(-90);
                    hunter.setYHeadRot(-90);
                    hunter.setOnGround(true);
                    if(!hunter.hasSupportAtAnchor()||!hunter.onGround())return;
                    startY[0]=hunter.getY();
                    highestY[0]=startY[0];
                    if(startDiagnostics.length()==0){
                        boolean supported=hunter.hasSupportAtAnchor();
                        boolean aligned=hunter.headAlignedForJump(Vec3.atCenterOf(destination));
                        ObstacleJump.Result candidate=ObstacleJump.findDetailed(hunter,destination);
                        startDiagnostics.append("position=").append(hunter.position())
                            .append(" yaw=").append(hunter.getYRot())
                            .append(" headYaw=").append(hunter.getYHeadRot())
                            .append(" support=").append(supported)
                            .append(" onGround=").append(hunter.onGround())
                            .append(" aligned=").append(aligned)
                            .append(" planner=").append(candidate.rejection())
                            .append(" farPlatform=").append(farPlatformCell)
                            .append(" farPlatformX=").append(farPlatformX);
                        if(candidate.plan()!=null)
                            startDiagnostics.append(" planStart=").append(candidate.plan().start())
                                .append(" planEnd=").append(candidate.plan().end())
                                .append(" measuredGap=").append(candidate.plan().gapWidth())
                                .append(" flightTicks=").append(candidate.plan().flightTime())
                                .append(" launchVelocity=").append(candidate.plan().launchVelocity());
                    }
                    started[0]=hunter.startObstacleJump(destination);
                }
                return;
            }
            highestY[0]=Math.max(highestY[0],hunter.getY());
            furthestX[0]=Math.max(furthestX[0],hunter.getX());
            if(hunter.action()==Hunter.OBSTACLE_JUMP){
                sawJump[0]=true;
                if(!hunter.hasSupportAtAnchor())throwWhileAirborne[0]=true;
            }else if(throwWhileAirborne[0]&&!landedOnBlock[0]&&
                    !hunter.hasSupportAtAnchor()){
                prematureExit[0]=true;
            }
            if(hunter.action()==Hunter.LAND){
                sawLanding[0]=true;
                if(hunter.hasSupportAtAnchor())landedOnBlock[0]=true;
            }
            if(trace.length()<6000&&hunter.tickCount%4==0)
                trace.append(" t=").append(hunter.tickCount)
                    .append(" pos=").append(hunter.position())
                    .append(" action=").append(hunter.action())
                    .append(" state=").append(hunter.locomotionDebug());
        });

        helper.runAtTickTime(2,()->{
            hunter.stage(Hunter.Phase.HUNT);
            hunter.setYRot(-90);
            hunter.setYHeadRot(-90);
            hunter.setOnGround(true);
        });

        helper.runAtTickTime(48,()->{
            String state="gapWidth="+gapWidth+" startY="+startY[0]+" position="+hunter.position()+" highestY="+highestY[0]+
                " farPlatform="+farPlatformCell+" farPlatformX="+farPlatformX+
                " clearancePastPlatform="+(furthestX[0]-farPlatformX)+
                " furthestX="+furthestX[0]+" sawJump="+sawJump[0]+
                " throwWhileAirborne="+throwWhileAirborne[0]+" prematureExit="+prematureExit[0]+
                " sawLanding="+sawLanding[0]+" landedOnBlock="+landedOnBlock[0]+
                " action="+hunter.action()+" trace="+trace;
            require(started[0]&&sawJump[0],"The controller never entered OBSTACLE_JUMP over the "+gapWidth+"-block gap: "+state+
                " startDiagnostics="+startDiagnostics);
            require(highestY[0]>startY[0]+.40,
                "The Hunter did not gain height over the unsupported "+gapWidth+"-block gap: "+state);
            require(furthestX[0]>farPlatformX+.45,
                "The head collider did not clear the far platform edge: "+state);
            require(throwWhileAirborne[0]&&!prematureExit[0],
                "The procedural throw pose must remain active throughout unsupported flight: "+state);
            require(sawLanding[0]&&landedOnBlock[0],
                "The throw state may end only after actual landing support: "+state);
            require(hunter.getX()>farPlatformX+.45,
                "The Hunter must finish on the far platform: "+state);
            require(Math.abs(hunter.getY()-startY[0])<.22,
                "The Hunter did not settle at the landing surface height: "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterExecutesGapJumpAcross"+gapWidth+"BlockGap");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 50)
    public static void glassBreachingRemovesOneBlockPerImpact(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)
            .set(true,level.getServer());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(1,2,1));
        BlockPos first=helper.absolutePos(new BlockPos(4,2,2));
        BlockPos second=helper.absolutePos(new BlockPos(4,2,3));
        helper.setBlock(new BlockPos(4,2,2),Blocks.GLASS.defaultBlockState());
        helper.setBlock(new BlockPos(4,2,3),Blocks.GLASS.defaultBlockState());
        hunter.setNoGravity(true);
        helper.runAtTickTime(1,()->{
            var state=level.getBlockState(first);
            require(state.is(GlassBreaching.BREACHABLE_GLASS),
                "Placed glass must be tagged as breachable: " + state);
            require(!state.hasBlockEntity()&&state.getFluidState().isEmpty()&&
                    state.getDestroySpeed(level,first)>=0,
                "Placed glass must have a valid non-special collision state.");
            require(state.canEntityDestroy(level,first,hunter),
                "Forge block state must permit this Hunter to break the glass.");
            require(net.minecraftforge.event.ForgeEventFactory.onEntityDestroyBlock(hunter,first,state),
                "Forge entity-destroy event must permit the test impact.");
            require(GlassBreaching.destroyOne(hunter,level,first),
                "The first valid glass impact must destroy its target block.");
            require(level.getBlockState(first).isAir(),
                "The struck glass block must be removed.");
            require(level.getBlockState(second).is(Blocks.GLASS),
                "A single impact must not remove the next block in the opening.");
            require(GlassBreaching.destroyOne(hunter,level,second),
                "The next impact must be able to destroy the next validated block.");
            require(level.getBlockState(second).isAir(),
                "The second glass block must only disappear on its own impact.");
            LOGGER.info("VORAX_GAMETEST_PASS: glassBreachingRemovesOneBlockPerImpact");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void surfaceFlankRouteUsesOnlyCaveOpening(GameTestHelper helper) {
        for(int x=1;x<=5;x++)for(int z=1;z<=9;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=5;y++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(1,y,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(3,y,z),Blocks.STONE.defaultBlockState());
            }
            for(int x=2;x<=4;x++){
                helper.setBlock(new BlockPos(x,y,1),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,y,9),Blocks.STONE.defaultBlockState());
            }
        }
        // One deliberate side opening is the only connection between rooms.
        for(int y=2;y<=6;y++)
            helper.setBlock(new BlockPos(3,y,5),Blocks.AIR.defaultBlockState());

        helper.runAtTickTime(1,()->{
            BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
            BlockPos target=helper.absolutePos(new BlockPos(4,2,5));
            Surface openCave=new Surface(helper.getLevel());
            Surface.Route openRoute=openCave.find(start,target,false,512);
            require(openRoute.reached(),
                "a rear flank waypoint behind a cave divider must be reachable through its only opening");
            boolean usedOpening=false;
            for(Surface.Step step:openRoute.steps()){
                require(openCave.open(step.pos()),
                    "a flank route may not enter a solid divider cell");
                usedOpening|=step.pos().getX()==helper.absolutePos(new BlockPos(3,2,5)).getX()&&
                    step.pos().getZ()==helper.absolutePos(new BlockPos(3,2,5)).getZ();
            }
            require(usedOpening,
                "the connected flank route must cross the deliberate cave opening rather than cut through the divider");

            for(int y=2;y<=6;y++)
                helper.setBlock(new BlockPos(3,y,5),Blocks.STONE.defaultBlockState());
            Surface sealedCave=new Surface(helper.getLevel());
            Surface.Route sealedRoute=sealedCave.find(start,target,false,512);
            require(!sealedRoute.reached(),
                "a fully sealed cave divider must reject the flank route instead of routing through solid blocks");
            LOGGER.info("VORAX_GAMETEST_PASS: surfaceFlankRouteUsesOnlyCaveOpening");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void cornerPeekRejectsBrokenOcclusionAndBlockedEyeGap(GameTestHelper helper) {
        helper.runAtTickTime(1,()->{
            BlockPos localFeet=new BlockPos(2,2,2);
            BlockPos feet=helper.absolutePos(localFeet);
            net.minecraft.core.Direction front=net.minecraft.core.Direction.SOUTH;
            Corner corner=new Corner(feet,front,1);
            BlockPos localWall=localFeet.relative(front,2);

            helper.setBlock(localFeet.below(),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.above(),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.above(2),Blocks.STONE.defaultBlockState());

            Surface intactSurface=new Surface(helper.getLevel());
            require(corner.intact(intactSurface),
                "a continuous two-block return wall with an open eye pocket must qualify as a hidden corner");

            helper.setBlock(localWall.above(2),Blocks.AIR.defaultBlockState());
            Surface brokenWall=new Surface(helper.getLevel());
            require(!corner.intact(brokenWall),
                "a missing upper return-wall block must invalidate the hiding corner");

            helper.setBlock(localWall.above(2),Blocks.STONE.defaultBlockState());
            helper.setBlock(localWall.relative(corner.openSide()).above(),Blocks.STONE.defaultBlockState());
            Surface blockedEyes=new Surface(helper.getLevel());
            require(!corner.intact(blockedEyes),
                "a blocked eye pocket must invalidate the hiding corner even when the torso wall remains intact");

            LOGGER.info("VORAX_GAMETEST_PASS: cornerPeekRejectsBrokenOcclusionAndBlockedEyeGap");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void surfaceRouteTransitionsFloorWallCeiling(GameTestHelper helper) {
        for(int x=1;x<=5;x++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());
            }
        }

        helper.runAtTickTime(1,()->{
            Surface surface=new Surface(helper.getLevel());
            BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
            BlockPos end=helper.absolutePos(new BlockPos(3,5,5));
            Surface.Route route=surface.find(start,end,false,512);
            require(route.reached(),
                "A supported floor-to-wall-to-ceiling route must reach its target.");
            boolean floor=false,wall=false,ceiling=false;
            for(Surface.Step step:route.steps()){
                int support=surface.support(step.pos());
                require((support&(1<<step.face().ordinal()))!=0,
                    "Every route node must retain its declared support face: "+step);
                floor|=step.face()==net.minecraft.core.Direction.DOWN;
                wall|=step.face()==net.minecraft.core.Direction.EAST;
                ceiling|=step.face()==net.minecraft.core.Direction.UP;
            }
            require(floor&&wall&&ceiling,
                "The route must contain floor, east-wall and ceiling contacts.");
            LOGGER.info("VORAX_GAMETEST_PASS: surfaceRouteTransitionsFloorWallCeiling");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 90)
    public static void caveEchoTravelsAroundCornerButNotThroughWall(GameTestHelper helper) {
        ServerLevel testLevel=helper.getLevel();
        BlockPos chamberOffset=new BlockPos(64,0,64);
        // GameTest structures may begin near a chunk edge. Explicitly load the
        // entire artificial cave before testing a sound path that must not
        // force-load chunks in normal gameplay.
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++)
            testLevel.getChunkAt(helper.absolutePos(chamberOffset.offset(x,3,z)));
        // The GameTest template is placed in natural terrain. Carve the
        // interior first so the only acoustic route is the deliberate gap.
        for(int x=1;x<12;x++)for(int y=2;y<=5;y++)for(int z=1;z<12;z++)
            helper.setBlock(chamberOffset.offset(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(chamberOffset.offset(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(x,6,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=5;y++)for(int i=0;i<=12;i++){
            helper.setBlock(chamberOffset.offset(0,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(12,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(i,y,0),Blocks.STONE.defaultBlockState());
            helper.setBlock(chamberOffset.offset(i,y,12),Blocks.STONE.defaultBlockState());
        }
        // The divider blocks direct travel but has one opening around the corner.
        for(int y=2;y<=5;y++)for(int z=1;z<=11;z++)if(z!=10)
            helper.setBlock(chamberOffset.offset(6,y,z),Blocks.STONE.defaultBlockState());

        helper.runAtTickTime(1,()->{
            ServerLevel level=helper.getLevel();
            Vec3 source=helper.absolutePos(chamberOffset.offset(2,3,5)).getCenter();
            BlockPos listener=helper.absolutePos(chamberOffset.offset(10,3,5));
            var openField=CaveAcoustics.flood(level,source,24,8192);
            BlockPos opening=helper.absolutePos(chamberOffset.offset(6,3,10));
            BlockPos direct=helper.absolutePos(chamberOffset.offset(6,3,5));
            BlockPos sourceBlock=BlockPos.containing(source);
            require(level.getBlockState(sourceBlock).isAir()&&level.getBlockState(listener).isAir(),
                "The source and listener cells must be carved out as air.");
            require(level.getBlockState(opening).isAir(),
                "The only opening through the divider must be air.");
            require(!level.getBlockState(direct).getCollisionShape(level,direct).isEmpty(),
                "The direct source-to-listener divider cell must remain solid.");
            require(openField.contains(opening)&&openField.contains(listener),
                "A loud cave echo must route through the deliberate connected-corner opening within its range.");
            require(!openField.contains(direct),
                "The direct blocked divider cell must not become acoustically passable.");

            for(int y=2;y<=5;y++){
                BlockPos seal=chamberOffset.offset(6,y,10);
                helper.setBlock(seal,Blocks.STONE.defaultBlockState());
                BlockPos absoluteSeal=helper.absolutePos(seal);
                require(!level.getBlockState(absoluteSeal)
                        .getCollisionShape(level,absoluteSeal).isEmpty(),
                    "Every cell in the acoustic divider must be solid after sealing: "+absoluteSeal);
            }
            var sealedField=CaveAcoustics.flood(level,source,80,8192);
            require(!sealedField.contains(listener),
                "A sealed divider must stop the acoustic path instead of transmitting through solid blocks.");

            LOGGER.info("VORAX_GAMETEST_PASS: caveEchoTravelsAroundCornerButNotThroughWall");
            helper.succeed();
        });
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static String wildlifeCandidateDiagnostics(GameTestHelper helper,Hunter hunter){
        StringBuilder trace=new StringBuilder();
        var level=helper.getLevel();
        for(net.minecraft.world.entity.LivingEntity candidate:
                level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    hunter.getBoundingBox().inflate(32,12,32),entity->true)){
            BodyFrame frame=BodyFrame.of(hunter.position(),hunter.side(),hunter.getYRot(),hunter.aim());
            float relativeHeadYaw=net.minecraft.util.Mth.wrapDegrees(
                hunter.getYHeadRot()-hunter.getYRot());
            VisionModel.Zone zone=VisionModel.zone(
                hunter.getEyePosition(),frame,relativeHeadYaw,candidate.position());
            boolean eyeClear=Encounter.clear(level,hunter.getEyePosition(),
                candidate.getEyePosition(),hunter);
            boolean bodyClear=Encounter.clear(level,hunter.getEyePosition(),
                candidate.position().add(0,.28,0),hunter);
            BlockPos floor=new Surface(level).nearFloor(BlockPos.containing(candidate.position()),2);
            Surface.Route route=floor==null?null:
                new Surface(level).find(hunter.blockPosition(),floor,false,Math.min(96,Vorax.BUDGET.get()));
            if(trace.length()>0)trace.append("; ");
            trace.append(candidate.getId()).append(':').append(candidate.getType())
                .append('@').append(candidate.position())
                .append(" eligible=").append(WildlifePrey.eligible(hunter,candidate))
                .append(" zone=").append(zone)
                .append(" clear=").append(eyeClear||bodyClear)
                .append(" floor=").append(floor)
                .append(" route=").append(route==null?"none":route.reached()+"/"+route.steps().size());
        }
        return trace.toString();
    }

    private static <T extends Mob> void verifyWildlifeHunt(GameTestHelper helper,
                                                               EntityType<T> preyType,
                                                               String species){
        // The empty GameTest template only clears its own footprint. This room
        // is larger than that template and may overlap natural underground stone.
        // Carve the whole interior so the LOS assertions exercise the cave,
        // not terrain left behind outside the template bounds.
        for(int x=1;x<12;x++)for(int y=2;y<=6;y++)for(int z=1;z<12;z++)
            helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());

        for(int x=0;x<=12;x++)for(int z=0;z<=12;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,7,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=6;y++){
            for(int p=0;p<=12;p++){
                helper.setBlock(new BlockPos(0,y,p),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(12,y,p),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(p,y,0),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(p,y,12),Blocks.STONE.defaultBlockState());
            }
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(6,2,3));
        hunter.setYRot(0);
        hunter.setYHeadRot(0);
        T target=helper.spawn(preyType,new BlockPos(6,2,8));
        target.setNoAi(true);
        target.setPersistenceRequired();
        float initialHealth=target.getHealth();

        helper.runAtTickTime(1,()->{
            require(WildlifePrey.eligible(hunter,target),
                "The cave "+species+" must spawn alive and eligible: alive="+target.isAlive()+
                ", removed="+target.isRemoved()+", baby="+(target instanceof net.minecraft.world.entity.AgeableMob ageable&&ageable.isBaby())+
                ", blockLight="+helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.BLOCK,target.blockPosition())+
                ", skyLight="+helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.SKY,target.blockPosition())+
                ", canSeeSky="+helper.getLevel().canSeeSky(target.blockPosition())+
                ", position="+target.position()+", box="+target.getBoundingBox());
            BodyFrame frame=BodyFrame.of(hunter.position(),hunter.side(),hunter.getYRot(),hunter.aim());
            float relativeHeadYaw=net.minecraft.util.Mth.wrapDegrees(hunter.getYHeadRot()-hunter.getYRot());
            require(VisionModel.zone(hunter.getEyePosition(),frame,relativeHeadYaw,target.position())!=VisionModel.Zone.OUTSIDE,
                "The spawned "+species+" must be inside the support-frame vision cone.");
            var eyeRay=helper.getLevel().clip(new net.minecraft.world.level.ClipContext(
                hunter.getEyePosition(),target.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            var bodyRay=helper.getLevel().clip(new net.minecraft.world.level.ClipContext(
                hunter.getEyePosition(),target.position().add(0,.28,0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            require(eyeRay.getType()==net.minecraft.world.phys.HitResult.Type.MISS||
                    bodyRay.getType()==net.minecraft.world.phys.HitResult.Type.MISS,
                "The spawned "+species+" must have an unobstructed voxel sight ray: hunterPos="+hunter.position()+
                ", eye="+hunter.getEyePosition()+", targetPos="+target.position()+
                ", targetEye="+target.getEyePosition()+", eyeHit="+eyeRay.getType()+
                " at "+eyeRay.getLocation()+" block="+eyeRay.getType().toString()+
                ", bodyHit="+bodyRay.getType()+" at "+bodyRay.getLocation()+", targetBlock="+target.blockPosition());
        });

        helper.runAtTickTime(42,()->{
            require(hunter.wildlifeTarget()==target,
                "An ordinary Hunter must select the visible adult cave "+species+" as its committed wildlife target; "+
                "hunter={phase="+hunter.phase()+", action="+hunter.action()+", pos="+hunter.position()+
                ", gaze="+hunter.gazeId()+", locomotion="+hunter.locomotionDebug()+
                "}, target={id="+target.getId()+
                ", pos="+target.position()+", alive="+target.isAlive()+", eligible="+
                WildlifePrey.eligible(hunter,target)+"}, candidates=["+
                wildlifeCandidateDiagnostics(helper,hunter)+"]");
            require(hunter.getTarget()==null,
                "Wildlife pursuit must not be routed through the player-only Mob target field.");
            require(hunter.gazeId()==target.getId(),
                "The client gaze must track the selected wildlife entity.");
        });

        helper.runAtTickTime(165,()->{
            require(!target.isAlive()||target.getHealth()<initialHealth,
                "A committed wildlife hunt must land ordinary mob damage through the LivingEntity damage pipeline.");
            require(hunter.getTarget()==null,
                "Biting wildlife must never enter player capture or execution state.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTracksAndBitesCave"+species.substring(0,1).toUpperCase()+species.substring(1));
            hunter.discard();
            target.discard();
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.cow", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveCow(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.COW,"cow");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.sheep", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveSheep(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.SHEEP,"sheep");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wildlife.villager", timeoutTicks = 210)
    public static void hunterTracksAndBitesCaveVillager(GameTestHelper helper){
        verifyWildlifeHunt(helper,EntityType.VILLAGER,"villager");
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 320)
    public static void hunterTraversesFloorWallAndCeilingInWorld(GameTestHelper helper) {
        for(int x=1;x<=10;x++){
            for(int z=1;z<=9;z++){
                helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x,6,z),Blocks.STONE.defaultBlockState());
            }
        }
        for(int y=2;y<=5;y++)for(int z=1;z<=9;z++)
            helper.setBlock(new BlockPos(5,y,z),Blocks.STONE.defaultBlockState());

        BlockPos start=helper.absolutePos(new BlockPos(2,2,5));
        BlockPos end=helper.absolutePos(new BlockPos(3,5,5));
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,5));

        Set<Direction> plannedFaces=new HashSet<>();
        Set<Direction> observedFaces=new HashSet<>();
        double[] maxDisplacement={0};
        int[] sampleTicks={0};
        boolean[] active={false};
        boolean[] wallSeen={false};
        boolean[] wallPitchSeen={false};
        boolean[] compactRootOnWall={false};
        boolean[] ceilingSeen={false};
        boolean[] reachedCeiling={false};
        String[] routeSummary={"[]"};
        StringBuilder trace=new StringBuilder();

        helper.onEachTick(()->{
            if(!active[0])return;
            sampleTicks[0]++;
            Direction currentSide=hunter.side();
            observedFaces.add(currentSide);
            if(currentSide==Direction.EAST){
                wallSeen[0]=true;
                if(hunter.aim()==1)wallPitchSeen[0]=true;
                if(hunter.body()==Hunter.LOW&&hunter.getBbHeight()<=.9f)
                    compactRootOnWall[0]=true;
            }
            if(currentSide==Direction.UP){
                ceilingSeen[0]=true;
                double targetDistance=hunter.position().distanceTo(Vec3.atBottomCenterOf(end));
                if(hunter.body()==Hunter.LOW&&hunter.getBbHeight()<=.9f&&targetDistance<1.5)
                    reachedCeiling[0]=true;
            }
            maxDisplacement[0]=Math.max(maxDisplacement[0],hunter.position().distanceToSqr(
                new Vec3(start.getX()+.5,start.getY(),start.getZ()+.5)));
            if(sampleTicks[0]%10==0&&trace.length()<9000){
                trace.append(" t=").append(hunter.tickCount)
                    .append(" pos=").append(hunter.position())
                    .append(" side=").append(hunter.side())
                    .append(" body=").append(hunter.body())
                    .append(" action=").append(hunter.action())
                    .append(" {").append(hunter.locomotionDebug()).append("}");
            }
        });

        // Let the ordinary no-target AI initialize before replacing its next
        // idle-wander destination with the deterministic surface route.
        helper.runAtTickTime(20,()->{
            Surface.Route route=new Surface(helper.getLevel()).find(start,end,false,512);
            require(route.reached()&&!route.steps().isEmpty(),
                "The integration route must reach the ceiling destination.");
            for(Surface.Step step:route.steps())plannedFaces.add(step.face());
            require(plannedFaces.contains(Direction.DOWN)&&plannedFaces.contains(Direction.EAST)&&
                    plannedFaces.contains(Direction.UP),
                "The integration route must include floor, east-wall and ceiling support faces: "+route.steps());

            hunter.approach(route);
            require(hunter.isAlive(),"The Hunter must remain active before route execution.");
            require(hunter.hasLocomotionGoal(end),
                "The Hunter must retain the requested route after no-target initialization: "+hunter.locomotionDebug());
            routeSummary[0]=route.steps().toString();
            require(hunter.side()==Direction.DOWN,
                "The traversal must begin on the floor before it records route progress.");
            observedFaces.add(hunter.side());
            active[0]=true;
        });

        helper.runAtTickTime(130,()->{
            String state="planned="+plannedFaces+" observed="+observedFaces+
                " wallSeen="+wallSeen[0]+" wallPitchSeen="+wallPitchSeen[0]+
                " compactRootOnWall="+compactRootOnWall[0]+" ceilingSeen="+ceilingSeen[0]+
                " reachedCeiling="+reachedCeiling[0]+
                " position="+hunter.position()+" side="+hunter.side()+
                " distanceSquared="+maxDisplacement[0]+" samples="+sampleTicks[0]+
                " report="+hunter.report()+" trace="+trace+" route="+routeSummary[0];
            require(sampleTicks[0]>=100,"The live traversal test did not collect enough server ticks: "+state);
            require(hunter.isAlive(),"The Hunter died during surface traversal: "+state);
            require(maxDisplacement[0]>4.0,
                "The live Hunter controller did not make sustained progress: "+state);
            require(observedFaces.contains(Direction.DOWN)&&wallSeen[0]&&ceilingSeen[0],
                "The live Hunter did not traverse floor, wall and ceiling support: "+state);
            require(wallPitchSeen[0],
                "The wall support frame must align its forward axis with the upcoming vertical route: "+state);
            require(compactRootOnWall[0],
                "The Hunter's posture changed without a compact server collision box: "+state);
            require(reachedCeiling[0],
                "The Hunter did not reach the requested ceiling destination with compact dimensions: "+state);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTraversesFloorWallAndCeilingInWorld");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 50)
    public static void surfaceRouteUsesContinuousFootfallAcrossOneBlockGap(GameTestHelper helper) {
        for(int x=0;x<=10;x++)for(int z=1;z<=7;z++){
            if(x!=3)helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=5;y++)helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        for(int z=1;z<=7;z++)
            for(int y=-6;y<=5;y++)
                helper.setBlock(new BlockPos(3,y,z),Blocks.AIR.defaultBlockState());

        helper.runAtTickTime(1,()->{
            BlockPos start=helper.absolutePos(new BlockPos(2,2,4));
            BlockPos gap=helper.absolutePos(new BlockPos(3,2,4));
            BlockPos landing=helper.absolutePos(new BlockPos(4,2,4));
            BlockPos destination=helper.absolutePos(new BlockPos(8,2,4));
            Surface.Route route=new Surface(helper.getLevel()).find(start,destination,false,4096);
            require(route.reached(),"The floor route must stay connected across a single unsupported cell.");
            require(route.steps().stream().anyMatch(step->step.acrossGap()&&step.pos().equals(gap)),
                "The route must explicitly represent the one-block unsupported footfall.");
            require(route.steps().stream().anyMatch(step->step.pos().equals(landing)&&!step.acrossGap()),
                "The footfall must land on the next supported block.");
            require(route.steps().stream().noneMatch(step->step.acrossGap()&&step.grade()!=0),
                "A one-block gap must remain a walking step, not a jump or stair transition.");

            Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(2,2,4));
            hunter.setNoAi(true);
            hunter.setYRot(-90);
            hunter.setYHeadRot(-90);
            ObstacleJump.Result jump=ObstacleJump.findDetailed(hunter,destination);
            require(jump.plan()==null,"The 1-block gap must not start an obstacle jump.");
            LOGGER.info("VORAX_GAMETEST_PASS: surfaceRouteUsesContinuousFootfallAcrossOneBlockGap");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterHeadCollisionUsesSolvedAnatomy(GameTestHelper helper) {
        for(int x=0;x<=8;x++)for(int z=0;z<=8;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=7;y++)helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.anatomyPose();
            AnatomyPose.PartPose skull=pose.require(AnatomyRegion.SKULL);
            require(!hunter.isMultipartEntity(),"Raymond must remain one entity without body child entities.");
            require(hunter.getBoundingBox().equals(hunter.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(hunter.position())),
                "The vanilla root box must retain entity dimensions independently of anatomical geometry.");
            require(!hunter.canBeCollidedWith(),
                "The service root AABB must not provide entity-to-entity collision.");
            require(hunter.getBoundingBoxForCulling().intersects(pose.worldBounds()),
                "The separate culling bounds must still cover the anatomical rig.");
            require(hunter.isPickable(),"The entity must remain available to exact anatomical hit checks.");

            Vec3 forward=pose.frame().forward().normalize();
            Vec3 rayStart=skull.worldCenter().add(forward.scale(1.5));
            Vec3 rayEnd=skull.worldCenter().add(forward.scale(.15));
            AnatomyPose.RayHit hit=pose.rayPick(rayStart,rayEnd).orElse(null);
            require(hit!=null&&java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,
                    AnatomyRegion.BRIDGE,AnatomyRegion.JAW).contains(hit.region()),
                "A front-to-center ray must resolve a separate head-part OBB, not a body region: "+
                    (hit==null?"no hit":hit.region().key()));

            Vec3 translation=forward.scale(2);
            BlockPos obstacle=BlockPos.containing(skull.worldCenter().add(translation.scale(.5)));
            helper.getLevel().setBlock(obstacle,Blocks.STONE.defaultBlockState(),3);
            AABB blockBounds=new AABB(obstacle);
            boolean headSweepHit=false;
            for(AnatomyRegion region:java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,
                    AnatomyRegion.BRIDGE,AnatomyRegion.JAW)){
                AnatomyPose.PartPose part=pose.require(region);
                headSweepHit|=part.sweptIntersects(part.translated(translation),blockBounds);
            }
            require(headSweepHit,"At least one independent head OBB must intersect the obstacle sweep.");
            require(!AnatomyCollision.headPathClear(helper.getLevel(),hunter,pose,translation),
                "World collision must reject a block crossed by any solid head-part OBB.");
            Vec3 allowed=AnatomyCollision.clipTranslation(helper.getLevel(),hunter,pose,translation);
            require(allowed.lengthSqr()<translation.lengthSqr()&&allowed.dot(translation)>0,
                "The movement solver must retain only the safe prefix of blocked head movement.");
            Vec3 moved=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,pose,translation);
            require(moved.lengthSqr()<translation.lengthSqr()&&moved.dot(translation)>0,
                "The root must stop at exact contact with the independent head-part OBBs.");
            require(hunter.noPhysics,
                "Custom head-part OBBs must remain authoritative after the movement query.");

            helper.getLevel().setBlock(obstacle,Blocks.AIR.defaultBlockState(),3);
            hunter.setPos(pose.frame().origin().x,pose.frame().origin().y,pose.frame().origin().z);
            AnatomyPose clearPose=hunter.anatomyPose();
            require(AnatomyCollision.headPathClear(helper.getLevel(),hunter,clearPose,translation),
                "Removing the block must clear the same head-part sweep.");
            Vec3 full=AnatomyCollision.moveHeadLimited(helper.getLevel(),hunter,clearPose,translation);
            require(full.distanceTo(translation)<1.0e-7,
                "An unobstructed set of head OBBs must allow full movement.");
            require(hunter.getBoundingBox().equals(hunter.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(hunter.position())),
                "Movement must preserve the service root dimensions instead of replacing them with anatomy bounds.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterHeadCollisionUsesSolvedAnatomy");
            helper.succeed();
        });
    }
    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty",
        batch = "vorax.headcollision.unloaded", timeoutTicks = 70)
    public static void hunterRejectsUnloadedHeadTrajectory(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            Vec3 start=hunter.position();
            Vec3 destination=start.add(512,0,0);
            BlockPos remoteChunk=BlockPos.containing(destination);
            require(!helper.getLevel().hasChunkAt(remoteChunk),
                "The negative fixture must leave the remote destination chunk genuinely unloaded.");

            AnatomyPose pose=hunter.anatomyPose();
            Vec3 translation=destination.subtract(start);
            require(!AnatomyCollision.headPathClear(helper.getLevel(),hunter,pose,translation),
                "Head movement must fail closed when its swept geometry reaches an unloaded chunk.");
            require(!ObstacleJump.clear(hunter,start,destination),
                "A ballistic path must fail closed when any part of its swept head route is unloaded.");
            require(!helper.getLevel().hasChunkAt(remoteChunk),
                "Collision and ballistic queries must not force-load the remote chunk.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterRejectsUnloadedHeadTrajectory");
            helper.succeed();
        });
    }
    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 70)
    public static void hunterWorldColliderIgnoresSoftTorso(GameTestHelper helper) {
        for(int x=0;x<=8;x++)for(int z=0;z<=8;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.anatomyPose();
            Vec3 translation=pose.frame().forward().scale(.12);
            BlockPos[] bodyBlock={null};
            AnatomyRegion[] contactingRegion={null};

            for(AnatomyRegion region:AnatomyRegion.all()){
                if(region==AnatomyRegion.SKULL||region==AnatomyRegion.MUZZLE||
                    region==AnatomyRegion.BRIDGE||region==AnatomyRegion.JAW)continue;
                AnatomyPose.PartPose part=pose.require(region);
                AABB sweep=part.sweptBounds(part.translated(translation));

                for(int x=net.minecraft.util.Mth.floor(sweep.minX);x<=net.minecraft.util.Mth.floor(sweep.maxX)&&bodyBlock[0]==null;x++)
                    for(int y=net.minecraft.util.Mth.floor(sweep.minY);y<=net.minecraft.util.Mth.floor(sweep.maxY)&&bodyBlock[0]==null;y++)
                        for(int z=net.minecraft.util.Mth.floor(sweep.minZ);z<=net.minecraft.util.Mth.floor(sweep.maxZ)&&bodyBlock[0]==null;z++){
                            BlockPos candidate=new BlockPos(x,y,z);
                            AABB bounds=new AABB(candidate);
                            boolean initialHit=false;
                            for(AnatomyRegion currentRegion:AnatomyRegion.all()){
                                AnatomyPose.PartPose current=pose.require(currentRegion);
                                if(AnatomyGeometry.intersectsAabb(
                                    current.geometry(),current.worldCenter(),current.worldOrientation(),bounds)){
                                    initialHit=true;
                                    break;
                                }
                            }
                            if(initialHit||!part.sweptIntersects(part.translated(translation),bounds))continue;

                            boolean headSweepHit=false;
                            for(AnatomyRegion headRegion:java.util.List.of(
                                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,
                                    AnatomyRegion.BRIDGE,AnatomyRegion.JAW)){
                                AnatomyPose.PartPose headPart=pose.require(headRegion);
                                if(headPart.sweptIntersects(headPart.translated(translation),bounds)){
                                    headSweepHit=true;
                                    break;
                                }
                            }
                            if(!headSweepHit){
                                bodyBlock[0]=candidate;
                                contactingRegion[0]=region;
                            }
                        }
                if(bodyBlock[0]!=null)break;
            }

            require(bodyBlock[0]!=null&&contactingRegion[0]!=null,
                "A non-head anatomy region must have a swept block contact independent of the hard head volume.");
            AABB obstacle=new AABB(bodyBlock[0]);
            AnatomyPose.PartPose contacted=pose.require(contactingRegion[0]);
            require(contacted.sweptIntersects(contacted.translated(translation),obstacle),
                "The selected body region must intersect the obstacle with its own OBB.");
            require(pose.collisionPartCount()==AnatomyRegion.all().size()+pose.modelPartCount(),
                "All nineteen independently tracked region hitboxes must remain registered.");
            helper.getLevel().setBlock(bodyBlock[0],Blocks.STONE.defaultBlockState(),3);
            require(hunter.headSpaceClear(Hunter.TALL,translation),
                "Posture fitting must allow the tall pose when a block intersects only soft body geometry.");
            require(AnatomyCollision.headPathClearForMovement(
                helper.getLevel(),hunter,pose,translation),
                "A block touching only soft torso or limb geometry must not obstruct the hard head collision path.");
            Vec3 actual=AnatomyCollision.moveHeadLimited(
                helper.getLevel(),hunter,pose,translation);
            require(actual.distanceTo(translation)<.002,
                "The root must move when only non-head anatomy volumes overlap a block.");
            require(!hunter.isMultipartEntity()&&!hunter.canBeCollidedWith()&&
                    hunter.getBoundingBox().equals(hunter.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(hunter.position())),
                "Anatomical parts must remain independent of the non-collidable service root box.");

            helper.getLevel().setBlock(bodyBlock[0],Blocks.AIR.defaultBlockState(),3);
            hunter.setPos(pose.frame().origin().x,pose.frame().origin().y,pose.frame().origin().z);
            BodyPose tallCandidate=hunter.bodyPose().withPosture(hunter.body(),Hunter.TALL);
            AnatomyPose tallPose=tallCandidate.anatomy();
            BlockPos skullBlock=BlockPos.containing(
                tallPose.require(AnatomyRegion.SKULL).worldCenter());
            helper.getLevel().setBlock(skullBlock,Blocks.STONE.defaultBlockState(),3);
            require(!hunter.headSpaceClear(Hunter.TALL,tallPose.frame().forward().scale(.01)),
                "Posture fitting must reject a candidate pose when an actual hard head OBB intersects a block.");
            helper.getLevel().setBlock(skullBlock,Blocks.AIR.defaultBlockState(),3);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterWorldColliderIgnoresSoftTorso");
            helper.succeed();
        });
    }
    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterTracksRecentBloodDamage(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            require(!hunter.hasRecentBloodDamage(60000),
                "An undamaged Hunter must not qualify for Simple Blood's low-health drip.");
            require(hunter.hurt(helper.getLevel().damageSources().magic(),1.0F),
                "The test magic hit must pass through the normal damage pipeline.");
            require(hunter.hasRecentBloodDamage(5000),
                "Accepted health loss must activate Simple Blood's recent-damage window.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTracksRecentBloodDamage");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 70)
    public static void hunterUsesTrackedAnatomicalHitboxes(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            hunter.setYRot(37);
            hunter.setYHeadRot(37);
            AnatomyPose pose=hunter.anatomyPose();
            require(!hunter.isMultipartEntity(),"Hunter must not expose multipart child entities.");
            require(hunter.getBoundingBox().equals(hunter.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(hunter.position())),
                "The service root AABB must preserve the configured entity dimensions.");
            require(pose.collisionPartCount()==AnatomyRegion.all().size()+pose.modelPartCount(),
                "Every authored anatomical region must own its own physical OBB.");

            for(AnatomyRegion region:AnatomyRegion.all()){
                AnatomyPose.PartPose part=pose.require(region);
                require(part.contains(part.worldCenter())&&part.worldBounds().contains(part.worldCenter()),
                    "Each anatomical OBB must track its own solved center: "+region.key());
                org.joml.Vector3f direction=part.worldOrientation().transform(new org.joml.Vector3f(0,0,1));
                Vec3 axis=new Vec3(direction.x,direction.y,direction.z);
                require(part.intersectsSegment(part.worldCenter().subtract(axis.scale(2)),
                        part.worldCenter().add(axis.scale(2))),
                    "A segment through the center must hit its exact part OBB: "+region.key());
            }

            AnatomyPose.PartPose skull=pose.require(AnatomyRegion.SKULL);
            Vec3 forward=pose.frame().forward().normalize();
            AnatomyPose.RayHit hit=pose.rayPick(
                skull.worldCenter().subtract(forward.scale(2)),
                skull.worldCenter().add(forward.scale(2))).orElse(null);
            require(hit!=null,"A ray through the head must hit one of its tracked anatomical parts.");

            AABB broad=skull.worldBounds();
            boolean foundBroadPhaseOnlyCorner=false;
            for(int xSign:new int[]{-1,1})for(int ySign:new int[]{-1,1})for(int zSign:new int[]{-1,1}){
                Vec3 corner=new Vec3(
                    xSign<0?broad.minX:broad.maxX,
                    ySign<0?broad.minY:broad.maxY,
                    zSign<0?broad.minZ:broad.maxZ);
                AABB tiny=new AABB(corner.x-.002,corner.y-.002,corner.z-.002,
                    corner.x+.002,corner.y+.002,corner.z+.002);
                if(AnatomyGeometry.intersectsAabb(skull.geometry(),skull.worldCenter(),
                    skull.worldOrientation(),tiny))continue;
                Vec3 start=corner.add(-.001,0,0),end=corner.add(.001,0,0);
                if(skull.intersectionFraction(start,end).isEmpty()){
                    foundBroadPhaseOnlyCorner=true;
                    break;
                }
            }
            require(foundBroadPhaseOnlyCorner,
                "A broad-phase AABB corner outside the skull OBB must not become a valid skull hit.");

            require(!hunter.canBeCollidedWith(),
                "The service root AABB must be inert for entity-to-entity collision.");
            AABB serviceRoot=hunter.getBoundingBox();
            boolean foundServiceBoxOnlyRay=false;
            for(int x=0;x<4&&!foundServiceBoxOnlyRay;x++)
                for(int y=0;y<4&&!foundServiceBoxOnlyRay;y++)
                    for(int z=0;z<4&&!foundServiceBoxOnlyRay;z++){
                        Vec3 start=new Vec3(
                            serviceRoot.minX+.002+(serviceRoot.maxX-serviceRoot.minX-.014)*x/3.0,
                            serviceRoot.minY+.002+(serviceRoot.maxY-serviceRoot.minY-.014)*y/3.0,
                            serviceRoot.minZ+.002+(serviceRoot.maxZ-serviceRoot.minZ-.014)*z/3.0);
                        Vec3 end=start.add(.008,0,0);
                        if(serviceRoot.contains(start)&&serviceRoot.contains(end)&&
                            hunter.pickAnatomicalHitbox(start,end).isEmpty())
                            foundServiceBoxOnlyRay=true;
                    }
            require(foundServiceBoxOnlyRay,
                "A ray intersecting only the service root AABB must not resolve to an anatomical hit.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterUsesTrackedAnatomicalHitboxes");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterResolvesServerPlayerMeleeAgainstAnatomy(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.anatomyPose();
            AnatomyPose.PartTransform skull=pose.part("skull").orElseThrow();
            Vec3 forward=pose.frame().forward().normalize();
            Vec3 eye=skull.worldCenter().add(forward.scale(3.0));
            ServerPlayer attacker=createHuntTestPlayer(helper,BlockPos.containing(eye));
            attacker.setPos(eye.x,eye.y-attacker.getEyeHeight(),eye.z);

            Vec3 delta=skull.worldCenter().subtract(attacker.getEyePosition());
            double horizontal=Math.sqrt(delta.x*delta.x+delta.z*delta.z);
            float yaw=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90.0);
            float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,horizontal));
            attacker.setYRot(yaw);
            attacker.setXRot(pitch);
            attacker.setYHeadRot(yaw);
            attacker.setYBodyRot(yaw);

            Vec3 rayStart=attacker.getEyePosition();
            Vec3 direction=attacker.getViewVector(1.0F).normalize();
            double reach=attacker.getAttributeValue(
                net.minecraftforge.common.ForgeMod.ENTITY_REACH.get());
            Vec3 rayEnd=rayStart.add(direction.scale(reach));
            AnatomyPose.RayHit expected=pose.rayPick(rayStart,rayEnd).orElse(null);
            require(expected!=null,
                "The player's actual eye ray must intersect a registered anatomical surface.");
            require(Encounter.clear(helper.getLevel(),rayStart,expected.point(),attacker),
                "The positive melee ray must be unobstructed up to the selected model surface.");

            float before=hunter.getHealth();
            int sequence=hunter.hitSequence();
            require(hunter.hurt(helper.getLevel().damageSources().playerAttack(attacker),1.0F),
                "A real playerAttack DamageSource must pass the server anatomical melee resolver.");
            require(hunter.getHealth()<before,
                "An accepted player melee hit must reduce health through the normal damage pipeline.");
            require(expected.partId().equals(hunter.lastHitPartId())&&
                    hunter.hitSequence()==sequence+1,
                "The server must record the nearest exact model-part hit: expected "+
                    expected.partId()+" but recorded "+hunter.lastHitPartId());

            BlockPos obstruction=BlockPos.containing(rayStart.lerp(expected.point(),.5));
            helper.setBlock(obstruction,Blocks.STONE.defaultBlockState());
            float afterAcceptedHit=hunter.getHealth();
            int acceptedSequence=hunter.hitSequence();
            require(!hunter.hurt(helper.getLevel().damageSources().playerAttack(attacker),1.0F),
                "A solid block between the player and anatomical surface must reject melee damage.");
            require(hunter.getHealth()==afterAcceptedHit&&hunter.hitSequence()==acceptedSequence,
                "An occluded player attack must neither damage Hunter nor publish a false hit region.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterResolvesServerPlayerMeleeAgainstAnatomy");
            attacker.discard();
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 100)
    public static void hunterPublishesTwelveLinkedAppendagePoses(GameTestHelper helper) {
        for(int x=0;x<=10;x++)for(int z=0;z<=10;z++)
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(5,2,5));

        helper.runAtTickTime(8,()->{
            BodyPose body=hunter.bodyPose();
            AnatomyPose anatomy=body.anatomy();
            AnatomyRegion[] appendages={
                AnatomyRegion.LEFT_UPPER_ARM,AnatomyRegion.LEFT_FOREARM,AnatomyRegion.LEFT_PALM,
                AnatomyRegion.RIGHT_UPPER_ARM,AnatomyRegion.RIGHT_FOREARM,AnatomyRegion.RIGHT_PALM,
                AnatomyRegion.LEFT_THIGH,AnatomyRegion.LEFT_SHIN,AnatomyRegion.LEFT_FOOT,
                AnatomyRegion.RIGHT_THIGH,AnatomyRegion.RIGHT_SHIN,AnatomyRegion.RIGHT_FOOT
            };
            require(body.appendages().size()==12,
                "The server-authoritative Hunter pose must publish all twelve limb meshes.");
            require(anatomy.regionCount()==19,
                "The shared AnatomyPose must expose six central meshes, twelve appendages and the jaw.");
            AnatomyPose.PartPose jaw=anatomy.require(AnatomyRegion.JAW);
            require(jaw.worldBounds().contains(jaw.worldCenter())&&jaw.contains(jaw.worldCenter()),
                "The synchronized jaw hinge must publish its own oriented damage volume.");
            require(body.jawHinge()>=0&&body.jawHinge()<=1.12,
                "The synchronized jaw hinge must remain within its authored limits.");
            for(AnatomyRegion region:appendages){
                BodyPose.MeshPose mesh=body.appendages().get(region);
                require(mesh!=null,
                    "A limb mesh must survive server entity-data synchronization: "+region.key());
                AnatomyPose.PartPose part=anatomy.require(region);
                require(part.worldBounds().contains(part.worldCenter())&&part.contains(part.worldCenter()),
                    "Every synchronized appendage must retain its oriented mesh bounds: "+region.key());
                require(Math.abs(part.worldOrientation().lengthSquared()-1)<1.0e-5,
                    "Every synchronized appendage orientation must be normalized: "+region.key());

                boolean point=mesh.proximalLocal().distanceToSqr(mesh.distalLocal())<1.0e-12;
                if(point){
                    require(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM||
                            region==AnatomyRegion.LEFT_FOOT||region==AnatomyRegion.RIGHT_FOOT,
                        "Only palm and foot meshes may use point-centred transforms: "+region.key());
                    if(region==AnatomyRegion.LEFT_PALM||region==AnatomyRegion.RIGHT_PALM){
                        org.joml.Quaternionf wristFrame=mesh.localOrientation()
                            .rotateX((float)(Math.PI*.5));
                        require(Math.abs(Math.abs(part.localOrientation().dot(wristFrame))-1)<1.0e-5,
                            "The palm OBB must use the same wrist-frame quarter turn as the renderer.");
                    }else{
                        require(Math.abs(Math.abs(part.localOrientation()
                            .dot(mesh.localOrientation()))-1)<1.0e-5,
                            "The foot OBB must retain the renderer's authored point orientation.");
                    }
                }else{
                    double expectedLength=region.geometry().height()-.065;
                    double actualLength=mesh.proximalLocal().distanceTo(mesh.distalLocal());
                    require(Math.abs(actualLength-expectedLength)<5.0e-4,
                        "The synchronized IK link must preserve its authored length within 1/4096-block codec precision: "+
                            region.key()+" expected="+expectedLength+" actual="+actualLength);
                    Vec3 expected=mesh.distalLocal().subtract(mesh.proximalLocal()).normalize();
                    org.joml.Vector3f meshLocalY=mesh.localOrientation().transform(
                        new org.joml.Vector3f(0,1,0));
                    Vec3 meshAxis=new Vec3(meshLocalY.x,meshLocalY.y,meshLocalY.z);
                    double meshAxisError=meshAxis.distanceTo(expected);
                    require(meshAxisError<1.0e-5,
                        "The synchronized MeshPose orientation must follow its decoded endpoints: "+
                            region.key()+" axisError="+meshAxisError+
                            " axis="+meshAxis+" expected="+expected+
                            " start="+mesh.proximalLocal()+" end="+mesh.distalLocal()+
                            " quaternion="+mesh.localOrientation());
                    org.joml.Vector3f localY=part.localOrientation().transform(
                        new org.joml.Vector3f(0,1,0));
                    Vec3 partAxis=new Vec3(localY.x,localY.y,localY.z);
                    double partAxisError=partAxis.distanceTo(expected);
                    require(partAxisError<1.0e-5,
                        "The anatomical OBB axis must follow the solved IK link: "+
                            region.key()+" axisError="+partAxisError+
                            " partAxis="+partAxis+" meshAxis="+meshAxis+
                            " expected="+expected+" quaternion="+part.localOrientation());
                }
            }

            double leftPalm=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.LEFT_PALM).worldCenter()).x;
            double rightPalm=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.RIGHT_PALM).worldCenter()).x;
            double leftFoot=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.LEFT_FOOT).worldCenter()).x;
            double rightFoot=anatomy.frame().toLocal(
                anatomy.require(AnatomyRegion.RIGHT_FOOT).worldCenter()).x;
            require(leftPalm*rightPalm<0&&leftFoot*rightFoot<0,
                "Mirrored hands and feet must remain on opposite body-local sides.");

            for(AnatomyRegion region:java.util.List.of(
                    AnatomyRegion.SKULL,AnatomyRegion.MUZZLE,
                    AnatomyRegion.BRIDGE,AnatomyRegion.JAW)){
                AnatomyPose.PartPose part=anatomy.require(region);
                require(part.contains(part.worldCenter()),
                    "Each head feature must retain its own tracked physical OBB: "+region.key());
            }
            require(anatomy.collisionPartCount()==AnatomyRegion.all().size()+anatomy.modelPartCount(),
                "All main body and appendage regions must publish independent collision volumes.");
            require(anatomy.region(AnatomyRegion.JAW).isPresent(),
                "The animated jaw must publish its server-shared hinge transform.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterPublishesTwelveLinkedAppendagePoses");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 70)
    public static void hunterTracksEveryRenderedFaceMeshComponent(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.anatomyPose();
            BodyPose body=hunter.bodyPose();
            java.util.List<AnatomyMeshCatalog.Component> expected=
                AnatomyMeshCatalog.face(body.jawHinge(),body.fringeAngle());
            require(expected.size()==15&&
                    pose.modelPartCount()==expected.size()+AnatomyMeshCatalog.appendageNails().size(),
                "Each separately rendered facial mesh and each claw must have exactly one independent hitbox.");
            require(pose.collisionPartCount()==AnatomyRegion.all().size()+expected.size()+
                    AnatomyMeshCatalog.appendageNails().size(),
                "Every primary anatomy region, facial mesh and claw must be independently targetable.");

            java.util.HashSet<String> ids=new java.util.HashSet<>();
            for(AnatomyMeshCatalog.Component component:expected){
                require(ids.add(component.id()),"Face component IDs must remain unique.");
                AnatomyPose.DynamicPartPose hitbox=pose.modelPart(component.id()).orElse(null);
                require(hitbox!=null&&hitbox.hittable()&&!hitbox.worldCollidable(),
                    "A facial mesh must have its own damage hitbox without becoming a duplicate world blocker: "+
                        component.id());
                require(hitbox.geometry().equals(component.geometry()),
                    "Rendered mesh dimensions and hitbox geometry must share one component definition: "+
                        component.id());
                Vec3 expectedCenter=pose.require(AnatomyRegion.SKULL).worldCenter().add(
                    AnatomyMeshCatalog.rotate(
                        pose.require(AnatomyRegion.SKULL).worldOrientation(),
                        component.offsetFromSkull()));
                require(hitbox.worldCenter().distanceTo(expectedCenter)<1.0e-6,
                    "The hitbox must use the exact rendered component offset: "+component.id());

                org.joml.Vector3f axisVector=hitbox.worldOrientation().transform(
                    new org.joml.Vector3f(0,0,1));
                Vec3 axis=new Vec3(axisVector.x,axisVector.y,axisVector.z).normalize();
                Vec3 start=hitbox.worldCenter().subtract(axis.scale(1.5));
                Vec3 end=hitbox.worldCenter().add(axis.scale(1.5));
                require(hitbox.intersectionFraction(start,end).isPresent(),
                    "A ray through the component center must hit its own geometry: "+component.id());
                require(pose.part(component.id()).isPresent(),
                    "The shared anatomy lookup must expose built-in face mesh IDs: "+component.id());
                SurfaceRayResult surfaceHit=nearestSurfaceHit(pose,hitbox);
                require(surfaceHit.hit()!=null&&component.id().equals(surfaceHit.hit().partId()),
                    "The complete nearest-part resolver must select an exposed facial mesh from its own surface: "+
                        component.id()+" selected="+surfaceHit.trace());
            }
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTracksEveryRenderedFaceMeshComponent");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 70)
    public static void hunterTracksEveryRenderedAppendageClaw(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            AnatomyPose pose=hunter.anatomyPose();
            java.util.List<AnatomyMeshCatalog.AppendageComponent> claws=
                AnatomyMeshCatalog.appendageNails();
            require(claws.size()==12,"All four pads must expose twelve individual claw hitboxes.");
            require(pose.modelPartCount()==15+12&&
                    pose.collisionPartCount()==AnatomyRegion.all().size()+15+12,
                "The fixed anatomy snapshot must contain every facial detail and every claw mesh.");

            java.util.HashSet<String> ids=new java.util.HashSet<>();
            for(AnatomyMeshCatalog.AppendageComponent claw:claws){
                require(ids.add(claw.id()),"Each rendered claw must have a stable unique ID.");
                AnatomyRegion parentRegion=AnatomyRegion.fromKey(claw.parentId());
                require(parentRegion!=null,"Each claw must have a solved parent appendage.");
                AnatomyPose.PartPose parent=pose.require(parentRegion);
                AnatomyPose.DynamicPartPose hitbox=pose.modelPart(claw.id()).orElse(null);
                require(hitbox!=null&&hitbox.hittable()&&!hitbox.worldCollidable(),
                    "Each claw must independently receive a damage hitbox without duplicating hard block collision.");

                Vec3 expectedCenter=parent.worldCenter().add(
                    AnatomyMeshCatalog.rotate(parent.worldOrientation(),claw.offsetFromPad()));
                org.joml.Quaternionf expectedOrientation=new org.joml.Quaternionf(
                    parent.worldOrientation()).mul(claw.orientationFromPad()).normalize();
                require(hitbox.worldCenter().distanceTo(expectedCenter)<1.0e-6&&
                        Math.abs(Math.abs(hitbox.worldOrientation().dot(expectedOrientation))-1)<1.0e-5,
                    "The claw hitbox must use the exact rendered parent transform and local offset: "+claw.id());
                require(hitbox.geometry().equals(claw.geometry()),
                    "The rendered claw and its hitbox must share the same mesh geometry: "+claw.id());

                org.joml.Vector3f normal=hitbox.worldOrientation().transform(
                    new org.joml.Vector3f(0,0,1));
                Vec3 axis=new Vec3(normal.x,normal.y,normal.z).normalize();
                Vec3 start=hitbox.worldCenter().subtract(axis.scale(.5));
                Vec3 end=hitbox.worldCenter().add(axis.scale(.5));
                require(hitbox.intersectionFraction(start,end).isPresent()&&
                        pose.part(claw.id()).isPresent(),
                    "A ray through every individual claw must resolve to that claw: "+claw.id());
                SurfaceRayResult surfaceHit=nearestSurfaceHit(pose,hitbox);
                require(surfaceHit.hit()!=null&&claw.id().equals(surfaceHit.hit().partId()),
                    "The complete nearest-part resolver must select each claw from an exposed mesh surface: "+
                        claw.id()+" selected="+surfaceHit.trace());
            }
            LOGGER.info("VORAX_GAMETEST_PASS: hunterTracksEveryRenderedAppendageClaw");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 60)
    public static void hunterRegistersDynamicAnatomyAtRuntime(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            hunter.registerProceduralAnatomyPart("runtime_head_plate","skull",
                2,2,2,new Vec3(0,1,0),new org.joml.Quaternionf(),
                true,true,116,56);
            hunter.registerProceduralAnatomyPart("runtime_torso_sensor","torso",
                2,2,2,Vec3.ZERO,new org.joml.Quaternionf(),
                true,false,120,60);

            AnatomyPose registered=hunter.anatomyPose();
            AnatomyPose.DynamicPartPose head=registered.proceduralPart("runtime_head_plate").orElseThrow();
            require(registered.proceduralPartCount()==2,
                "Server registration must publish an independent pose for each new mesh component.");
            org.joml.Vector3f worldAxisVector=head.worldOrientation().transform(
                new org.joml.Vector3f(1,0,0));
            Vec3 worldAxis=new Vec3(worldAxisVector.x,worldAxisVector.y,worldAxisVector.z).normalize();
            AnatomyPose.RayHit hit=registered.rayPick(
                head.worldCenter().subtract(worldAxis.scale(.4)),
                head.worldCenter().add(worldAxis.scale(.4))).orElse(null);
            require(hit!=null&&"runtime_head_plate".equals(hit.partId()),
                "The dynamically registered mesh must receive its own exact ray hitbox.");
            require(!registered.headPathClear(Vec3.ZERO,java.util.List.of(head.worldBounds())),
                "A head-attached component marked world-collidable must block head movement.");

            boolean rejectedBodyCollider=false;
            try{
                hunter.registerProceduralAnatomyPart("runtime_invalid_body_collider","torso",
                    2,2,2,Vec3.ZERO,new org.joml.Quaternionf(),true,true,124,56);
            }catch(IllegalArgumentException expected){
                rejectedBodyCollider=true;
            }
            require(rejectedBodyCollider&&
                    hunter.anatomyPose().proceduralPart("runtime_invalid_body_collider").isEmpty(),
                "A procedural torso collider must be rejected instead of changing movement collision.");

            hunter.registerProceduralAnatomyPart("runtime_head_mount","skull",
                2,2,2,new Vec3(4,0,0),new org.joml.Quaternionf(),
                false,false,124,56);
            hunter.registerProceduralAnatomyPart("runtime_head_contact","runtime_head_mount",
                2,2,2,new Vec3(0,0,1),new org.joml.Quaternionf(),
                true,true,124,56);
            boolean rejectedUnsafeReparent=false;
            try{
                hunter.updateProceduralAnatomyPart("runtime_head_mount","torso",
                    2,2,2,Vec3.ZERO,new org.joml.Quaternionf(),
                    false,false,124,56);
            }catch(IllegalArgumentException expected){
                rejectedUnsafeReparent=true;
            }
            AnatomyPose nestedPose=hunter.anatomyPose();
            AnatomyPose.DynamicPartPose retainedMount=
                nestedPose.proceduralPart("runtime_head_mount").orElseThrow();
            AnatomyPose.DynamicPartPose retainedContact=
                nestedPose.proceduralPart("runtime_head_contact").orElseThrow();
            require(rejectedUnsafeReparent&&"skull".equals(retainedMount.parentId())&&
                    "runtime_head_mount".equals(retainedContact.parentId())&&
                    retainedContact.worldCollidable(),
                "Reparenting a soft mount must be rejected when it would carry a hard descendant outside the skull.");
            require(!nestedPose.headPathClear(Vec3.ZERO,java.util.List.of(retainedContact.worldBounds())),
                "A valid nested head collider must remain part of the swept head collision.");
            BlockPos runtimeObstacle=BlockPos.containing(retainedContact.worldCenter());
            helper.getLevel().setBlock(runtimeObstacle,Blocks.STONE.defaultBlockState(),3);
            require(!ObstacleJump.clear(hunter,hunter.position(),hunter.position()),
                "Ballistic head clearance must include runtime-registered head colliders, not only BodyPose regions.");
            helper.getLevel().setBlock(runtimeObstacle,Blocks.AIR.defaultBlockState(),3);
            require(hunter.unregisterProceduralAnatomyPart("runtime_head_mount")&&
                    hunter.anatomyPose().proceduralPart("runtime_head_contact").isEmpty(),
                "Removing a procedural parent must unregister every descendant collider.");

            AABB removedBounds=head.worldBounds();
            require(hunter.unregisterProceduralAnatomyPart("runtime_head_plate"),
                "A registered runtime component must be removable.");
            AnatomyPose withoutHeadAddon=hunter.anatomyPose();
            require(withoutHeadAddon.proceduralPart("runtime_head_plate").isEmpty()&&
                    withoutHeadAddon.proceduralPartCount()==1,
                "Unregistering a part must remove its pose and hitbox from the next snapshot.");
            require(withoutHeadAddon.headPathClear(Vec3.ZERO,java.util.List.of(removedBounds)),
                "Unregistering a part must remove it from the physical collision immediately.");
            require(hunter.unregisterProceduralAnatomyPart("runtime_torso_sensor")&&
                    hunter.anatomyPose().proceduralPartCount()==0,
                "The remaining dynamic component must also unregister cleanly.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterRegistersDynamicAnatomyAtRuntime");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterRestoresProceduralAnatomyAfterEntitySave(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            hunter.registerProceduralAnatomyPart("save_head_mount","skull",
                2,2,2,new Vec3(0,1,0),new org.joml.Quaternionf(),
                false,false,116,56);
            hunter.registerProceduralAnatomyPart("save_head_contact","save_head_mount",
                2,2,2,new Vec3(0,0,.25),new org.joml.Quaternionf(),
                true,true,120,56);
            hunter.registerProceduralAnatomyPart("save_torso_sensor","torso",
                2,2,2,new Vec3(.1,0,0),new org.joml.Quaternionf(),
                true,false,124,56);

            CompoundTag saved=hunter.saveWithoutId(new CompoundTag());
            Hunter restored=new Hunter(Vorax.TYPE.get(),helper.getLevel());
            restored.load(saved);

            require(restored.position().distanceTo(hunter.position())<1.0e-6,
                "Vanilla entity NBT must restore the Hunter root position before anatomy is evaluated.");
            AnatomyPose before=hunter.anatomyPose();
            AnatomyPose after=restored.anatomyPose();
            require(after.proceduralPartCount()==3,
                "Saving and loading the Hunter must restore every registered procedural anatomy part.");
            for(String id:java.util.List.of(
                    "save_head_mount","save_head_contact","save_torso_sensor")){
                AnatomyPose.DynamicPartPose original=before.proceduralPart(id).orElseThrow();
                AnatomyPose.DynamicPartPose loaded=after.proceduralPart(id).orElseThrow();
                require(original.parentId().equals(loaded.parentId())&&
                        original.geometry().equals(loaded.geometry())&&
                        original.hittable()==loaded.hittable()&&
                        original.worldCollidable()==loaded.worldCollidable(),
                    "Entity save/load must preserve model-part identity, geometry, hierarchy and collision policy: "+id);
                Vec3 originalOffset=parentRelativeOffset(before,original);
                Vec3 loadedOffset=parentRelativeOffset(after,loaded);
                org.joml.Quaternionf originalRelative=parentRelativeOrientation(before,original);
                org.joml.Quaternionf loadedRelative=parentRelativeOrientation(after,loaded);
                require(originalOffset.distanceTo(loadedOffset)<1.0e-6&&
                        Math.abs(Math.abs(originalRelative.dot(loadedRelative))-1.0)<1.0e-5,
                    "Entity save/load must preserve the exact parent-local transform for "+id+
                        ": before="+originalOffset+"/"+originalRelative+
                        ", after="+loadedOffset+"/"+loadedRelative);
            }

            AnatomyPose.DynamicPartPose contact=after.proceduralPart("save_head_contact").orElseThrow();
            org.joml.Vector3f axisVector=contact.worldOrientation().transform(
                new org.joml.Vector3f(1,0,0));
            Vec3 axis=new Vec3(axisVector.x,axisVector.y,axisVector.z).normalize();
            AnatomyPose.RayHit hit=after.rayPick(
                contact.worldCenter().subtract(axis.scale(.25)),
                contact.worldCenter().add(axis.scale(.25))).orElse(null);
            require(hit!=null&&"save_head_contact".equals(hit.partId()),
                "A restored procedural mesh must retain its own nearest-part hitbox.");
            require(!after.headPathClear(Vec3.ZERO,java.util.List.of(contact.worldBounds())),
                "A restored skull-descendant collider must remain part of hard head collision.");
            require(!after.part("save_torso_sensor").orElseThrow().worldCollidable(),
                "A restored torso mesh must remain soft and must not become a terrain blocker.");

            restored.discard();
            LOGGER.info("VORAX_GAMETEST_PASS: hunterRestoresProceduralAnatomyAfterEntitySave");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty",
        batch = "vorax.shoulder", timeoutTicks = 80)
    public static void hunterPlansShoulderImpactOnlyForAlignedClosedWoodenDoors(GameTestHelper helper){
        for(int x=0;x<=12;x++)for(int z=1;z<=8;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=6;y++)helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        }
        BlockPos door=new BlockPos(6,2,4);
        BlockPos target=new BlockPos(10,2,4);
        BlockPos absoluteDoor=helper.absolutePos(door);
        BlockPos absoluteTarget=helper.absolutePos(target);
        net.minecraft.world.level.block.DoorBlock oak=
            (net.minecraft.world.level.block.DoorBlock)Blocks.OAK_DOOR;
        net.minecraft.world.level.block.state.BlockState lower=oak.defaultBlockState()
            .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
            .setValue(net.minecraft.world.level.block.DoorBlock.FACING,Direction.EAST);
        helper.setBlock(door,lower);
        helper.setBlock(door.above(),lower.setValue(
            net.minecraft.world.level.block.DoorBlock.HALF,
            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,2,4));
        hunter.setNoAi(true);
        hunter.setYRot(-90);
        helper.runAtTickTime(2,()->{
          try{
            var level=helper.getLevel();
            Vec3 muzzle=hunter.anatomyPose().require(AnatomyRegion.MUZZLE).worldCenter();
            Vec3 rayTarget=DoorShoulderBreach.aimPoint(absoluteTarget);
            var ray=level.clip(new net.minecraft.world.level.ClipContext(
                muzzle,rayTarget,net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            DoorShoulderBreach.Plan plan=DoorShoulderBreach.find(level,hunter,absoluteTarget);
            Vec3 rayForward=Vec3.atLowerCornerOf(ray.getDirection().getOpposite().getNormal());
            Vec3 rayRootDelta=ray.getLocation().subtract(hunter.position()).multiply(1,0,1);
            double rayRunUp=rayRootDelta.dot(rayForward);
            double rootLateral=rayRootDelta.subtract(rayForward.scale(rayRunUp)).horizontalDistance();
            Vec3 rayHeadDelta=ray.getLocation().subtract(muzzle).multiply(1,0,1);
            double headForward=rayHeadDelta.dot(rayForward);
            double headLateral=rayHeadDelta.subtract(rayForward.scale(headForward)).horizontalDistance();
            String rayTrace="muzzle="+muzzle+", root="+hunter.position()+", target="+rayTarget+
                ", ray="+ray.getType()+", hit="+ray.getBlockPos()+", hitPoint="+ray.getLocation()+
                ", face="+ray.getDirection()+", runUp="+rayRunUp+
                ", rootLateral="+rootLateral+", headLateral="+headLateral+
                ", runUpValid="+DoorShoulderBreach.runUpValid(rayRunUp,headLateral)+
                ", expectedDoor="+absoluteDoor+", doorState="+level.getBlockState(absoluteDoor)+
                ", hitState="+level.getBlockState(ray.getBlockPos());
            require(plan!=null&&plan.door().equals(absoluteDoor)&&
                plan.direction().distanceTo(new Vec3(1,0,0))<1.0e-6&&
                DoorShoulderBreach.runUpValid(plan.runUp(),headLateral),
                "A straight, clear run-up to a closed wooden door must produce an east-facing shoulder plan: "+rayTrace);

            require(DoorShoulderBreach.facing(-90,plan),
                "The shoulder charge must accept a root yaw already aligned with the door.");
            require(!DoorShoulderBreach.facing(0,plan),
                "The shoulder charge must not start while the root faces away from the door.");

            double previous=0;
            for(int age=0;age<=DoorShoulderBreach.MAX_RUN_TICKS;age++){
                double speed=DoorShoulderBreach.speed(age);
                require(Double.isFinite(speed)&&speed>=previous&&
                    speed<=DoorShoulderBreach.SPEED_LIMIT+1.0e-9,
                    "The shoulder run-up must use a finite, monotonic, capped acceleration curve.");
                previous=speed;
            }
            require(Math.abs(previous-DoorShoulderBreach.SPEED_LIMIT)<1.0e-9,
                "The shoulder run-up must reach its configured speed cap.");

            BlockPos collisionBlock=plan.collisionBlock();
            var shape=level.getBlockState(collisionBlock).getCollisionShape(
                level,collisionBlock,net.minecraft.world.phys.shapes.CollisionContext.of(hunter));
            require(!shape.isEmpty(),"The planned door half must expose a real collision shape.");
            var first=shape.toAabbs().get(0).move(collisionBlock);
            AnatomyCollision.Contact correct=new AnatomyCollision.Contact(
                AnatomyRegion.SKULL,"skull",first);
            require(DoorShoulderBreach.matchesContact(level,hunter,plan,correct),
                "Only a solved hard-head contact against the planned door collision shape may trigger the mining hand-off.");
            AnatomyCollision.Contact soft=new AnatomyCollision.Contact(
                AnatomyRegion.TORSO,"torso",first);
            require(!DoorShoulderBreach.matchesContact(level,hunter,plan,soft),
                "A soft torso contact must never count as a shoulder impact.");

            BlockPos obstruction=new BlockPos(5,3,4);
            BlockPos absoluteObstruction=helper.absolutePos(obstruction);
            helper.setBlock(obstruction,Blocks.STONE.defaultBlockState());
            var blockedRay=level.clip(new net.minecraft.world.level.ClipContext(
                muzzle,rayTarget,net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,hunter));
            require(blockedRay.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&
                    blockedRay.getBlockPos().equals(absoluteObstruction),
                "The obstruction fixture must occupy the actual swept head ray, not merely the floor below it.");
            require(DoorShoulderBreach.find(level,hunter,absoluteTarget)==null,
                "A solid block in front of the door must cancel the shoulder plan instead of allowing a blind charge.");
            helper.setBlock(obstruction,Blocks.AIR.defaultBlockState());

            helper.setBlock(door,lower.setValue(net.minecraft.world.level.block.DoorBlock.OPEN,true));
            require(DoorShoulderBreach.find(level,hunter,absoluteTarget)==null,
                "An already-open door must not receive a shoulder charge.");
            helper.setBlock(door,Blocks.IRON_DOOR.defaultBlockState());
            require(DoorShoulderBreach.find(level,hunter,absoluteTarget)==null,
                "An iron door must remain outside the shoulder-breach and wooden mining behavior.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterPlansShoulderImpactOnlyForAlignedClosedWoodenDoors");
            helper.succeed();
          }finally{
            hunter.discard();
          }
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty",
        batch = "vorax.shoulder.ai", timeoutTicks = 420)
    public static void hunterRunsShoulderImpactBeforeStagedDoorMining(GameTestHelper helper){
        ServerLevel level=helper.getLevel();
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)
            .set(true,level.getServer());
        for(int x=0;x<=14;x++)for(int z=2;z<=9;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            for(int y=2;y<=6;y++)helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            helper.setBlock(new BlockPos(x,7,z),Blocks.GLASS_PANE.defaultBlockState());
        }
        for(int x=-1;x<=15;x++)for(int y=2;y<=7;y++){
            helper.setBlock(new BlockPos(x,y,1),Blocks.GLASS_PANE.defaultBlockState());
            helper.setBlock(new BlockPos(x,y,10),Blocks.GLASS_PANE.defaultBlockState());
        }
        for(int z=2;z<=9;z++)for(int y=2;y<=7;y++){
            helper.setBlock(new BlockPos(-1,y,z),Blocks.GLASS_PANE.defaultBlockState());
            helper.setBlock(new BlockPos(15,y,z),Blocks.GLASS_PANE.defaultBlockState());
        }
        BlockPos door=new BlockPos(6,2,4);
        BlockPos preyPosition=helper.absolutePos(new BlockPos(10,2,4));
        ServerPlayer prey=createHuntTestPlayer(helper,preyPosition);
        prey.setInvulnerable(true);
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,2,4));
        hunter.setYRot(-90.0F);
        hunter.setYHeadRot(-90.0F);
        hunter.prepare(prey);
        hunter.setTemperament(BehaviorProfile.ORDINARY);

        // First establish the exact prey position from a real clear sightline.
        // Only then close the route with the door, so the HUNT memory follows
        // the target behind the obstruction rather than a random hidden guess.
        for(int z=2;z<=9;z++)for(int y=2;y<=6;y++){
            if(z==4&&(y==2||y==3))continue;
            helper.setBlock(new BlockPos(6,y,z),Blocks.GLASS_PANE.defaultBlockState());
        }

        net.minecraft.world.level.block.DoorBlock oak=
            (net.minecraft.world.level.block.DoorBlock)Blocks.OAK_DOOR;
        net.minecraft.world.level.block.state.BlockState lower=oak.defaultBlockState()
            .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
            .setValue(net.minecraft.world.level.block.DoorBlock.FACING,Direction.EAST);
        helper.setBlock(door,lower);
        helper.setBlock(door.above(),lower.setValue(
            net.minecraft.world.level.block.DoorBlock.HALF,
            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockPos absoluteDoor=helper.absolutePos(door);
        BlockPos westPaneApproach=helper.absolutePos(new BlockPos(5,2,3));
        int sideSupport=new Surface(level).support(westPaneApproach);
        require((sideSupport&(1<<Direction.EAST.ordinal()))==0,
            "The glass pane beside the door must not provide an east-facing wall attachment for a Surface detour.");

        Surface.Route sealedRoute=new Surface(level).find(
            hunter.blockPosition(),prey.blockPosition(),false,512);
        require(!sealedRoute.reached(),
            "The closed cross-wall must make the prey unreachable to Surface without opening the door: "+
                sealedRoute.steps());

        hunter.stage(Hunter.Phase.HUNT);

        boolean[] sawShoulder={false},sawIntactShoulder={false},sawUprightShoulder={false};
        boolean[] sawPound={false},sawIntactPound={false},doorBroken={false},playerRemoved={false};
        int[] poundStarts={0},previousAction={Hunter.IDLE};
        helper.onEachTick(()->{
            int action=hunter.action();
            var state=level.getBlockState(absoluteDoor);
            boolean closedWoodenDoor=state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock&&
                !state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
            if(action==Hunter.SHOULDER){
                sawShoulder[0]=true;
                sawIntactShoulder[0]|=closedWoodenDoor;
                sawUprightShoulder[0]|=hunter.body()==Hunter.LOOM||hunter.body()==Hunter.TALL;
            }
            if(action==Hunter.POUND){
                sawPound[0]=true;
                sawIntactPound[0]|=closedWoodenDoor;
                if(previousAction[0]!=Hunter.POUND)poundStarts[0]++;
            }
            if(sawPound[0]&&state.isAir()&&level.getBlockState(absoluteDoor.above()).isAir()){
                doorBroken[0]=true;
                if(!playerRemoved[0]){
                    level.removePlayerImmediately(prey,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                    playerRemoved[0]=true;
                }
            }
            previousAction[0]=action;
        });

        helper.runAtTickTime(350,()->{
            String diagnostics="A hidden HUNT target behind a sealed wooden door must produce a head-first shoulder impact, "+
                "then staged POUND actions before the door is removed; sawShoulder="+sawShoulder[0]+
                ", sawIntactShoulder="+sawIntactShoulder[0]+", sawUprightShoulder="+sawUprightShoulder[0]+
                ", sawPound="+sawPound[0]+
                ", sawIntactPound="+sawIntactPound[0]+", poundStarts="+poundStarts[0]+
                ", doorBroken="+doorBroken[0]+", report="+hunter.report()+
                ", locomotion="+hunter.locomotionDebug()+", door="+level.getBlockState(absoluteDoor)+
                ", upper="+level.getBlockState(absoluteDoor.above())+", player="+prey.position();
            try{
                require(sawShoulder[0]&&sawIntactShoulder[0]&&sawUprightShoulder[0],
                    "The hunter must hold its upright SHOULDER launch posture against the intact door: "+diagnostics);
                require(sawPound[0]&&sawIntactPound[0]&&poundStarts[0]>=2,
                    "The shoulder contact must hand off to repeated POUND actions without instantly deleting the door: "+diagnostics);
                require(doorBroken[0],
                    "The existing staged door strikes must eventually remove both door halves: "+diagnostics);
                LOGGER.info("VORAX_GAMETEST_PASS: hunterRunsShoulderImpactBeforeStagedDoorMining");
                helper.succeed();
            }finally{
                if(!prey.isRemoved())
                    level.removePlayerImmediately(prey,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                hunter.discard();
            }
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterPickRadiusCoversEveryAnatomicalPart(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            AABB serviceRoot=hunter.getBoundingBox();
            AABB baseAnatomy=hunter.anatomyPose().worldBounds();
            float baseMargin=hunter.getPickRadius();
            AABB baseBroadPhase=serviceRoot.inflate(baseMargin);
            require(baseBroadPhase.minX<=baseAnatomy.minX&&baseBroadPhase.minY<=baseAnatomy.minY&&
                    baseBroadPhase.minZ<=baseAnatomy.minZ&&baseBroadPhase.maxX>=baseAnatomy.maxX&&
                    baseBroadPhase.maxY>=baseAnatomy.maxY&&baseBroadPhase.maxZ>=baseAnatomy.maxZ,
                "The service root may only act as a broad-phase bound when expanded to contain all normal anatomy.");

            hunter.registerProceduralAnatomyPart("runtime_remote_probe","root",
                2,2,2,new Vec3(7,0,0),new org.joml.Quaternionf(),
                true,false,124,60);
            AnatomyPose expandedPose=hunter.anatomyPose();
            AnatomyPose.DynamicPartPose probe=expandedPose.proceduralPart("runtime_remote_probe").orElseThrow();
            AABB expandedAnatomy=expandedPose.worldBounds();
            float expandedMargin=hunter.getPickRadius();
            AABB expandedBroadPhase=serviceRoot.inflate(expandedMargin);
            require(expandedMargin>baseMargin,
                "Adding a component outside the service root must grow only the derived pick broad phase.");
            require(expandedBroadPhase.minX<=expandedAnatomy.minX&&
                    expandedBroadPhase.minY<=expandedAnatomy.minY&&
                    expandedBroadPhase.minZ<=expandedAnatomy.minZ&&
                    expandedBroadPhase.maxX>=expandedAnatomy.maxX&&
                    expandedBroadPhase.maxY>=expandedAnatomy.maxY&&
                    expandedBroadPhase.maxZ>=expandedAnatomy.maxZ,
                "The expanded broad phase must contain every runtime component without changing the root box.");

            org.joml.Vector3f axis=probe.worldOrientation().transform(new org.joml.Vector3f(1,0,0));
            Vec3 direction=new Vec3(axis.x,axis.y,axis.z).normalize();
            AnatomyPose.RayHit hit=expandedPose.rayPick(
                probe.worldCenter().subtract(direction.scale(.75)),
                probe.worldCenter().add(direction.scale(.75))).orElse(null);
            require(hit!=null&&"runtime_remote_probe".equals(hit.partId()),
                "A remote dynamic component must remain independently targetable by its actual oriented mesh.");

            require(hunter.unregisterProceduralAnatomyPart("runtime_remote_probe"),
                "The broad-phase test component must unregister cleanly.");
            require(hunter.getBoundingBox().equals(serviceRoot)&&
                    Math.abs(hunter.getPickRadius()-baseMargin)<1.0e-5f,
                "Removing a runtime component must restore the derived broad phase without resizing the service root.");
            LOGGER.info("VORAX_GAMETEST_PASS: hunterPickRadiusCoversEveryAnatomicalPart");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void hunterRestoresAndReleasesAnatomicalArrowAttachments(GameTestHelper helper) {
        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(4,2,4));
        hunter.setNoAi(true);
        helper.runAtTickTime(2,()->{
            hunter.registerProceduralAnatomyPart("runtime_arrow_target","root",
                3,3,3,new Vec3(6,0,0),new org.joml.Quaternionf(),
                true,false,124,60);
            AnatomyPose pose=hunter.anatomyPose();
            AnatomyPose.DynamicPartPose part=pose.proceduralPart("runtime_arrow_target").orElseThrow();

            org.joml.Vector3f axisVector=part.worldOrientation().transform(
                new org.joml.Vector3f(1,0,0));
            Vec3 direction=new Vec3(axisVector.x,axisVector.y,axisVector.z).normalize();
            Vec3 start=part.worldCenter().subtract(direction.scale(1));
            Vec3 end=part.worldCenter().add(direction.scale(1));
            AnatomyPose.RayHit expectedHit=pose.rayPick(start,end).orElse(null);
            require(expectedHit!=null&&"runtime_arrow_target".equals(expectedHit.partId()),
                "The arrow fixture ray must resolve the isolated registered anatomical part.");

            for(int sample=0;sample<=32;sample++){
                Vec3 point=start.lerp(end,sample/32.0);
                BlockPos cell=BlockPos.containing(point);
                helper.getLevel().setBlock(cell,Blocks.AIR.defaultBlockState(),3);
            }
            net.minecraft.world.entity.projectile.Arrow arrow=helper.spawn(
                EntityType.ARROW,BlockPos.containing(start));
            arrow.setPos(start.x,start.y,start.z);
            arrow.setDeltaMovement(direction.scale(2));
            require(Encounter.clear(helper.getLevel(),start,expectedHit.point(),arrow),
                "The projectile fixture's direct anatomical ray must not be occluded by world blocks.");
            float beforeHealth=hunter.getHealth();
            require(hunter.hurt(helper.getLevel().damageSources().arrow(arrow,null),1.0F),
                "A projectile DamageSource must pass the server-side anatomical hit resolver.");
            float afterHealth=hunter.getHealth();
            String recordedPart=hunter.lastHitPartId();
            require(afterHealth<beforeHealth,
                "The accepted arrow DamageSource did not reduce health: before="+beforeHealth+
                    " after="+afterHealth+" recordedPart="+recordedPart);
            require("runtime_arrow_target".equals(recordedPart),
                "The server projectile hit must retain its exact anatomical part ID: "+recordedPart);
            require(hunter.embeddedArrowCount()==1&&arrow.isNoPhysics()&&arrow.isNoGravity()&&
                    arrow.getDeltaMovement().lengthSqr()<1.0e-10,
                "The accepted anatomical hit must attach the arrow and stop its physical simulation.");

            Vec3 originalArrowPosition=arrow.position();
            org.joml.Quaternionf inverseOriginal=new org.joml.Quaternionf(
                part.worldOrientation()).conjugate().normalize();
            org.joml.Vector3f localOffsetVector=inverseOriginal.transform(new org.joml.Vector3f(
                (float)(originalArrowPosition.x-part.worldCenter().x),
                (float)(originalArrowPosition.y-part.worldCenter().y),
                (float)(originalArrowPosition.z-part.worldCenter().z)));
            Vec3 localOffset=new Vec3(localOffsetVector.x,localOffsetVector.y,localOffsetVector.z);
            org.joml.Vector3f localDirectionVector=inverseOriginal.transform(
                new org.joml.Vector3f((float)direction.x,(float)direction.y,(float)direction.z));
            Vec3 localDirection=new Vec3(localDirectionVector.x,localDirectionVector.y,
                localDirectionVector.z).normalize();

            net.minecraft.nbt.CompoundTag saved=new net.minecraft.nbt.CompoundTag();
            hunter.addAdditionalSaveData(saved);
            AnatomicalArrowAttachments restored=new AnatomicalArrowAttachments();
            restored.load(saved);
            require(restored.size()==1,
                "Hunter NBT must restore the accepted arrow UUID, part key, local offset and direction.");

            org.joml.Quaternionf rotated=new org.joml.Quaternionf()
                .rotationY((float)Math.toRadians(37));
            hunter.updateProceduralAnatomyPart("runtime_arrow_target","root",
                3,3,3,new Vec3(6,1,0),rotated,
                true,false,124,60);
            AnatomyPose.DynamicPartPose moved=hunter.anatomyPose()
                .proceduralPart("runtime_arrow_target").orElseThrow();
            restored.tickServer(hunter,(ServerLevel)helper.getLevel());

            org.joml.Vector3f expectedOffset=moved.worldOrientation().transform(
                new org.joml.Vector3f(
                    (float)localOffset.x,(float)localOffset.y,(float)localOffset.z));
            Vec3 expectedPosition=moved.worldCenter().add(
                expectedOffset.x,expectedOffset.y,expectedOffset.z);
            org.joml.Vector3f expectedDirection=moved.worldOrientation().transform(
                new org.joml.Vector3f(
                    (float)localDirection.x,(float)localDirection.y,(float)localDirection.z)).normalize();
            Vec3 actualDirection=arrow.getViewVector(1.0F).normalize();
            require(arrow.position().distanceTo(expectedPosition)<1.0e-5,
                "A restored arrow must follow its parent's updated pose using its saved local offset.");
            require(actualDirection.dot(new Vec3(expectedDirection.x,expectedDirection.y,
                    expectedDirection.z))>.999,
                "A restored arrow must preserve its local direction through parent rotation.");

            require(hunter.unregisterProceduralAnatomyPart("runtime_arrow_target"),
                "The procedural parent must be removable while an arrow is attached.");
            restored.tickServer(hunter,(ServerLevel)helper.getLevel());
            require(restored.size()==0&&!arrow.isNoPhysics()&&!arrow.isNoGravity(),
                "Removing an attached anatomical part must release the arrow and clear its attachment.");

            LOGGER.info("VORAX_GAMETEST_PASS: hunterRestoresAndReleasesAnatomicalArrowAttachments");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", batch = "vorax.wander", timeoutTicks = 360)
    public static void hunterWandersWithoutPrey(GameTestHelper helper) {
        // Keep every possible radius-3..8 candidate inside the sealed room so
        // the random candidate sampler is testing route choice, not missing floor.
        for(int x=1;x<24;x++)for(int y=2;y<=6;y++)for(int z=1;z<24;z++)
            helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
        for(int x=0;x<=24;x++)for(int z=0;z<=24;z++){
            helper.setBlock(new BlockPos(x,1,z),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(x,7,z),Blocks.STONE.defaultBlockState());
        }
        for(int y=2;y<=6;y++)for(int i=0;i<=24;i++){
            helper.setBlock(new BlockPos(0,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(24,y,i),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,0),Blocks.STONE.defaultBlockState());
            helper.setBlock(new BlockPos(i,y,24),Blocks.STONE.defaultBlockState());
        }

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(12,2,12));
        Vec3 start=hunter.position();

        helper.runAtTickTime(300,()->{
            require(hunter.isAlive(),"A targetless Hunter must remain alive while wandering.");
            require(hunter.getTarget()==null,
                "Targetless cave wandering must not invent a combat target.");
            require(hunter.position().distanceToSqr(start)>1.0,
                "A targetless Hunter must choose and walk a cave route instead of freezing; searches="+
                    hunter.searches+", visited="+hunter.visited+", position="+hunter.position()+
                    ", start="+start);
            LOGGER.info("VORAX_GAMETEST_PASS: hunterWandersWithoutPrey");
            helper.succeed();
        });
    }


    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void gapJumpRejectsBlockedFarSideLanding(GameTestHelper helper) {
        int floorY=1;
        for(int x=0;x<=16;x++){
            for(int z=2;z<=10;z++){
                helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
                for(int y=floorY+1;y<=floorY+7;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
        }
        for(int x=4;x<=6;x++)
            for(int y=floorY-7;y<=floorY;y++)
                for(int z=2;z<=10;z++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());

        for(int y=floorY+2;y<=floorY+5;y++)
            for(int z=4;z<=8;z++)
                helper.setBlock(new BlockPos(8,y,z),Blocks.STONE.defaultBlockState());

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,floorY+1,6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        hunter.setYRot(-90.0F);
        hunter.setYHeadRot(-90.0F);
        hunter.setOnGround(true);
        BlockPos destination=helper.absolutePos(new BlockPos(16,floorY+1,6));

        helper.runAtTickTime(1,()->{
            ObstacleJump.Result attempt=ObstacleJump.findDetailed(hunter,destination);
            require(attempt.plan()==null,
                "A supported landing platform is not sufficient when the far-side approach blocks the solved head: "+
                    attempt.rejection());
            require(attempt.rejection().contains("no-head-clear-ballistic-arc-within-apex-limit"),
                "A blocked far-side landing approach must be rejected by swept head geometry, not by an unrelated fixture failure: "+
                    attempt.rejection());
            LOGGER.info("VORAX_GAMETEST_PASS: gapJumpRejectsBlockedFarSideLanding");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(templateNamespace = Vorax.ID, template = "empty", timeoutTicks = 80)
    public static void gapJumpRejectsWorldBorderCrossing(GameTestHelper helper) {
        int floorY=1;
        for(int x=0;x<=16;x++){
            for(int z=2;z<=10;z++){
                helper.setBlock(new BlockPos(x,floorY,z),Blocks.STONE.defaultBlockState());
                for(int y=floorY+1;y<=floorY+7;y++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
        }
        for(int x=4;x<=6;x++)
            for(int y=floorY-7;y<=floorY;y++)
                for(int z=2;z<=10;z++)
                    helper.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());

        Hunter hunter=helper.spawn(Vorax.TYPE.get(),new BlockPos(3,floorY+1,6));
        hunter.setNoAi(true);
        hunter.setNoGravity(true);
        hunter.setYRot(-90.0F);
        hunter.setYHeadRot(-90.0F);
        hunter.setOnGround(true);
        BlockPos destination=helper.absolutePos(new BlockPos(16,floorY+1,6));

        net.minecraft.world.level.border.WorldBorder border=helper.getLevel().getWorldBorder();
        double oldCenterX=border.getCenterX();
        double oldCenterZ=border.getCenterZ();
        double oldSize=border.getSize();
        try{
            border.setCenter(hunter.getX(),hunter.getZ());
            border.setSize(3.0);
            ObstacleJump.Result attempt=ObstacleJump.findDetailed(hunter,destination);
            require(attempt.plan()==null,
                "An open gap whose scan crosses the world border must never receive a ballistic plan: "+
                    attempt.plan());
            require(attempt.rejection().contains("gap-scan-enters-unloaded-or-out-of-bounds-area"),
                "The planner must identify the world-border interval as unavailable support geometry: "+
                    attempt.rejection());
            LOGGER.info("VORAX_GAMETEST_PASS: gapJumpRejectsWorldBorderCrossing");
        }finally{
            border.setCenter(oldCenterX,oldCenterZ);
            border.setSize(oldSize);
        }
        helper.succeed();
    }
}
