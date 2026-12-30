package dev.universaladmin.worldguard;

/**
 * How wide a text is in the game's own font, in the pixels menus are measured in. Only the server's resource pack can
 * change that, and then nobody here knows about it.
 */
public final class FontWidth {

    /** Between the borders of a chest: whatever is longer runs out of the window. */
    public static final int MENU_TITLE = 168;
    /** The title of a form on the smallest screen the game has. */
    public static final int FORM_TITLE = 290;

    private FontWidth() {
    }

    static int of(String text) {
        return text.chars().map(FontWidth::of).sum();
    }

    private static int of(int letter) {
        return switch (letter) {
            case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
            case '`', 'l' -> 3;
            case ' ', '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}' -> 4;
            case '<', '>', 'f', 'k' -> 5;
            case '@', '~' -> 7;
            case '…' -> 8;
            default -> letter < 0x180 ? 6 : 9;
        };
    }

    /**
     * {@code name} in at most {@code width} pixels. What is missing is missing in the middle: the regions of a town
     * often differ in nothing but the number at the end.
     */
    static String cut(String name, int width) {
        String shown = name;
        for (int left = name.length() - 1; of(shown) > width && left > 1; left--) {
            shown = name.substring(0, left - left / 2) + "…" + name.substring(name.length() - left / 2);
        }
        return shown;
    }
}
