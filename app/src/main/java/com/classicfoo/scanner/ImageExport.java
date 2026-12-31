package com.classicfoo.scanner;

import java.io.*;
import java.util.*;

/** Stages only newly-created image copies; commits all or rolls back owned outputs. */
final class ImageExport {
    interface Destination<T> {
        T create(String name,int index)throws IOException;
        OutputStream open(T location)throws IOException;
        void publish(T location)throws IOException;
        void rollback(T location)throws IOException;
    }
    static <T> int save(File[] pages,String prefix,Destination<T> dest)throws IOException{
        if(pages.length==0)throw new IOException("No pages");
        List<T> staged=new ArrayList<>();
        try{
            for(int i=0;i<pages.length;i++){
                if(!pages[i].isFile()||pages[i].length()==0)throw new IOException("Page missing");
                T item=dest.create(name(prefix,i),i);if(item==null)throw new IOException("Could not create image");staged.add(item);
                try(InputStream in=new FileInputStream(pages[i]);OutputStream out=dest.open(item)){
                    if(out==null)throw new IOException("Could not open image");
                    byte[] buffer=new byte[32768];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
                }
            }
            for(T item:staged)dest.publish(item);
            return staged.size();
        }catch(Exception failure){
            for(T item:staged)try{dest.rollback(item);}catch(Exception ignored){}
            if(failure instanceof IOException)throw (IOException)failure;
            throw new IOException("Image export failed",failure);
        }
    }
    static String name(String prefix,int index){return String.format(Locale.US,"%s-%03d.jpg",prefix,index+1);}
}
