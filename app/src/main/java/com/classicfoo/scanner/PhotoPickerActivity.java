package com.classicfoo.scanner;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class PhotoPickerActivity extends Activity {
    static final int FILES=Activity.RESULT_FIRST_USER;
    static final int PERMISSION=89;
    final SelectionOrder<Uri> chosen=new SelectionOrder<>(BatchStore.MAX);
    final ArrayList<Uri> photos=new ArrayList<>();
    final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(12*1024*1024){@Override protected int sizeOf(String k,Bitmap v){return v.getAllocationByteCount();}};
    final ExecutorService images=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),new ThreadPoolExecutor.DiscardOldestPolicy());
    GridView grid;TextView hint;Button importButton;BaseAdapter adapter;
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int fill,int border,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);if(border!=0)d.setStroke(dp(1),border);d.setCornerRadius(dp(radius));return d;}
    Button button(String label,boolean primary){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(primary?Color.WHITE:0xff202020);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x33ffffff:0x18000000),bg(primary?0xff202020:Color.WHITE,primary?0:0xffdddddd,8),null));return b;}
    boolean allowed(){
        if(Build.VERSION.SDK_INT>=33){return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)==PackageManager.PERMISSION_GRANTED||(Build.VERSION.SDK_INT>=34&&checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED);}
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.WHITE);root.setPadding(dp(12),dp(8),dp(12),dp(12));
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12),dp(8)+i.getSystemWindowInsetTop(),dp(12),dp(12)+i.getSystemWindowInsetBottom());return i;});
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this);title.setText("Select photos");title.setTextSize(24);title.setTypeface(null,Typeface.BOLD);title.setTextColor(0xff202020);
        bar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));Button files=button("Files",false);files.setOnClickListener(v->{setResult(FILES);finish();});bar.addView(files,new LinearLayout.LayoutParams(dp(76),dp(44)));root.addView(bar);
        hint=new TextView(this);hint.setTextSize(14);hint.setTextColor(0xff666666);hint.setPadding(0,dp(5),0,dp(12));root.addView(hint);
        grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(3));grid.setVerticalSpacing(dp(3));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setClipToPadding(false);
        adapter=new BaseAdapter(){
            public int getCount(){return photos.size();}public Object getItem(int p){return photos.get(p);}public long getItemId(int p){return p;}
            public View getView(int pos,View convert,android.view.ViewGroup parent){
                FrameLayout cell;ImageView img;TextView check;
                if(convert==null){cell=new FrameLayout(PhotoPickerActivity.this);int side=Math.max(dp(86),(getResources().getDisplayMetrics().widthPixels-dp(30))/3);cell.setLayoutParams(new AbsListView.LayoutParams(-1,side));
                    img=new ImageView(PhotoPickerActivity.this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setBackgroundColor(0xffeeeeee);cell.addView(img,new FrameLayout.LayoutParams(-1,-1));
                    check=new TextView(PhotoPickerActivity.this);check.setTextSize(13);check.setTypeface(null,Typeface.BOLD);check.setGravity(Gravity.CENTER);FrameLayout.LayoutParams c=new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.TOP|Gravity.END);c.setMargins(0,dp(7),dp(7),0);cell.addView(check,c);
                } else {cell=(FrameLayout)convert;img=(ImageView)cell.getChildAt(0);check=(TextView)cell.getChildAt(1);}
                Uri uri=photos.get(pos);String key=uri.toString();img.setTag(key);img.setImageDrawable(null);
                int n=chosen.number(uri);check.setText(n==0?"":Integer.toString(n));check.setTextColor(Color.WHITE);check.setBackground(bg(n==0?0x77000000:0xff202020,Color.WHITE,3));cell.setContentDescription("Photo "+(pos+1)+(n==0?", not selected":", selected "+n));
                Bitmap hit=cache.get(key);if(hit!=null)img.setImageBitmap(hit);
                else {final ImageView target=img;try{images.execute(()->{try{Bitmap b=getContentResolver().loadThumbnail(uri,new Size(240,240),null);if(b!=null){cache.put(key,b);runOnUiThread(()->{if(!isDestroyed()&&key.equals(target.getTag()))target.setImageBitmap(b);});}}catch(Exception ignored){}});}catch(RejectedExecutionException ignored){}}
                return cell;
            }
        };
        grid.setAdapter(adapter);grid.setOnItemClickListener((p,v,pos,id)->{if(!chosen.toggle(photos.get(pos)))Toast.makeText(this,"Select up to "+BatchStore.MAX+" photos",Toast.LENGTH_SHORT).show();update();adapter.notifyDataSetChanged();});root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=new LinearLayout(this);Button cancel=button("Cancel",false);cancel.setOnClickListener(v->finish());bottom.addView(cancel,new LinearLayout.LayoutParams(0,dp(48),1));
        importButton=button("Import",true);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,dp(48),1);ip.leftMargin=dp(8);bottom.addView(importButton,ip);importButton.setOnClickListener(v->submit());root.addView(bottom);setContentView(root);update();
        if(allowed())load();else {
            if(Build.VERSION.SDK_INT>=34)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED},PERMISSION);
            else if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES},PERMISSION);
            else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},PERMISSION);
        }
    }
    void update(){int n=chosen.size();hint.setText(n==0?"Tap photos to select several (up to "+BatchStore.MAX+").":n+" selected · in selection order");importButton.setText(n==0?"Import":"Import ("+n+")");importButton.setEnabled(n>0);importButton.setAlpha(n>0?1f:.45f);}
    void load(){
        hint.setText("Loading photos…");new Thread(()->{
            ArrayList<Uri> result=new ArrayList<>();Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try(Cursor cursor=getContentResolver().query(collection,new String[]{MediaStore.Images.Media._ID},null,null,MediaStore.Images.Media.DATE_ADDED+" DESC, "+MediaStore.Images.Media._ID+" DESC")){
                if(cursor!=null)while(cursor.moveToNext())result.add(ContentUris.withAppendedId(collection,cursor.getLong(0)));
            }catch(Exception ignored){}
            runOnUiThread(()->{if(isDestroyed())return;photos.clear();photos.addAll(result);adapter.notifyDataSetChanged();update();if(photos.isEmpty())hint.setText("No accessible photos. Tap Files to browse.");});
        },"scanner-photo-list").start();
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] grants){super.onRequestPermissionsResult(req,p,grants);if(req==PERMISSION){if(allowed())load();else hint.setText("Photo access not granted. Tap Files to browse instead.");}}
    void submit(){ArrayList<Uri> items=chosen.values();if(items.isEmpty())return;Intent data=new Intent();ClipData clip=ClipData.newRawUri("Selected photos",items.get(0));for(int i=1;i<items.size();i++)clip.addItem(new ClipData.Item(items.get(i)));data.setClipData(clip);data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);setResult(RESULT_OK,data);finish();}
    @Override protected void onDestroy(){images.shutdownNow();cache.evictAll();super.onDestroy();}
}
