package io.github.lexlavelock.vorax;

/** Deterministic boundary checks for the supported-depth rule used by Wading. */
public final class WadingCheck {
    private WadingCheck(){}

    public static void main(String[] args){
        require(Wading.supportedDepth(1,1),"A full source over a full block is a ford.");
        require(Wading.supportedDepth(.5,.5),"A half-height fluid over a half tread is a ford.");
        require(Wading.supportedDepth(.5005,.5),"The collision epsilon must tolerate sub-millimetre rounding.");
        require(!Wading.supportedDepth(.502,.5),"Fluid above the tread is too deep.");
        require(!Wading.supportedDepth(.1,0),"Water without a supporting tread is not a ford.");
        System.out.println("PASS shallow-water tread thresholds");
    }

    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
}
