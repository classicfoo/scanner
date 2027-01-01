package com.classicfoo.scanner;
import android.graphics.*;
import java.io.*;
import java.util.*;

/** Optional local export only. All page/source files remain byte-for-byte intact. */
final class CompactScan implements AutoCloseable {
    private final List<File> temporary=new ArrayList<>();
    File[] prepare(File[] pages,File directory,boolean compact)throws IOException {
        if(!compact)return pages;
        File[] result=pages.clone();
        for(int i=0;i<pages.length;i++)result[i]=compress(pages[i],directory);
        return result;
    }
    private File compress(File source,File directory)throws IOException {
        Bitmap original=BitmapFactory.decodeFile(source.getPath());
        if(original==null)throw new IOException("Invalid page");
        File candidate=null;
        try{
            int width=original.getWidth(),height=original.getHeight();
            int[] a=new int[width],b=new int[width];
            for(int y=0;y<height;y++){
                original.getPixels(a,0,width,0,y,width,1);
                for(int pixel:a)if(!CompactMath.neutral(pixel))return source;
            }
            candidate=File.createTempFile("compact-",".jpg",directory);
            temporary.add(candidate);
            // Try strong compression first, then retain a higher quality copy if required.
            for(int quality:new int[]{85,90,94}){
                try(FileOutputStream out=new FileOutputStream(candidate)){
                    if(!original.compress(Bitmap.CompressFormat.JPEG,quality,out))throw new IOException("Compression failed");
                }
                if(candidate.length()>=source.length())continue;
                Bitmap test=BitmapFactory.decodeFile(candidate.getPath());
                if(test==null)continue;
                try{
                    if(test.getWidth()!=width||test.getHeight()!=height)continue;
                    CompactMath.Fidelity fidelity=new CompactMath.Fidelity();
                    for(int y=0;y<height&&fidelity.valid;y++){
                        original.getPixels(a,0,width,0,y,width,1);
                        test.getPixels(b,0,width,0,y,width,1);
                        for(int x=0;x<width;x++)fidelity.add(a[x],b[x]);
                    }
                    if(fidelity.acceptable())return candidate;
                }finally{test.recycle();}
            }
            return source;
        }finally{original.recycle();}
    }
    @Override public void close(){for(File f:temporary)f.delete();}
}
