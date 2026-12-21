package it.unicas.se.affittalo.gui;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.image.Image;
import javafx.stage.Stage;

/** Task #224: the Affittalo logo used as the icon of the windows. */
public final class Logo {

    static final String FOLDER = "/it/unicas/se/affittalo/gui/immagini/";

    // Several sizes, because the operating system picks the one closest to
    // what it needs (taskbar, title bar, Alt+Tab) instead of scaling one badly.
    static final List<String> ICON_FILES = List.of(
            "icona-16.png", "icona-32.png", "icona-48.png",
            "icona-64.png", "icona-128.png", "icona-256.png");

    private Logo() {
    }

    public static void setIcons(Stage stage) {
        stage.getIcons().setAll(icons());
    }

    static List<Image> icons() {
        List<Image> icons = new ArrayList<>();
        for (String file : ICON_FILES) {
            InputStream input = Logo.class.getResourceAsStream(FOLDER + file);
            // A missing icon must not stop the application from starting.
            if (input != null) {
                icons.add(new Image(input));
            }
        }
        return icons;
    }
}
