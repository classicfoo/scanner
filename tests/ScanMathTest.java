package com.classicfoo.scanner;
import java.util.Arrays;
class ScanMathTest {static void check(boolean ok){if(!ok)throw new AssertionError();}public static void main(String[] x){
check(ScanMath.valid(ScanMath.full()));check(!ScanMath.valid(new float[]{0,0,1,1,1,0,0,1}));check(!ScanMath.valid(new float[]{0,0,0,0,1,1,0,1}));
check(Arrays.equals(ScanMath.target(ScanMath.full(),2400,3200,3500),new int[]{2400,3200}));check(Arrays.equals(ScanMath.target(ScanMath.full(),4000,6000,3000),new int[]{2000,3000}));
int[] p=new int[200*200];Arrays.fill(p,45);for(int y=25;y<175;y++)for(int z=35;z<165;z++)p[y*200+z]=235;
float[] c=ScanMath.detect(p,200,200);check(ScanMath.valid(c));check(c[0]>.10&&c[0]<.25&&c[1]>.04&&c[1]<.18);check(c[4]>.76&&c[5]>.82);check(Arrays.equals(ScanMath.detect(new int[100],10,10),ScanMath.full()));
check(ScanMath.clean(15,190)<30);check(ScanMath.clean(180,190)>180);check(ScanMath.clean(45,50)==45);System.out.println("12 scanner geometry and cleanup tests passed");}}
