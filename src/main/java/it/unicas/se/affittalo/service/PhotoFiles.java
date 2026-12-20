package it.unicas.se.affittalo.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import javax.imageio.ImageIO;

import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.model.ItemPhoto;

/**
 * Reads and checks one photo chosen by the owner, and makes its thumbnail
 * (Taiga task #136, user story #128, criteria 2, 3 and 4).
 *
 * <p>Used by {@link ListingService#publish}: a class of its own so that
 * the service keeps the order of the steps, and the details of the files stay
 * here. Since task #140 also by {@link CaricatoreDatiDemo}, for the photos of
 * the demo items, and since task #221 by {@link AuthService#changeProfilePhoto}
 * for the profile photo, which keeps only the thumbnail. Package-private:
 * nobody else needs it.
 *
 * <h2>The checks, in order</h2>
 * <ol>
 *   <li><b>name</b>: the extension must be .jpg, .jpeg or .png (upper or
 *       lower case), otherwise «Formato non supportato, usa JPG o PNG»;</li>
 *   <li><b>size</b>: at most {@link ItemPhoto#MAX_SIZE_BYTES}, otherwise «La
 *       foto supera i 5 MB». Read from the file system before reading the
 *       bytes: a 2 GB file is refused without loading it in memory;</li>
 *   <li><b>content</b>: a file renamed from .gif to .png has the right name
 *       but is not a PNG. The first bytes of every JPG and PNG are always the
 *       same (the "signature"): if they are missing the file is not a JPG or
 *       PNG. If Java can still open it as an image (a GIF, a BMP) the format
 *       is the problem, otherwise the file is not an image at all;</li>
 *   <li><b>image</b>: {@link ImageIO#read} must return an image. It returns
 *       {@code null}, or fails, for a damaged or truncated file: «Impossibile
 *       leggere la foto».</li>
 * </ol>
 *
 * <h2>The thumbnail</h2>
 * <p>{@value ItemPhoto#THUMBNAIL_WIDTH} px wide, height in proportion, same
 * format as the original. It is made here, once, at publication: the list
 * then shows it without ever reading the original (see {@link ItemPhoto}).
 */
final class PhotoFiles {

