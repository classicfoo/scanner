package com.classicfoo.scanner;
import android.content.*;import android.net.Uri;import android.os.ParcelFileDescriptor;import android.database.*;import android.provider.OpenableColumns;import java.io.*;import java.util.*;
public class ScanProvider extends ContentProvider{
    static final String AUTH="com.classicfoo.scanner.files";
    static Uri uri(String name){return Uri.parse("content://"+AUTH+"/"+name);}
    File resolve(Uri u)throws FileNotFoundException{if(!AUTH.equals(u.getAuthority())||u.getPathSegments().size()!=1)throw new FileNotFoundException();String n=u.getLastPathSegment();if(n==null||!(n.matches("(capture|scan)-[a-f0-9]{32}\\.(jpg|png|pdf)")||n.matches("scan-[a-f0-9]{32}-[0-9]{3}\\.(jpg|png)") ))throw new FileNotFoundException();File f=new File(getContext().getFilesDir(),"exchange/"+n);if(!f.isFile())throw new FileNotFoundException();return f;}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){try{String n=resolve(u).getName();return n.endsWith(".pdf")?"application/pdf":n.endsWith(".png")?"image/png":"image/jpeg";}catch(Exception e){return null;}}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{File f=resolve(u);if(!"r".equals(mode)&&!f.getName().startsWith("capture-"))throw new FileNotFoundException();return ParcelFileDescriptor.open(f,ParcelFileDescriptor.parseMode(mode));}
    static void setDisplayName(File file,String name)throws IOException{
        BatchStore.atomic(new File(file.getParentFile(),file.getName()+".display-name"),name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    static String displayName(File f){
        try{String name=new String(java.nio.file.Files.readAllBytes(new File(f.getParentFile(),f.getName()+".display-name").toPath()),java.nio.charset.StandardCharsets.UTF_8);
            if(!name.isEmpty()&&name.length()<150&&!name.contains("/")&&!name.contains("\\"))return name;
        }catch(IOException ignored){}
        return f.getName().matches("scan-[a-f0-9]{32}-[0-9]{3}\\.(jpg|png)")?"Page-"+f.getName().substring(38):"Document."+(f.getName().endsWith(".pdf")?"pdf":f.getName().endsWith(".png")?"png":"jpg");
    }
    @Override public Cursor query(Uri u,String[] projection,String a,String[] b,String sort){try{File f=resolve(u);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor c=new MatrixCursor(cols);Object[] r=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))r[i]=displayName(f);else if(OpenableColumns.SIZE.equals(cols[i]))r[i]=f.length();}c.addRow(r);return c;}catch(Exception e){return null;}}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}@Override public int update(Uri u,ContentValues v,String a,String[] b){throw new UnsupportedOperationException();}@Override public int delete(Uri u,String a,String[] b){throw new UnsupportedOperationException();}
}
