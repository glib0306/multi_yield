package org.hyf.farming.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.util.TypedValue;
import android.widget.TextView;

import org.hyf.farming.R;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Material Design icons (Round style, from the Material Icons set bundled with Android Studio, Apache 2.0).
 * Screens keep writing short emoji keys; this class swaps them for tinted Material vectors so the UI is consistent
 * and does not depend on the device's emoji font.
 */
public final class Icons {
    private Icons() {}

    private static final Map<String, Integer> MAP = new LinkedHashMap<>();
    private static final List<String> KEYS = new ArrayList<>();

    static {
        Map<String, Integer> m = MAP;
        m.put("🧑‍🌾", R.drawable.mi_agriculture);
        m.put("⚙️", R.drawable.mi_settings);
        m.put("⚗️", R.drawable.mi_science);
        m.put("🗺️", R.drawable.mi_map);
        m.put("🛡️", R.drawable.mi_shield);
        m.put("🖼️", R.drawable.mi_image);
        m.put("⚠️", R.drawable.mi_warning);
        m.put("🌧️", R.drawable.mi_water_drop);
        m.put("☀️", R.drawable.mi_wb_sunny);
        m.put("☁️", R.drawable.mi_cloud);
        m.put("✍️", R.drawable.mi_draw);
        m.put("👁️", R.drawable.mi_visibility);
        m.put("🌡️", R.drawable.mi_thermostat);
        m.put("☑️", R.drawable.mi_check_box);
        m.put("🗂️", R.drawable.mi_folder_copy);
        m.put("🛍️", R.drawable.mi_shopping_bag);
        m.put("🏛️", R.drawable.mi_account_balance);
        m.put("♻️", R.drawable.mi_recycling);
        m.put("🛠️", R.drawable.mi_handyman);
        m.put("🌬️", R.drawable.mi_air);
        m.put("✏️", R.drawable.mi_edit);
        m.put("⏸️", R.drawable.mi_pause);
        m.put("🌾💻", R.drawable.mi_computer);
        m.put("❚❚", R.drawable.mi_pause);
        m.put("🌾", R.drawable.mi_grass);
        m.put("🌱", R.drawable.mi_spa);
        m.put("📋", R.drawable.mi_assignment);
        m.put("📷", R.drawable.mi_photo_camera);
        m.put("🔖", R.drawable.mi_bookmark);
        m.put("⚙", R.drawable.mi_settings);
        m.put("📄", R.drawable.mi_description);
        m.put("⛅", R.drawable.mi_wb_cloudy);
        m.put("⚗", R.drawable.mi_science);
        m.put("📖", R.drawable.mi_menu_book);
        m.put("🛒", R.drawable.mi_shopping_cart);
        m.put("✅", R.drawable.mi_check_circle);
        m.put("📏", R.drawable.mi_straighten);
        m.put("📦", R.drawable.mi_inventory_2);
        m.put("📝", R.drawable.mi_edit_note);
        m.put("💬", R.drawable.mi_chat);
        m.put("📅", R.drawable.mi_event);
        m.put("📈", R.drawable.mi_trending_up);
        m.put("📚", R.drawable.mi_local_library);
        m.put("📊", R.drawable.mi_bar_chart);
        m.put("🏠", R.drawable.mi_home);
        m.put("🪴", R.drawable.mi_yard);
        m.put("👤", R.drawable.mi_person);
        m.put("🔒", R.drawable.mi_lock);
        m.put("🕒", R.drawable.mi_history);
        m.put("📍", R.drawable.mi_place);
        m.put("🗺", R.drawable.mi_map);
        m.put("🤖", R.drawable.mi_smart_toy);
        m.put("🧪", R.drawable.mi_science);
        m.put("💧", R.drawable.mi_water_drop);
        m.put("🛡", R.drawable.mi_shield);
        m.put("🖼", R.drawable.mi_image);
        m.put("🐞", R.drawable.mi_pest_control);
        m.put("➕", R.drawable.mi_add_circle);
        m.put("📡", R.drawable.mi_sensors);
        m.put("🎓", R.drawable.mi_school);
        m.put("❓", R.drawable.mi_help);
        m.put("⚠", R.drawable.mi_warning);
        m.put("🔍", R.drawable.mi_search);
        m.put("🔎", R.drawable.mi_search);
        m.put("📘", R.drawable.mi_auto_stories);
        m.put("📥", R.drawable.mi_file_download);
        m.put("💾", R.drawable.mi_storage);
        m.put("📰", R.drawable.mi_newspaper);
        m.put("🐄", R.drawable.mi_pets);
        m.put("🌧", R.drawable.mi_water_drop);
        m.put("☀", R.drawable.mi_wb_sunny);
        m.put("☁", R.drawable.mi_cloud);
        m.put("📜", R.drawable.mi_history_edu);
        m.put("✍", R.drawable.mi_draw);
        m.put("🌿", R.drawable.mi_nature);
        m.put("📤", R.drawable.mi_file_upload);
        m.put("📴", R.drawable.mi_wifi_off);
        m.put("📂", R.drawable.mi_folder_open);
        m.put("👁", R.drawable.mi_visibility);
        m.put("🏡", R.drawable.mi_cottage);
        m.put("🌡", R.drawable.mi_thermostat);
        m.put("⚡", R.drawable.mi_bolt);
        m.put("🔔", R.drawable.mi_notifications);
        m.put("👑", R.drawable.mi_workspace_premium);
        m.put("💰", R.drawable.mi_payments);
        m.put("🔗", R.drawable.mi_link);
        m.put("🥕", R.drawable.mi_local_florist);
        m.put("🍎", R.drawable.mi_emoji_nature);
        m.put("🚜", R.drawable.mi_agriculture);
        m.put("💉", R.drawable.mi_vaccines);
        m.put("📗", R.drawable.mi_menu_book);
        m.put("🔄", R.drawable.mi_sync);
        m.put("❌", R.drawable.mi_cancel);
        m.put("☑", R.drawable.mi_check_box);
        m.put("☐", R.drawable.mi_check_box_outline_blank);
        m.put("🐛", R.drawable.mi_bug_report);
        m.put("🗂", R.drawable.mi_folder_copy);
        m.put("🧮", R.drawable.mi_calculate);
        m.put("🏅", R.drawable.mi_military_tech);
        m.put("⭐", R.drawable.mi_star);
        m.put("★", R.drawable.mi_star);
        m.put("📒", R.drawable.mi_book);
        m.put("🧴", R.drawable.mi_sanitizer);
        m.put("🚿", R.drawable.mi_shower);
        m.put("🧱", R.drawable.mi_grid_view);
        m.put("🛍", R.drawable.mi_shopping_bag);
        m.put("⏰", R.drawable.mi_alarm);
        m.put("📱", R.drawable.mi_smartphone);
        m.put("🆔", R.drawable.mi_badge);
        m.put("🔐", R.drawable.mi_enhanced_encryption);
        m.put("🎨", R.drawable.mi_palette);
        m.put("🔤", R.drawable.mi_text_fields);
        m.put("🌐", R.drawable.mi_language);
        m.put("🏛", R.drawable.mi_account_balance);
        m.put("🍃", R.drawable.mi_park);
        m.put("📸", R.drawable.mi_add_a_photo);
        m.put("📁", R.drawable.mi_folder);
        m.put("♻", R.drawable.mi_recycling);
        m.put("📐", R.drawable.mi_square_foot);
        m.put("🧠", R.drawable.mi_psychology);
        m.put("🛠", R.drawable.mi_handyman);
        m.put("❝", R.drawable.mi_format_quote);
        m.put("🔥", R.drawable.mi_local_fire_department);
        m.put("📑", R.drawable.mi_article);
        m.put("🌬", R.drawable.mi_air);
        m.put("✏", R.drawable.mi_edit);
        m.put("🟩", R.drawable.mi_crop_square);
        m.put("⏸", R.drawable.mi_pause);
        m.put("⏳", R.drawable.mi_hourglass_top);
        m.put("➤", R.drawable.mi_send);
        m.put("📨", R.drawable.mi_outbox);
        m.put("📙", R.drawable.mi_menu_book);
        m.put("📶", R.drawable.mi_signal_cellular_alt);
        m.put("🔌", R.drawable.mi_power);
        m.put("🔋", R.drawable.mi_battery_full);
        m.put("❗", R.drawable.mi_priority_high);
        m.put("☰", R.drawable.mi_menu);
        m.put("←", R.drawable.mi_arrow_back);
        m.put("⏮️", R.drawable.mi_chevron_left);
        m.put("⏭️", R.drawable.mi_chevron_right);
        m.put("🔳", R.drawable.mi_qr_code_2);
        m.put("🔵", R.drawable.mi_bluetooth);
        m.put("🖇️", R.drawable.mi_usb);
        m.put("↻", R.drawable.mi_rotate_right);
        m.put("✂️", R.drawable.mi_crop);
        m.put("🔆", R.drawable.mi_light_mode);
        m.put("▶", R.drawable.mi_play_arrow);
        m.put("⬜", R.drawable.mi_crop_square);
        m.put("🟢", R.drawable.mi_circle);
        m.put("🟡", R.drawable.mi_circle);
        m.put("⚪", R.drawable.mi_circle);
        m.put("🟠", R.drawable.mi_circle);
        m.put("🔴", R.drawable.mi_circle);
        KEYS.addAll(MAP.keySet()); // longest keys first
    }

