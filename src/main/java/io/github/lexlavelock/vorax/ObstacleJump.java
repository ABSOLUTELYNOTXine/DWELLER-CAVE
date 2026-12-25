package io.github.lexlavelock.vorax;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative ballistic plan for crossing one continuous, unsupported
 * floor gap. The gap is measured between the actual support boundaries along
 * the intended travel line, not by the distance to an obstacle.
 */
record ObstacleJump(
    Vec3 start,
    Vec3 end,
    BlockPos takeoffEdge,
    BlockPos landingCell,
    double gapWidth,
    Vec3 launchVelocity,
    double apex
) {
    static final double GRAVITY = .08;
    private static final double MIN_GAP_WIDTH = 2.0;
    private static final double MAX_GAP_WIDTH = 9.0;
    private static final double MAX_TAKEOFF_DISTANCE = 1.35;
    private static final double LANDING_MARGIN = .55;
    private static final double MAX_HORIZONTAL_SPEED = .90;
    private static final double MAX_APEX = 1.60;
    private static final double MIN_APEX = .55;
    private static final double SAMPLE_STEP = .125;
    private static final int BOUNDARY_STEPS = 24;
    private static final int LANDING_FOOTPRINT_SUBDIVISIONS = 4;

    private record Support(boolean loaded, double surfaceY) {
        boolean onLevel(double referenceY) {
            return loaded && Double.isFinite(surfaceY) &&
                surfaceY >= referenceY - .45 && surfaceY <= referenceY + .35;
        }
    }

    record Result(ObstacleJump plan, String rejection) {}
    private record ArcCheck(boolean clear,double blockedAt,
                            AnatomyCollision.Contact contact,String condition,
                            double apex) {}

    double flightTime() {
        double discriminant = launchVelocity.y * launchVelocity.y -
            2.0 * GRAVITY * (end.y - start.y);
        if (discriminant < 0) return Double.NaN;
        return (launchVelocity.y + Math.sqrt(discriminant)) / GRAVITY;
    }

    Vec3 at(double ticks) {
        double time = Math.max(0, ticks);
        return start.add(
            launchVelocity.x * time,
            launchVelocity.y * time - .5 * GRAVITY * time * time,
            launchVelocity.z * time
        );
    }

    static ObstacleJump find(Hunter hunter, BlockPos target) {
        return findDetailed(hunter, target).plan();
    }

    static Result findDetailed(Hunter hunter, BlockPos target) {
        if (hunter == null || target == null) return reject("missing-hunter-or-target");

        Vec3 start = hunter.position();
        Vec3 destination = Vec3.atCenterOf(target);
        Vec3 direction = destination.subtract(start).multiply(1, 0, 1);
        double routeDistance = direction.horizontalDistance();
        if (routeDistance < 2.0 || routeDistance > 48.0)
            return reject("route-distance-outside-gap-search-range");
        direction = direction.normalize();

        if (!hunter.headAlignedForJump(destination))
            return reject("head-not-aligned-with-gap");
        if (!hunter.hasSupportAtAnchor())
            return reject("takeoff-anchor-not-supported");

        Support initial = supportAt(hunter, start, start.y);
        if (!initial.onLevel(start.y) || Math.abs(initial.surfaceY - start.y) > .075)
            return reject("takeoff-surface-not-continuous");

        double scanLimit = Math.min(routeDistance,
            MAX_TAKEOFF_DISTANCE + MAX_GAP_WIDTH + LANDING_MARGIN + .25);
        double previousDistance = 0;
        double gapStart = Double.NaN;
        double gapEnd = Double.NaN;
        boolean insideGap = false;

        for (double distance = SAMPLE_STEP; distance <= scanLimit + 1.0e-7;
             distance += SAMPLE_STEP) {
            Vec3 point = start.add(direction.scale(distance));
            Support support = supportAt(hunter, point, start.y);
            if (!support.loaded) return reject("gap-scan-enters-unloaded-or-out-of-bounds-area");
            boolean supported = support.onLevel(start.y);

            if (!insideGap) {
                if (supported) {
                    previousDistance = distance;
                    continue;
                }
                gapStart = boundary(hunter, start, direction, previousDistance,
                    distance, start.y, true);
                if (!Double.isFinite(gapStart)) return reject("takeoff-edge-could-not-be-resolved");
                if (gapStart > MAX_TAKEOFF_DISTANCE)
                    return reject("gap-is-not-yet-at-the-takeoff-edge");
                insideGap = true;
            } else if (supported) {
                gapEnd = boundary(hunter, start, direction, previousDistance,
                    distance, start.y, false);
                if (!Double.isFinite(gapEnd)) return reject("landing-edge-could-not-be-resolved");
                break;
            }

            previousDistance = distance;
        }

        if (!Double.isFinite(gapStart) || !Double.isFinite(gapEnd))
            return reject("no-complete-open-gap-found: start=" + gapStart +
                ", end=" + gapEnd + ", scanned=" + previousDistance +
                ", limit=" + scanLimit + ", route=" + routeDistance);

        double gapWidth = gapEnd - gapStart;
        if (gapWidth < MIN_GAP_WIDTH)
            return reject("gap-narrower-than-two-blocks: " + gapWidth);
        if (gapWidth > MAX_GAP_WIDTH)
            return reject("gap-wider-than-nine-blocks: " + gapWidth);

        double landingDistance = gapEnd + LANDING_MARGIN;
        if (routeDistance < landingDistance + .20)
            return reject("destination-does-not-reach-the-far-landing-platform");

        Vec3 forward = direction;
        Vec3 lateral = new Vec3(-direction.z, 0, direction.x);
        Vec3 landingPoint = start.add(forward.scale(landingDistance));
        Support landingSupport = supportAt(hunter, landingPoint, start.y);
        if (!landingSupport.onLevel(start.y))
            return reject("landing-center-has-no-supported-floor");

        double landingY = landingSupport.surfaceY;
        double landingHalfWidth = landingFootprintRadius(hunter);
        for (int forwardIndex = 0; forwardIndex <= LANDING_FOOTPRINT_SUBDIVISIONS; forwardIndex++) {
            double forwardOffset = -landingHalfWidth +
                2.0 * landingHalfWidth * forwardIndex / LANDING_FOOTPRINT_SUBDIVISIONS;
            for (int lateralIndex = 0; lateralIndex <= LANDING_FOOTPRINT_SUBDIVISIONS; lateralIndex++) {
                double lateralOffset = -landingHalfWidth +
                    2.0 * landingHalfWidth * lateralIndex / LANDING_FOOTPRINT_SUBDIVISIONS;
                Vec3 sample = landingPoint
                    .add(forward.scale(forwardOffset))
                    .add(lateral.scale(lateralOffset));
                Support foot = supportAt(hunter, sample, start.y);
                if (!foot.onLevel(start.y) || Math.abs(foot.surfaceY - landingY) > .10)
                    return reject("landing-platform-does-not-support-the-full-footprint");
            }
        }

        Vec3 finish = new Vec3(landingPoint.x, landingY, landingPoint.z);
        Vec3 displacement = finish.subtract(start);
        double horizontalDistance = displacement.horizontalDistance();
        double verticalDelta = finish.y - start.y;
        if (verticalDelta < -.45 || verticalDelta > .35)
            return reject("landing-height-outside-safe-gap-range");

        boolean ballisticRangeAvailable = false;
        ArcCheck closestClearance=null;
        BlockPos takeoffCell = BlockPos.containing(start.add(direction.scale(gapStart)));
        BlockPos landingCell = BlockPos.containing(finish.x, finish.y - 1.0e-4, finish.z);

        // Do not reject the gap because the lowest speed-valid arc clips a ledge.
        // Search the bounded physical arc range and choose the first trajectory
        // whose complete swept head geometry is clear.
        for (double candidate = MIN_APEX; candidate <= MAX_APEX + 1.0e-7;
             candidate += .05) {
            if (candidate <= verticalDelta + .08) continue;
            double verticalVelocity = Math.sqrt(2.0 * GRAVITY * candidate);
            double discriminant = verticalVelocity * verticalVelocity -
                2.0 * GRAVITY * verticalDelta;
            if (discriminant < 0) continue;
            double flightTime = (verticalVelocity + Math.sqrt(discriminant)) / GRAVITY;
            if (!Double.isFinite(flightTime) || flightTime < 3.0 || flightTime > 24.0)
                continue;
            if (horizontalDistance / flightTime > MAX_HORIZONTAL_SPEED) continue;
            ballisticRangeAvailable = true;

            Vec3 horizontalVelocity = displacement.multiply(1, 0, 1).scale(1.0 / flightTime);
            Vec3 launchVelocity = horizontalVelocity.add(0, verticalVelocity, 0);
            ObstacleJump plan = new ObstacleJump(
                start, finish, takeoffCell.immutable(), landingCell.immutable(),
                gapWidth, launchVelocity, candidate
            );
            ArcCheck clearance=clearArc(hunter,plan,flightTime,candidate);
            if(clearance.clear())
                return new Result(plan, "accepted-gap-width-" + gapWidth +
                    "-apex-" + candidate);
            if(closestClearance==null||clearance.blockedAt()>closestClearance.blockedAt())
                closestClearance=clearance;
        }

        if (!ballisticRangeAvailable)
            return reject("gap-exceeds-bounded-jump-range");
        if(closestClearance==null)
            return reject("no-head-clear-ballistic-arc-within-apex-limit:no-candidate-tested");
        AnatomyCollision.Contact contact=closestClearance.contact();
        String blocker=contact==null?"none":
            contact.partId()+":"+contact.obstacle();
        return reject("no-head-clear-ballistic-arc-within-apex-limit" +
            ":best-apex="+closestClearance.apex()+
            ":blocked-at-tick="+closestClearance.blockedAt()+
            ":condition="+closestClearance.condition()+
            ":blocker="+blocker);
    }

    static double landingFootprintRadius(Hunter hunter) {
        if (hunter == null) throw new IllegalArgumentException("Missing Hunter landing footprint");
        double width = hunter.getBbWidth();
        if (!Double.isFinite(width) || width <= 0)
            throw new IllegalStateException("Hunter has an invalid landing footprint width: " + width);
        return width * .5;
    }

    private static Support supportAt(Hunter hunter, Vec3 point, double referenceY) {
        BlockPos column = BlockPos.containing(point.x, referenceY, point.z);
        if (!hunter.level().isInWorldBounds(column) ||
            !hunter.level().hasChunkAt(column) ||
            !hunter.level().getWorldBorder().isWithinBounds(column)) {
            return new Support(false, Double.NaN);
        }
        double surface = hunter.supportingSurfaceY(point.x, point.z, referenceY + .10);
        return new Support(true, surface);
    }

    private static double boundary(Hunter hunter, Vec3 origin, Vec3 direction,
                                   double low, double high, double referenceY,
                                   boolean lowIsSupported) {
        for (int step = 0; step < BOUNDARY_STEPS; step++) {
            double middle = (low + high) * .5;
            Support support = supportAt(hunter, origin.add(direction.scale(middle)), referenceY);
            if (!support.loaded) return Double.NaN;
            if (support.onLevel(referenceY) == lowIsSupported) low = middle;
            else high = middle;
        }
        return (low + high) * .5;
    }

    private static ArcCheck clearArc(Hunter hunter,ObstacleJump plan,double flightTime,
                                      double apex){
        Vec3 previous=plan.at(0);
        double previousTime=0;
        AnatomyPose base=hunter.bodyPose().anatomy();
        for(double time=.25;time<flightTime;time+=.25){
            Vec3 next=plan.at(time);
            AnatomyPose start=base.translated(previous.subtract(hunter.position()));
            AnatomyPose end=base.translated(next.subtract(hunter.position()));
            if(!clear(hunter,previous,next)){
                AnatomyCollision.Contact contact=AnatomyCollision.firstHeadContact(
                    hunter.level(),hunter,start,end);
                return new ArcCheck(false,time,contact,
                    contact==null?"fluid-border-or-unloaded":"head-geometry-contact",apex);
            }
            previous=next;
            previousTime=time;
        }
        AnatomyPose start=base.translated(previous.subtract(hunter.position()));
        AnatomyPose end=base.translated(plan.end().subtract(hunter.position()));
        if(!clear(hunter,previous,plan.end())){
            AnatomyCollision.Contact contact=AnatomyCollision.firstHeadContact(
                hunter.level(),hunter,start,end);
            return new ArcCheck(false,flightTime,contact,
                contact==null?"fluid-border-or-unloaded":"head-geometry-contact",apex);
        }
        return new ArcCheck(true,flightTime,null,"clear",apex);
    }

    private static Result reject(String reason) {
        return new Result(null, reason);
    }

    static boolean clear(Hunter hunter, Vec3 from, Vec3 to) {
        if (hunter == null || from == null || to == null) return false;
        AnatomyPose startPose = hunter.bodyPose().anatomy()
            .translated(from.subtract(hunter.position()));
        return AnatomyCollision.headPathClearForMovement(
            hunter.level(), hunter, startPose, to.subtract(from)
        );
    }
}
