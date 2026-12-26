package io.github.lexlavelock.vorax;

import net.minecraft.world.phys.Vec3;

/** Deterministic checks for recognizing a mining cadence and one bounded silence pause. */
public final class WorkRhythmCheck {
    private WorkRhythmCheck(){}

    public static void main(String[] args){
        Vec3 site=new Vec3(4,8,12);
        WorkRhythm rhythm=new WorkRhythm();
        require(rhythm.listeningTime(100,site)==0,"A single mining impact is not a rhythm.");
        rhythm.breakHeard(100,site);
        rhythm.breakHeard(120,site.add(.5,0,0));
        require(!rhythm.missedBeat(143),"Two impacts are not enough to establish a cadence.");
        rhythm.breakHeard(140,site.add(1,0,0));
        require(rhythm.working(140,site.add(1,0,0)),
            "A repeated mining cadence remains tied to its witnessed work site.");
        require(!rhythm.working(140,site.add(7,0,0)),
            "A distant point cannot inherit the miner's cadence.");
        require(rhythm.approachSpeed(140)>0&&rhythm.approachSpeed(149)>0&&
            rhythm.approachSpeed(150)==0,
            "Movement is available only during the bounded post-impact step window.");
        require(!rhythm.missedBeat(162),"The expected third interval must elapse before listening.");
        require(rhythm.missedBeat(163),"Three evenly spaced impacts establish a missed beat.");
        require(rhythm.listeningTime(163,site.add(1,0,0))==45,
            "The next listening window uses the measured 20-tick cadence.");
        require(rhythm.listeningTime(163,site.add(7,0,0))==0,
            "A pause cannot be assigned to a different work site.");

        long last=rhythm.lastImpact();
        rhythm.breakHeard(141,site.add(1,0,0));
        rhythm.breakHeard(142,site.add(1,0,0));
        require(rhythm.lastImpact()==last,"Duplicate and near-simultaneous block impacts are ignored.");

        rhythm.breakHeard(180,site.add(1.5,0,0));
        require(rhythm.lastImpact()==180&&!rhythm.missedBeat(181)&&
            rhythm.working(181,site.add(1.5,0,0))&&rhythm.approachSpeed(181)>0,
            "A fresh strike resumes both work recognition and the short approach window.");
        require(rhythm.listeningTime(181,site)==0,
            "An active rhythm cannot trigger a silence pause.");

        WorkRhythm changedSite=new WorkRhythm();
        changedSite.breakHeard(10,site);
        changedSite.breakHeard(20,site.add(1,0,0));
        changedSite.breakHeard(30,site.add(15,0,0));
        require(!changedSite.missedBeat(60),
            "Mining in a different area starts a new cadence instead of inheriting the old one.");

        WorkRhythm shortBeat=new WorkRhythm();
        shortBeat.breakHeard(10,site);
        shortBeat.breakHeard(15,site);
        shortBeat.breakHeard(20,site);
        require(shortBeat.listeningTime(28,site)>0&&shortBeat.listeningTime(28,site)<=26,
            "Short mining intervals still receive a bounded minimum grace window.");

        WorkRhythm longBeat=new WorkRhythm();
        longBeat.breakHeard(10,site);
        longBeat.breakHeard(40,site);
        longBeat.breakHeard(70,site);
        require(longBeat.listeningTime(103,site)>0&&longBeat.listeningTime(103,site)<=52,
            "Slow mining intervals cannot create an unbounded pause.");

        rhythm.clear();
        require(rhythm.lastImpact()==-1&&rhythm.listeningTime(1000,site)==0,
            "Forgetting work clears every cadence and deadline.");
        System.out.println("PASS mining cadence, missed beat and bounded listening window");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
