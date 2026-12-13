package com.digitalzoo.common;
import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
public final class QrCodes {
 private QrCodes() { }
 public static byte[] png(String value) {
  try { var matrix=new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,320,320);var image=new BufferedImage(320,320,BufferedImage.TYPE_INT_RGB);
   for(int x=0;x<320;x++) for(int y=0;y<320;y++) image.setRGB(x,y,matrix.get(x,y)?0x142d24:0xffffff);
   var bytes=new ByteArrayOutputStream();ImageIO.write(image,"png",bytes);return bytes.toByteArray();
  } catch(Exception exception) { throw new IllegalStateException("QR rendering failed"); }
 }
}
