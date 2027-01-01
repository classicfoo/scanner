package com.classicfoo.scanner;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.*;
import javax.imageio.stream.*;
public final class CompactPdfTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static void jpeg(BufferedImage image,File out,float quality)throws IOException{
        out.delete(); ImageWriter writer=ImageIO.getImageWritersByFormatName("jpeg").next();
        try(ImageOutputStream stream=ImageIO.createImageOutputStream(out)){
            writer.setOutput(stream);ImageWriteParam param=writer.getDefaultWriteParam();param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);param.setCompressionQuality(quality);
            writer.write(null,new IIOImage(image,null,null),param);
        }finally{writer.dispose();}
    }
    public static void main(String[] args)throws Exception {
        File dir=args.length>0?new File(args[0]):Files.createTempDirectory("compact-test").toFile();dir.mkdirs();
        BufferedImage image=new BufferedImage(1240,1754,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,1240,1754);
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,24));g.setColor(Color.BLACK);
        for(int y=80;y<1600;y+=40)g.drawString("Synthetic scanned text: line "+y+" 1234567890",45,y);
        g.setColor(new Color(221,221,221));g.drawString("Faint printed information 1234567890",45,1650);g.dispose();
        File original=new File(dir,"original.jpg"),candidate=new File(dir,"compact.jpg");jpeg(image,original,.97f);
        BufferedImage before=ImageIO.read(original);boolean accepted=false;
        for(int quality:new int[]{85,90,94}){
            jpeg(before,candidate,quality/100f);BufferedImage after=ImageIO.read(candidate);
            CompactMath.Fidelity fidelity=new CompactMath.Fidelity();
            int max=0;long crosses=0;for(int y=0;y<before.getHeight();y++)for(int x=0;x<before.getWidth();x++){int a=before.getRGB(x,y),b=after.getRGB(x,y);max=Math.max(max,Math.abs((a&255)-(b&255)));if((a&255)<=230&&(b&255)>=250)crosses++;fidelity.add(a,b);} System.out.println("max "+max+" crossings "+crosses+" mean "+((double)fidelity.error/fidelity.total));
            System.out.println("Quality "+quality+" => "+candidate.length()+" / "+original.length()+" fidelity="+fidelity.acceptable());
            if(candidate.length()<original.length()&&fidelity.acceptable()){accepted=true;break;}
        }
        check(accepted,"At least one candidate should preserve synthetic text and reduce size");
        check(!CompactMath.neutral(0xfffdfdfe),"Even tiny tint retained");
        CompactMath.Fidelity bad=new CompactMath.Fidelity();bad.add(0xffe0e0e0,0xfff5f5f5);check(!bad.acceptable(),"Faint text erased");
        BufferedImage colour=new BufferedImage(320,480,BufferedImage.TYPE_INT_RGB);Graphics2D c=colour.createGraphics();c.setColor(Color.WHITE);c.fillRect(0,0,320,480);c.setColor(Color.RED);c.fillRect(10,10,5,5);c.dispose();File red=new File(dir,"colour.jpg");jpeg(colour,red,.97f);
        byte[] untouched=Files.readAllBytes(red.toPath());File pdf=new File(dir,"compact.pdf");
        CompactPdf.write(new File[]{candidate,red},pdf);
        check(CompactPdf.Jpeg.read(candidate).components==3,"Gray image");check(CompactPdf.Jpeg.read(red).components==3,"Colour image");
        check(pdf.length()<candidate.length()+red.length()+3000,"PDF adds minimal overhead");check(java.util.Arrays.equals(untouched,Files.readAllBytes(red.toPath())),"Preserve color source");
        System.out.println("Compact PDF: "+pdf+" ("+pdf.length()+" bytes)");
    }
}
