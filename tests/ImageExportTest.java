package com.classicfoo.scanner;
import java.io.*;
import java.nio.file.*;
import java.util.*;

class ImageExportTest {
    static void ck(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static class Fake implements ImageExport.Destination<String>{
        final LinkedHashMap<String,ByteArrayOutputStream> staged=new LinkedHashMap<>();
        final Set<String> published=new HashSet<>();
        int failOpen=-1,failPublish=-1,publishCalls,openCalls;
        public String create(String name,int index){staged.put(name,new ByteArrayOutputStream());return name;}
        public OutputStream open(String name)throws IOException{if(openCalls++==failOpen)throw new IOException("write failure");return staged.get(name);}
        public void publish(String name)throws IOException{if(publishCalls++==failPublish)throw new IOException("publish failure");published.add(name);}
        public void rollback(String name){staged.remove(name);published.remove(name);}
    }
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("image-export-test");
        File a=root.resolve("a.jpg").toFile(),b=root.resolve("b.jpg").toFile();
        byte[] aa={1,2,3},bb={4,5,6};Files.write(a.toPath(),aa);Files.write(b.toPath(),bb);
        try{
            Fake ok=new Fake();ck(ImageExport.save(new File[]{a,b},"Scan-example",ok)==2,"count");
            ck(new ArrayList<>(ok.staged.keySet()).equals(List.of("Scan-example-001.jpg","Scan-example-002.jpg")),"order and names");
            ck(Arrays.equals(aa,ok.staged.get("Scan-example-001.jpg").toByteArray()),"exact first bytes");
            ck(Arrays.equals(bb,ok.staged.get("Scan-example-002.jpg").toByteArray()),"exact second bytes");
            Fake failed=new Fake();failed.failOpen=1;
            try{ImageExport.save(new File[]{a,b},"bad",failed);throw new AssertionError("write failure not reported");}catch(IOException expected){}
            ck(failed.staged.isEmpty()&&failed.published.isEmpty(),"rollback on write failure");
            Fake failed2=new Fake();failed2.failPublish=1;
            try{ImageExport.save(new File[]{a,b},"bad",failed2);throw new AssertionError("publish failure not reported");}catch(IOException expected){}
            ck(failed2.staged.isEmpty()&&failed2.published.isEmpty(),"rollback on publish failure");
            ck(Arrays.equals(Files.readAllBytes(a.toPath()),aa)&&Arrays.equals(Files.readAllBytes(b.toPath()),bb),"source unchanged");
            System.out.println("Image export: byte preservation, order, naming and failure rollback passed");
        }finally{Files.deleteIfExists(a.toPath());Files.deleteIfExists(b.toPath());Files.deleteIfExists(root);}
    }
}
