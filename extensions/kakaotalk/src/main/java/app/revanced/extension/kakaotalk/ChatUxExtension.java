package app.revanced.extension.kakaotalk;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Phase 1: Chat & Message UX Extension
 * - 1-1: Original quality default & per-room/global media auto-download block
 * - 1-2: Long/spam message auto-collapse ('더보기' / '접기')
 * - 1-3: Keyword & regex local highlighting
 * - 1-4: Emoticon & link preview scaling + hidden link preview domains
 * - 1-5: Opposite-direction (right) swipe action customization
 * - 1-6: Inline one-line translation toggle (Google free / DeepL / Gemini)
 * - 1-7: Emoticon tab cleanup (hide expired tabs & pin favorite tab order)
 */
public final class ChatUxExtension {
    private static final int TAG_RAW_TEXT = 0x7A010001;
    private static final int TAG_MSG_KEY = 0x7A010002;
    private static final int TAG_ORIG_W = 0x7A010003;
    private static final int TAG_ORIG_H = 0x7A010004;
    private static final int TAG_TOUCH_ATTACHED = 0x7A010005;
    private static final int TAG_SHOWING_TRANS = 0x7A010006;

    private static final int[] HIGHLIGHT_BG = {0xFFFEE500, 0xFF34D399, 0xFF60A5FA, 0xFFFB7185};
    private static final int[] HIGHLIGHT_FG = {0xFF191919, 0xFF064E3B, 0xFF0C2D57, 0xFF4C0519};

