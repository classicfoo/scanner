package com.classicfoo.scanner;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;import android.net.Uri;import android.os.*;import android.provider.MediaStore;import android.view.*;import android.widget.*;
import java.io.*;import java.util.*;import java.text.SimpleDateFormat;
public class MainActivity extends Activity{
    static final int INK=0xff202020,MUTED=0xff666666,LINE=0xffdedede;
    static final int CAPTURE=20,IMPORT=21,EXPORT=22;
    LinearLayout root;Bitmap source,cropped,filtered;CornerView cropView;ZoomPhotoView image;int mode=0,screen=0;boolean aiPage=false,showOriginal=false;
    String captureName="",exportName="",documentId=null;File pageEditing=null;boolean busy=false;
    final Handler ui=new Handler(Looper.getMainLooper());
    boolean batchRunning=false;long lastScanState=-1;boolean scanReceiverRegistered=false;String batchMessage="";TextView batchStatus;BatchStore.Entry batchReview;
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    String random(){return UUID.randomUUID().toString().replace("-","");}
    File dir(String name){File f=new File(getFilesDir(),name);f.mkdirs();return f;}
    File exchange(String name){return new File(dir("exchange"),name);}
    TextView text(String s,int sp,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    GradientDrawable bg(int color,int stroke,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
    Button button(String label,boolean primary,Runnable action){Button b=PillControls.button(this,label,primary);b.setOnClickListener(v->{if(!busy)action.run();});return b;}
    ImageButton icon(int resource,String desc,Runnable action){ImageButton b=new ImageButton(this);b.setImageResource(resource);b.setContentDescription(desc);b.setScaleType(ImageView.ScaleType.CENTER);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x18000000),null,bg(Color.WHITE,0,24)));b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setOnClickListener(v->{if(!busy)action.run();});return b;}
    void w(LinearLayout row,View b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,p);}
    void reset(){root=col();root.setBackgroundColor(Color.WHITE);root.setPadding(dp(16),dp(10),dp(16),dp(12));root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(16),dp(10)+i.getSystemWindowInsetTop(),dp(16),dp(12)+i.getSystemWindowInsetBottom());return i;});setContentView(root);}
    void header(String title,String detail){TextView t=text(title,26,INK);t.setTypeface(null,Typeface.BOLD);root.addView(t);if(!detail.isEmpty()){TextView sub=text(detail,14,MUTED);sub.setPadding(0,dp(5),0,dp(14));root.addView(sub);}}
    private final BroadcastReceiver scanReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent intent){refreshScanState();}};
    @Override protected void onStart(){super.onStart();if(!scanReceiverRegistered){IntentFilter f=new IntentFilter(ScanProcessingService.CHANGE);if(Build.VERSION.SDK_INT>=33)registerReceiver(scanReceiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(scanReceiver,f);scanReceiverRegistered=true;}}
    @Override protected void onResume(){super.onResume();ScanProcessingService.focused(this,true);refreshScanState();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!getPreferences(MODE_PRIVATE).getBoolean("notifications-asked",false)){
            getPreferences(MODE_PRIVATE).edit().putBoolean("notifications-asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},81);
        }
    }
    @Override protected void onPause(){ScanProcessingService.focused(this,false);super.onPause();}
    @Override protected void onStop(){if(scanReceiverRegistered){unregisterReceiver(scanReceiver);scanReceiverRegistered=false;}super.onStop();}
    void refreshScanState(){
        ScanProcessingService.State st=ScanProcessingService.snapshot();
        if(st.version==0||st.version==lastScanState)return;
        lastScanState=st.version;
        if(st.running&&!Objects.equals(documentId,st.document))selectDocument(st.document);
        if(!Objects.equals(documentId,st.document))return;
        if(st.running){
            busy=true;batchRunning=st.batch;batchMessage=st.message;
            if(st.batch){if(screen!=9)showBatch();}else showSingleProgress(st.message);
        }else{
            busy=false;batchRunning=false;batchMessage=st.message;
            if(st.batch){if(screen!=9)showBatch();}
            else if(singleDraft().isFile()){if(st.ready&&restoreSingleResult())return;if(source==null)source=BitmapFactory.decodeFile(singleDraft().getPath());if(source!=null)showAiStart(st.message);else home();}
            else home();
        }
    }
    DocumentStore documents(){return new DocumentStore(getFilesDir());}
    boolean selectDocument(String id){
        if(!documents().exists(id))return false;
        documentId=id;getPreferences(MODE_PRIVATE).edit().putString("open-document",id).apply();return true;
    }
    SharedPreferences resumePrefs(){return getSharedPreferences(DocumentStore.resumePrefs(documentId),MODE_PRIVATE);}
    File documentRoot(){return documents().root(documentId);}
    File pageDir(){File f=documents().pageDir(documentId);f.mkdirs();return f;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(b!=null){captureName=b.getString("capture","");exportName=b.getString("export","");}
        ScanProcessingService.State running=ScanProcessingService.snapshot();
        if(running.running){selectDocument(running.document);refreshScanState();return;}
        lastScanState=running.version;
        String target=getIntent().getStringExtra("document");
        if(b!=null)target=b.getString("document");
        if(target==null)target=getPreferences(MODE_PRIVATE).getString("open-document",null);
        if(target==null&&!getPreferences(MODE_PRIVATE).getBoolean("documents-introduced",false)&&documents().unfinished(DocumentStore.LEGACY))target=DocumentStore.LEGACY;
        if(documents().hasLegacy()&&!documents().titles(DocumentStore.LEGACY).exists()){try{documents().rename(DocumentStore.LEGACY,"Existing scans");}catch(IOException ignored){}}
        getPreferences(MODE_PRIVATE).edit().putBoolean("documents-introduced",true).apply();
        if(target!=null)selectDocument(target);
        if(b==null&&isShare(getIntent())){showDocuments();chooseImportDocument(getIntent());return;}
        if(documentId!=null){openCurrent(true);return;}
        showDocuments();
    }
    boolean isShare(Intent i){return Intent.ACTION_SEND.equals(i.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(i.getAction());}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(!isShare(intent)){
            String id=intent.getStringExtra("document");
            if(!busy&&selectDocument(id))openCurrent(true);
            return;
        }
        if(busy||ScanProcessingService.snapshot().running){toast("Finish the current scan before importing more photos");return;}
        chooseImportDocument(intent);
    }
    void chooseImportDocument(Intent intent){
        if(busy)return;
        String[] ids=documents().ids();ArrayList<String> choices=new ArrayList<>();
        for(String id:ids)if(!documents().unfinished(id))choices.add(id);
        ArrayList<String> labels=new ArrayList<>();labels.add("New document");
        for(String id:choices)labels.add(documents().title(id));
        new AlertDialog.Builder(this).setTitle("Import into").setItems(labels.toArray(new String[0]),(d,i)->{
            if(i==0)newDocument(()->importShared(intent));
            else if(selectDocument(choices.get(i-1))){home();importShared(intent);}
        }).setNegativeButton("Cancel",null).show();
    }
    void importShared(Intent intent){
        if(documentId==null||documents().unfinished(documentId))return;
        if(Intent.ACTION_SEND.equals(intent.getAction())){Uri u=intent.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null)load(u,false);}
        else{ArrayList<Uri> items=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(items!=null)importSelected(items,false);}
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putString("capture",captureName);b.putString("export",exportName);b.putString("document",documentId);super.onSaveInstanceState(b);}
    BatchStore batch(){pageDir();return documents().batch(documentId);}
    File[] pages(){return documents().pages(documentId);}
    void openCurrent(boolean resume){
        if(documentId==null){showDocuments();return;}
        if(batch().active()){batch().finishIfDone();if(batch().active()){
            showBatch();if(resume&&resumePrefs().getBoolean("resume-batch",false)&&AiScan.paired(this))startBatch();return;
        }}
        if(singleDraft().isFile()){
            source=BitmapFactory.decodeFile(singleDraft().getPath());
            if(source!=null){if(restoreSingleResult())return;showAiStart("Resume your last scan.");if(resume&&resumePrefs().getBoolean("resume-single",false)&&AiScan.paired(this))runAi();return;}
        }
        home();
    }
    void showDocuments(){
        if(ScanProcessingService.snapshot().running){moveTaskToBack(true);return;}
        documentId=null;getPreferences(MODE_PRIVATE).edit().remove("open-document").apply();
        screen=10;pageEditing=null;source=null;cropped=null;filtered=null;cropView=null;image=null;aiPage=false;showOriginal=false;reset();
        LinearLayout bar=row();TextView title=text("Scanner",28,INK);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER_VERTICAL);bar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        ImageButton more=icon(R.drawable.ic_more,"Scanner settings",()->scannerSettings());bar.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(bar);
        if(!AiScan.paired(this))root.addView(button("Connect AI",false,()->pair(false)),new LinearLayout.LayoutParams(-1,dp(48)));
        ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        String[] ids=documents().ids();
        if(ids.length==0){TextView empty=text("No documents yet",19,MUTED);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(65),0,dp(35));list.addView(empty);}
        for(String id:ids){
            File[] pages=documents().pages(id);LinearLayout item=row();item.setPadding(0,dp(10),0,dp(10));
            ImageView img=new ImageView(this);img.setBackgroundColor(0xffeeeeee);img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setImageResource(R.drawable.ic_scanner);
            if(pages.length>0){Bitmap b=thumb(pages[0]);if(b!=null)img.setImageBitmap(b);}item.addView(img,new LinearLayout.LayoutParams(dp(54),dp(70)));
            LinearLayout details=col();details.setPadding(dp(12),0,0,0);TextView label=text(documents().title(id),18,INK);label.setTypeface(null,Typeface.BOLD);details.addView(label);
            details.addView(text(pages.length+(pages.length==1?" page":" pages")+(documents().unfinished(id)?" · Unfinished scan":""),14,MUTED));
            item.addView(details,new LinearLayout.LayoutParams(0,-2,1));Runnable open=()->{if(selectDocument(id))openCurrent(true);};
            img.setOnClickListener(v->open.run());details.setOnClickListener(v->open.run());
            ImageButton actions=icon(R.drawable.ic_more,"Rename "+documents().title(id),()->nameDocument(id,null));item.addView(actions,new LinearLayout.LayoutParams(dp(48),dp(48)));
            list.addView(item);View line=new View(this);line.setBackgroundColor(LINE);list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        }
        root.addView(button("New document",true,()->newDocument(null)),new LinearLayout.LayoutParams(-1,dp(48)));
    }
    void newDocument(Runnable after){
        try{String created=documents().createAuto();selectDocument(created);home();if(after!=null)after.run();}
        catch(IOException e){toast("Could not create document");}
    }
    void nameDocument(String id,Runnable after){
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Document name");name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        if(id!=null){name.setText(documents().title(id));name.setSelection(name.length());}
        LinearLayout box=col();box.setPadding(dp(20),dp(8),dp(20),0);box.addView(name);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(id==null?"New document":"Rename document").setView(box).setNegativeButton("Cancel",null).setPositiveButton(id==null?"Create":"Save",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();if(value.isEmpty()){name.setError("Enter a document name");return;}
            try{
                if(id==null){String created=documents().create(value);selectDocument(created);dialog.dismiss();home();if(after!=null)after.run();}
                else{documents().rename(id,value);dialog.dismiss();if(documentId==null)showDocuments();else home();}
            }catch(IOException e){toast("Could not save document name");}
        }));dialog.show();
    }
    Bitmap thumb(File f){BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;return BitmapFactory.decodeFile(f.getPath(),o);}
    void home(){
        if(documentId==null){showDocuments();return;}
        screen=0;pageEditing=null;source=null;cropped=null;filtered=null;cropView=null;image=null;aiPage=false;showOriginal=false;reset();File[] pages=pages();
        LinearLayout bar=row();Button back=button("‹",false,()->showDocuments());back.setContentDescription("All documents");bar.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView title=text(documents().title(documentId),24,INK);title.setPadding(dp(8),0,0,0);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER_VERTICAL);bar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        ImageButton more=icon(R.drawable.ic_more,"Rename document",()->nameDocument(documentId,null));bar.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(bar);
        if(!AiScan.paired(this)){root.addView(button("Connect AI",false,()->pair(false)),new LinearLayout.LayoutParams(-1,dp(48)));}
        if(pages.length>0){TextView count=text(pages.length+(pages.length==1?" page":" pages"),14,MUTED);count.setPadding(0,0,0,dp(8));root.addView(count);}
        ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        if(pages.length==0){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(65),dp(16),dp(35));TextView label=text("No pages yet",19,INK);label.setTypeface(null,Typeface.BOLD);empty.addView(label);TextView hint=text("Scan a document or import photos.",14,MUTED);hint.setGravity(Gravity.CENTER);hint.setPadding(0,dp(6),0,0);empty.addView(hint);list.addView(empty,new LinearLayout.LayoutParams(-1,-2));}
        for(int i=0;i<pages.length;i++){File f=pages[i];int number=i+1;
            LinearLayout r=row();r.setPadding(0,dp(10),0,dp(10));ImageView img=new ImageView(this);img.setImageBitmap(thumb(f));img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setBackgroundColor(0xffeeeeee);r.addView(img,new LinearLayout.LayoutParams(dp(68),dp(90)));
            LinearLayout detail=col();detail.setPadding(dp(12),0,0,0);TextView name=text("Page "+number,17,INK);name.setTypeface(null,Typeface.BOLD);detail.addView(name);detail.addView(text(originalFor(f).isFile()?"AI scan":"Scanned image",13,MUTED));detail.setOnClickListener(v->review(f));r.addView(detail,new LinearLayout.LayoutParams(0,-2,1));img.setOnClickListener(v->review(f));
            ImageButton remove=icon(R.drawable.ic_trash,"Remove page "+number,()->new AlertDialog.Builder(this).setTitle("Remove page "+number+"?").setMessage("This removes the scanned copy from this document. Your imported original remains untouched.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,k)->{if(f.delete()){originalFor(f).delete();home();}else toast("Could not remove page");}).show());r.addView(remove,new LinearLayout.LayoutParams(dp(48),dp(48)));list.addView(r);View line=new View(this);line.setBackgroundColor(LINE);list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        }
        if(pages.length>0){Button export=button("Export",true,()->exportMenu());LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,dp(48));layout.setMargins(dp(3),dp(4),dp(3),dp(6));root.addView(export,layout);}
        if(singleDraft().isFile()&&!batch().active()){root.addView(button("Resume scan",false,()->{source=BitmapFactory.decodeFile(singleDraft().getPath());if(source!=null){if(!restoreSingleResult())showAiStart("Resume your last scan.");}else toast("Could not open draft");}),new LinearLayout.LayoutParams(-1,dp(48)));}
        if(batch().active()){root.addView(button("Resume batch",true,()->showBatch()),new LinearLayout.LayoutParams(-1,dp(48)));}else if(!singleDraft().isFile()){LinearLayout add=row();w(add,button("Import photos",false,()->choosePhoto()));w(add,button("Scan",pages.length==0,()->capture()));root.addView(add);}
    }
    void scannerSettings(){
        String[] options=AiScan.paired(this)?new String[]{"About AI scanning","Disconnect AI"}:new String[]{"Connect AI","About AI scanning"};
        new AlertDialog.Builder(this).setTitle("Scanner").setItems(options,(d,i)->{
            String selected=options[i];
            if(selected.equals("Connect AI"))pair(false);
            else if(selected.equals("Disconnect AI"))new AlertDialog.Builder(this).setTitle("Disconnect AI?").setMessage("Your saved pages will remain on this phone.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(a,b)->{Credentials.clear(this);home();}).show();
            else new AlertDialog.Builder(this).setTitle("AI scanning").setMessage("Selected photos are sent to your VPS and OpenAI for image editing. AI can change details. Check the result against the original before using it.").setPositiveButton("OK",null).show();
        }).show();
    }
    String safeTitle(){return DocumentStore.exportTitle(documents().title(documentId));}
    String fileSize(long bytes){return bytes>=1000000?String.format(Locale.US,"%.2f MB",bytes/1000000.0):String.format(Locale.US,"%.0f KB",Math.max(1,bytes/1000.0));}
    void exportMenu(){
        File[] selected=pages();if(selected.length==0)return;
        final String title=safeTitle();final String doc=documentId;
        work("Calculating export sizes…",()->{
            ExportRaster raster=ExportRaster.prepare(selected,getCacheDir());
            return ()->{if(Objects.equals(doc,documentId))showExportOptions(selected,title,raster);else raster.close();};
        });
    }
    void showExportOptions(File[] selected,String title,ExportRaster raster){
        LinearLayout body=col();body.setPadding(dp(20),dp(8),dp(20),dp(12));
        LinearLayout type=row();body.addView(type);
        LinearLayout choices=col();body.addView(choices);
        TextView note=text("",13,MUTED);note.setPadding(0,dp(8),0,dp(10));body.addView(note);
        LinearLayout actions=row();body.addView(actions);
        final boolean[] pdf={true},transferred={false};final int[] choice={0};
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Export "+selected.length+(selected.length==1?" page":" pages")).setView(scroll).setNegativeButton("Cancel",null).create();
        Button pdfTab=button("PDF",true,()->{}),imageTab=button("Images",false,()->{});w(type,pdfTab);w(type,imageTab);
        final Runnable[] redraw=new Runnable[1];
        Runnable save=()->{
            int mode=choice[0];transferred[0]=true;dialog.dismiss();
            if(pdf[0]&&mode==3){raster.close();createTextPdf(selected,title,false);}
            else if(pdf[0])deliverRasterPdf(raster,mode,title,false);
            else deliverRasterImages(raster,mode,title,false);
        };
        Runnable share=()->{
            int mode=choice[0];transferred[0]=true;dialog.dismiss();
            if(pdf[0]&&mode==3){raster.close();createTextPdf(selected,title,true);}
            else if(pdf[0])deliverRasterPdf(raster,mode,title,true);
            else deliverRasterImages(raster,mode,title,true);
        };
        Button saveButton=button("Save",true,save),shareButton=button("Share",false,share);w(actions,saveButton);w(actions,shareButton);
        redraw[0]=()->{
            choices.removeAllViews();String[] labels={"Colour","Grayscale","Black & white","AI Text PDF"};
            RadioGroup radios=new RadioGroup(this);radios.setOrientation(1);
            int count=pdf[0]?4:3;
            for(int i=0;i<count;i++){
                RadioButton radio=new RadioButton(this);radio.setId(View.generateViewId());radio.setTag(i);radio.setTextColor(INK);radio.setTextSize(15);
                String size=i==3?"~"+(selected.length*10)+"–"+(selected.length*50)+" KB":fileSize(pdf[0]?raster.pdfBytes(i):raster.imageBytes(i));
                radio.setText(labels[i]+"  ·  "+size);radio.setPadding(dp(6),dp(4),0,dp(4));radio.setMinHeight(dp(48));radios.addView(radio,new RadioGroup.LayoutParams(-1,-2));
                if(i==choice[0])radios.check(radio.getId());
            }
            choices.addView(radios);
            Runnable updateHint=()->{
                note.setText(choice[0]==3?"Estimate only until AI transcription is ready. Text may be misread; signatures and graphics may be missing. Uses your selected source pages online.":choice[0]==2?"Actual size. Pure black and white may lose faint marks. Your saved scans are unchanged.":choice[0]==1?"Actual size. Colour is removed, but shades of gray are retained.":"Actual size. Original scan colours and resolution retained.");
                saveButton.setText(choice[0]==3?"Generate & save":"Save");shareButton.setText(choice[0]==3?"Generate & share":"Share");
                saveButton.setEnabled(choice[0]!=3||AiScan.paired(this));shareButton.setEnabled(saveButton.isEnabled());
                if(choice[0]==3&&!AiScan.paired(this))note.append("\nConnect AI in Settings first.");
            };
            radios.setOnCheckedChangeListener((g,id)->{View v=g.findViewById(id);if(v!=null){choice[0]=(Integer)v.getTag();updateHint.run();}});
            updateHint.run();pdfTab.setAlpha(pdf[0]?1f:.55f);imageTab.setAlpha(pdf[0]?.55f:1f);
        };
        pdfTab.setOnClickListener(v->{if(!pdf[0]){pdf[0]=true;choice[0]=0;redraw[0].run();}});
        imageTab.setOnClickListener(v->{if(pdf[0]){pdf[0]=false;choice[0]=0;redraw[0].run();}});
        redraw[0].run();
        dialog.setOnDismissListener(d->{if(!transferred[0])raster.close();});dialog.show();
    }
    void deliverRasterPdf(ExportRaster raster,int mode,String title,boolean share){
        work("Preparing PDF…",()->{
            try(ExportRaster close=raster){
                String name="scan-"+random()+".pdf";File f=exchange(name);
                BatchStore.copy(raster.pdfs[mode],f);ScanProvider.setDisplayName(f,title+".pdf");
                return ()->offerPdf(name,title+".pdf",share);
            }
        });
    }
    void offerPdf(String name,String displayName,boolean share){
        exportName=name;Uri uri=ScanProvider.uri(name);
        if(share){Intent i=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri);i.setClipData(ClipData.newRawUri("Document",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Share PDF"));}
        else{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,displayName);startActivityForResult(i,EXPORT);}
    }
    String extension(File f){return f.getName().endsWith(".png")?".png":".jpg";}
    String imageMime(File f){return extension(f).equals(".png")?"image/png":"image/jpeg";}
    String imageName(String title,int index,File f){return String.format(Locale.US,"%s-%03d%s",title,index+1,extension(f));}
    void deliverRasterImages(ExportRaster raster,int mode,String title,boolean share){
        work(share?"Preparing images…":"Saving images…",()->{
            try(ExportRaster close=raster){
                File[] files=raster.images[mode];
                if(share){
                    ArrayList<Uri> uris=new ArrayList<>();ArrayList<File> copies=new ArrayList<>();String prefix="scan-"+random();
                    try{
                        for(int i=0;i<files.length;i++){
                            String name=imageName(prefix,i,files[i]);File f=exchange(name);copies.add(f);BatchStore.copy(files[i],f);
                            ScanProvider.setDisplayName(f,imageName(title,i,files[i]));uris.add(ScanProvider.uri(name));
                        }
                    }catch(Exception e){for(File f:copies){f.delete();new File(f.getParentFile(),f.getName()+".display-name").delete();}throw e;}
                    return ()->{Intent intent=new Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*");intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
                        ClipData clip=ClipData.newRawUri("Scanned pages",uris.get(0));for(int i=1;i<uris.size();i++)clip.addItem(new ClipData.Item(uris.get(i)));
                        intent.setClipData(clip);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(intent,"Share images"));};
                }
                ArrayList<Uri> staged=new ArrayList<>();ContentResolver resolver=getContentResolver();long now=System.currentTimeMillis();
                try{
                    for(int i=0;i<files.length;i++){
                        ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,imageName(title,i,files[i]));
                        v.put(MediaStore.Images.Media.MIME_TYPE,imageMime(files[i]));v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Scanner");
                        v.put(MediaStore.Images.Media.IS_PENDING,1);v.put(MediaStore.Images.Media.DATE_TAKEN,now-i*1000L);
                        Uri uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Cannot create image");staged.add(uri);
                        try(InputStream in=new FileInputStream(files[i]);OutputStream out=resolver.openOutputStream(uri,"w")){if(out==null)throw new IOException();byte[] buffer=new byte[32768];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);}
                    }
                    for(Uri uri:staged){ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.IS_PENDING,0);if(resolver.update(uri,v,null,null)!=1)throw new IOException();}
                }catch(Exception e){for(Uri uri:staged)try{resolver.delete(uri,null,null);}catch(Exception ignored){}throw e;}
                return ()->toast(files.length+" image"+(files.length==1?"":"s")+" saved to Gallery");
            }
        });
    }
    void createTextPdf(File[] selected,String title,boolean preferShare){
        if(busy||!AiScan.paired(this))return;
        busy=true;AiScan.Control control=new AiScan.Control();
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Transcribing page 1 of "+selected.length+"…");progress.setIndeterminate(true);progress.setCancelable(false);
        progress.setButton(DialogInterface.BUTTON_NEGATIVE,"Cancel",(DialogInterface.OnClickListener)null);progress.show();
        progress.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{control.cancel();progress.setMessage("Cancelling…");v.setEnabled(false);});
        new Thread(()->{
            String name="scan-"+random()+".pdf";File output=exchange(name);
            try{
                ArrayList<org.json.JSONObject> layouts=new ArrayList<>();
                for(int i=0;i<selected.length;i++){
                    if(control.cancelled)throw new AiScan.Cancelled(true);
                    final int page=i+1;ui.post(()->{if(!isDestroyed()&&!control.cancelled)progress.setMessage("Transcribing page "+page+" of "+selected.length+"…");});
                    File original=originalFor(selected[i]);layouts.add(AiScan.transcribe(this,original.isFile()?original:selected[i],control));
                }
                if(control.cancelled)throw new AiScan.Cancelled(true);
                TextPdf.write(layouts,output);String label=title+" - AI transcription.pdf";ScanProvider.setDisplayName(output,label);
                ui.post(()->{busy=false;if(isFinishing()||isDestroyed()){output.delete();return;}progress.dismiss();if(control.cancelled){output.delete();toast("Transcription cancelled. Scans retained.");return;}
                    LinearLayout box=col();box.setPadding(dp(20),dp(8),dp(20),dp(14));box.addView(text("Actual size: "+fileSize(output.length())+" · "+selected.length+" source pages",16,INK));
                    TextView disclaimer=text("AI transcription may contain errors or omit non-text elements. Compare with your original scan before use. Not an official copy.",14,MUTED);disclaimer.setPadding(0,dp(10),0,dp(10));box.addView(disclaimer);
                    AlertDialog ready=new AlertDialog.Builder(this).setTitle("AI Text PDF ready").setView(box).setNegativeButton("Cancel",null).create();
                    box.addView(button("Preview PDF",false,()->{try{Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(ScanProvider.uri(name),"application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(view);}catch(Exception e){toast("No PDF viewer available");}}));
                    LinearLayout buttons=row();w(buttons,button("Save",!preferShare,()->{ready.dismiss();offerPdf(name,label,false);}));w(buttons,button("Share",preferShare,()->{ready.dismiss();offerPdf(name,label,true);}));box.addView(buttons);ready.show();
                });
            }catch(Exception e){output.delete();ui.post(()->{busy=false;if(!isFinishing()&&!isDestroyed()){progress.dismiss();toast(control.cancelled?"Transcription cancelled. Scans retained.":"Could not generate text PDF. Scans retained.");}});}
        },"scanner-text-export").start();
    }
    void saveImages(File[] selected){saveImages(selected,false);}
    void saveImages(File[] selected,boolean compact){
        if(selected.length==0)return;
        work("Saving images…",()->{
            ContentResolver resolver=getContentResolver();long now=System.currentTimeMillis();
            String prefix=safeTitle();
            int count;try(CompactScan prepared=new CompactScan()){count=ImageExport.save(prepared.prepare(selected,getCacheDir(),compact),prefix,new ImageExport.Destination<Uri>(){
                @Override public Uri create(String name,int index)throws IOException{
                    ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);
                    v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Scanner");
                    v.put(MediaStore.Images.Media.IS_PENDING,1);v.put(MediaStore.Images.Media.DATE_TAKEN,now-index*1000L);
                    Uri uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Cannot create image");return uri;
                }
                @Override public OutputStream open(Uri uri)throws IOException{return resolver.openOutputStream(uri,"w");}
                @Override public void publish(Uri uri)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.IS_PENDING,0);if(resolver.update(uri,v,null,null)!=1)throw new IOException("Cannot publish image");}
                @Override public void rollback(Uri uri){resolver.delete(uri,null,null);}
            });}
            return ()->toast(count+(count==1?" image saved":" images saved")+" to Gallery · Scanner");
        });
    }
    void shareImages(File[] selected,boolean compact){
        if(selected.length==0)return;
        work("Preparing images…",()->{
            ArrayList<Uri> uris=new ArrayList<>();ArrayList<File> copies=new ArrayList<>();String prefix="scan-"+random();
            try(CompactScan prepared=new CompactScan()){
                File[] exports=prepared.prepare(selected,getCacheDir(),compact);
                for(int i=0;i<exports.length;i++){
                    String name=ImageExport.name(prefix,i);File f=exchange(name);copies.add(f);BatchStore.copy(exports[i],f);ScanProvider.setDisplayName(f,ImageExport.name(safeTitle(),i));uris.add(ScanProvider.uri(name));
                }
            }catch(Exception e){for(File f:copies){f.delete();new File(f.getParentFile(),f.getName()+".display-name").delete();}throw e;}
            return ()->{
                Intent intent=new Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg");intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
                ClipData clip=ClipData.newRawUri("Scanned pages",uris.get(0));for(int i=1;i<uris.size();i++)clip.addItem(new ClipData.Item(uris.get(i)));
                intent.setClipData(clip);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(intent,"Share images"));
            };
        });
    }
    void choosePhoto(){startActivityForResult(new Intent(this,PhotoPickerActivity.class),IMPORT);}
    void chooseFiles(){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);}catch(Exception e){toast("No photo picker available");}}
    void capture(){try{captureName="capture-"+random()+".jpg";File f=exchange(captureName);if(!f.createNewFile())throw new IOException();Uri uri=ScanProvider.uri(captureName);Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,uri);i.setClipData(ClipData.newRawUri("Capture",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(i,CAPTURE);}catch(Exception e){toast("Camera unavailable; import a photo instead");}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==IMPORT&&result==PhotoPickerActivity.FILES){chooseFiles();return;}if(result!=RESULT_OK)return;
        if(req==CAPTURE&&!captureName.isEmpty()){File f=exchange(captureName);if(f.length()>0)load(ScanProvider.uri(captureName));else toast("No full-size image returned by camera");}
        if(req==IMPORT&&data!=null){
            ArrayList<Uri> selected=new ArrayList<>();ClipData clip=data.getClipData();
            if(clip!=null){for(int i=0;i<clip.getItemCount();i++){Uri uri=clip.getItemAt(i).getUri();if(uri!=null&&!selected.contains(uri))selected.add(uri);}}
            else if(data.getData()!=null)selected.add(data.getData());
            importSelected(selected,true);
        }
        if(req==EXPORT&&data!=null&&data.getData()!=null&&!exportName.isEmpty()){String name=exportName;Uri output=data.getData();work("Saving…",()->{try(InputStream in=new FileInputStream(exchange(name));OutputStream out=getContentResolver().openOutputStream(output,"w")){if(out==null)throw new IOException();byte[] b=new byte[32768];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}return ()->toast("Saved");});}
    }
    interface Work{Runnable run()throws Exception;}
    void work(String name,Work task){if(busy)return;busy=true;ProgressDialog p=new ProgressDialog(this);p.setMessage(name);p.setCancelable(false);p.show();new Thread(()->{try{Runnable result=task.run();ui.post(()->{busy=false;if(!isFinishing()&&!isDestroyed()){p.dismiss();result.run();}});}catch(Throwable e){ui.post(()->{busy=false;if(!isFinishing()&&!isDestroyed()){p.dismiss();toast("Could not complete this operation. Original retained.");}});}},"scanner-processing").start();}
    void load(Uri uri){load(uri,true);}
    File singleDraft(){return new File(documentRoot(),"single-draft.jpg");}
    File singleClean(){return new File(documentRoot(),"single-clean.jpg");}
    boolean restoreSingleResult(){if(!singleClean().isFile())return false;filtered=BitmapFactory.decodeFile(singleClean().getPath());if(filtered==null)return false;aiPage=true;showOriginal=false;showAiReview();return true;}
    void discardSingle(){resumePrefs().edit().putBoolean("resume-single",false).apply();singleDraft().delete();singleClean().delete();getSharedPreferences(DocumentStore.singlePrefs(documentId),MODE_PRIVATE).edit().clear().apply();home();}
    void load(Uri uri,boolean auto){work("Opening photo…",()->{Bitmap b=ScanImage.decode(this,uri);singleClean().delete();writeBitmap(b,singleDraft());return ()->{source=b;aiPage=false;showOriginal=false;if(AiScan.paired(this)&&auto)runAi();else showAiStart(AiScan.paired(this)?"Clean this selected photo with AI.":"Connect AI to clean this page.");};});}
    void pair(boolean resume){
        LinearLayout content=col();content.setPadding(dp(20),dp(8),dp(20),0);
        content.addView(text("AI scans send the selected photo to your VPS and OpenAI's image editor. The generated copy can change text or details. Compare it with the original before using it. Your original is retained on this phone.",14,MUTED));
        EditText code=new EditText(this);code.setHint("One-time pairing code");code.setSingleLine(true);code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);content.addView(code);
        new AlertDialog.Builder(this).setTitle("Connect AI scanner").setView(content).setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,k)->{
            String value=code.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(!value.matches("[a-f0-9]{32}")){toast("Enter the 32-character code");return;}
            work("Connecting…",()->{try{AiScan.pair(this,value);return ()->{if(documentId!=null&&batch().active()){showBatch();startBatch();}else if(resume&&source!=null)runAi();else home();};}catch(Exception e){return ()->{toast("Pairing failed or code expired");if(documentId!=null&&batch().active())showBatch();else if(resume)showAiStart("Connect AI to clean this page.");};}});
        }).show();
    }
    void importSelected(List<Uri> selected,boolean auto){
        if(selected.isEmpty())return;if(batch().active()){toast("Finish the current batch first");return;}
        if(selected.size()==1){load(selected.get(0),auto);return;}
        if(selected.size()>BatchStore.MAX){toast("Select up to "+BatchStore.MAX+" photos at a time");return;}
        List<Uri> uris=new ArrayList<>(selected);
        work("Preparing "+uris.size()+" photos…",()->{
            BatchStore store=batch();File stage=store.staging();long timestamp=System.currentTimeMillis();
            try{
                for(int i=0;i<uris.size();i++){
                    BatchStore.Entry entry=BatchStore.add(stage,i,timestamp);
                    Bitmap b=ScanImage.decode(this,uris.get(i));
                    try{writeBitmap(b,entry.original());}finally{b.recycle();}
                }
                store.install(stage);
            }catch(Exception e){BatchStore.remove(stage);throw e;}
            return ()->{batchMessage="";showBatch();if(auto&&AiScan.paired(this))startBatch();};
        });
    }
    void writeBitmap(Bitmap bitmap,File target)throws IOException{
        File tmp=File.createTempFile("image-",".tmp",target.getParentFile());
        try{try(FileOutputStream out=new FileOutputStream(tmp)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException();out.getFD().sync();}if(!tmp.renameTo(target))throw new IOException();}finally{tmp.delete();}
    }
    void showBatch(){
        BatchStore store=batch();store.finishIfDone();if(!store.active()){home();return;}
        screen=6;source=null;filtered=null;image=null;reset();
        int total=store.entries().length;
        int processed=total-store.pending();
        header(documents().title(documentId),processed+" of "+total+" processed");
        root.addView(PillControls.progress(this,processed,total),PillControls.progressLayout(this));
        batchStatus=text(batchMessage.isEmpty()?"AI cleans one page at a time, in selection order.":batchMessage,14,MUTED);
        batchStatus.setPadding(0,0,0,dp(12));root.addView(batchStatus);
        ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        for(BatchStore.Entry e:store.entries()){
            LinearLayout r=row();r.setPadding(0,dp(7),0,dp(7));
            ImageView preview=new ImageView(this);preview.setImageBitmap(thumb(e.ready()?e.clean():e.original()));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);r.addView(preview,new LinearLayout.LayoutParams(dp(56),dp(74)));
            LinearLayout details=col();details.setPadding(dp(12),0,0,0);details.addView(text("Page "+store.number(e),16,INK));details.addView(text(store.done(e)?"Reviewed":e.ready()?"Ready · tap to preview":"Waiting",13,MUTED));r.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            if(e.ready()&&!store.done(e)){r.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x18000000),null,bg(Color.WHITE,0,8)));r.setOnClickListener(v->showReadyPreview(e));r.setContentDescription("Preview page "+store.number(e));}
            list.addView(r);
        }
        if(batchRunning){
            Button pause=button(ScanProcessingService.isPausing()?"Pausing after this page…":"Pause after this page",false,()->{});
            pause.setOnClickListener(v->{ScanProcessingService.pause(this);pause.setText("Pausing after this page…");pause.setEnabled(false);});pause.setEnabled(!ScanProcessingService.isPausing());root.addView(pause,new LinearLayout.LayoutParams(-1,dp(48)));
            Button cancel=button("Cancel current scan",false,()->{});cancel.setOnClickListener(v->{ScanProcessingService.cancel(this);cancel.setText("Cancelling…");cancel.setEnabled(false);});root.addView(cancel,new LinearLayout.LayoutParams(-1,dp(48)));return;
        }
        if(store.pending()>0){
            Button run=button(AiScan.paired(this)?"Continue cleanup":"Connect AI",true,()->{if(AiScan.paired(this))startBatch();else pair(false);});root.addView(run,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        if(store.pending()==0&&store.ready()>0){
            Button all=button("Add all & export",true,()->work("Adding scans…",()->{store.commitAllReady();store.finishIfDone();return ()->{home();exportMenu();};}));
            root.addView(all,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        if(store.review()!=null){
            Button review=button(store.pending()==0?"Review individually":"Review next page",store.pending()!=0,()->reviewNextBatch());root.addView(review,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        LinearLayout bottom=row();w(bottom,button("Back",false,()->home()));w(bottom,button("Discard batch",false,()->new AlertDialog.Builder(this).setTitle("Discard unfinished batch?").setMessage("Reviewed pages and original photos remain unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Discard",(d,k)->{BatchStore.remove(store.root);home();}).show()));root.addView(bottom);
    }
    void startBatch(){
        if(busy||ScanProcessingService.snapshot().running)return;
        if(!batch().active())return;if(!AiScan.paired(this)){pair(false);return;}
        ScanProcessingService.start(this,true,documentId);refreshScanState();
    }
    Bitmap batchPreview(File f){BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),b);int sample=1;while(Math.max(b.outWidth,b.outHeight)/sample>3500)sample*=2;b.inJustDecodeBounds=false;b.inSampleSize=sample;return BitmapFactory.decodeFile(f.getPath(),b);}
    void showReadyPreview(BatchStore.Entry entry){
        if(!entry.ready())return;screen=9;reset();
        header("Page "+batch().number(entry),"AI scan · compare with original");
        ZoomPhotoView preview=new ZoomPhotoView(this);preview.setBackgroundColor(0xffeeeeee);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout toggles=row();Button ai=button("AI scan",true,()->{}),original=button("Original",false,()->{});
        w(toggles,ai);w(toggles,original);root.addView(toggles);
        final java.util.concurrent.atomic.AtomicInteger sequence=new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Consumer<Boolean> show=(useOriginal)->{
            int request=sequence.incrementAndGet();File selected=useOriginal?entry.original():entry.clean();
            ai.setText(useOriginal?"AI scan":"AI scan ✓");original.setText(useOriginal?"Original ✓":"Original");
            new Thread(()->{Bitmap bitmap=batchPreview(selected);ui.post(()->{
                if(screen==9&&sequence.get()==request&&!isDestroyed()&&preview.isAttachedToWindow())preview.setImageBitmap(bitmap);
                else if(bitmap!=null)bitmap.recycle();
            });},"scanner-preview").start();
        };
        ai.setOnClickListener(v->show.accept(false));original.setOnClickListener(v->show.accept(true));
        Button back=button("Back to batch",true,()->{});back.setOnClickListener(v->showBatch());root.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));show.accept(false);
    }
    void reviewNextBatch(){
        BatchStore store=batch();store.finishIfDone();BatchStore.Entry entry=store.review();
        if(entry==null){store.finishIfDone();home();return;}
        work("Opening page…",()->{
            Bitmap original=batchPreview(entry.original());if(original==null)throw new IOException();
            Bitmap cleaned=entry.ready()?batchPreview(entry.clean()):null;if(entry.ready()&&cleaned==null)throw new IOException();
            return ()->{source=original;filtered=cleaned;batchReview=entry;showOriginal=cleaned==null;showBatchReview();};
        });
    }
    void showBatchReview(){
        screen=7;BatchStore store=batch();BatchStore.Entry e=batchReview;reset();
        header("Page "+store.number(e)+" of "+store.entries().length,filtered!=null?"Compare AI scan against the original before adding.":"No AI result yet. Retry cleanup or use the original.");
        ZoomPhotoView preview=new ZoomPhotoView(this);preview.setImageBitmap(showOriginal?source:filtered);preview.setBackgroundColor(0xffeeeeee);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        if(filtered!=null){LinearLayout toggle=row();w(toggle,button("AI scan",!showOriginal,()->{showOriginal=false;showBatchReview();}));w(toggle,button("Original",showOriginal,()->{showOriginal=true;showBatchReview();}));root.addView(toggle);}
        else if(e.attempted().exists()){
            root.addView(button("Retry AI cleanup",false,()->new AlertDialog.Builder(this).setTitle("Retry this page?").setMessage("A previous request may have completed. Retrying sends this selected photo again.").setNegativeButton("Cancel",null).setPositiveButton("Retry",(d,k)->{try{BatchStore.retry(e);showBatch();startBatch();}catch(IOException ex){toast("Could not retry");}}).show()),new LinearLayout.LayoutParams(-1,dp(48)));
        }else root.addView(button("Clean with AI",false,()->{showBatch();startBatch();}),new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout actions=row();w(actions,button("Back",false,()->showBatch()));
        Button exclude=button("Exclude",false,()->work("Excluding page…",()->{BatchStore.skip(e);return ()->reviewNextBatch();}));exclude.setContentDescription("Exclude this page from the document");w(actions,exclude);
        w(actions,button(showOriginal?"Use original":"Add page",true,()->{boolean keepOriginal=showOriginal;work("Saving page…",()->{store.commit(e,keepOriginal);return ()->reviewNextBatch();});}));root.addView(actions);
    }
    void showAiStart(String detail){
        screen=4;reset();header("Scan document",detail);
        ZoomPhotoView preview=new ZoomPhotoView(this);preview.setImageBitmap(source);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=row();w(controls,button("Cancel",false,()->discardSingle()));w(controls,button(AiScan.paired(this)?"Clean scan":"Connect AI",true,()->{if(AiScan.paired(this))runAi();else pair(true);}));root.addView(controls);
        Button local=button("Use offline crop instead",false,()->work("Finding edges…",()->{float[] c=ScanImage.detect(source);return ()->{aiPage=false;showCrop(c);};}));root.addView(local,new LinearLayout.LayoutParams(-1,dp(48)));
    }
    void runAi(){
        if(busy||ScanProcessingService.snapshot().running)return;if(restoreSingleResult())return;
        ScanProcessingService.start(this,false,documentId);refreshScanState();
    }
    void showSingleProgress(String message){
        screen=8;reset();header("Cleaning document",message+" You can switch apps while this runs.");
        if(source==null&&singleDraft().isFile())source=BitmapFactory.decodeFile(singleDraft().getPath());
        ZoomPhotoView preview=new ZoomPhotoView(this);preview.setImageBitmap(source);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(INK));root.addView(progress,PillControls.progressLayout(this));
        Button cancel=button("Cancel",false,()->{});cancel.setOnClickListener(v->{ScanProcessingService.cancel(this);cancel.setText("Cancelling…");cancel.setEnabled(false);});root.addView(cancel,new LinearLayout.LayoutParams(-1,dp(48)));
    }
    void showAiReview(){
        screen=5;reset();header("Review scan","AI-generated copy. Check text, numbers and signatures against the original.");
        image=new ZoomPhotoView(this);image.setBackgroundColor(0xffeeeeee);image.setImageBitmap(showOriginal?source:filtered);root.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout toggle=row();w(toggle,button("AI scan",!showOriginal,()->{showOriginal=false;showAiReview();}));w(toggle,button("Original",showOriginal,()->{showOriginal=true;showAiReview();}));root.addView(toggle);
        LinearLayout actions=row();w(actions,button("Cancel",false,()->discardSingle()));w(actions,button(showOriginal?"Use original":"Add page",true,()->{if(showOriginal){filtered=source;aiPage=false;}savePage();}));root.addView(actions);
    }
    File originalFor(File f){return new File(f.getParentFile(),f.getName()+".original");}

    void showCrop(float[] corners){
        screen=1;reset();header("Crop document","Drag the four corners to the edges of the paper.");
        cropView=new CornerView(this);cropView.set(source,corners);root.addView(cropView,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=row();w(controls,button("Rotate",false,()->work("Rotating…",()->{Bitmap b=ScanImage.rotate(source);float[] pts=ScanImage.detect(b);return ()->{source=b;showCrop(pts);};})));w(controls,button("Full image",false,()->cropView.set(source,ScanMath.full())));w(controls,button("Auto",false,()->work("Finding edges…",()->{float[] pts=ScanImage.detect(source);return ()->cropView.set(source,pts);})));root.addView(controls);
        LinearLayout bottom=row();w(bottom,button("Cancel",false,()->discardSingle()));w(bottom,button("Next",true,()->{float[] p=cropView.getCorners();work("Straightening page…",()->{Bitmap b=ScanImage.crop(source,p);return ()->{cropped=b;filtered=b;mode=0;showFilter();};});}));root.addView(bottom);
    }
    void showFilter(){
        screen=2;reset();header("Review scan","Check that all text and signatures remain readable.");
        image=new ZoomPhotoView(this);image.setImageBitmap(filtered);image.setBackgroundColor(0xffeeeeee);root.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout modes=row();String[] labels={"Colour","Grey","Remove shadows"};for(int i=0;i<3;i++){int selected=i;Button choice=button(labels[i],mode==i,()->changeFilter(selected));choice.setTextSize(13);choice.setContentDescription(i==2?"Remove shadows, clean grayscale":labels[i]);w(modes,choice);}root.addView(modes);
        LinearLayout actions=row();w(actions,button("Back",false,()->{filtered=null;cropped=null;showCrop(cropView==null?ScanImage.detect(source):cropView.getCorners());}));w(actions,button("Add page",true,()->savePage()));root.addView(actions);
    }
    void changeFilter(int selected){if(selected==mode)return;work("Cleaning page…",()->{Bitmap b=ScanImage.filter(cropped,selected);return ()->{filtered=b;mode=selected;showFilter();};});}
    void savePage(){Bitmap b=filtered,original=source;boolean keep=aiPage;work("Saving page…",()->{File d=pageDir(),tmp=File.createTempFile("page-",".tmp",d);File f=new File(d,String.format(Locale.US,"%013d",System.currentTimeMillis())+"-"+random()+".jpg");File side=originalFor(f);try{try(FileOutputStream out=new FileOutputStream(tmp)){if(!b.compress(Bitmap.CompressFormat.JPEG,97,out))throw new IOException();out.getFD().sync();}if(keep){try(FileOutputStream out=new FileOutputStream(side)){if(!original.compress(Bitmap.CompressFormat.JPEG,97,out))throw new IOException();out.getFD().sync();}}if(!tmp.renameTo(f))throw new IOException();}catch(Exception e){tmp.delete();side.delete();throw e;}singleDraft().delete();singleClean().delete();return ()->home();});}
    void review(File f){
        screen=3;pageEditing=f;reset();header("Scanned page",originalFor(f).isFile()?"AI-generated copy. Original available for comparison.":"Save or share the cleaned image.");
        ZoomPhotoView preview=new ZoomPhotoView(this);preview.setImageBitmap(batchPreview(f));preview.setBackgroundColor(0xffeeeeee);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        if(originalFor(f).isFile()){LinearLayout compare=row();w(compare,button("AI scan",false,()->preview.setImageBitmap(batchPreview(f))));w(compare,button("Original",false,()->preview.setImageBitmap(batchPreview(originalFor(f)))));root.addView(compare);Button saveOriginal=button("Save original",false,()->export(false,originalFor(f),false));root.addView(saveOriginal,new LinearLayout.LayoutParams(-1,dp(48)));}
        LinearLayout actions=row();w(actions,button("Back",false,()->home()));w(actions,button("Save image",false,()->saveImages(new File[]{f})));w(actions,button("Share image",true,()->export(false,f,true)));root.addView(actions);
    }
    File generatePdf(File[] pages,File output)throws Exception{
        if(pages.length==0)throw new IOException();PdfDocument doc=new PdfDocument();
        try{for(int i=0;i<pages.length;i++){Bitmap b=BitmapFactory.decodeFile(pages[i].getPath());if(b==null)throw new IOException();
            PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,i+1).create());Canvas c=page.getCanvas();c.drawColor(Color.WHITE);
            float scale=Math.min(575f/b.getWidth(),822f/b.getHeight());float w=b.getWidth()*scale,h=b.getHeight()*scale;RectF dest=new RectF((595-w)/2,(842-h)/2,(595+w)/2,(842+h)/2);c.drawBitmap(b,null,dest,new Paint(Paint.FILTER_BITMAP_FLAG));doc.finishPage(page);b.recycle();}
            try(OutputStream out=new FileOutputStream(output)){doc.writeTo(out);}
        }finally{doc.close();}return output;
    }
    void export(boolean pdf,File page,boolean share){export(pdf,page,share,false);}
    void export(boolean pdf,File page,boolean share,boolean compact){File[] f=pages();if(pdf&&f.length==0)return;work(pdf?"Creating PDF…":"Preparing image…",()->{
        String name="scan-"+random()+(pdf?".pdf":".jpg");File out=exchange(name);if(pdf&&compact){try(CompactScan prepared=new CompactScan()){CompactPdf.write(prepared.prepare(f,getCacheDir(),true),out);}}else if(pdf)generatePdf(f,out);else try(InputStream in=new FileInputStream(page);OutputStream stream=new FileOutputStream(out)){byte[] b=new byte[32768];for(int n;(n=in.read(b))!=-1;)stream.write(b,0,n);}
        String displayName=pdf?safeTitle()+".pdf":ImageExport.name(safeTitle(),Math.max(0,Arrays.asList(f).indexOf(page)));ScanProvider.setDisplayName(out,displayName);
        return ()->{exportName=name;String mime=pdf?"application/pdf":"image/jpeg";if(share){Uri uri=ScanProvider.uri(name);Intent i=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri);i.setClipData(ClipData.newRawUri("Document",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Share document"));}else{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,displayName);startActivityForResult(i,EXPORT);}};
    });}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){
        if(screen==9){showBatch();return;}if(busy){if(ScanProcessingService.snapshot().running){moveTaskToBack(true);}return;}
        if(screen==7){showBatch();}else if(screen==5){showAiStart("Review cancelled. Original retained.");}else if(screen==2){filtered=null;cropped=null;showCrop(cropView==null?ScanImage.detect(source):cropView.getCorners());}else if(screen==0)showDocuments();else if(screen!=10)home();else super.onBackPressed();
    }
}
