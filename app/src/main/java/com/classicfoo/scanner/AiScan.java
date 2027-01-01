package com.classicfoo.scanner;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
final class AiScan {
    private static final String BASE="https://scanner-ai.classicfoo.com";
    private static final int MAX=16*1024*1024;
    static boolean paired(Context c){return !Credentials.get(c).isEmpty();}
    static final class JobUnavailable extends IOException {JobUnavailable(String message){super(message);}}
    static final class Busy extends IOException {Busy(){super("AI is busy");}}
    static final class Control {volatile boolean cancelled;String suggestedTitle="";void cancel(){cancelled=true;}}
    static final class Cancelled extends IOException {final boolean confirmed;Cancelled(boolean confirmed){super("Cancelled");this.confirmed=confirmed;}}
    static void checkCancel(Context c,Control control,String id)throws Cancelled {
        if(control==null||!control.cancelled)return;
        if(id==null||id.isEmpty())throw new Cancelled(true);
        boolean confirmed=false;
        try{exchange("POST","/v1/jobs/"+id+"/cancel",Credentials.get(c),new byte[0],"application/json",4096);confirmed=true;}
        catch(JobUnavailable e){confirmed=true;}
        catch(Exception ignored){}
        throw new Cancelled(confirmed);
    }
    private static byte[] exchange(String method,String path,String token,byte[] body,String type,int max)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(BASE+path).openConnection();
        conn.setConnectTimeout(15000);conn.setReadTimeout(25000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(method);conn.setRequestProperty("User-Agent","ClassicfooScanner/0.1");
        if(!token.isEmpty())conn.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(body!=null){conn.setDoOutput(true);conn.setRequestProperty("Content-Type",type);conn.setFixedLengthStreamingMode(body.length);try(OutputStream out=conn.getOutputStream()){out.write(body);}}
            int code=conn.getResponseCode();if(code==401)throw new SecurityException("Pair scanner again");if(code==404)throw new JobUnavailable("Saved job expired");if(code==429)throw new Busy();
            if(code<200||code>=300)throw new IOException("Scanner service unavailable ("+code+")");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[32768];int total=0;
                for(int n;(n=in.read(buffer))!=-1;){total+=n;if(total>max)throw new IOException("Output too large");out.write(buffer,0,n);}return out.toByteArray();
            }
        }finally{conn.disconnect();}
    }
    private static JSONObject json(byte[] data)throws Exception{return new JSONObject(new String(data,StandardCharsets.UTF_8));}
    static void pair(Context c,String code)throws Exception{
        byte[] body=new JSONObject().put("code",code).toString().getBytes(StandardCharsets.UTF_8);
        String token=json(exchange("POST","/v1/pair","",body,"application/json",4096)).getString("token");
        Credentials.save(c,token);
    }
    static String start(Context c,byte[] input)throws Exception{
        String token=Credentials.get(c);if(token.isEmpty())throw new SecurityException("Pair scanner first");
        if(input.length>12*1024*1024)throw new IOException("Image too large");
        String id=json(exchange("POST","/v1/scan",token,input,"image/jpeg",4096)).getString("id");
        if(!id.matches("[a-f0-9]{32}"))throw new IOException("Invalid job");
        return id;
    }
    static Bitmap await(Context c,String id)throws Exception{return await(c,id,null);}
    static Bitmap await(Context c,String id,Control control)throws Exception{
        String token=Credentials.get(c);if(token.isEmpty())throw new SecurityException("Pair scanner first");
        if(!id.matches("[a-f0-9]{32}"))throw new IOException("Invalid job");
        String path="/v1/jobs/"+id;long until=android.os.SystemClock.elapsedRealtime()+290000;
        while(android.os.SystemClock.elapsedRealtime()<until){
            checkCancel(c,control,id);Thread.sleep(1500);checkCancel(c,control,id);
            try{
                JSONObject status=json(exchange("GET",path,token,null,null,4096));String state=status.getString("status");
                if("cancelled".equals(state))throw new Cancelled(true);if("failed".equals(state))throw new JobUnavailable("AI cleanup failed");
                if("ready".equals(state)){
                    byte[] data=exchange("GET",path+"/result",token,null,null,MAX);
                    BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
                    if(bounds.outWidth<32||bounds.outHeight<32||Math.max(bounds.outWidth,bounds.outHeight)>4096)throw new JobUnavailable("Invalid scan");
                    Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length);if(result==null)throw new JobUnavailable("Invalid scan");
                    if(control!=null&&control.cancelled){result.recycle();checkCancel(c,control,id);}
                    if(control!=null)control.suggestedTitle=status.optString("title","");
                    return result;
                }
                if(!"processing".equals(state)&&!"cancelling".equals(state))throw new JobUnavailable("Unknown status");
            }catch(JobUnavailable|Cancelled|SecurityException e){throw e;}
            catch(IOException e){/* Brief connectivity interruptions must not trigger a new submission. */}
        }
        throw new IOException("AI cleanup timed out");
    }
    static JSONObject transcribe(Context c,File source,Control control)throws Exception{
        String token=Credentials.get(c);if(token.isEmpty())throw new SecurityException("Pair scanner first");
        checkCancel(c,control,"");
        byte[] data=java.nio.file.Files.readAllBytes(source.toPath());
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
        if(bounds.outWidth<32||bounds.outHeight<32)throw new IOException("Invalid source");
        if(Math.max(bounds.outWidth,bounds.outHeight)>3500||data.length>12*1024*1024){
            Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length);if(b==null)throw new IOException("Invalid source");
            try{float scale=Math.min(1f,3500f/Math.max(b.getWidth(),b.getHeight()));Bitmap scaled=Bitmap.createScaledBitmap(b,Math.round(b.getWidth()*scale),Math.round(b.getHeight()*scale),true);
                try{ByteArrayOutputStream image=new ByteArrayOutputStream();if(!scaled.compress(Bitmap.CompressFormat.JPEG,90,image))throw new IOException();data=image.toByteArray();}finally{if(scaled!=b)scaled.recycle();}
            }finally{b.recycle();}
        }
        if(data.length>12*1024*1024)throw new IOException("Image too large");
        checkCancel(c,control,"");
        String id=json(exchange("POST","/v1/transcribe",token,data,"image/jpeg",4096)).getString("id");
        if(!id.matches("[a-f0-9]{32}"))throw new IOException("Invalid job");
        String path="/v1/jobs/"+id;long until=android.os.SystemClock.elapsedRealtime()+210000;
        while(android.os.SystemClock.elapsedRealtime()<until){
            checkCancel(c,control,id);Thread.sleep(1500);checkCancel(c,control,id);
            try{
                JSONObject status=json(exchange("GET",path,token,null,null,4096));String state=status.getString("status");
                if("cancelled".equals(state))throw new Cancelled(true);
                if("failed".equals(state))throw new JobUnavailable("AI transcription failed");
                if("ready".equals(state)){
                    JSONObject result=json(exchange("GET",path+"/result",token,null,null,200000));
                    checkCancel(c,control,id);ack(c,id);return result;
                }
                if(!"processing".equals(state)&&!"cancelling".equals(state))throw new JobUnavailable("Unknown status");
            }catch(JobUnavailable|Cancelled|SecurityException e){throw e;}
            catch(IOException ignored){}
        }
        throw new IOException("Transcription timed out");
    }
    static void ack(Context c,String id){
        if(!id.matches("[a-f0-9]{32}"))return;
        try{exchange("DELETE","/v1/jobs/"+id,Credentials.get(c),null,null,4096);}catch(Exception ignored){}
    }
    static Bitmap clean(Context c,Bitmap original)throws Exception{return clean(c,original,null);}
    static Bitmap clean(Context c,Bitmap original,Control control)throws Exception{
        ByteArrayOutputStream image=new ByteArrayOutputStream();if(!original.compress(Bitmap.CompressFormat.JPEG,95,image))throw new IOException();
        return cleanBytes(c,image.toByteArray(),control,null);
    }
    static Bitmap clean(Context c,File original,Control control)throws Exception{return cleanBytes(c,java.nio.file.Files.readAllBytes(original.toPath()),control,new File(original.getParentFile(),"single-clean.jpg"));}
    private static Bitmap cleanBytes(Context c,byte[] bytes,Control control,File output)throws Exception{
        byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex=new StringBuilder();for(byte b:hash)hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        String fingerprint=hex.toString();android.content.SharedPreferences p=c.getSharedPreferences(DocumentStore.singlePrefs(output==null?DocumentStore.LEGACY:DocumentStore.idForRoot(c.getFilesDir(),output.getParentFile())),Context.MODE_PRIVATE);
        String id=fingerprint.equals(p.getString("fingerprint",""))?p.getString("id",""):"";
        if(!id.matches("[a-f0-9]{32}")){
            checkCancel(c,control,"");id=start(c,bytes);p.edit().putString("fingerprint",fingerprint).putString("id",id).commit();
        }
        try{Bitmap result=await(c,id,control);
            if(output!=null){File tmp=File.createTempFile("clean-",".tmp",output.getParentFile());try{try(FileOutputStream o=new FileOutputStream(tmp)){if(!result.compress(Bitmap.CompressFormat.JPEG,97,o))throw new IOException("Cannot save scan");o.getFD().sync();}if(!tmp.renameTo(output))throw new IOException("Cannot save scan");}finally{tmp.delete();}}
            if(output!=null&&control!=null){try{DocumentStore store=new DocumentStore(c.getFilesDir());store.autoName(DocumentStore.idForRoot(c.getFilesDir(),output.getParentFile()),control.suggestedTitle);}catch(IOException ignored){}}
            ack(c,id);p.edit().clear().apply();return result;}
        catch(Cancelled e){if(e.confirmed)p.edit().clear().apply();throw e;}
        catch(JobUnavailable|SecurityException e){p.edit().clear().apply();throw e;}
    }
}
