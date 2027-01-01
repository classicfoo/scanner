package com.classicfoo.scanner;
import java.io.*;
import java.nio.file.*;
import java.util.*;
class BatchStoreTest {
    static void ck(boolean x,String label){if(!x)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        File base=Files.createTempDirectory("batch-test-").toFile();try{
            File pages=new File(base,"pages");pages.mkdir();File root=new File(base,"batch");
            BatchStore b=new BatchStore(root,pages);File stage=b.staging();
            for(int i=0;i<3;i++){BatchStore.Entry e=BatchStore.add(stage,i,1234567890123L);BatchStore.atomic(e.original(),new byte[]{(byte)i});}
            b.install(stage);ck(b.active()&&b.pending()==3,"all staged");
            BatchStore.Entry first=b.next();ck(b.number(first)==1,"selection order");
            BatchStore.attempted(first);BatchStore.noteJob(first,"a".repeat(32));
            BatchStore reopened=new BatchStore(root,pages);
            ck(reopened.next().id().equals("a".repeat(32)),"job persisted");
            BatchStore.atomic(first.clean(),new byte[]{8});ck(reopened.pending()==2&&reopened.ready()==1,"completed output retained");
            ck(reopened.number(reopened.next())==2,"next pending");
            reopened.commit(first,false);reopened.commit(first,false);ck(pages.listFiles().length==2,"idempotent save and source copy");
            BatchStore.Entry second=reopened.review();ck(reopened.number(second)==2,"review order");
            BatchStore.attempted(second);BatchStore.retry(second);ck(!second.attempted().exists()&&second.id().isEmpty(),"explicit retry resets request");
            reopened.commit(second,true);ck(pages.listFiles().length==3,"use original");
            BatchStore.Entry third=reopened.review();ck(reopened.number(third)==3,"third page");BatchStore.skip(third);
            ck(reopened.remaining()==0,"review complete");reopened.finishIfDone();ck(!root.exists()&&pages.listFiles().length==3,"finish retains accepted pages");
            File stage2=reopened.staging();
            BatchStore.Entry x=BatchStore.add(stage2,0,1234567890223L),y=BatchStore.add(stage2,1,1234567890223L);
            BatchStore.atomic(x.original(),new byte[]{3});BatchStore.atomic(x.clean(),new byte[]{7});
            BatchStore.atomic(y.original(),new byte[]{4});reopened.install(stage2);
            try{reopened.commitAllReady();throw new AssertionError("Missing page exported");}catch(IOException expected){}
            ck(pages.listFiles().length==3,"not-ready batch unchanged");
            BatchStore.atomic(reopened.entries()[1].clean(),new byte[]{8});
            reopened.commitAllReady();reopened.commitAllReady();
            ck(pages.listFiles().length==7,"all ready and no duplicate export");
            reopened.finishIfDone();
            System.out.println("Bulk staging, order, resume, retry, idempotent review, source preservation, all-ready export and cleanup passed");
        }finally{BatchStore.remove(base);}
    }
}
