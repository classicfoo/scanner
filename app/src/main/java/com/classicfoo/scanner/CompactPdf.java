package com.classicfoo.scanner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Writes original JPEG streams directly into a conventional A4 PDF. */
final class CompactPdf {
    static final class Jpeg {
        final int width,height,components;
        Jpeg(int width,int height,int components){this.width=width;this.height=height;this.components=components;}
        static Jpeg read(File file)throws IOException {
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
                if(in.readUnsignedShort()!=0xffd8)throw new IOException("Not JPEG");
                while(true){
                    int prefix=in.readUnsignedByte();if(prefix!=255)throw new IOException("Bad JPEG marker");
                    int marker;do{marker=in.readUnsignedByte();}while(marker==255);
                    if(marker==0xd9||marker==0xda)throw new IOException("Missing dimensions");
                    int length=in.readUnsignedShort();if(length<2)throw new IOException("Bad JPEG length");
                    if(marker==0xc0||marker==0xc1||marker==0xc2){
                        int bits=in.readUnsignedByte(),h=in.readUnsignedShort(),w=in.readUnsignedShort(),c=in.readUnsignedByte();
                        if(bits!=8||h==0||w==0||(c!=1&&c!=3))throw new IOException("Unsupported JPEG format");
                        return new Jpeg(w,h,c);
                    }
                    if(in.skipBytes(length-2)!=length-2)throw new EOFException();
                }
            }
        }
    }
    static void write(File[] pages,File output)throws IOException {
        if(pages.length==0)throw new IOException("No pages");
        Jpeg[] images=new Jpeg[pages.length];
        for(int i=0;i<pages.length;i++)images[i]=Jpeg.read(pages[i]);
        try(RandomAccessFile out=new RandomAccessFile(output,"rw")){
            out.setLength(0);long[] offsets=new long[3+pages.length*3];
            out.writeBytes("%PDF-1.4\n%");out.write(new byte[]{(byte)0xe2,(byte)0xe3,(byte)0xcf,(byte)0xd3});out.writeBytes("\n");
            start(out,offsets,1);out.writeBytes("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
            start(out,offsets,2);out.writeBytes("<< /Type /Pages /Count "+pages.length+" /Kids [");
            for(int i=0;i<pages.length;i++)out.writeBytes((3+3*i)+" 0 R ");
            out.writeBytes("] >>\nendobj\n");
            byte[] buffer=new byte[32768];
            for(int i=0;i<pages.length;i++){
                int id=3+i*3;Jpeg jpg=images[i];
                start(out,offsets,id);
                out.writeBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 "+(id+1)+" 0 R >> >> /Contents "+(id+2)+" 0 R >>\nendobj\n");
                start(out,offsets,id+1);
                out.writeBytes("<< /Type /XObject /Subtype /Image /Width "+jpg.width+" /Height "+jpg.height+" /ColorSpace "+(jpg.components==1?"/DeviceGray":"/DeviceRGB")+" /BitsPerComponent 8 /Filter /DCTDecode /Length "+pages[i].length()+" >>\nstream\n");
                try(InputStream in=new FileInputStream(pages[i])){for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);}
                out.writeBytes("\nendstream\nendobj\n");
                double scale=Math.min(575.0/jpg.width,822.0/jpg.height),w=jpg.width*scale,h=jpg.height*scale;
                byte[] content=String.format(Locale.US,"q %.5f 0 0 %.5f %.5f %.5f cm /Im0 Do Q\n",w,h,(595-w)/2,(842-h)/2).getBytes(StandardCharsets.US_ASCII);
                start(out,offsets,id+2);out.writeBytes("<< /Length "+content.length+" >>\nstream\n");out.write(content);out.writeBytes("endstream\nendobj\n");
            }
            long xref=out.getFilePointer();out.writeBytes("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");
            for(int i=1;i<offsets.length;i++)out.writeBytes(String.format(Locale.US,"%010d 00000 n \n",offsets[i]));
            out.writeBytes("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
        }catch(IOException e){output.delete();throw e;}
    }
    private static void start(RandomAccessFile out,long[] offsets,int id)throws IOException {offsets[id]=out.getFilePointer();out.writeBytes(id+" 0 obj\n");}
}
