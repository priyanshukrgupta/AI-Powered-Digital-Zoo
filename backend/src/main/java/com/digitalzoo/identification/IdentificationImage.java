package com.digitalzoo.identification;

import com.digitalzoo.common.ApiException;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Transient bounded decoding. ImageIO's disk cache is never used. */
final class IdentificationImage {
    static final int MAX_BYTES = 5 * 1024 * 1024;
    static BufferedImage decode(byte[] bytes) {
        if (bytes == null || bytes.length < 12 || bytes.length > MAX_BYTES) throw invalid("Choose a JPEG or PNG photo up to 5 MiB.");
        boolean png = bytes[0] == (byte) 137 && bytes[1] == 80 && bytes[2] == 78 && bytes[3] == 71
                && bytes[4] == 13 && bytes[5] == 10 && bytes[6] == 26 && bytes[7] == 10;
        boolean jpeg = bytes[0] == (byte) 255 && bytes[1] == (byte) 216 && bytes[2] == (byte) 255;
        if (!png && !jpeg) throw invalid("Only real JPEG and PNG photos are accepted.");
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalid("The photo cannot be read. Choose another image.");
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("PNG") && !format.equalsIgnoreCase("JPEG")) throw invalid("Choose a JPEG or PNG photo.");
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 64 || h < 64 || w > 8192 || h > 8192 || (long) w * h > 12_000_000)
                    throw invalid("Choose a photo at least 64 pixels on each side and no larger than 12 megapixels or 8192 pixels per side.");
                var options = reader.getDefaultReadParam();
                int sample = Math.max(1, Math.max(w, h) / 1200);
                options.setSourceSubsampling(sample, sample, 0, 0);
                BufferedImage decoded = reader.read(0, options);
                int orientation = jpeg ? orientation(bytes) : 1;
                return orient(decoded, orientation);
            } finally { reader.dispose(); }
        } catch (ApiException failure) { throw failure; }
        catch (IOException | RuntimeException failure) { throw invalid("The photo is damaged or unsupported. Choose another JPEG or PNG."); }
    }
    // Read only the bounded JPEG APP1 TIFF orientation; no metadata library or file writes.
    static int orientation(byte[] bytes) {
        try {
            int pos = 2;
            while (pos + 4 <= bytes.length) {
                if ((bytes[pos++] & 255) != 255) break;
                int marker = bytes[pos++] & 255;
                if (marker == 218 || marker == 217) break;
                if (marker == 255 || marker == 1 || marker >= 208 && marker <= 215) continue;
                int length = (bytes[pos] & 255) * 256 + (bytes[pos + 1] & 255);
                if (length < 2 || pos + length > bytes.length) break;
                int start = pos + 2;
                if (marker == 225 && length >= 16 && bytes[start] == 'E' && bytes[start+1] == 'x'
                        && bytes[start+2] == 'i' && bytes[start+3] == 'f' && bytes[start+4] == 0 && bytes[start+5] == 0) {
                    var t = ByteBuffer.wrap(bytes, start + 6, length - 8).slice();
                    t.order(t.get(0) == 'I' && t.get(1) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                    if (t.getShort(2) != 42) return 1;
                    int ifd = t.getInt(4);
                    if (ifd < 8 || ifd + 2 > t.limit()) return 1;
                    int count = Short.toUnsignedInt(t.getShort(ifd));
                    for (int i = 0; i < Math.min(count, 256); i++) {
                        int at = ifd + 2 + 12 * i;
                        if (at + 12 > t.limit()) break;
                        if (Short.toUnsignedInt(t.getShort(at)) == 274 && t.getShort(at+2) == 3 && t.getInt(at+4) == 1) {
                            int result = Short.toUnsignedInt(t.getShort(at+8)); return result >= 1 && result <= 8 ? result : 1;
                        }
                    }
                    return 1;
                }
                pos += length;
            }
        } catch (IndexOutOfBoundsException ignored) { }
        return 1;
    }
    static BufferedImage orient(BufferedImage image, int o) {
        int w = image.getWidth(), h = image.getHeight();
        var out = new BufferedImage(o >= 5 ? h : w, o >= 5 ? w : h, BufferedImage.TYPE_INT_RGB);
        // Alpha is composited against white, consistent with a normal photo preview.
        var rgb = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = rgb.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, w, h); g.drawImage(image, 0, 0, null); g.dispose();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int dx = x, dy = y;
            switch(o) {
                case 2 -> dx = w-1-x;
                case 3 -> { dx = w-1-x; dy = h-1-y; }
                case 4 -> dy = h-1-y;
                case 5 -> { dx = y; dy = x; }
                case 6 -> { dx = h-1-y; dy = x; }
                case 7 -> { dx = h-1-y; dy = w-1-x; }
                case 8 -> { dx = y; dy = w-1-x; }
                default -> { }
            }
            out.setRGB(dx, dy, rgb.getRGB(x,y));
        }
        rgb.flush(); image.flush(); return out;
    }
    static float[] tensor(BufferedImage image, boolean whole) {
        return tensor(image,whole,false);
    }
    static float[] tensor(BufferedImage image,boolean whole,boolean unpaddedCorroboration) {
        int w=image.getWidth(), h=image.getHeight();
        var scaled = new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
        var graphics=scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        // Main: shortest edge 256 / central 224. Optional cattle corroboration: 224 / 224.
        // Both preserve aspect ratio. Other categories retain the original padded full field below.
        if (!whole || unpaddedCorroboration) {
            double ratio=(whole?224.0:256.0)/Math.min(w,h); int rw=(int)(w*ratio), rh=(int)(h*ratio);
            graphics.drawImage(image,(256-rw)/2,(256-rh)/2,rw,rh,null);
        } else {
            // Additional conservative consistency view retains the full field of view.
            graphics.setColor(new Color(124,116,104)); graphics.fillRect(0,0,256,256);
            double ratio=224.0/Math.max(w,h); int rw=Math.max(1,(int)(w*ratio)),rh=Math.max(1,(int)(h*ratio));
            graphics.drawImage(image,(256-rw)/2,(256-rh)/2,rw,rh,null);
        }
        graphics.dispose();
        float[] result=new float[3*224*224];
        float[] mean={.485f,.456f,.406f},std={.229f,.224f,.225f};
        for(int y=0;y<224;y++)for(int x=0;x<224;x++) {
            int pixel=scaled.getRGB(x+16,y+16);
            for(int c=0;c<3;c++)result[c*224*224+y*224+x]=(((pixel>>(16-8*c))&255)/255f-mean[c])/std[c];
        }
        scaled.flush(); return result;
    }
    private static ApiException invalid(String detail) { return new ApiException(400,"INVALID_IDENTIFICATION_IMAGE",detail); }
}