    /** Material icon resource for an emoji key, or 0 if there is none. */
    public static int res(String key) {
        if (key == null) return 0;
        Integer r = MAP.get(key.trim());
        if (r == null) r = MAP.get(key.trim().replace("️", ""));
        return r == null ? 0 : r;
    }

    public static Drawable drawable(Context c, int res, int color, int sizePx) {
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(color);
        d.setBounds(0, 0, sizePx, sizePx);
        return d;
    }

    /** Replaces known emoji inside text with Material icons drawn at the text size in the given colour. */
    public static CharSequence inline(Context c, CharSequence s, float textPx, int color) {
        if (s == null || s.length() == 0) return s;
        String str = s.toString();
        SpannableStringBuilder b = null;
        int size = Math.round(textPx * 1.15f);
        for (int i = 0; i < str.length(); ) {
            String hit = null;
            for (String k : KEYS) {
                if (str.startsWith(k, i)) { hit = k; break; }
            }
            if (hit == null) { i += Character.charCount(str.codePointAt(i)); continue; }
            if (b == null) b = new SpannableStringBuilder(s);
            int end = i + hit.length();
            if (end < str.length() && str.charAt(end) == '️') end++;
            b.setSpan(new CenteredSpan(drawable(c, MAP.get(hit), dotColor(hit, color), size)), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i = end;
        }
        return b == null ? s : b;
    }

    /** ImageSpan centred on the text line instead of sitting on the baseline. */
    static final class CenteredSpan extends ImageSpan {
        CenteredSpan(Drawable d) { super(d); }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, android.graphics.Paint paint) {
            Drawable d = getDrawable();
            android.graphics.Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            int transY = y + (fm.descent + fm.ascent) / 2 - d.getBounds().height() / 2;
            canvas.save();
            canvas.translate(x, transY);
            d.draw(canvas);
            canvas.restore();
        }
    }

    /** Coloured status dots keep their meaning; every other icon follows the text colour. */
    private static int dotColor(String key, int fallback) {
        switch (key) {
            case "🟢": return 0xFF2E9D55;
            case "🔴": return 0xFFD93025;
            case "🟡": return 0xFFF9A825;
            case "🟠": return 0xFFF57C00;
            case "⚪": return 0xFFB0BEC5;
            default: return fallback;
        }
    }

    /** True when white is the better icon colour on this background. */
    public static boolean dark(int bg) {
        if (Color.alpha(bg) < 0x60) return true;
        double l = 0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg);
        return l < 170;
    }
}
