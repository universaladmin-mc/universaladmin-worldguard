package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class FontWidthTest {

    public static void assertFits(String title) {
        assertTrue(FontWidth.of(title) <= FontWidth.MENU_TITLE, title + ": " + FontWidth.of(title));
    }

    /** Measured in the font files of the game. */
    @Test
    void isTheOneOfTheGame() {
        assertEquals(176, FontWidth.of("Region haus-von-wolfgang_mueller"));
        assertEquals(127, FontWidth.of("Die ganze Welt schützen?"));
        assertEquals(246, FontWidth.of("respawn-anchors in haus-von-wolfgang_mueller"));
        assertEquals(43, FontWidth.of("{I'm} (ok)"));
    }

    @Test
    void aNameIsOnlyCutIfItHasTo() {
        String name = "grundstueck-am-hafen-17";
        assertEquals(name, FontWidth.cut(name, FontWidth.of(name)));
        assertEquals("grundstuec…m-hafen-17", FontWidth.cut(name, FontWidth.of(name) - 5));
        assertEquals("grun…-17", FontWidth.cut(name, 50));
        assertEquals("g…7", FontWidth.cut(name, 0));
    }
}
