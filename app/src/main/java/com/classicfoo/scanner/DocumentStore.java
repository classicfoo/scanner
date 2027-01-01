package com.classicfoo.scanner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Explicit document scopes. Legacy scans are exposed in place, never moved or copied. */
final class DocumentStore {
    static final String LEGACY="legacy";
    final File files,documents;
    DocumentStore(File files){this.files=files;documents=new File(files,"documents");}
    static boolean validId(String id){return LEGACY.equals(id)||(id!=null&&id.matches("[a-f0-9]{32}"));}
    File root(String id){
        if(!validId(id))throw new IllegalArgumentException("Invalid document");
        return LEGACY.equals(id)?files:new File(documents,id);
    }
    File titles(String id){return LEGACY.equals(id)?new File(files,"legacy-document-title"):new File(root(id),"title");}
    boolean exists(String id){return validId(id)&&(LEGACY.equals(id)?hasLegacy():root(id).isDirectory());}
    boolean hasLegacy(){
        return titles(LEGACY).exists()||new File(files,"single-draft.jpg").exists()||new File(files,"single-clean.jpg").exists()
            ||new File(files,"scan-batch").exists()||pages(LEGACY).length>0||hasAny(new File(files,"pages"));
    }
    static boolean hasAny(File directory){String[] names=directory.list();return names!=null&&names.length>0;}
    String title(String id){
        try{String value=new String(Files.readAllBytes(titles(id).toPath()),StandardCharsets.UTF_8).trim();if(!value.isEmpty())return value;}catch(IOException ignored){}
        return LEGACY.equals(id)?"Existing scans":"Untitled document";
    }
    String createAuto()throws IOException {
        if(!documents.isDirectory()&&!documents.mkdirs())throw new IOException("Cannot create document folder");
        String id=UUID.randomUUID().toString().replace("-","");File root=root(id);
        if(!root.mkdir())throw new IOException("Cannot create document");
        return id;
    }
    String create(String title)throws IOException {
        String id=createAuto();
        try{rename(id,title);}catch(IOException e){root(id).delete();throw e;}return id;
    }
    void rename(String id,String title)throws IOException {
        synchronized(DocumentStore.class){
            String normalized=title.trim();
            if(normalized.isEmpty()||normalized.length()>100)throw new IOException("Invalid title");
            if(!root(id).isDirectory())throw new IOException("Document missing");
            BatchStore.atomic(titles(id),normalized.getBytes(StandardCharsets.UTF_8));
        }
    }
    boolean autoName(String id,String suggestion)throws IOException {
        synchronized(DocumentStore.class){
            if(!validId(id)||LEGACY.equals(id)||!exists(id)||titles(id).exists())return false;
            if(suggestion==null)return false;
            String clean=suggestion.trim();
            if(clean.isEmpty()||clean.length()>80||clean.chars().anyMatch(Character::isISOControl)||!clean.chars().anyMatch(Character::isLetter))return false;
            rename(id,clean);return true;
        }
    }
    static String exportTitle(String title){
        String clean=title.replace('\\','_').replaceAll("[\\/:*?\"<>|\\p{Cntrl}]","_").trim();
        clean=clean.replaceAll("^[.]+|[. ]+$","");
        if(clean.isEmpty())return "Scan";
        while(clean.getBytes(StandardCharsets.UTF_8).length>180)clean=clean.substring(0,clean.offsetByCodePoints(clean.length(),-1));
        return clean;
    }
    String[] ids(){
        ArrayList<String> all=new ArrayList<>();if(hasLegacy())all.add(LEGACY);
        String[] list=documents.list((d,n)->n.matches("[a-f0-9]{32}")&&new File(d,n).isDirectory());
        if(list!=null)all.addAll(Arrays.asList(list));
        all.sort(Comparator.comparing(this::title,String.CASE_INSENSITIVE_ORDER).thenComparing(s->s));return all.toArray(new String[0]);
    }
    File pageDir(String id){return new File(root(id),"pages");}
    File[] pages(String id){File[] f=pageDir(id).listFiles((d,n)->n.matches("[0-9]{13}-[a-f0-9]{32}\\.jpg"));if(f==null)return new File[0];Arrays.sort(f,Comparator.comparing(File::getName));return f;}
    BatchStore batch(String id){return new BatchStore(new File(root(id),"scan-batch"),pageDir(id));}
    boolean unfinished(String id){return new File(root(id),"single-draft.jpg").isFile()||batch(id).active();}
    static String resumePrefs(String id){return LEGACY.equals(id)?"MainActivity":"document-resume-"+id;}
    static String singlePrefs(String id){return LEGACY.equals(id)?"single-scan-resume":"single-scan-resume-"+id;}
    static String idForRoot(File files,File root){return files.equals(root)?LEGACY:root.getName();}
}
