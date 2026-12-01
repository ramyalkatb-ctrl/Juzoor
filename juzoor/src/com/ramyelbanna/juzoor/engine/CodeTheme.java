package com.ramyelbanna.juzoor.engine;

/**
 * Juzoor 5.0.0 - the three code-viewer palettes.
 *
 * <p>The editor is plain Android text, so the palette is a small immutable set
 * of ARGB colours that the activity applies to the editor surface and the
 * syntax spans.  Keeping it outside the Activity makes the colours testable
 * and lets both the full editor and the project editor share the same theme.</p>
 */
public final class CodeTheme {

    public static final String DRACULA = "dracula";
    public static final String MONOKAI = "monokai";
    public static final String SOLARIZED = "solarized";
    /** 5.2.0 deep-navy palette requested by the theme chooser. */
    public static final String MIDNIGHT = "midnight";

    /** Stable ids persisted by {@code Prefs.codeTheme()}. */
    public static final String[] IDS = {DRACULA, MONOKAI, SOLARIZED, MIDNIGHT};

    public static final class Palette {
        public final int background;
        public final int text;
        public final int keyword;
        public final int string;
        public final int comment;
        public final int number;
        public final int tag;

        Palette(int background, int text, int keyword, int string, int comment, int number, int tag) {
            this.background = background;
            this.text = text;
            this.keyword = keyword;
            this.string = string;
            this.comment = comment;
            this.number = number;
            this.tag = tag;
        }
    }

    private static final Palette DRACULA_PALETTE = new Palette(
            0xFF282A36, 0xFFF8F8F2, 0xFFFF79C6, 0xFFF1FA8C,
            0xFF6272A4, 0xFFBD93F9, 0xFF8BE9FD);

    private static final Palette MONOKAI_PALETTE = new Palette(
            0xFF272822, 0xFFF8F8F2, 0xFFF92672, 0xFFE6DB74,
            0xFF75715E, 0xFFAE81FF, 0xFF66D9EF);

    private static final Palette SOLARIZED_PALETTE = new Palette(
            0xFF002B36, 0xFF839496, 0xFF859900, 0xFF2AA198,
            0xFF586E75, 0xFFD33682, 0xFF268BD2);

    private static final Palette MIDNIGHT_PALETTE = new Palette(
            0xFF0B1026, 0xFFE6EDF7, 0xFF7AA2F7, 0xFF9ECE6A,
            0xFF565F89, 0xFFBB9AF7, 0xFF7DCFFF);

    private CodeTheme() {
    }

    /** Normalises an unknown or null id to Dracula. */
    public static String id(String value) {
        if (MONOKAI.equals(value)) return MONOKAI;
        if (SOLARIZED.equals(value)) return SOLARIZED;
        if (MIDNIGHT.equals(value)) return MIDNIGHT;
        return DRACULA;
    }

    public static Palette palette(String value) {
        String id = id(value);
        if (MONOKAI.equals(id)) return MONOKAI_PALETTE;
        if (SOLARIZED.equals(id)) return SOLARIZED_PALETTE;
        if (MIDNIGHT.equals(id)) return MIDNIGHT_PALETTE;
        return DRACULA_PALETTE;
    }
}
