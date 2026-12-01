package com.opencheps.util;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {

    private static final String FILE = "opencheps";
    public  static final String KEY_USER_SIDE = "user_side";
    public static final String AUTO_SIDE = "auto";
    public  static final String KEY_THINK_MS  = "think_ms";
    public  static final String KEY_MULTIPV   = "multipv";

    public static final String KEY_LANGUAGE="app_language", KEY_SETUP="setup_v6_complete";
    public static final String KEY_PROFILE = "profile_name";
    public static final String KEY_ONBOARDED="profile_onboarded", KEY_AVATAR="avatar_choice", KEY_POSTS="local_posts";
    public static final String KEY_STATUS="overlay_status", KEY_SIDE="overlay_side", KEY_SOURCE="overlay_source", KEY_TARGET="overlay_target";
    public static final String KEY_STREAM_PRIVACY = "stream_privacy";
    public static final String KEY_SYSTEM_STATUS = "system_status_beta";
    public static final String KEY_PANEL_WIDTH = "panel_width";
    public static final String KEY_PANEL_OPACITY = "panel_opacity";
    public static final String KEY_SHOW_HIGHLIGHTS = "show_board_highlights";
    public static final String KEY_HIGHLIGHT_COLOR = "highlight_color";
    public static final String KEY_HIGHLIGHT_WEIGHT = "highlight_weight";
    public static final int PANEL_WIDTH_DEFAULT = 292;
    public static final int PANEL_OPACITY_DEFAULT = 100;
    public static final int HIGHLIGHT_WEIGHT_DEFAULT = 100;
    public static final int HIGHLIGHT_COLOR_DEFAULT = 0xFFF4F4F5;

    public static final String KEY_MOVE_TEXT = "show_move_text";
    public static final String KEY_TURN_CONTROLS = "show_turn_controls";
    public static final String KEY_STATS = "collect_stats";
    public static final String KEY_SESSIONS = "total_sessions";
    public static final String KEY_MOVES = "recognized_moves";
    public static final String KEY_ANALYSES = "total_analyses";
    public static synchronized void increment(Context c, String key, int delta) {
        SharedPreferences sp=get(c);
        if(sp.getBoolean(KEY_STATS,true)) sp.edit().putLong(key,sp.getLong(key,0L)+delta).apply();
    }
    public static synchronized void resetStats(Context c) {
        get(c).edit().remove(KEY_SESSIONS).remove(KEY_MOVES).remove(KEY_ANALYSES).apply();
    }

    public static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static String userSide(Context c) {
        return get(c).getString(KEY_USER_SIDE, AUTO_SIDE);
    }

    public static void setUserSide(Context c, String side) {
        get(c).edit().putString(KEY_USER_SIDE, side).apply();
    }

    public static boolean streamPrivacy(Context c) {
        return get(c).getBoolean(KEY_STREAM_PRIVACY, false);
    }

    public static int highlightColor(Context c) {
        return get(c).getInt(KEY_HIGHLIGHT_COLOR, HIGHLIGHT_COLOR_DEFAULT);
    }

    public static int thinkMs(Context c) { return get(c).getInt(KEY_THINK_MS, 1500); }
    public static int multiPv(Context c) { return 1; }
}
