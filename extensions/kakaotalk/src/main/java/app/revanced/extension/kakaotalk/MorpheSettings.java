package app.revanced.extension.kakaotalk;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;

public final class MorpheSettings {
    private static final String PREFS_NAME = "morphe_kakaotalk_prefs";
    private static final Set<Class<?>> AD_ITEM_CLASSES =
        Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private static final Set<String> INSTALLED_FEATURES =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    // Core patches
    public static final String KEY_SHOW_DELETED = "show_deleted_messages";
    public static final String KEY_GHOST_MODE = "ghost_mode";
    public static final String KEY_REMOVE_ADS = "remove_ads";
    public static final String KEY_ALLOW_REPLY_FEED = "allow_reply_to_feed";
    public static final String KEY_ALLOW_HIDE_ANY_CHAT = "allow_hide_any_chat";
    public static final String KEY_REMOVE_SHOP_TAB = "remove_shop_tab";

    // Phase 1: Chat & Message UX
    public static final String KEY_FORCE_ORIGINAL_QUALITY = "p1_force_original_quality";
    public static final String KEY_DISABLE_AUTO_DOWNLOAD = "p1_disable_auto_download";
    public static final String KEY_AUTO_DOWNLOAD_EXCLUDED_ROOMS = "p1_auto_dl_excluded_rooms";

    public static final String KEY_FOLD_LONG_TEXT = "p1_fold_long_text";
    public static final String KEY_FOLD_MAX_LINES = "p1_fold_max_lines";
    public static final String KEY_FOLD_MAX_CHARS = "p1_fold_max_chars";

    public static final String KEY_KEYWORD_HIGHLIGHT = "p1_keyword_highlight";
    public static final String KEY_HIGHLIGHT_KEYWORDS = "p1_highlight_keywords";
    public static final String KEY_HIGHLIGHT_COLOR_IDX = "p1_highlight_color_idx";

    public static final String KEY_EMOTICON_SCALE_PCT = "p1_emoticon_scale_pct";
    public static final String KEY_LINK_PREVIEW_SCALE_PCT = "p1_link_preview_scale_pct";
    public static final String KEY_HIDDEN_LINK_DOMAINS = "p1_hidden_link_domains";

    public static final String KEY_SWIPE_RIGHT_ACTION = "p1_swipe_right_action";

    public static final String KEY_TRANSLATE_ENABLED = "p1_translate_enabled";
    public static final String KEY_TRANSLATE_TARGET_LANG = "p1_translate_target_lang";
    public static final String KEY_TRANSLATE_PROVIDER = "p1_translate_provider";
    public static final String KEY_TRANSLATE_API_KEY = "p1_translate_api_key";

    public static final String KEY_HIDE_EXPIRED_EMOTICON_TABS = "p1_hide_expired_emoticon_tabs";
    public static final String KEY_PINNED_EMOTICON_TABS = "p1_pinned_emoticon_tabs";

    public static final String KEY_BOOKMARKS = "p6_bookmarks";

    private static final String DELETED_PREFIX = "[Deleted]\u200b ";

    private static volatile Context appContext;
    private static volatile String activeChatRoomTitle = "";

    private MorpheSettings() {}

    public static void init(Context context) {
        if (context != null && appContext == null) {
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
        }
    }

    public static Context getAppContext() {
        return appContext;
    }

    public static void setActiveChatRoomTitle(String title) {
        activeChatRoomTitle = title != null ? title : "";
    }

    public static String getActiveChatRoomTitle() {
        return activeChatRoomTitle;
    }

    private static SharedPreferences getPrefs() {
        Context ctx = appContext;
        if (ctx == null) return null;
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        SharedPreferences prefs = getPrefs();
        return prefs == null ? defaultValue : prefs.getBoolean(key, defaultValue);
    }

    public static void setBoolean(String key, boolean value) {
        SharedPreferences prefs = getPrefs();
        if (prefs != null) prefs.edit().putBoolean(key, value).apply();
    }

    public static int getInt(String key, int defaultValue) {
        SharedPreferences prefs = getPrefs();
        return prefs == null ? defaultValue : prefs.getInt(key, defaultValue);
    }

    public static void setInt(String key, int value) {
        SharedPreferences prefs = getPrefs();
        if (prefs != null) prefs.edit().putInt(key, value).apply();
    }

    public static String getString(String key, String defaultValue) {
        SharedPreferences prefs = getPrefs();
        return prefs == null ? defaultValue : prefs.getString(key, defaultValue);
    }

    public static void setString(String key, String value) {
        SharedPreferences prefs = getPrefs();
        if (prefs != null) prefs.edit().putString(key, value != null ? value : "").apply();
    }

