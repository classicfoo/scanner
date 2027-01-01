package com.classicfoo.scanner;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class DocumentStoreTest {
    static void check(boolean x,String m){if(!x)throw new AssertionError(m);}
    static void write(File f,String data)throws IOException{f.getParentFile().mkdirs();Files.write(f.toPath(),data.getBytes(StandardCharsets.UTF_8));}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("scanner-projects").toFile();
        try{
            DocumentStore store=new DocumentStore(root);check(store.ids().length==0,"Clean install empty");
            String page="1700000000000-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.jpg";
            File legacyPage=new File(root,"pages/"+page),side=new File(root,"pages/"+page+".original"),draft=new File(root,"single-draft.jpg"),clean=new File(root,"single-clean.jpg");
            write(legacyPage,"legacy page");write(side,"legacy original");write(draft,"legacy draft");write(clean,"legacy cleaned");
            BatchStore old=store.batch(DocumentStore.LEGACY);File stage=old.staging();BatchStore.Entry e=BatchStore.add(stage,0,1700000000010L);write(e.original(),"legacy batch draft");old.install(stage);
            check(store.exists(DocumentStore.LEGACY)&&store.unfinished(DocumentStore.LEGACY),"Legacy visible and draft retained");
            check(store.title(DocumentStore.LEGACY).equals("Existing scans"),"Default title");
            check(store.pages(DocumentStore.LEGACY).length==1,"Legacy page visible");
            store.rename(DocumentStore.LEGACY,"Old scans");check(store.title(DocumentStore.LEGACY).equals("Old scans"),"Legacy rename");
            check(Files.readString(legacyPage.toPath()).equals("legacy page")&&Files.readString(side.toPath()).equals("legacy original")&&Files.readString(draft.toPath()).equals("legacy draft")&&Files.readString(clean.toPath()).equals("legacy cleaned"),"Legacy bytes untouched");
            check(old.active(),"Legacy batch preserved");
            String first=store.create("Travel documents"),second=store.create("Receipts");
            check(store.ids().length==3,"All documents listed");check(!first.equals(second),"Unique IDs");
            write(new File(store.pageDir(first),page),"first page");write(new File(store.root(second),"single-draft.jpg"),"second draft");
            store.pageDir(second).mkdirs();BatchStore isolated=store.batch(second);File staged=isolated.staging();BatchStore.Entry x=BatchStore.add(staged,0,1700000000011L);write(x.original(),"second original");write(x.clean(),"second cleaned");isolated.install(staged);isolated.commitAllReady();
            check(store.pages(first).length==1&&store.pages(second).length==1&&store.pages(DocumentStore.LEGACY).length==1,"Page exports isolated even with same filename across collections");
            check(Files.readString(store.pages(first)[0].toPath()).equals("first page"),"First page preserved");
            check(Files.readString(store.pages(second)[0].toPath()).equals("second cleaned"),"Second batch commits to second only");
            check(old.active(),"Legacy batch unaffected");
            check(!DocumentStore.resumePrefs(first).equals(DocumentStore.resumePrefs(second))&&!DocumentStore.singlePrefs(first).equals(DocumentStore.singlePrefs(second)),"Independent resume state");
            check(DocumentStore.resumePrefs(DocumentStore.LEGACY).equals("MainActivity")&&DocumentStore.singlePrefs(DocumentStore.LEGACY).equals("single-scan-resume"),"Old resume state still discoverable");
            store.rename(first,"Travel documents 2027");check(new DocumentStore(root).title(first).equals("Travel documents 2027"),"Rename persists");
            check(!store.exists("../pages"),"Reject invalid IDs");
            String auto=store.createAuto();
            check(store.title(auto).equals("Untitled document"),"Fallback before AI");
            check(store.autoName(auto,"Utility bill"),"New document receives title");
            check(!store.autoName(auto,"Second page")&&store.title(auto).equals("Utility bill"),"Later pages cannot rename");
            String manual=store.createAuto();store.rename(manual,"My title");
            check(!store.autoName(manual,"AI title"),"Manual title never overwritten");
            check(!store.autoName(DocumentStore.LEGACY,"AI title"),"Legacy title never changed");
            check(DocumentStore.exportTitle("A/B: test").equals("A_B_ test"),"Export title safe");
            check(DocumentStore.exportTitle("...").equals("Scan"),"Avoid dot-only filename");
            System.out.println("Document creation, in-place legacy migration, isolated drafts and batch commit/export, durable rename and resume keys passed");
        }finally{BatchStore.remove(root);}
    }
}
