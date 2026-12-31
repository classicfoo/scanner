package com.classicfoo.scanner;
import java.util.*;
class ShadowCleanerTest {
    static void ck(boolean pass,String label){if(!pass)throw new AssertionError(label);}
    public static void main(String[] args){
        int w=400,h=500;int[] p=new int[w*h];int[] expected=new int[p.length];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int b=(x<175?125:235)-y/15;int i=y*w+x;expected[i]=b;
            // Letter-like dark strokes and faint pencil, with original contrast
            if(y%30==10&&x>25&&x<w-25)p[i]=b/5;
            else if(y%30==15&&x>25&&x<w-25)p[i]=b*85/100;
            else p[i]=b;
        }
        int[] bg=ShadowCleaner.background(p,w,h);
        double error=0;int count=0;
        for(int y=10;y<h-10;y++)for(int x=10;x<w-10;x++){
            int i=y*w+x;error+=Math.abs(bg[i]-expected[i]);count++;
            int v=ShadowCleaner.clean(p[i],bg[i]);
            if(p[i]==expected[i])ck(v>=240,"paper whitened");
            else if(p[i]<expected[i]/2)ck(v<90,"dark ink preserved");
            else ck(v<235&&v>175,"faint ink preserved");
        }
        System.out.printf(Locale.US,"Mean background error %.2f levels%n",error/count);
        ck(error/count<3,"background accuracy");
        ck(ShadowCleaner.localBackground(125,125,235,125,235,.5f,.5f)==125,"sharp shadow edge");
        ck(ShadowCleaner.localBackground(235,125,235,125,235,.5f,.5f)==235,"bright edge");
        ck(ShadowCleaner.clean(10,20)==10,"underexposed fallback");
        System.out.println("Shadow, sharp boundary and ink preservation tests passed");
    }
}