    private static final Set<String> EXPANDED_KEYS =
        Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Map<String, String> TRANSLATION_CACHE = Collections.synchronizedMap(
        new LinkedHashMap<String, String>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                return size() > 150;
            }
        }
    );

    private static final ExecutorService NET_EXEC = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // Cached reflection for ChatLogViewHolder subclasses
    private static final Map<Class<?>, Method> TEXT_GETTER_CACHE = new ConcurrentHashMap<>();
    private static final Method NO_METHOD_SENTINEL;
    private static final Set<Class<?>> EMOTICON_HOLDER_CLASSES =
        Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private static volatile Class<?> scrapHolderClass;
    private static volatile Field scrapContainerField;

    static {
        Method sentinel = null;
        try {
            sentinel = Object.class.getMethod("toString");
        } catch (Throwable ignored) {
        }
        NO_METHOD_SENTINEL = sentinel;
    }

    // Cached reflection for EmoticonTabItem (ItemBasedEmoticonTabItem -> Item)
    private static volatile boolean emoReflectInit;
    private static volatile Field emoItemField;
    private static volatile Method emoExpiredMethod;
    private static volatile Field emoTitleField;
    private static volatile Field emoCodeField;

    private ChatUxExtension() {}

    public static void registerEmoticonHolderClass(Class<?> cls) {
        if (cls != null) EMOTICON_HOLDER_CLASSES.add(cls);
    }

    public static void registerScrapHolderClass(Class<?> cls) {
        if (cls != null) {
            scrapHolderClass = cls;
            for (Field f : cls.getDeclaredFields()) {
                if (f.getType() == ViewGroup.class) {
                    f.setAccessible(true);
                    scrapContainerField = f;
                    break;
                }
            }
        }
    }

    /**
     * Universal post-d1() hook called from ChatLogViewHolder.k0() right after d1() completes.
     */
    public static void onChatLogViewHolderBound(Object vh) {
        if (vh == null) return;
        try {
            Class<?> cls = vh.getClass();

            // 1. Text bubble hooks (1-2 fold, 1-3 highlight, 1-5 swipe, 1-6 translate)
            TextView tv = resolveBubbleTextView(vh, cls);
            if (tv != null) {
                captureRoomTitleFromView(tv);
                onTextBubbleBound(tv);

                // 2. Link preview scrap hook (1-4)
                if (scrapHolderClass != null && scrapHolderClass.isInstance(vh) && scrapContainerField != null) {
                    Object scrapView = scrapContainerField.get(vh);
                    if (scrapView instanceof View) {
                        onScrapBound((View) scrapView, tv);
                    }
                }
            }

            // 3. Emoticon scaling hook (1-4)
            if (EMOTICON_HOLDER_CLASSES.contains(cls)) {
                View emoView = findEmoticonView(vh, cls);
                if (emoView != null) {
                    onEmoticonBound(emoView);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static TextView resolveBubbleTextView(Object vh, Class<?> cls) {
        Method m = TEXT_GETTER_CACHE.get(cls);
        if (m == null) {
            try {
                Method candidate = cls.getMethod("f");
                if (candidate.getReturnType() == TextView.class && candidate.getParameterTypes().length == 0) {
                    candidate.setAccessible(true);
                    m = candidate;
                } else {
                    m = NO_METHOD_SENTINEL;
                }
            } catch (Throwable ignored) {
                m = NO_METHOD_SENTINEL;
            }
            TEXT_GETTER_CACHE.put(cls, m);
        }
        if (m == NO_METHOD_SENTINEL) return null;
        try {
            Object res = m.invoke(vh);
            return res instanceof TextView ? (TextView) res : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findEmoticonView(Object vh, Class<?> cls) {
        try {
            for (Field f : cls.getDeclaredFields()) {
                Class<?> ft = f.getType();
                if (ft == android.widget.FrameLayout.class || ft == android.widget.ImageView.class) {
                    f.setAccessible(true);
                    Object v = f.get(vh);
                    if (v instanceof View) return (View) v;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void captureRoomTitleFromView(View v) {
        try {
            Context ctx = v.getContext();
            while (ctx instanceof android.content.ContextWrapper && !(ctx instanceof android.app.Activity)) {
                ctx = ((android.content.ContextWrapper) ctx).getBaseContext();
            }
            if (ctx instanceof android.app.Activity) {
                CharSequence title = ((android.app.Activity) ctx).getTitle();
                if (title != null && title.length() > 0) {
                    MorpheSettings.setActiveChatRoomTitle(title.toString());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------------------
    // 1-1: Auto-download block (global or per-room)
    // -------------------------------------------------------------------------
    public static boolean isAutoDownloadBlocked() {
        if (!MorpheSettings.isFeatureInstalled("p1_media_quality")) return false;
        if (MorpheSettings.isDisableAutoDownloadEnabled()) {
            return true;
        }
        String room = MorpheSettings.getActiveChatRoomTitle();
        if (room == null || room.isEmpty()) return false;
        String roomLower = room.toLowerCase(Locale.ROOT);
        for (String rule : MorpheSettings.getStringList(MorpheSettings.KEY_AUTO_DOWNLOAD_EXCLUDED_ROOMS)) {
            if (!rule.isEmpty() && roomLower.contains(rule.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // 1-2, 1-3, 1-5, 1-6: Text bubble binding hook
    // -------------------------------------------------------------------------
    public static void onTextBubbleBound(TextView tv) {
        if (tv == null) return;
        try {
            CharSequence current = tv.getText();
            if (current == null || current.length() == 0) return;

            String raw = current.toString();
            String msgKey = raw.length() + "_" + raw.hashCode();
            tv.setTag(TAG_RAW_TEXT, raw);
            tv.setTag(TAG_MSG_KEY, msgKey);
            tv.setTag(TAG_SHOWING_TRANS, Boolean.FALSE);

            renderTextBubble(tv, raw, msgKey, false);
            attachInteractiveGestures(tv);
        } catch (Throwable ignored) {
        }
    }

    private static void renderTextBubble(TextView tv, String raw, String msgKey, boolean showTranslation) {
        String displayStr = raw;
        boolean folded = false;

        if (showTranslation) {
            String lang = MorpheSettings.getTranslateTargetLang();
            String cached = TRANSLATION_CACHE.get(lang + ":" + raw);
            if (cached != null && !cached.isEmpty()) {
                displayStr = raw + "\n──────────\n" + cached;
            }
        } else if (MorpheSettings.isFoldLongTextEnabled() && !EXPANDED_KEYS.contains(msgKey)) {
            int maxLines = MorpheSettings.getFoldMaxLines();
            int maxChars = MorpheSettings.getFoldMaxChars();
            String truncated = truncateIfNeeded(raw, maxLines, maxChars);
            if (truncated != null) {
                displayStr = truncated;
                folded = true;
            }
        }

        SpannableStringBuilder ssb = new SpannableStringBuilder(displayStr);

        if (folded) {
            String suffix = "\n... 더보기";
            int start = ssb.length();
            ssb.append(suffix);
            ssb.setSpan(new StyleSpan(Typeface.BOLD), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.setSpan(new ForegroundColorSpan(0xFF888888), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        if (MorpheSettings.isKeywordHighlightEnabled()) {
            applyKeywordHighlights(ssb);
        }

        if (folded || MorpheSettings.isKeywordHighlightEnabled() || showTranslation) {
            tv.setText(ssb);
        }

        if (folded) {
            tv.setOnClickListener(v -> {
                EXPANDED_KEYS.add(msgKey);
                renderTextBubble(tv, raw, msgKey, false);
            });
        }
    }

    private static String truncateIfNeeded(String text, int maxLines, int maxChars) {
        int lineCount = 1;
        int cutAtLine = -1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lineCount++;
                if (lineCount > maxLines && cutAtLine == -1) {
                    cutAtLine = i;
                }
            }
        }
        boolean tooManyLines = cutAtLine != -1;
        boolean tooLong = text.length() > maxChars;
        if (!tooManyLines && !tooLong) return null;

        int cut = text.length();
        if (tooManyLines) cut = Math.min(cut, cutAtLine);
        if (tooLong) cut = Math.min(cut, maxChars);
        if (cut <= 0) return null;
        return text.substring(0, cut).trim();
    }

    private static void applyKeywordHighlights(SpannableStringBuilder ssb) {
        List<String> keywords = MorpheSettings.getStringList(MorpheSettings.KEY_HIGHLIGHT_KEYWORDS);
        if (keywords.isEmpty()) return;

        int colorIdx = Math.max(0, Math.min(HIGHLIGHT_BG.length - 1, MorpheSettings.getHighlightColorIdx()));
        int bg = HIGHLIGHT_BG[colorIdx];
        int fg = HIGHLIGHT_FG[colorIdx];
        String text = ssb.toString();

        for (String kw : keywords) {
            if (kw == null || kw.isEmpty()) continue;
            try {
                Pattern pattern;
                if (kw.length() >= 3 && kw.startsWith("/") && kw.endsWith("/")) {
                    pattern = Pattern.compile(kw.substring(1, kw.length() - 1), Pattern.CASE_INSENSITIVE);
                } else {
                    pattern = Pattern.compile(Pattern.quote(kw), Pattern.CASE_INSENSITIVE);
                }
                Matcher m = pattern.matcher(text);
                int guard = 0;
                while (m.find() && guard++ < 50) {
                    int s = m.start();
                    int e = m.end();
                    if (e > s) {
                        ssb.setSpan(new BackgroundColorSpan(bg), s, e, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        ssb.setSpan(new ForegroundColorSpan(fg), s, e, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void attachInteractiveGestures(TextView tv) {
        String swipeAction = MorpheSettings.getSwipeRightAction();
        boolean translateDoubleTap = MorpheSettings.isTranslateEnabled();
        if ("off".equals(swipeAction) && !translateDoubleTap) {
            if (Boolean.TRUE.equals(tv.getTag(TAG_TOUCH_ATTACHED))) {
                tv.setOnTouchListener(null);
                tv.setTag(TAG_TOUCH_ATTACHED, Boolean.FALSE);
            }
            return;
        }
        if (Boolean.TRUE.equals(tv.getTag(TAG_TOUCH_ATTACHED))) {
            return;
        }
        tv.setTag(TAG_TOUCH_ATTACHED, Boolean.TRUE);

        final float density = tv.getResources().getDisplayMetrics().density;
        final float triggerPx = 56f * density;
        final float maxSlidePx = 72f * density;
        final float slopPx = 12f * density;

        tv.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private boolean swipingRight;
            private boolean triggered;
            private long lastTapMs;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                String action = MorpheSettings.getSwipeRightAction();
                boolean canSwipe = !"off".equals(action);
                boolean canDoubleTap = MorpheSettings.isTranslateEnabled();

                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        swipingRight = false;
                        triggered = false;
                        return false;

                    case MotionEvent.ACTION_MOVE:
                        if (!canSwipe) return false;
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;
                        if (!swipingRight && dx > slopPx && dx > Math.abs(dy) * 1.8f) {
                            swipingRight = true;
                            ViewParent parent = v.getParent();
                            if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                        }
                        if (swipingRight) {
                            float clamped = Math.max(0f, Math.min(maxSlidePx, dx * 0.65f));
                            v.setTranslationX(clamped);
                            if (clamped >= triggerPx && !triggered) {
                                triggered = true;
                                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            }
                            return true;
                        }
                        return false;

                    case MotionEvent.ACTION_UP:
                        if (swipingRight) {
                            v.animate().translationX(0f).setDuration(150).start();
                            if (triggered) {
                                performCustomBubbleAction((TextView) v, action);
                            }
                            swipingRight = false;
                            return true;
                        }
                        if (canDoubleTap) {
                            float dist = Math.abs(event.getRawX() - downX) + Math.abs(event.getRawY() - downY);
                            if (dist < slopPx) {
                                long now = System.currentTimeMillis();
                                if (now - lastTapMs < 300) {
                                    lastTapMs = 0;
                                    toggleTranslation((TextView) v);
                                    return true;
                                }
                                lastTapMs = now;
                            }
                        }
                        return false;

                    case MotionEvent.ACTION_CANCEL:
                        if (swipingRight) {
                            v.animate().translationX(0f).setDuration(150).start();
                            swipingRight = false;
                        }
                        return false;
                }
                return false;
            }
        });
    }

    private static void performCustomBubbleAction(TextView tv, String action) {
        Object rawObj = tv.getTag(TAG_RAW_TEXT);
        if (!(rawObj instanceof String)) return;
        String raw = (String) rawObj;
        Context ctx = tv.getContext();

        if ("copy".equals(action)) {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("KakaoTalk", raw));
                MorpheUiKit.toast(ctx, "메시지를 복사했습니다.");
            }
        } else if ("bookmark".equals(action)) {
            List<String> bookmarks = new ArrayList<>(MorpheSettings.getStringList(MorpheSettings.KEY_BOOKMARKS));
            String entry = "[" + (MorpheSettings.getActiveChatRoomTitle().isEmpty() ? "채팅" : MorpheSettings.getActiveChatRoomTitle()) + "] " + raw;
            if (entry.length() > 300) entry = entry.substring(0, 300) + "...";
            bookmarks.add(0, entry);
            if (bookmarks.size() > 200) bookmarks = bookmarks.subList(0, 200);
            MorpheSettings.setStringList(MorpheSettings.KEY_BOOKMARKS, bookmarks);
            MorpheUiKit.toast(ctx, "북마크에 저장했습니다.");
        } else if ("translate".equals(action)) {
            toggleTranslation(tv);
        }
    }

    private static void toggleTranslation(TextView tv) {
        Object rawObj = tv.getTag(TAG_RAW_TEXT);
        Object keyObj = tv.getTag(TAG_MSG_KEY);
        if (!(rawObj instanceof String) || !(keyObj instanceof String)) return;
        final String raw = (String) rawObj;
        final String msgKey = (String) keyObj;
        final boolean currentlyShowing = Boolean.TRUE.equals(tv.getTag(TAG_SHOWING_TRANS));

        if (currentlyShowing) {
            tv.setTag(TAG_SHOWING_TRANS, Boolean.FALSE);
            renderTextBubble(tv, raw, msgKey, false);
            return;
        }

        final String lang = MorpheSettings.getTranslateTargetLang();
        final String cacheKey = lang + ":" + raw;
        if (TRANSLATION_CACHE.containsKey(cacheKey)) {
            tv.setTag(TAG_SHOWING_TRANS, Boolean.TRUE);
            renderTextBubble(tv, raw, msgKey, true);
            return;
        }

        final Context ctx = tv.getContext();
        MorpheUiKit.toast(ctx, "번역 중...");
        NET_EXEC.execute(() -> {
            String translated = fetchTranslation(raw, lang);
            MAIN.post(() -> {
                if (translated != null && !translated.isEmpty()) {
                    TRANSLATION_CACHE.put(cacheKey, translated);
                    if (msgKey.equals(tv.getTag(TAG_MSG_KEY))) {
                        tv.setTag(TAG_SHOWING_TRANS, Boolean.TRUE);
                        renderTextBubble(tv, raw, msgKey, true);
                    }
                } else {
                    MorpheUiKit.toast(ctx, "번역에 실패했습니다. 설정을 확인해 주세요.");
                }
            });
        });
    }

    private static String fetchTranslation(String text, String targetLang) {
        String provider = MorpheSettings.getTranslateProvider();
        String apiKey = MorpheSettings.getTranslateApiKey();
        try {
            if ("deepl".equals(provider) && !apiKey.isEmpty()) {
                return translateDeepL(text, targetLang, apiKey);
            }
            if ("gemini".equals(provider) && !apiKey.isEmpty()) {
                return translateGemini(text, targetLang, apiKey);
            }
            return translateGoogleFree(text, targetLang);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String translateGoogleFree(String text, String targetLang) throws Exception {
        String encoded = URLEncoder.encode(text, "UTF-8");
        URL url = new URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
            + URLEncoder.encode(targetLang, "UTF-8") + "&dt=t&q=" + encoded);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONArray root = new JSONArray(sb.toString());
            JSONArray sentences = root.getJSONArray(0);
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < sentences.length(); i++) {
                JSONArray part = sentences.optJSONArray(i);
                if (part != null && !part.isNull(0)) result.append(part.getString(0));
            }
            return result.toString().trim();
        } finally {
            conn.disconnect();
        }
    }

    private static String translateDeepL(String text, String targetLang, String apiKey) throws Exception {
        String host = apiKey.endsWith(":fx") ? "https://api-free.deepl.com/v2/translate" : "https://api.deepl.com/v2/translate";
        String deeplLang = targetLang.startsWith("zh") ? "ZH" : targetLang.toUpperCase(Locale.ROOT);
        URL url = new URL(host);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("Authorization", "DeepL-Auth-Key " + apiKey);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        JSONObject body = new JSONObject();
        JSONArray texts = new JSONArray();
        texts.put(text);
        body.put("text", texts);
        body.put("target_lang", deeplLang);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONObject resp = new JSONObject(sb.toString());
            return resp.getJSONArray("translations").getJSONObject(0).getString("text").trim();
        } finally {
            conn.disconnect();
        }
    }

    private static String translateGemini(String text, String targetLang, String apiKey) throws Exception {
        URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key="
            + URLEncoder.encode(apiKey, "UTF-8"));
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        JSONObject part = new JSONObject().put("text",
            "Translate the following chat message naturally into language code '" + targetLang
                + "'. Output ONLY the translated text without quotes or explanation:\n" + text);
        JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
        JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONObject resp = new JSONObject(sb.toString());
            return resp.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim();
        } finally {
            conn.disconnect();
        }
    }

    // -------------------------------------------------------------------------
    // 1-4: Link preview domain hiding & scaling + Emoticon scaling
    // -------------------------------------------------------------------------
    public static void onScrapBound(View scrapContainer, TextView msgTextView) {
        if (scrapContainer == null || !MorpheSettings.isFeatureInstalled("p1_emoticon_link")) return;
        try {
            List<String> hiddenDomains = MorpheSettings.getStringList(MorpheSettings.KEY_HIDDEN_LINK_DOMAINS);
            if (!hiddenDomains.isEmpty()) {
                StringBuilder combined = new StringBuilder();
                if (msgTextView != null && msgTextView.getText() != null) {
                    combined.append(msgTextView.getText()).append(' ');
                }
                collectText(scrapContainer, combined);
                String lower = combined.toString().toLowerCase(Locale.ROOT);
                for (String domain : hiddenDomains) {
                    if (!domain.isEmpty() && lower.contains(domain.toLowerCase(Locale.ROOT))) {
                        scrapContainer.setVisibility(View.GONE);
                        return;
                    }
                }
            }

            int scalePct = MorpheSettings.getLinkPreviewScalePct();
            if (scalePct != 100 && scalePct >= 50 && scalePct <= 120) {
                float s = scalePct / 100f;
                scrapContainer.setPivotX(0f);
                scrapContainer.setPivotY(0f);
                scrapContainer.setScaleX(s);
                scrapContainer.setScaleY(s);
            } else {
                scrapContainer.setScaleX(1f);
                scrapContainer.setScaleY(1f);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void collectText(View v, StringBuilder out) {
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) out.append(cs).append(' ');
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectText(vg.getChildAt(i), out);
            }
        }
    }

    public static void onEmoticonBound(View emoticonView) {
        if (emoticonView == null) return;
        try {
            int pct = MorpheSettings.getEmoticonScalePct();
            ViewGroup.LayoutParams lp = emoticonView.getLayoutParams();
            if (lp == null) return;

            Integer origW = (Integer) emoticonView.getTag(TAG_ORIG_W);
            Integer origH = (Integer) emoticonView.getTag(TAG_ORIG_H);
            if (origW == null && lp.width > 0) {
                origW = lp.width;
                emoticonView.setTag(TAG_ORIG_W, origW);
            }
            if (origH == null && lp.height > 0) {
                origH = lp.height;
                emoticonView.setTag(TAG_ORIG_H, origH);
            }

            if (pct == 100) {
                if (origW != null && lp.width != origW) lp.width = origW;
                if (origH != null && lp.height != origH) lp.height = origH;
                emoticonView.setScaleX(1f);
                emoticonView.setScaleY(1f);
                emoticonView.setLayoutParams(lp);
                return;
            }

            float scale = Math.max(0.5f, Math.min(1.5f, pct / 100f));
            if (origW != null && origH != null && origW > 0 && origH > 0) {
                lp.width = Math.round(origW * scale);
                lp.height = Math.round(origH * scale);
                emoticonView.setLayoutParams(lp);
            } else {
                emoticonView.setScaleX(scale);
                emoticonView.setScaleY(scale);
            }
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------------------
    // 1-7: Emoticon tab cleanup (hide expired & pin favorites)
    // -------------------------------------------------------------------------
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List filterEmoticonTabsIfNeeded(List items) {
        if (items == null || items.isEmpty() || !MorpheSettings.isFeatureInstalled("p1_emoticon_tabs")) return items;
        boolean hideExpired = MorpheSettings.isHideExpiredEmoticonTabsEnabled();
        List<String> pinned = MorpheSettings.getStringList(MorpheSettings.KEY_PINNED_EMOTICON_TABS);
        if (!hideExpired && pinned.isEmpty()) return items;

        // Fast check: does this list contain EmoticonTabItem entries?
        Object first = null;
        for (Object o : items) {
            if (o != null) {
                first = o;
                break;
            }
        }
        if (first == null) return items;
        String firstStr = first.toString();
        if (firstStr == null || (!firstStr.contains("tabId:") && !firstStr.contains("isSelectable:"))) {
            return items;
        }

        try {
            ArrayList filtered = new ArrayList(items.size());
            boolean changed = false;

            for (Object tab : items) {
                if (tab == null) continue;
                Object itemObj = extractEmoticonItem(tab);
                if (hideExpired && itemObj != null && isEmoticonItemExpired(itemObj)) {
                    changed = true;
                    continue;
                }
                filtered.add(tab);
            }

            if (!pinned.isEmpty() && filtered.size() > 1) {
                // Keep leading non-item system tabs (Search, Favorites, Recent, etc.) in place,
                // then place pinned item tabs in priority order, then remaining tabs.
                ArrayList leadingSystem = new ArrayList();
                ArrayList rest = new ArrayList();
                boolean seenItemTab = false;
                for (Object tab : filtered) {
                    Object itemObj = extractEmoticonItem(tab);
                    if (!seenItemTab && itemObj == null) {
                        leadingSystem.add(tab);
                    } else {
                        seenItemTab = true;
                        rest.add(tab);
                    }
                }

                ArrayList pinnedOut = new ArrayList();
                boolean[] used = new boolean[rest.size()];
                for (String pin : pinned) {
                    String pinLower = pin.toLowerCase(Locale.ROOT);
                    for (int i = 0; i < rest.size(); i++) {
                        if (used[i]) continue;
                        String label = extractEmoticonTabLabel(rest.get(i));
                        if (label != null && label.toLowerCase(Locale.ROOT).contains(pinLower)) {
                            pinnedOut.add(rest.get(i));
                            used[i] = true;
                        }
                    }
                }
                if (!pinnedOut.isEmpty()) {
                    ArrayList reordered = new ArrayList(filtered.size());
                    reordered.addAll(leadingSystem);
                    reordered.addAll(pinnedOut);
                    for (int i = 0; i < rest.size(); i++) {
                        if (!used[i]) reordered.add(rest.get(i));
                    }
                    return reordered;
                }
            }

            return changed ? filtered : items;
        } catch (Throwable ignored) {
            return items;
        }
    }

    private static Object extractEmoticonItem(Object tab) {
        try {
            Class<?> cls = tab.getClass();
            while (cls != null && cls != Object.class) {
                for (Field f : cls.getDeclaredFields()) {
                    String typeName = f.getType().getName();
                    if (!typeName.startsWith("java.") && !typeName.startsWith("android.") && !f.getType().isPrimitive()) {
                        f.setAccessible(true);
                        Object val = f.get(tab);
                        if (val != null && val.toString().startsWith("Item(itemCode=")) {
                            return val;
                        }
                    }
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isEmoticonItemExpired(Object itemObj) {
        try {
            if (!emoReflectInit) {
                Class<?> cls = itemObj.getClass();
                try {
                    Method m = cls.getDeclaredMethod("d");
                    if (m.getReturnType() == boolean.class) {
                        m.setAccessible(true);
                        emoExpiredMethod = m;
                    }
                } catch (Throwable ignored) {
                }
                emoReflectInit = true;
            }
            if (emoExpiredMethod != null && emoExpiredMethod.getDeclaringClass().isInstance(itemObj)) {
                return Boolean.TRUE.equals(emoExpiredMethod.invoke(itemObj));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String extractEmoticonTabLabel(Object tab) {
        Object item = extractEmoticonItem(tab);
        if (item != null) {
            return item.toString();
        }
        return tab != null ? tab.toString() : null;
    }
}
