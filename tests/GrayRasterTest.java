package com.classicfoo.scanner;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import javax.imageio.*;
import javax.imageio.stream.*;
public class GrayRasterTest {
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        File dir=args.length>0?new File(args[0]):Files.createTempDirectory("gray-raster-test").toFile();dir.mkdirs();
        int w=1241,h=1754;
        BufferedImage original=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=original.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,w,h);
        g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,20));g.setColor(Color.BLACK);
        for(int y=80;y<1570;y+=40)g.drawString("Synthetic document detail "+y+" 1234567890",50,y);
        g.setColor(new Color(213,213,213));g.fillRect(100,1650,50,4);
        g.setColor(new Color(255,0,0));g.fillRect(1000,100,100,100);g.dispose();
        File color=new File(dir,"colour.jpg");ImageIO.write(original,"jpeg",color);
        byte[] preserved=Files.readAllBytes(color.toPath());
        int[] pixels=new int[w];byte[] gray=new byte[w],mono=new byte[(w+7)/8];
        try(GrayRaster gs=new GrayRaster(dir,w,h,8);GrayRaster bw=new GrayRaster(dir,w,h,1)){
            for(int y=0;y<h;y++){
                original.getRGB(0,y,w,1,pixels,0,w);
                GrayRaster.fromArgb(pixels,gray,mono,225);
                gs.row(gray);bw.row(mono);
            }
            File grayPng=new File(dir,"gray.png"),bwPng=new File(dir,"bw.png"),grayPdf=new File(dir,"gray.pdf"),bwPdf=new File(dir,"bw.pdf"),colorPdf=new File(dir,"color.pdf");
            gs.png(grayPng);bw.png(bwPng);
            GrayRaster.pdf(new GrayRaster[]{gs},grayPdf);GrayRaster.pdf(new GrayRaster[]{bw},bwPdf);
            CompactPdf.write(new File[]{color},colorPdf);
            BufferedImage decodedGray=ImageIO.read(grayPng),decodedBw=ImageIO.read(bwPng);
            check(decodedGray.getWidth()==w&&decodedGray.getHeight()==h&&decodedBw.getWidth()==w&&decodedBw.getHeight()==h,"Full resolution retained");
            check(decodedGray.getSampleModel().getSampleSize(0)==8,"8-bit grayscale");
            check(decodedBw.getSampleModel().getSampleSize(0)==1,"True 1-bit monochrome");
            for(int y=0;y<h;y++){
                original.getRGB(0,y,w,1,pixels,0,w);
                for(int x=0;x<w;x++){int expected=GrayRaster.gray(pixels[x]);check(decodedGray.getRaster().getSample(x,y,0)==expected,"Grayscale level");check(decodedBw.getRaster().getSample(x,y,0)==(expected>=225?1:0),"Bilevel packed pixel");}
            }
            check(decodedGray.getRaster().getSample(101,1651,0)==213&&decodedBw.getRaster().getSample(101,1651,0)==0,"Faint print preserved");
            check(decodedGray.getRaster().getSample(1005,105,0)==54,"Red stamp converted to dark gray");
            check(Arrays.equals(preserved,Files.readAllBytes(color.toPath())),"Original JPEG untouched");
            check(bwPng.length()<grayPng.length()&&bwPdf.length()<grayPdf.length(),"Bilevel export smaller than grayscale");
            check(bwPng.length()<color.length()&&bwPdf.length()<colorPdf.length(),"Bilevel export smaller than colour");
            System.out.printf("Image bytes: colour=%d gray=%d bw=%d; PDF: colour=%d gray=%d bw=%d%n",color.length(),grayPng.length(),bwPng.length(),colorPdf.length(),grayPdf.length(),bwPdf.length());
        }
    }
}
