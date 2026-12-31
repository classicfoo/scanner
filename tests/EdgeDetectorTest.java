package com.classicfoo.scanner;
import java.util.*;

class EdgeDetectorTest {
    static final int W=380,H=480;
    static boolean inside(double x,double y,double[] c){
        for(int i=0;i<4;i++){int j=(i+1)%4;if((c[2*j]-c[2*i])*(y-c[2*i+1])-(c[2*j+1]-c[2*i+1])*(x-c[2*i])<0)return false;}return true;
    }
    static int[] scene(double[] c,int paper,int table,int shadows,boolean clutter,long seed){
        Random r=new Random(seed);int[] p=new int[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int v=table;
            if(clutter){
                v+=(int)(10*Math.sin(x*.16)+8*Math.sin(y*.09));
                if(x<45&&y>85&&y<310)v=245;
                if(y>425&&x>260)v=225;
                if(Math.abs(y-.12*x-25)<2)v=35;
            }
            if(inside(x,y,c)){
                v=paper-(int)(shadows*(.5+.5*Math.sin(x*.012+y*.015)));
                // Simulated dense printed text, interrupted lines inside the page.
                if(inside(x-16,y,c)&&inside(x+16,y,c)&&inside(x,y-20,c)&&inside(x,y+20,c)&&y%19<3&&x%23<16)v=Math.max(20,v-125);
            }
            p[y*W+x]=Math.max(0,Math.min(255,v+r.nextInt(9)-4));
        }
        return p;
    }
    static void test(String label,double[] c,int paper,int table,int shadow,boolean clutter,double tolerance){
        long t=System.nanoTime();float[] r=ScanMath.detect(scene(c,paper,table,shadow,clutter,42),W,H);
        double max=0;for(int i=0;i<4;i++)max=Math.max(max,Math.hypot(r[2*i]*(W-1)-c[2*i],r[2*i+1]*(H-1)-c[2*i+1]));
        System.out.printf(Locale.US,"%s: max corner error %.2f px, %.0f ms %s%n",label,max,(System.nanoTime()-t)/1e6,Arrays.toString(r));
        if(max>tolerance)throw new AssertionError(label+" max error "+max);
    }
    public static void main(String[] args){
        double[] skew={52,48,330,70,300,420,75,435};
        test("perspective",skew,235,55,0,false,4);
        test("shadow and clutter",skew,235,65,110,true,7);
        test("low contrast",skew,158,125,10,false,5);
        test("dark paper",skew,65,210,0,false,5);
        test("rotated",new double[]{115,39,351,150,244,443,23,325},235,70,65,true,6);
        test("near frame",new double[]{7,10,371,23,366,462,18,473},230,85,20,false,5);
        float[] rough={.138f,.095f,.875f,.145f,.795f,.883f,.194f,.913f};
        float[] fine=EdgeDetector.refineHighResolution(scene(skew,235,60,80,true,77),W,H,rough);
        double error=0;for(int i=0;i<4;i++)error=Math.max(error,Math.hypot(fine[i*2]*(W-1)-skew[i*2],fine[i*2+1]*(H-1)-skew[i*2+1]));
        System.out.println("Refined corners max error "+error+" "+Arrays.toString(fine));
        if(error>4)throw new AssertionError("High resolution refinement");
        int[] blank=new int[W*H];Arrays.fill(blank,175);
        if(!Arrays.equals(ScanMath.detect(blank,W,H),ScanMath.full()))throw new AssertionError("blank fallback");
        Random r=new Random(7);for(int i=0;i<blank.length;i++)blank[i]=130+r.nextInt(11)-5;
        if(!Arrays.equals(ScanMath.detect(blank,W,H),ScanMath.full()))throw new AssertionError("noise fallback");
        System.out.println("9 document boundary tests passed");
    }
}
