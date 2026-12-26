package io.github.lexlavelock.vorax;

/** Deterministic bounds for the alternating two-hand ledge pull. */
public final class MantleCheck {
    private MantleCheck(){}

    public static void main(String[] args){
        require(Mantle.across(0)==0&&Mantle.rise(0)==0,"The pull starts at the wall anchor.");
        require(Mantle.across(Mantle.ACROSS)==1&&Mantle.rise(Mantle.ACROSS)==1,
            "The hands and hips reach the upper tread together.");
        require(Mantle.FIRST<Mantle.SECOND&&Mantle.SECOND<Mantle.DRIVE
            &&Mantle.DRIVE<Mantle.CLEAR&&Mantle.CLEAR<Mantle.KNEE
            &&Mantle.KNEE<Mantle.HEEL&&Mantle.HEEL<Mantle.RELEASE
            &&Mantle.RELEASE<Mantle.FINISH,
            "The leading hand, second catch, body rise and recovery stay ordered.");
        float previousAcross=0,previousRise=0;
        for(int tick=0;tick<=Mantle.FINISH;tick++){
            float across=Mantle.across(tick),rise=Mantle.rise(tick);
            require(across>=previousAcross-1e-6&&rise>=previousRise-1e-6,
                "The mantle trajectory never reverses at tick "+tick);
            require(across>=0&&across<=1&&rise>=0&&rise<=1,
                "The mantle trajectory stays within the checked lip at tick "+tick);
            require(Mantle.pull(tick)>=0&&Mantle.pull(tick)<=1
                &&Mantle.load(tick)>=0&&Mantle.load(tick)<=1
                &&Mantle.push(tick)>=0&&Mantle.push(tick)<=1,
                "Each load phase remains normalized at tick "+tick);
            previousAcross=across;previousRise=rise;
        }
        require(Mantle.reachTime(0,true)==0&&Mantle.reachTime(Mantle.FIRST,false)==0
            &&Mantle.reachTime(Mantle.SECOND,true)==1,
            "The second hand does not leave before the first hand catches.");
        require(Mantle.palm(Mantle.KNEE+1,true)>0
            &&Mantle.palm(Mantle.KNEE+5,true)==0
            &&Mantle.palm(Mantle.RELEASE+4,false)==0,
            "The leading hand stays loaded through the knee transfer, then both hands release.");
        for(float phase=0;phase<1;phase+=.01f){
            double drive=Mantle.drive(phase);
            require(drive>=.71f&&drive<=1.30f,
                "Vertical wall pace remains inside its movement envelope.");
        }
        System.out.println("PASS alternating mantle timing, monotonic path and recovery bounds");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
