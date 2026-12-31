package com.classicfoo.scanner;

/** Estimate illumination separately from ink using grayscale morphological closing.
 * No thresholding, synthesis or replacement of text. */
final class ShadowCleaner {
    static int[] background(int[] gray,int w,int h){
        if(gray.length!=w*h||w<1||h<1)throw new IllegalArgumentException("Invalid illumination map");
        int radius=Math.max(2,Math.min(12,Math.round(Math.min(w,h)*.018f)));
        int[] a=new int[gray.length],b=new int[gray.length];
        pass(gray,a,w,h,radius,true,true);
        pass(a,b,w,h,radius,false,true);
        pass(b,a,w,h,radius,true,false);
        pass(a,b,w,h,radius,false,false);
        return b;
    }
    // Sliding-window max/min, including clamped borders; linear work.
    private static void pass(int[] src,int[] dst,int w,int h,int r,boolean horizontal,boolean max){
        int n=horizontal?w:h,lines=horizontal?h:w;
        int[] q=new int[n+2*r+1],value=new int[q.length];
        for(int line=0;line<lines;line++){
            int head=0,tail=0;
            for(int i=-r;i<n+r;i++){
                int j=Math.max(0,Math.min(n-1,i));
                int v=src[horizontal?line*w+j:j*w+line];
                while(tail>head&&(max?value[tail-1]<=v:value[tail-1]>=v))tail--;
                q[tail]=i;value[tail++]=v;
                while(head<tail&&q[head]<i-2*r)head++;
                int out=i-r;
                if(out>=0&&out<n)dst[horizontal?line*w+out:out*w+line]=value[head];
            }
        }
    }
    static int localBackground(int g,int a,int b,int c,int d,float fx,float fy){
        float top=a*(1-fx)+b*fx,bot=c*(1-fx)+d*fx;
        int mixed=Math.round(top*(1-fy)+bot*fy);
        int lo=Math.min(Math.min(a,b),Math.min(c,d)),hi=Math.max(Math.max(a,b),Math.max(c,d));
        // At a sharp lighting boundary, select the nearby paper tone when the
        // original pixel is itself close to that tone. Don't choose it for dark ink.
        if(hi-lo>28){
            if(Math.abs(g-lo)<=12&&Math.abs(g-lo)<Math.abs(g-hi))return lo;
            if(Math.abs(g-hi)<=12)return hi;
        }
        return mixed;
    }
    static int clean(int g,int background){
        if(background<40)return g; // too little signal: don't amplify noise aggressively
        // Divide by estimated illumination; keep continuous tones and faint ink.
        double normalized=255.0*g/Math.max(1,background);
        return Math.max(0,Math.min(255,(int)Math.round(normalized)));
    }
}