    /** The first bytes of every JPG file. */
    private static final byte[] JPEG_SIGNATURE = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF };

    /** The first bytes of every PNG file: "\x89PNG\r\n\x1A\n". */
    private static final byte[] PNG_SIGNATURE = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' };

    /**
     * A photo that passed every check, ready to become an {@link ItemPhoto}
     * once the item has been saved.
     *
     * @param contentType {@link ItemPhoto#JPEG} or {@link ItemPhoto#PNG}, read from the content
     * @param data        the bytes of the file, unchanged
     * @param thumbnail   the bytes of the 120 px copy
     */
    record CheckedPhoto(String contentType, byte[] data, byte[] thumbnail) {
    }

    private PhotoFiles() {
    }

    /**
     * Reads one file and checks it.
     *
     * @param file the path chosen in the form
     * @return the photo, with its thumbnail
     * @throws InvalidListingDataException on {@link Field#PHOTOS}, with the
     *         exact message of criterion 2, 3 or 4
     */
    static CheckedPhoto check(Path file) throws InvalidListingDataException {
        if (file == null || file.getFileName() == null) {
            throw refused(ListingService.PHOTO_UNREADABLE);
        }

        // 1. The name.
        if (!hasSupportedExtension(file)) {
            throw refused(ListingService.PHOTO_FORMAT_NOT_SUPPORTED);
        }

        // 2. The size, before reading the bytes.
        byte[] data;
        try {
            if (!ItemPhoto.isWithinMaxSize(Files.size(file))) {
                throw refused(ListingService.PHOTO_TOO_BIG);
            }
            data = Files.readAllBytes(file);
        } catch (IOException missingOrLocked) {
            throw refused(ListingService.PHOTO_UNREADABLE);
        }
        return check(data);
    }

    /**
     * Checks the bytes of a photo already read, and makes its thumbnail:
     * the size again, then steps 3 and 4. Used by {@link #check(Path)} and by
     * {@link CaricatoreDatiDemo}, whose photos are inside the application
     * (task #140): the demo photos follow the same path as the real ones.
     *
     * @param data the bytes of the file
     * @return the photo, with its thumbnail
     * @throws InvalidListingDataException on {@link Field#PHOTOS}, with the
     *         exact message of criterion 3 or 4
     */
    static CheckedPhoto check(byte[] data) throws InvalidListingDataException {
        // The file may have changed between the two reads: the bytes decide.
        if (!ItemPhoto.isWithinMaxSize(data.length)) {
            throw refused(ListingService.PHOTO_TOO_BIG);
        }

        // 3. The content.
        String contentType = contentTypeOf(data);
        BufferedImage image = decode(data);
        if (contentType == null) {
            // Not a JPG or PNG: another kind of image, or no image at all.
            if (image != null) {
                // An image, but neither JPG nor PNG.
                throw refused(ListingService.PHOTO_FORMAT_NOT_SUPPORTED);
            } else {
                // Not an image at all.
                throw refused(ListingService.PHOTO_UNREADABLE);
            }
        }

        // 4. The image.
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            throw refused(ListingService.PHOTO_UNREADABLE);
        }

        try {
            return new CheckedPhoto(contentType, data, thumbnail(image, contentType));
        } catch (IOException | RuntimeException cannotWrite) {
            throw refused(ListingService.PHOTO_UNREADABLE);
        }
    }

    /** Criterion 2 on the name: .jpg, .jpeg or .png, in any case ("FOTO.JPG" too). */
    private static boolean hasSupportedExtension(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png");
    }

    /** Criterion 2 on the content: the content type told by the first bytes, or null if neither JPG nor PNG. */
    private static String contentTypeOf(byte[] data) {
        if (startsWith(data, JPEG_SIGNATURE)) {
            return ItemPhoto.JPEG;
        }
        if (startsWith(data, PNG_SIGNATURE)) {
            return ItemPhoto.PNG;
        }
        return null;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return data.length >= prefix.length && Arrays.equals(data, 0, prefix.length, prefix, 0, prefix.length);
    }

    /**
     * Criterion 4: the image, or {@code null} if Java cannot open it.
     * {@link ImageIO#read} returns {@code null} when no reader recognizes the
     * bytes, and throws when a reader recognizes them but the file is damaged:
     * for the user both mean «Impossibile leggere la foto».
     */
    private static BufferedImage decode(byte[] data) {
        try {
            return ImageIO.read(new ByteArrayInputStream(data));
        } catch (IOException | RuntimeException damaged) {
            return null;
        }
    }

    /**
     * The copy {@value ItemPhoto#THUMBNAIL_WIDTH} px wide, in the same format.
     *
     * <p>A JPG has no transparency: the copy is drawn on white, in RGB (the
     * JPG writer of Java refuses images with an alpha channel). A PNG keeps
     * its transparency (ARGB).
     */
    private static byte[] thumbnail(BufferedImage image, String contentType) throws IOException {
        boolean jpeg = ItemPhoto.JPEG.equals(contentType);
        int width = ItemPhoto.THUMBNAIL_WIDTH;
        int height = (int) Math.max(1, Math.round((double) image.getHeight() * width / image.getWidth()));

        // JPG: RGB without transparency, drawn on white. PNG: ARGB, transparency kept.
        int imageType = BufferedImage.TYPE_INT_ARGB;
        Color background = null;
        String format = "png";
        if (jpeg) {
            imageType = BufferedImage.TYPE_INT_RGB;
            background = Color.WHITE;
            format = "jpg";
        }

        BufferedImage small = new BufferedImage(width, height, imageType);
        Graphics2D graphics = small.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(image, 0, 0, width, height, background, null);
        } finally {
            graphics.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(small, format, out)) {
            throw new IOException("no ImageIO writer for " + contentType);
        }
        return out.toByteArray();
    }

    private static InvalidListingDataException refused(String message) {
        return new InvalidListingDataException(Field.PHOTOS, message);
    }
}
