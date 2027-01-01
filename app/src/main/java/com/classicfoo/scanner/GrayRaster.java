package com.classicfoo.scanner;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.*;

/** Lossless 8-bit grayscale or true bilevel raster, encoded once for both PNG and PDF. */
final class GrayRaster implements AutoCloseable {
    final int width,height,bits,rowBytes;
    final File compressed;
    private final Deflater deflater=new Deflater(Deflater.BEST_COMPRESSION);
    private final OutputStream encoded;
    private final byte[] previous, candidate, best;
    private int rows=0; private boolean closed=false;
    GrayRaster(File directory,int width,int height,int bits)throws IOException{
        if(width<1||height<1||(bits!=1&&bits!=8))throw new IOException("Invalid raster");
        this.width=width;this.height=height;this.bits=bits;rowBytes=bits==1?(width+7)/8:width;
        previous=new byte[rowBytes];candidate=new byte[rowBytes];best=new byte[rowBytes];
        compressed=File.createTempFile("raster-",".flate",directory);
        encoded=new DeflaterOutputStream(new BufferedOutputStream(new FileOutputStream(compressed)),deflater,32768);
    }
    static int gray(int rgb){
        // Integer Rec.709 luma; preserve every original neutral shade exactly.
        int r=(rgb>>>16)&255,g=(rgb>>>8)&255,b=rgb&255;
        return (54*r+183*g+19*b+128)>>>8;
    }
    static void fromArgb(int[] pixels,byte[] gray,byte[] binary,int threshold){
        java.util.Arrays.fill(binary,(byte)0);
        for(int x=0;x<pixels.length;x++){
            int l=gray(pixels[x]);gray[x]=(byte)l;
            if(l>=threshold)binary[x>>>3]|=(byte)(0x80>>>(x&7));
        }
    }
    void row(byte[] raw)throws IOException{
        if(closed||rows>=height||raw.length!=rowBytes)throw new IOException("Invalid row");
        int bestType=0;long bestScore=Long.MAX_VALUE;
        for(int type=0;type<=4;type++){
            long score=0;
            for(int i=0;i<rowBytes;i++){
                int a=i==0?0:raw[i-1]&255,b=previous[i]&255,c=i==0?0:previous[i-1]&255;
                int prediction=type==0?0:type==1?a:type==2?b:type==3?(a+b)/2:paeth(a,b,c);
                byte delta=(byte)((raw[i]&255)-prediction);candidate[i]=delta;score+=Math.abs((int)delta);
            }
            if(score<bestScore){bestScore=score;bestType=type;System.arraycopy(candidate,0,best,0,rowBytes);}
        }
        encoded.write(bestType);encoded.write(best);System.arraycopy(raw,0,previous,0,rowBytes);rows++;
    }
    private static int paeth(int a,int b,int c){
        int p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c);
        return pa<=pb&&pa<=pc?a:pb<=pc?b:c;
    }
    void finish()throws IOException{
        if(!closed){closed=true;try{encoded.close();}finally{deflater.end();}}
        if(rows!=height)throw new IOException("Incomplete raster");
    }
    void png(File output)throws IOException {
        finish();
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){
            out.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
            ByteArrayOutputStream header=new ByteArrayOutputStream(13);
            try(DataOutputStream data=new DataOutputStream(header)){
                data.writeInt(width);data.writeInt(height);data.writeByte(bits);data.writeByte(0);data.writeByte(0);data.writeByte(0);data.writeByte(0);
            }
            chunk(out,"IHDR",header.toByteArray());
            try(InputStream in=new BufferedInputStream(new FileInputStream(compressed))){byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)chunk(out,"IDAT",buf,n);}
            chunk(out,"IEND",new byte[0]);
        }
    }
    private static void chunk(DataOutputStream out,String name,byte[] data)throws IOException{chunk(out,name,data,data.length);}
    private static void chunk(DataOutputStream out,String name,byte[] data,int count)throws IOException{
        byte[] type=name.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc=new CRC32();crc.update(type);crc.update(data,0,count);
        out.writeInt(count);out.write(type);out.write(data,0,count);out.writeInt((int)crc.getValue());
    }
    @Override public void close(){try{if(!closed){encoded.close();deflater.end();closed=true;}}catch(IOException ignored){}compressed.delete();}
    static void pdf(GrayRaster[] rasters,File output)throws IOException {pdf(rasters,null,output);}
    static void pdf(GrayRaster[] rasters,File[] jpeg,File output)throws IOException {
        if(rasters.length==0)throw new IOException("No pages");
        for(GrayRaster r:rasters)r.finish();
        try(RandomAccessFile out=new RandomAccessFile(output,"rw")){
            out.setLength(0);long[] offsets=new long[3+rasters.length*3];
            out.writeBytes("%PDF-1.4\n%");out.write(new byte[]{(byte)0xe2,(byte)0xe3,(byte)0xcf,(byte)0xd3});out.writeBytes("\n");
            start(out,offsets,1);out.writeBytes("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
            start(out,offsets,2);out.writeBytes("<< /Type /Pages /Count "+rasters.length+" /Kids [");
            for(int i=0;i<rasters.length;i++)out.writeBytes((3+3*i)+" 0 R ");
            out.writeBytes("] >>\nendobj\n");
            byte[] buffer=new byte[32768];
            for(int i=0;i<rasters.length;i++){
                int id=3+i*3;GrayRaster r=rasters[i];
                start(out,offsets,id);
                out.writeBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 "+(id+1)+" 0 R >> >> /Contents "+(id+2)+" 0 R >>\nendobj\n");
                start(out,offsets,id+1);
                File stream=r.compressed;
                if(jpeg!=null&&jpeg[i]!=null&&jpeg[i].getName().endsWith(".jpg")){
                    stream=jpeg[i];CompactPdf.Jpeg info=CompactPdf.Jpeg.read(stream);
                    if(info.width!=r.width||info.height!=r.height)throw new IOException("JPEG dimensions changed");
                    out.writeBytes("<< /Type /XObject /Subtype /Image /Width "+r.width+" /Height "+r.height+" /ColorSpace "+(info.components==1?"/DeviceGray":"/DeviceRGB")+" /BitsPerComponent 8 /Filter /DCTDecode /Length "+stream.length()+" >>\nstream\n");
                }else out.writeBytes("<< /Type /XObject /Subtype /Image /Width "+r.width+" /Height "+r.height+" /ColorSpace /DeviceGray /BitsPerComponent "+r.bits+" /Filter /FlateDecode /DecodeParms << /Predictor 15 /Colors 1 /BitsPerComponent "+r.bits+" /Columns "+r.width+" >> /Length "+stream.length()+" >>\nstream\n");
                try(InputStream in=new FileInputStream(stream)){for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);}
                out.writeBytes("\nendstream\nendobj\n");
                double scale=Math.min(575.0/r.width,822.0/r.height),w=r.width*scale,h=r.height*scale;
                byte[] content=String.format(Locale.US,"q %.5f 0 0 %.5f %.5f %.5f cm /Im0 Do Q\n",w,h,(595-w)/2,(842-h)/2).getBytes(StandardCharsets.US_ASCII);
                start(out,offsets,id+2);out.writeBytes("<< /Length "+content.length+" >>\nstream\n");out.write(content);out.writeBytes("endstream\nendobj\n");
            }
            long xref=out.getFilePointer();out.writeBytes("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");
            for(int i=1;i<offsets.length;i++)out.writeBytes(String.format(Locale.US,"%010d 00000 n \n",offsets[i]));
            out.writeBytes("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
        }catch(IOException e){output.delete();throw e;}
    }
    private static void start(RandomAccessFile out,long[] offsets,int id)throws IOException{offsets[id]=out.getFilePointer();out.writeBytes(id+" 0 obj\n");}
}
