package com.classicfoo.scanner;

/** Never discard even a tiny coloured annotation; check all pixels, not a sample. */
final class CompactMath {
    static boolean neutral(int argb) {
        return (argb>>>24)==255 && ((argb>>16)&255)==((argb>>8)&255) && ((argb>>16)&255)==(argb&255);
    }
    static final class Fidelity {
        long total, error;
        boolean valid=true;
        void add(int before,int after) {
            if (!neutral(before) || !neutral(after)) {valid=false;return;}
            int a=before&255,b=after&255,d=Math.abs(a-b);
            ++total;error+=d;
            // Bound local damage, including low contrast lettering, not merely average error.
            if(d>30 || (a<=230 && b>=250)) valid=false;
        }
        boolean acceptable(){return valid && total>0 && error<=total;}
    }
}
