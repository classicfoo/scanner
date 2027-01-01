package com.classicfoo.scanner;

import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import org.json.*;
import java.io.*;
import java.util.List;

/** Text only. Original images stay in their document; no image pixels enter this PDF. */
final class TextPdf {
    static void write(List<JSONObject> layouts,File output)throws Exception{
        PdfDocument doc=new PdfDocument();
        try {
            int pageNumber=0;
            for(JSONObject layout:layouts){
                JSONArray lines=layout.getJSONArray("lines");
                if(lines.length()<1||lines.length()>300)throw new IOException("Invalid transcription");
                PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,++pageNumber).create());
                Canvas c=page.getCanvas();c.drawColor(Color.WHITE);
                Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);ink.setColor(Color.BLACK);ink.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
                for(int i=0;i<lines.length();i++){
                    JSONObject line=lines.getJSONObject(i);String value=line.getString("text").replace('\t',' ');
                    double x=line.getDouble("x"),y=line.getDouble("y"),w=line.getDouble("w"),h=line.getDouble("h");
                    if(value.isEmpty()||value.length()>1000||!Double.isFinite(x+y+w+h)||x<0||y<0||w<=0||h<=0||x+w>1.051||y+h>1.051)throw new IOException("Invalid text line");
                    float left=24+(float)x*547,top=20+(float)y*777;
                    float size=Math.max(4,Math.min(32,(float)h*777*.80f));ink.setTextSize(size);
                    float maxWidth=Math.min(571-left,(float)w*547);
                    if(maxWidth<=0)throw new IOException("Invalid text position");
                    float measured=ink.measureText(value);if(measured>maxWidth)ink.setTextSize(size*maxWidth/measured);
                    c.drawText(value,left,Math.min(797,top-ink.ascent()),ink);
                }
                Paint footer=new Paint(Paint.ANTI_ALIAS_FLAG);footer.setColor(0xff555555);footer.setTextSize(9);footer.setTypeface(Typeface.DEFAULT);
                c.drawLine(24,806,571,806,footer);c.drawText("AI TRANSCRIPTION - Verify against original scan. Not an official copy.",24,820,footer);
                doc.finishPage(page);
            }
            try(OutputStream stream=new FileOutputStream(output)){doc.writeTo(stream);}
        }catch(Exception e){output.delete();throw e;}finally{doc.close();}
    }
    private TextPdf(){}
}
