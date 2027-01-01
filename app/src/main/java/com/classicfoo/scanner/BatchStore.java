package com.classicfoo.scanner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** One ordered, recoverable batch. Only explicit reviewed pages enter the document. */
final class BatchStore {
    static final int MAX=12;
    final File root,pages;
    BatchStore(File root,File pages){this.root=root;this.pages=pages;}
    static class Entry {
        final File dir;
        Entry(File dir){this.dir=dir;}
        File original(){return new File(dir,"original.jpg");}
        File clean(){return new File(dir,"clean.jpg");}
        File job(){return new File(dir,"job");}
        File attempted(){return new File(dir,"attempted");}
        File skipped(){return new File(dir,"skipped");}
        File saved(){return new File(dir,"saved");}
        String name(){return dir.getName().substring(5)+".jpg";}
        String id()throws IOException{String s=job().isFile()?new String(Files.readAllBytes(job().toPath()),StandardCharsets.UTF_8).trim():"";return s.matches("[a-f0-9]{32}")?s:"";}
        boolean ready(){return clean().isFile()&&clean().length()>0;}
    }
    Entry[] entries(){
        File[] files=root.listFiles(f->f.isDirectory()&&f.getName().matches("[0-9]{4}-[0-9]{13}-[a-f0-9]{32}"));
        if(files==null)return new Entry[0];Arrays.sort(files,Comparator.comparing(File::getName));
        Entry[] result=new Entry[files.length];for(int i=0;i<files.length;i++)result[i]=new Entry(files[i]);return result;
    }
    boolean active(){return entries().length>0;}
    boolean done(Entry e){return e.skipped().exists()||e.saved().exists()||new File(pages,e.name()).isFile();}
    int remaining(){int n=0;for(Entry e:entries())if(!done(e))n++;return n;}
    int pending(){int n=0;for(Entry e:entries())if(!done(e)&&!e.ready())n++;return n;}
    int ready(){int n=0;for(Entry e:entries())if(!done(e)&&e.ready())n++;return n;}
    Entry next(){for(Entry e:entries())if(!done(e)&&!e.ready())return e;return null;}
    Entry review(){for(Entry e:entries())if(!done(e))return e;return null;}
    int number(Entry e){return Integer.parseInt(e.dir.getName().substring(0,4))+1;}
    File staging()throws IOException{File dir=new File(root.getParentFile(),"batch-stage-"+UUID.randomUUID());if(!dir.mkdir())throw new IOException();return dir;}
    static Entry add(File stage,int index,long timestamp)throws IOException{
        if(index<0||index>=MAX)throw new IOException("Too many pages");
        File dir=new File(stage,String.format(Locale.US,"%04d-%013d-%s",index,timestamp+index,UUID.randomUUID().toString().replace("-","")));
        if(!dir.mkdir())throw new IOException();return new Entry(dir);
    }
    void install(File stage)throws IOException{if(root.exists()||!stage.renameTo(root))throw new IOException("Batch already exists");}
    static void atomic(File target,byte[] bytes)throws IOException{
        File tmp=File.createTempFile("batch-",".tmp",target.getParentFile());try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}if(!tmp.renameTo(target))throw new IOException();}finally{tmp.delete();}
    }
    static void copy(File source,File target)throws IOException{
        File tmp=File.createTempFile("batch-",".tmp",target.getParentFile());try{try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[32768];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);out.getFD().sync();}if(!tmp.renameTo(target))throw new IOException();}finally{tmp.delete();}
    }
    static void noteJob(Entry e,String job)throws IOException{if(!job.matches("[a-f0-9]{32}"))throw new IOException();atomic(e.job(),job.getBytes(StandardCharsets.UTF_8));}
    static void attempted(Entry e)throws IOException{atomic(e.attempted(),new byte[]{1});}
    static void retry(Entry e)throws IOException{if(e.job().exists()&&!e.job().delete())throw new IOException();if(e.attempted().exists()&&!e.attempted().delete())throw new IOException();}
    static void skip(Entry e)throws IOException{atomic(e.skipped(),new byte[]{1});}
    void commit(Entry e,boolean original)throws IOException{
        if(done(e))return;
        File dest=new File(pages,e.name()),side=new File(pages,e.name()+".original");
        if(!original){if(!e.ready())throw new IOException("Scan not ready");copy(e.original(),side);}else if(side.exists()&&!side.delete())throw new IOException("Cannot remove incomplete comparison copy");
        copy(original?e.original():e.clean(),dest);
        atomic(e.saved(),new byte[]{1});
    }
    void commitAllReady()throws IOException{Entry[] all=entries();for(Entry e:all)if(!done(e)&&!e.ready())throw new IOException("Not all pages are ready");for(Entry e:all)if(!done(e))commit(e,false);}
    void finishIfDone(){if(active()&&remaining()==0)remove(root);}
    static void remove(File f){if(f.isDirectory()){File[] list=f.listFiles();if(list!=null)for(File x:list)remove(x);}f.delete();}
}
