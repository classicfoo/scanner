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
    private static byte[] exchange(String method,String path,String token,byte[] body,String type,int max)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(BASE+path).openConnection();
        conn.setConnectTimeout(15000);conn.setReadTimeout(25000);conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(method);conn.setRequestProperty("User-Agent","ClassicfooScanner/0.1");
        if(!token.isEmpty())conn.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(body!=null){conn.setDoOutput(true);conn.setRequestProperty("Content-Type",type);conn.setFixedLengthStreamingMode(body.length);try(OutputStream out=conn.getOutputStream()){out.write(body);}}
            int code=conn.getResponseCode();if(code==401)throw new SecurityException("Pair scanner again");if(code==404)throw new JobUnavailable("Saved job expired");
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
    static Bitmap await(Context c,String id)throws Exception{
        String token=Credentials.get(c);if(token.isEmpty())throw new SecurityException("Pair scanner first");
        if(!id.matches("[a-f0-9]{32}"))throw new IOException("Invalid job");
        String path="/v1/jobs/"+id;long until=android.os.SystemClock.elapsedRealtime()+290000;
        while(android.os.SystemClock.elapsedRealtime()<until){
            Thread.sleep(2500);
            String state=json(exchange("GET",path,token,null,null,4096)).getString("status");
            if("failed".equals(state))throw new JobUnavailable("AI cleanup failed");
            if("ready".equals(state)){
                byte[] data=exchange("GET",path+"/result",token,null,null,MAX);
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
                if(bounds.outWidth<32||bounds.outHeight<32||Math.max(bounds.outWidth,bounds.outHeight)>4096)throw new JobUnavailable("Invalid scan");
                Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length);if(result==null)throw new JobUnavailable("Invalid scan");
                return result;
            }
            if(!"processing".equals(state))throw new IOException("Unknown status");
        }
        throw new IOException("AI cleanup timed out");
    }
    static void ack(Context c,String id){
        if(!id.matches("[a-f0-9]{32}"))return;
        try{exchange("DELETE","/v1/jobs/"+id,Credentials.get(c),null,null,4096);}catch(Exception ignored){}
    }
    static Bitmap clean(Context c,Bitmap original)throws Exception{
        ByteArrayOutputStream image=new ByteArrayOutputStream();if(!original.compress(Bitmap.CompressFormat.JPEG,95,image))throw new IOException();
        String id=start(c,image.toByteArray());Bitmap result=await(c,id);ack(c,id);return result;
    }
}
