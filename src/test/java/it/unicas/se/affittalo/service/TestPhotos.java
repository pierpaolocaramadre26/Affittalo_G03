package it.unicas.se.affittalo.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

/**
 * Photo files for the tests of the publication (Taiga task #136). Each test
 * writes its files in a {@code @TempDir}, which JUnit deletes at the end.
 *
 * <p>The images are drawn here with {@link ImageIO}, so the tests need no
 * binary file in the repository.
 */
final class TestPhotos {

    private TestPhotos() {
    }

    /**
     * A real image.
     *
     * @param folder the folder of the test
     * @param name   file name with extension, e.g. "trapano.jpg"
     * @param format the content: "jpg", "png", "gif" or "bmp", whatever the name says
     * @param width  pixels
     * @param height pixels
     */
    static Path image(Path folder, String name, String format, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.BLUE);
        graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        graphics.dispose();
        Path file = folder.resolve(name);
        try {
            if (!ImageIO.write(image, format, file.toFile())) {
                throw new IllegalArgumentException("no writer for " + format);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    /** A small JPG, 400 x 300. */
    static Path jpg(Path folder, String name) {
        return image(folder, name, "jpg", 400, 300);
    }

    /** A small PNG, 400 x 300. */
    static Path png(Path folder, String name) {
        return image(folder, name, "png", 400, 300);
    }

    /** A file with the given bytes, e.g. text renamed to .jpg. */
    static Path file(Path folder, String name, byte[] content) {
        try {
            return Files.write(folder.resolve(name), content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A valid PNG made exactly {@code size} bytes long: the bytes after the
     * end of the image are ignored by every reader, so the image still opens.
     */
    static Path pngOfSize(Path folder, String name, int size) {
        try {
            byte[] image = Files.readAllBytes(png(folder, name));
            return Files.write(folder.resolve(name), Arrays.copyOf(image, size));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The bytes of a file, decoded: to check a saved photo or thumbnail. */
    static BufferedImage decode(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
