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

public final class MorpheSettings {
    private static final String PREFS_NAME = "morphe_kakaotalk_prefs";
    private static final Set<Class<?>> AD_ITEM_CLASSES =
        Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());

    public static final String KEY_SHOW_DELETED = "show_deleted_messages";
    public static final String KEY_GHOST_MODE = "ghost_mode";
    public static final String KEY_REMOVE_ADS = "remove_ads";
    public static final String KEY_ALLOW_REPLY_FEED = "allow_reply_to_feed";
    public static final String KEY_ALLOW_HIDE_ANY_CHAT = "allow_hide_any_chat";
    public static final String KEY_REMOVE_SHOP_TAB = "remove_shop_tab";

    private static final String DELETED_PREFIX = "[Deleted]\u200b ";

    private static volatile Context appContext;

    private MorpheSettings() {}

    public static void init(Context context) {
        if (context != null && appContext == null) {
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
        }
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
        if (prefs != null) {
            prefs.edit().putBoolean(key, value).apply();
        }
    }

    public static boolean isShowDeletedEnabled() {
        return getBoolean(KEY_SHOW_DELETED, true);
    }

    public static boolean isGhostModeEnabled() {
        return getBoolean(KEY_GHOST_MODE, true);
    }

    public static boolean isRemoveAdsEnabled() {
        return getBoolean(KEY_REMOVE_ADS, true);
    }

    public static boolean isAllowReplyToFeedEnabled() {
        return getBoolean(KEY_ALLOW_REPLY_FEED, true);
    }

    public static boolean isAllowHideAnyChatEnabled() {
        return getBoolean(KEY_ALLOW_HIDE_ANY_CHAT, true);
    }

    public static boolean isRemoveShopTabEnabled() {
        return getBoolean(KEY_REMOVE_SHOP_TAB, true);
    }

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
        if (cls != null) {
            AD_ITEM_CLASSES.add(cls);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List filterChatListAds(List items) {
        if (items == null || items.isEmpty() || !isRemoveAdsEnabled() || AD_ITEM_CLASSES.isEmpty()) {
            return items;
        }
        ArrayList filtered = new ArrayList(items.size());
        boolean removed = false;
        for (Object item : items) {
            if (item != null && AD_ITEM_CLASSES.contains(item.getClass())) {
                removed = true;
                continue;
            }
            filtered.add(item);
        }
        return removed ? filtered : items;
    }

    public static void collapseAdView(View view) {
        if (view == null || !isRemoveAdsEnabled()) {
            return;
        }
        view.setVisibility(View.GONE);
        view.setMinimumHeight(0);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null) {
            lp.height = 0;
            view.setLayoutParams(lp);
        }
    }

    public static String formatDeletedText(String original) {
        if (original == null) {
            return null;
        }
        if (original.startsWith(DELETED_PREFIX)) {
            return original;
        }
        return DELETED_PREFIX + original;
    }
}
