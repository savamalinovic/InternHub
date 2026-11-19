package com.internhub.cv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import static com.internhub.cv.CvModels.*;

@Component
public class CvPhotoSanitizer {
    public Photo sanitize(MultipartFile upload, int maxBytes, int maxSide, long maxPixels) {
        if (upload == null || upload.isEmpty()) throw CvException.invalid("A JPEG or PNG photo is required");
        if (upload.getSize() > maxBytes) throw CvException.tooLarge();
        try (var source = upload.getInputStream()) {
            byte[] bytes = source.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) throw CvException.tooLarge();
            try (var input = new MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw CvException.invalid("Photo must be an actual JPEG or PNG image");
                var reader = readers.next();
                try {
                    String format = reader.getFormatName();
                    if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG"))
                        throw CvException.invalid("Photo must be an actual JPEG or PNG image");
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0), height = reader.getHeight(0);
                    if (width < 1 || height < 1 || width > maxSide || height > maxSide || (long) width * height > maxPixels)
                        throw CvException.invalid("Photo dimensions exceed the supported size");
                    var image = reader.read(0);
                    if (image == null) throw CvException.invalid("Photo could not be decoded");
                    var output = new BoundedOutput(maxBytes);
                    if (!ImageIO.write(image, format, output)) throw CvException.invalid("Photo could not be encoded");
                    return new Photo(output.toByteArray(), format.equalsIgnoreCase("PNG") ? "image/png" : "image/jpeg");
                } finally { reader.dispose(); }
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw CvException.invalid("Photo could not be decoded");
        }
    }
    private static final class BoundedOutput extends ByteArrayOutputStream {
        private final int maximum;
        private BoundedOutput(int maximum) { this.maximum = maximum; }
        @Override public synchronized void write(int value) {
            if (count >= maximum) throw CvException.tooLarge();
            super.write(value);
        }
        @Override public synchronized void write(byte[] bytes, int offset, int length) {
            if (length > maximum - count) throw CvException.tooLarge();
            super.write(bytes, offset, length);
        }
    }
}
