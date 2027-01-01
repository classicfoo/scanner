package com.classicfoo.scanner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;

/** Builds actual export files locally so the UI can display exact sizes and reuse those bytes. */
final class ExportRaster implements AutoCloseable {
    static final int COLOUR=0,GRAYSCALE=1,BLACK_WHITE=2;
    final File[][] images;
    final File[] pdfs;
    private final File directory;
    private ExportRaster(File directory,int count){
        this.directory=directory;images=new File[3][count];pdfs=new File[3];
    }
    public static ExportRaster prepare(File[] pages,File cacheDir)throws IOException{
        if(pages.length==0)throw new IOException("No pages");
        File temp=new File(cacheDir,"export-"+UUID.randomUUID());
        if(!temp.mkdir())throw new IOException("Could not create export cache");
        ExportRaster result=new ExportRaster(temp,pages.length);
        GrayRaster[][] rasters=new GrayRaster[2][pages.length];
        boolean success=false;
        try{
            // Colour is an exact copy, not a second lossy JPEG compression.
            for(int p=0;p<pages.length;p++){
                result.images[COLOUR][p]=new File(temp,"colour-"+p+".jpg");
                BatchStore.copy(pages[p],result.images[COLOUR][p]);
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;Bitmap b=BitmapFactory.decodeFile(pages[p].getPath(),opts);
                if(b==null)throw new IOException("Cannot read scan");
                try{
                    int w=b.getWidth(),h=b.getHeight();
                    GrayRaster gray=rasters[0][p]=new GrayRaster(temp,w,h,8);
                    GrayRaster mono=rasters[1][p]=new GrayRaster(temp,w,h,1);
                    int[] argb=new int[w];byte[] gr=new byte[w],bw=new byte[(w+7)/8];
                    for(int y=0;y<h;y++){
                        b.getPixels(argb,0,w,0,y,w,1);
                        GrayRaster.fromArgb(argb,gr,bw,225);
                        gray.row(gr);mono.row(bw);
                        for(int x=0;x<w;x++){int l=gr[x]&255;argb[x]=0xff000000|(l<<16)|(l<<8)|l;}
                        b.setPixels(argb,0,w,0,y,w,1);
                    }
                    result.images[GRAYSCALE][p]=new File(temp,"grayscale-"+p+".png");
                    result.images[BLACK_WHITE][p]=new File(temp,"black-white-"+p+".png");
                    gray.png(result.images[GRAYSCALE][p]);mono.png(result.images[BLACK_WHITE][p]);
                    File jpeg=new File(temp,"grayscale-"+p+".jpg");
                    for(int quality:new int[]{88,94}){
                        try(OutputStream out=new FileOutputStream(jpeg)){if(!b.compress(Bitmap.CompressFormat.JPEG,quality,out))throw new IOException("Could not compress grayscale page");}
                        if(jpeg.length()>=result.images[GRAYSCALE][p].length())continue;
                        Bitmap check=BitmapFactory.decodeFile(jpeg.getPath());if(check==null)continue;
                        boolean accepted=false;
                        try{
                            if(check.getWidth()!=w||check.getHeight()!=h)continue;
                            CompactMath.Fidelity fidelity=new CompactMath.Fidelity();int[] after=new int[w];
                            for(int y=0;y<h&&fidelity.valid;y++){
                                b.getPixels(argb,0,w,0,y,w,1);check.getPixels(after,0,w,0,y,w,1);
                                for(int x=0;x<w;x++)fidelity.add(argb[x],after[x]);
                            }
                            accepted=fidelity.acceptable();
                        }finally{check.recycle();}
                        if(accepted){result.images[GRAYSCALE][p].delete();result.images[GRAYSCALE][p]=jpeg;break;}
                    }
                    if(!result.images[GRAYSCALE][p].equals(jpeg))jpeg.delete();
                }finally{b.recycle();}
            }
            result.pdfs[COLOUR]=new File(temp,"colour.pdf");CompactPdf.write(result.images[COLOUR],result.pdfs[COLOUR]);
            result.pdfs[GRAYSCALE]=new File(temp,"grayscale.pdf");GrayRaster.pdf(rasters[0],result.images[GRAYSCALE],result.pdfs[GRAYSCALE]);
            result.pdfs[BLACK_WHITE]=new File(temp,"black-white.pdf");GrayRaster.pdf(rasters[1],result.pdfs[BLACK_WHITE]);
            success=true;return result;
        }finally{
            for(GrayRaster[] mode:rasters)for(GrayRaster r:mode)if(r!=null)r.close();
            if(!success)result.close();
        }
    }
    long imageBytes(int mode){long n=0;for(File f:images[mode])n+=f.length();return n;}
    long pdfBytes(int mode){return pdfs[mode].length();}
    @Override public void close(){BatchStore.remove(directory);}
}
