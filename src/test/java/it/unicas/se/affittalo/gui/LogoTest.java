package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URL;

import org.junit.jupiter.api.Test;

/** Task #224: the logo files are inside the jar, where the window looks for them. */
class LogoTest {

    @Test
    void everyIconIsPackaged() {
        for (String file : Logo.ICON_FILES) {
            assertNotNull(Logo.class.getResource(Logo.FOLDER + file), file);
        }
    }

    @Test
    void topBarImageIsPackaged() {
        // principale.fxml points to this file with "@immagini/icona-64.png".
        URL image = Logo.class.getResource(Logo.FOLDER + "icona-64.png");
        assertNotNull(image);
    }

    @Test
    void iconsGoFromSmallToLarge() {
        // The 16 and 32 pixel icons are the version without the dotted trail,
        // which would only be noise at that size.
        assertEquals("icona-16.png", Logo.ICON_FILES.get(0));
        assertEquals("icona-256.png", Logo.ICON_FILES.get(Logo.ICON_FILES.size() - 1));
    }
}
