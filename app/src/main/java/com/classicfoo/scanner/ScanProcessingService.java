package com.classicfoo.scanner;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.os.*;
import java.io.*;
import java.nio.file.Files;

/** Owns only an explicitly initiated scan while the activity is out of focus. */
public final class ScanProcessingService extends Service {
    static final String CHANGE="com.classicfoo.scanner.SCAN_STATE_CHANGED";
    private static final String START="com.classicfoo.scanner.SCAN_START",CANCEL="com.classicfoo.scanner.SCAN_CANCEL";
    private static final String PROGRESS="scanner_processing",READY="scanner_ready";
    private static final int WORK_ID=710,READY_ID=711;
    static final class State {
        final long version;final boolean running,batch;final String message,document;final boolean ready;
        State(long version,boolean running,boolean batch,String message,boolean ready,String document){this.version=version;this.running=running;this.batch=batch;this.message=message;this.ready=ready;this.document=document;}
    }
    private static volatile State state=new State(0,false,false,"",false,DocumentStore.LEGACY);
    private static volatile boolean focused=false,pause=false;
    private static volatile AiScan.Control control;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Thread worker;private PowerManager.WakeLock wake;private String document=DocumentStore.LEGACY;
    static State snapshot(){return state;}
    static void focused(Context context,boolean visible){focused=visible;if(visible)context.getSystemService(NotificationManager.class).cancel(READY_ID);}
    static synchronized boolean start(Context c,boolean batch,String document){
        if(state.running||!new DocumentStore(c.getFilesDir()).exists(document))return false;
        pause=false;control=null;state=new State(state.version+1,true,batch,"Starting AI cleanup…",false,document);
        try{
            Intent i=new Intent(c,ScanProcessingService.class).setAction(START).putExtra("batch",batch).putExtra("document",document);
            c.startForegroundService(i);return true;
        }catch(Exception e){state=new State(state.version+1,false,batch,"Could not start background processing. Tap to retry.",false,document);return false;}
    }
    static void pause(Context c){pause=true;c.getSharedPreferences(DocumentStore.resumePrefs(state.document),MODE_PRIVATE).edit().putBoolean("resume-batch",false).apply();}
    static void cancel(Context c){
        pause(c);c.getSharedPreferences(DocumentStore.resumePrefs(state.document),MODE_PRIVATE).edit().putBoolean("resume-single",false).apply();
        AiScan.Control current=control;if(current!=null)current.cancel();
    }
    static boolean isPausing(){return pause;}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();createChannels();}
    private void createChannels(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel progress=new NotificationChannel(PROGRESS,"Scan progress",NotificationManager.IMPORTANCE_LOW);
        progress.setSound(null,null);progress.enableVibration(false);manager.createNotificationChannel(progress);
        NotificationChannel ready=new NotificationChannel(READY,"Scan ready",NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(ready);
    }
    private PendingIntent openApp(){
        Intent i=new Intent(this,MainActivity.class).putExtra("document",document).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this,410,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification inProgress(String msg){
        Intent i=new Intent(this,ScanProcessingService.class).setAction(CANCEL);
        PendingIntent cancel=PendingIntent.getService(this,411,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,PROGRESS).setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle("Scanner").setContentText(msg).setContentIntent(openApp())
            .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setProgress(0,0,true).addAction(new Notification.Action.Builder(null,"Cancel",cancel).build()).build();
    }
    private void broadcast(){sendBroadcast(new Intent(CHANGE).setPackage(getPackageName()));}
    private void progress(boolean batch,String message){
        state=new State(state.version+1,true,batch,message,false,document);
        main.post(()->{if(state.running){getSystemService(NotificationManager.class).notify(WORK_ID,inProgress(message));broadcast();}});
    }
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null&&CANCEL.equals(i.getAction())){if(state.running){cancel(this);progress(state.batch,"Cancelling scan…");}else stopSelf();return START_NOT_STICKY;}
        if(worker!=null&&worker.isAlive())return START_NOT_STICKY;
        boolean batch=i!=null&&i.getBooleanExtra("batch",false);
        document=i!=null?i.getStringExtra("document"):null;
        if(!new DocumentStore(getFilesDir()).exists(document)){state=new State(state.version+1,false,batch,"Document unavailable",false,state.document);broadcast();stopSelf();return START_NOT_STICKY;}
        try{startForeground(WORK_ID,inProgress("Cleaning document…"));}catch(Exception ex){
            state=new State(state.version+1,false,batch,"Could not keep scanning in the background. Tap to retry.",false,document);broadcast();stopSelf();return START_NOT_STICKY;
        }
        getSystemService(NotificationManager.class).cancel(READY_ID);
        try{wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Scanner:active-scan");wake.setReferenceCounted(false);wake.acquire(60L*60L*1000L);}catch(Exception ignored){}
        getSharedPreferences(DocumentStore.resumePrefs(document),MODE_PRIVATE).edit().putBoolean(batch?"resume-batch":"resume-single",true).commit();
        worker=new Thread(()->{if(batch)runBatch();else runSingle();},"scanner-background");worker.start();
        return START_NOT_STICKY;
    }
    private File singleDraft(){return new File(new DocumentStore(getFilesDir()).root(document),"single-draft.jpg");}
    private BatchStore batchStore(){return new DocumentStore(getFilesDir()).batch(document);}
    private AiScan.Control newControl(){AiScan.Control c=new AiScan.Control();control=c;if(pause)c.cancel();return c;}
    private void runSingle(){
        String message;boolean ready=false;
        try{
            progress(false,"Cleaning document…");
            if(!singleDraft().isFile())throw new IOException("Draft missing");
            AiScan.Control c=newControl();Bitmap output=AiScan.clean(this,singleDraft(),c);output.recycle();ready=true;message="Scan ready to review";
        }catch(AiScan.Cancelled e){message=e.confirmed?"Scan cancelled. Original retained.":"Stopped waiting; the server may finish the scan.";}
        catch(SecurityException e){Credentials.clear(this);message="Reconnect AI to continue.";}
        catch(AiScan.Busy e){message="AI is finishing another scan. Try again shortly.";}
        catch(AiScan.JobUnavailable e){message="The previous AI scan expired or failed. Tap Clean scan to retry.";}
        catch(Throwable e){message="AI cleanup interrupted. Tap Clean scan to resume.";}
        finishWork(false,ready,message);
    }
    private void runBatch(){
        BatchStore store=batchStore();String message="Scans ready to review";boolean ready=false;
        try{
            while(!pause){
                BatchStore.Entry entry=store.next();if(entry==null)break;
                String id=entry.id();AiScan.Control c=newControl();
                progress(true,"Cleaning page "+store.number(entry)+" of "+store.entries().length+"…");
                if(id.isEmpty()){
                    if(entry.attempted().exists()){message="A previous request was interrupted. Review or retry the page.";break;}
                    AiScan.checkCancel(this,c,"");BatchStore.attempted(entry);
                    id=AiScan.start(this,Files.readAllBytes(entry.original().toPath()));
                    BatchStore.noteJob(entry,id);
                }
                Bitmap cleaned;
                try{cleaned=AiScan.await(this,id,c);}catch(AiScan.Cancelled e){if(e.confirmed)BatchStore.retry(entry);throw e;}
                try{writeBitmap(cleaned,entry.clean());}finally{cleaned.recycle();}
                try{new DocumentStore(getFilesDir()).autoName(document,c.suggestedTitle);}catch(IOException ignored){}
                AiScan.ack(this,id);
            }
            if(pause)message="Batch paused. Completed pages are ready.";
            else if(store.pending()==0)ready=store.ready()>0;
        }catch(AiScan.Cancelled e){message=e.confirmed?"Current scan cancelled. Batch retained.":"Stopped waiting. The server may finish the current scan.";}
        catch(SecurityException e){Credentials.clear(this);message="Reconnect AI to continue. Your photos are safe.";}
        catch(AiScan.JobUnavailable e){message="A scan failed or expired. Review or retry that page.";}
        catch(Throwable e){message="Cleanup paused. Check your connection and continue.";}
        finishWork(true,ready,message);
    }
    static void writeBitmap(Bitmap bitmap,File target)throws IOException{
        File tmp=File.createTempFile("image-",".tmp",target.getParentFile());
        try{try(FileOutputStream out=new FileOutputStream(tmp)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException();out.getFD().sync();}if(!tmp.renameTo(target))throw new IOException();}finally{tmp.delete();}
    }
    private synchronized void releaseWake(){if(wake!=null&&wake.isHeld())wake.release();wake=null;}
    @Override public void onDestroy(){releaseWake();super.onDestroy();}
    private void finishWork(boolean batch,boolean ready,String message){
        control=null;releaseWake();getSharedPreferences(DocumentStore.resumePrefs(document),MODE_PRIVATE).edit().putBoolean(batch?"resume-batch":"resume-single",false).apply();
        main.post(()->{
            state=new State(state.version+1,false,batch,message,ready,document);
            stopForeground(STOP_FOREGROUND_REMOVE);
            if(ScanNoticePolicy.notifyOutcome(focused,pause,ready)){
                Notification n=new Notification.Builder(this,READY).setSmallIcon(R.drawable.ic_scan_notification)
                    .setContentTitle(ready?(batch?"Scans ready":"Scan ready"):"Scanner")
                    .setContentText(ready?"Tap to review": "Tap to view scan status")
                    .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(openApp()).build();
                try{getSystemService(NotificationManager.class).notify(READY_ID,n);}catch(SecurityException ignored){}
            }
            broadcast();stopSelf();
        });
    }
}