    public static List<String> getStringList(String key) {
        String raw = getString(key, "");
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        try {
            JSONArray arr = new JSONArray(raw);
            List<String> out = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
            return out;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static void setStringList(String key, List<String> values) {
        JSONArray arr = new JSONArray();
        if (values != null) {
            for (String v : values) {
                if (v != null && !v.trim().isEmpty()) arr.put(v.trim());
            }
        }
        setString(key, arr.toString());
    }

    // Core getters
    public static boolean isShowDeletedEnabled() { return getBoolean(KEY_SHOW_DELETED, true); }
    public static boolean isGhostModeEnabled() { return getBoolean(KEY_GHOST_MODE, true); }
    public static boolean isRemoveAdsEnabled() { return getBoolean(KEY_REMOVE_ADS, true); }
    public static boolean isAllowReplyToFeedEnabled() { return getBoolean(KEY_ALLOW_REPLY_FEED, true); }
    public static boolean isAllowHideAnyChatEnabled() { return getBoolean(KEY_ALLOW_HIDE_ANY_CHAT, true); }
    public static boolean isRemoveShopTabEnabled() { return getBoolean(KEY_REMOVE_SHOP_TAB, true); }

    public static void registerFeature(String featureId) {
        if (featureId != null && !featureId.isEmpty()) {
            INSTALLED_FEATURES.add(featureId);
        }
    }

    public static boolean isFeatureInstalled(String featureId) {
        return featureId != null && INSTALLED_FEATURES.contains(featureId);
    }

    // Phase 1 getters (also respect whether the individual patch was selected)
    public static boolean isForceOriginalQualityEnabled() { return isFeatureInstalled("p1_media_quality") && getBoolean(KEY_FORCE_ORIGINAL_QUALITY, false); }
    public static boolean isDisableAutoDownloadEnabled() { return isFeatureInstalled("p1_media_quality") && getBoolean(KEY_DISABLE_AUTO_DOWNLOAD, false); }
    public static boolean isFoldLongTextEnabled() { return isFeatureInstalled("p1_fold_long") && getBoolean(KEY_FOLD_LONG_TEXT, false); }
    public static int getFoldMaxLines() { return getInt(KEY_FOLD_MAX_LINES, 12); }
    public static int getFoldMaxChars() { return getInt(KEY_FOLD_MAX_CHARS, 400); }
    public static boolean isKeywordHighlightEnabled() { return isFeatureInstalled("p1_keyword_highlight") && getBoolean(KEY_KEYWORD_HIGHLIGHT, false); }
    public static int getHighlightColorIdx() { return getInt(KEY_HIGHLIGHT_COLOR_IDX, 0); }
    public static int getEmoticonScalePct() { return isFeatureInstalled("p1_emoticon_link") ? getInt(KEY_EMOTICON_SCALE_PCT, 100) : 100; }
    public static int getLinkPreviewScalePct() { return isFeatureInstalled("p1_emoticon_link") ? getInt(KEY_LINK_PREVIEW_SCALE_PCT, 100) : 100; }
    public static String getSwipeRightAction() { return isFeatureInstalled("p1_swipe_action") ? getString(KEY_SWIPE_RIGHT_ACTION, "off") : "off"; }
    public static boolean isTranslateEnabled() { return isFeatureInstalled("p1_translator") && getBoolean(KEY_TRANSLATE_ENABLED, false); }
    public static String getTranslateTargetLang() { return getString(KEY_TRANSLATE_TARGET_LANG, "ko"); }
    public static String getTranslateProvider() { return getString(KEY_TRANSLATE_PROVIDER, "google_free"); }
    public static String getTranslateApiKey() { return getString(KEY_TRANSLATE_API_KEY, ""); }
    public static boolean isHideExpiredEmoticonTabsEnabled() { return isFeatureInstalled("p1_emoticon_tabs") && getBoolean(KEY_HIDE_EXPIRED_EMOTICON_TABS, false); }

    // Hook helpers
    public static boolean filterIsFeed(boolean isFeed) {
        return isAllowReplyToFeedEnabled() ? false : isFeed;
    }

    public static boolean filterShopTab(boolean isShopEnabled) {
        return isRemoveShopTabEnabled() ? false : isShopEnabled;
    }

    public static Object guardAdTarget(Object target) {
        return isRemoveAdsEnabled() ? null : target;
    }

    public static void registerAdItemClass(Class<?> cls) {
        if (cls != null) AD_ITEM_CLASSES.add(cls);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List filterChatListAds(List items) {
        if (items == null || items.isEmpty()) {
            return items;
        }
        // First apply emoticon tab cleanup if this list contains EmoticonTabItem entries
        List processed = ChatUxExtension.filterEmoticonTabsIfNeeded(items);
        if (!isRemoveAdsEnabled() || AD_ITEM_CLASSES.isEmpty() || processed == null || processed.isEmpty()) {
            return processed;
        }
        ArrayList filtered = new ArrayList(processed.size());
        boolean removed = false;
        for (Object item : processed) {
            if (item != null && AD_ITEM_CLASSES.contains(item.getClass())) {
                removed = true;
                continue;
            }
            filtered.add(item);
        }
        return removed ? filtered : processed;
    }

    public static void collapseAdView(View view) {
        if (view == null || !isRemoveAdsEnabled()) return;
        view.setVisibility(View.GONE);
        view.setMinimumHeight(0);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null) {
            lp.height = 0;
            view.setLayoutParams(lp);
        }
    }

    public static String formatDeletedText(String original) {
        if (original == null) return null;
        if (original.startsWith(DELETED_PREFIX)) return original;
        return DELETED_PREFIX + original;
    }
}
