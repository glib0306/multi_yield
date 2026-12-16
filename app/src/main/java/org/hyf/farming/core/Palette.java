package org.hyf.farming.core;

/** UI-07: six selectable colour themes. */
public final class Palette {
    public final String name;
    public final int primary, primaryDark, primaryLight, accent, bg, card, text, muted, line;

    private Palette(String name, int primary, int primaryDark, int primaryLight, int accent) {
        this.name = name;
        this.primary = primary;
        this.primaryDark = primaryDark;
        this.primaryLight = primaryLight;
        this.accent = accent;
        this.bg = 0xFFF1F8F3;
        this.card = 0xFFFFFFFF;
        this.text = 0xFF1B2B22;
        this.muted = 0xFF5F6F66;
        this.line = 0xFFDDE8E1;
    }

    public static final Palette[] ALL = {
            new Palette("Field Green", 0xFF1E8E3E, 0xFF0B5D2A, 0xFFE3F4E7, 0xFFF9B900),
            new Palette("Golden Paddy", 0xFFB7791F, 0xFF7A4E0E, 0xFFFBF0DA, 0xFFFFD54F),
            new Palette("River Teal", 0xFF00897B, 0xFF00564D, 0xFFDDF3F0, 0xFFFFCA28),
            new Palette("Sky Blue", 0xFF1A73E8, 0xFF0D47A1, 0xFFE3EEFD, 0xFFFFC107),
            new Palette("Earth Brown", 0xFF795548, 0xFF4E342E, 0xFFF1E9E5, 0xFFFFB300),
            new Palette("Plum", 0xFF7B1FA2, 0xFF4A0072, 0xFFF1E4F6, 0xFFFFC400),
    };
}
