package app.revanced.extension.kakaotalk;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Phase 1: Chat & Message UX Extension
 */
public final class ChatUxExtension {
    private static final int TAG_RAW_TEXT = 0x7A010001;
    private static final int TAG_MSG_KEY = 0x7A010002;
    private static final int TAG_ORIG_W = 0x7A010003;
    private static final int TAG_ORIG_H = 0x7A010004;
    private static final int TAG_SHOWING_TRANS = 0x7A010006;
    private static final int TAG_TRANS_BTN = 0x7A010007;
    private static final String TRANS_DIVIDER = "\n──────────\n";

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

    // Weakly tracked active BubbleTextViews per Activity for Window.Callback hit-testing
    private static final Map<TextView, Boolean> TRACKED_BUBBLES =
        Collections.synchronizedMap(new WeakHashMap<TextView, Boolean>());
    private static final Map<Activity, Boolean> WRAPPED_ACTIVITIES =
        Collections.synchronizedMap(new WeakHashMap<Activity, Boolean>());

    private static final ExecutorService NET_EXEC = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // Cached reflection for ChatLogViewHolder subclasses
    private static final Map<Class<?>, Method> TEXT_GETTER_CACHE = new ConcurrentHashMap<>();
    private static final Method NO_METHOD_SENTINEL;
    private static final Set<Class<?>> EMOTICON_HOLDER_CLASSES =
        Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());
    private static volatile Class<?> scrapHolderClass;
    private static volatile Field scrapContainerField;

    // Registered exact EmoticonTab classes (NEVER call toString() on arbitrary RecyclerView items!)
    private static volatile Class<?> emoticonTabBaseClass;
    private static volatile Class<?> itemBasedTabClass;
    private static volatile Class<?> emoticonItemClass;
    private static volatile Field itemBasedTabItemField;
    private static volatile Method itemExpiredMethod;
    private static volatile Field itemTitleField;
    private static volatile Field itemCodeField;

    static {
        Method sentinel = null;
        try {
            sentinel = Object.class.getMethod("toString");
        } catch (Throwable ignored) {
        }
        NO_METHOD_SENTINEL = sentinel;
    }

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

    public static void registerEmoticonTabClasses(Class<?> baseCls, Class<?> itemBasedCls, Class<?> itemCls) {
        emoticonTabBaseClass = baseCls;
        itemBasedTabClass = itemBasedCls;
        emoticonItemClass = itemCls;
        try {
            if (itemBasedCls != null && itemCls != null) {
                for (Field f : itemBasedCls.getDeclaredFields()) {
                    if (f.getType() == itemCls) {
                        f.setAccessible(true);
                        itemBasedTabItemField = f;
                        break;
                    }
                }
            }
            if (itemCls != null) {
                Method m = itemCls.getDeclaredMethod("d");
                if (m.getReturnType() == boolean.class) {
                    m.setAccessible(true);
                    itemExpiredMethod = m;
                }
                // Item.kt: C = itemCode (String), G = title (String)
                try {
                    Field fCode = itemCls.getDeclaredField("C");
                    if (fCode.getType() == String.class) {
                        fCode.setAccessible(true);
                        itemCodeField = fCode;
                    }
                } catch (Throwable ignored) {}
                try {
                    Field fTitle = itemCls.getDeclaredField("G");
                    if (fTitle.getType() == String.class) {
                        fTitle.setAccessible(true);
                        itemTitleField = fTitle;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Universal post-d1() hook called from ChatLogViewHolder.k0() right after d1() completes.
     */
    public static void onChatLogViewHolderBound(Object vh) {
        if (vh == null) return;
        try {
            Class<?> cls = vh.getClass();

            TextView tv = resolveBubbleTextView(vh, cls);
            if (tv != null) {
                captureRoomTitleFromView(tv);
                onTextBubbleBound(tv);

                if (scrapHolderClass != null && scrapHolderClass.isInstance(vh) && scrapContainerField != null) {
                    Object scrapView = scrapContainerField.get(vh);
                    if (scrapView instanceof View) {
                        onScrapBound((View) scrapView, tv);
                    }
                }
            }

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

    private static Activity findActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }

    private static void captureRoomTitleFromView(View v) {
        try {
            Activity act = findActivity(v.getContext());
            if (act != null) {
                CharSequence title = act.getTitle();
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
    // 1-2, 1-3, 1-5, 1-6: Text bubble binding & Window.Callback gestures
    // -------------------------------------------------------------------------
    public static void onTextBubbleBound(TextView tv) {
        if (tv == null) return;
        try {
            TRACKED_BUBBLES.put(tv, Boolean.TRUE);
            ensureWindowCallbackInstalled(tv);

            CharSequence current = tv.getText();
            if (current == null || current.length() == 0) {
                // In case KakaoTalk populates text right after d1(), post once
                tv.post(() -> applyTextDecorations(tv));
                return;
            }
            applyTextDecorations(tv);
        } catch (Throwable ignored) {
        }
    }

    private static void applyTextDecorations(TextView tv) {
        try {
            CharSequence current = tv.getText();
            if (current == null || current.length() == 0) return;
            String raw = current.toString();
            int divIdx = raw.indexOf(TRANS_DIVIDER);
            if (divIdx > 0) {
                raw = raw.substring(0, divIdx);
            }
            String msgKey = raw.length() + "_" + raw.hashCode();
            tv.setTag(TAG_RAW_TEXT, raw);
            tv.setTag(TAG_MSG_KEY, msgKey);
            tv.setTag(TAG_SHOWING_TRANS, Boolean.FALSE);

            renderTextBubble(tv, raw, msgKey, false);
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
                displayStr = raw + TRANS_DIVIDER + cached;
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

        if (folded || MorpheSettings.isKeywordHighlightEnabled() || showTranslation || !displayStr.equals(tv.getText().toString())) {
            tv.setText(ssb);
        }

        if (folded) {
            tv.setOnClickListener(v -> {
                EXPANDED_KEYS.add(msgKey);
                renderTextBubble(tv, raw, msgKey, false);
            });
        }

        updateInlineTranslateButton(tv, showTranslation);
    }

    private static void updateInlineTranslateButton(TextView tv, boolean showingTranslation) {
        try {
            ViewParent vp = tv.getParent();
            if (!(vp instanceof LinearLayout)) return;
            LinearLayout parent = (LinearLayout) vp;
            if (parent.getOrientation() != LinearLayout.VERTICAL) return;

            TextView btn = (TextView) tv.getTag(TAG_TRANS_BTN);
            if (!MorpheSettings.isTranslateEnabled()) {
                if (btn != null) btn.setVisibility(View.GONE);
                return;
            }
            if (btn == null) {
                Context ctx = tv.getContext();
                MorpheUiKit.Palette p = MorpheUiKit.palette(ctx);
                btn = new TextView(ctx);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                btn.setTextColor(p.textSecondary);
                btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                int padH = MorpheUiKit.dp(ctx, 2);
                int padV = MorpheUiKit.dp(ctx, 4);
                btn.setPadding(padH, padV, MorpheUiKit.dp(ctx, 10), padH);
                btn.setClickable(true);
                btn.setFocusable(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                );
                btn.setLayoutParams(lp);
                btn.setOnClickListener(v -> toggleTranslation(tv));

                int tvIdx = parent.indexOfChild(tv);
                if (tvIdx >= 0) {
                    parent.addView(btn, tvIdx + 1);
                } else {
                    parent.addView(btn);
                }
                tv.setTag(TAG_TRANS_BTN, btn);
            }
            btn.setText(showingTranslation ? "원문 보기" : "번역");
            btn.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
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

    private static void ensureWindowCallbackInstalled(TextView tv) {
        try {
            Activity act = findActivity(tv.getContext());
            if (act == null || Boolean.TRUE.equals(WRAPPED_ACTIVITIES.get(act))) return;
            Window window = act.getWindow();
            if (window == null) return;
            Window.Callback existing = window.getCallback();
            if (existing == null || existing instanceof BubbleTouchWindowCallback) {
                WRAPPED_ACTIVITIES.put(act, Boolean.TRUE);
                return;
            }
            window.setCallback(new BubbleTouchWindowCallback(act, existing));
            WRAPPED_ACTIVITIES.put(act, Boolean.TRUE);
        } catch (Throwable ignored) {
        }
    }

    private static TextView findBubbleUnder(float rawX, float rawY) {
        int[] loc = new int[2];
        List<TextView> snapshot;
        synchronized (TRACKED_BUBBLES) {
            snapshot = new ArrayList<>(TRACKED_BUBBLES.keySet());
        }
        for (TextView tv : snapshot) {
            if (tv == null || !tv.isShown() || !tv.isAttachedToWindow()) continue;
            View hitView = findSlideTarget(tv);
            int w = hitView.getWidth();
            int h = hitView.getHeight();
            if (w <= 0 || h <= 0) {
                hitView = tv;
                w = tv.getWidth();
                h = tv.getHeight();
            }
            if (w <= 0 || h <= 0) continue;
            hitView.getLocationOnScreen(loc);
            float pad = 16f * tv.getResources().getDisplayMetrics().density;
            if (rawX >= loc[0] - pad && rawX <= loc[0] + w + pad &&
                rawY >= loc[1] - pad && rawY <= loc[1] + h + pad) {
                return tv;
            }
        }
        return null;
    }

    private static View findSlideTarget(TextView tv) {
        View cur = tv;
        ViewParent p = tv.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 12) {
            String name = p.getClass().getName();
            if (name.contains("RecyclerView")) {
                return cur;
            }
            cur = (View) p;
            p = cur.getParent();
        }
        return tv.getParent() instanceof View ? (View) tv.getParent() : tv;
    }

    private static View findBubbleBoundsView(TextView tv) {
        // The bubble container (parent of BubbleTextView) gives the exact visual bubble bounds
        ViewParent p = tv.getParent();
        if (p instanceof View && !p.getClass().getName().contains("RecyclerView")) {
            return (View) p;
        }
        return tv;
    }

    private static final class SwipeActionBadgeView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rectF = new RectF();
        private final Path path = new Path();
        private final int idleBgColor;
        private final int idleIconColor;
        private final int activeBgColor;
        private final int activeIconColor = 0xFF191919;
        private String action = "copy";
        private boolean active;

        SwipeActionBadgeView(Context context) {
            super(context);
            MorpheUiKit.Palette p = MorpheUiKit.palette(context);
            this.idleBgColor = p.isNight ? 0xE62C2C2E : 0xE6F0F0F2;
            this.idleIconColor = p.textPrimary;
            this.activeBgColor = p.yellow;

            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setStrokeWidth(MorpheUiKit.dpF(context, 1.8f));
            iconPaint.setStrokeCap(Paint.Cap.ROUND);
            iconPaint.setStrokeJoin(Paint.Join.ROUND);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(MorpheUiKit.dpF(context, 13f));
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

            setClickable(false);
            setFocusable(false);
            setVisibility(GONE);
        }

        void setState(String action, boolean active) {
            this.action = action != null ? action : "copy";
            this.active = active;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float r = Math.min(w, h) / 2f;

            bgPaint.setColor(active ? activeBgColor : idleBgColor);
            canvas.drawCircle(cx, cy, r, bgPaint);

            int fg = active ? activeIconColor : idleIconColor;
            iconPaint.setColor(fg);
            float d = MorpheUiKit.dpF(getContext(), 1f);

            if ("copy".equals(action)) {
                // Back sheet (top-left)
                rectF.set(cx - 6.5f * d, cy - 7.5f * d, cx + 2.5f * d, cy + 3.5f * d);
                canvas.drawRoundRect(rectF, 2f * d, 2f * d, iconPaint);
                // Front sheet (bottom-right, filled with bg so overlapping lines stay crisp)
                rectF.set(cx - 2.5f * d, cy - 3.5f * d, cx + 6.5f * d, cy + 7.5f * d);
                canvas.drawRoundRect(rectF, 2f * d, 2f * d, bgPaint);
                canvas.drawRoundRect(rectF, 2f * d, 2f * d, iconPaint);
            } else if ("bookmark".equals(action)) {
                path.reset();
                path.moveTo(cx - 5f * d, cy - 7f * d);
                path.lineTo(cx + 5f * d, cy - 7f * d);
                path.lineTo(cx + 5f * d, cy + 7f * d);
                path.lineTo(cx, cy + 3.2f * d);
                path.lineTo(cx - 5f * d, cy + 7f * d);
                path.close();
                canvas.drawPath(path, iconPaint);
            } else {
                // Translate icon ("번")
                textPaint.setColor(fg);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float ty = cy - (fm.ascent + fm.descent) / 2f;
                canvas.drawText("번", cx, ty, textPaint);
            }
        }
    }

    private static final class BubbleTouchWindowCallback implements Window.Callback {
        private final Activity activity;
        private final Window.Callback base;
        private final float density;
        private final float slopPx;
        private final float triggerPx;
        private final float maxSlidePx;
        private final int badgeSizePx;
        private SwipeActionBadgeView badgeView;

        private TextView activeTv;
        private View slideView;
        private View boundsView;
        private float downX;
        private float downY;
        private boolean swipingRight;
        private boolean triggered;

        BubbleTouchWindowCallback(Activity activity, Window.Callback base) {
            this.activity = activity;
            this.base = base;
            this.density = activity.getResources().getDisplayMetrics().density;
            this.slopPx = 14f * density;
            this.triggerPx = 52f * density;
            this.maxSlidePx = 76f * density;
            this.badgeSizePx = Math.round(36f * density);
        }

        private SwipeActionBadgeView getOrCreateBadge() {
            if (badgeView != null) return badgeView;
            try {
                View decor = activity.getWindow().getDecorView();
                if (decor instanceof FrameLayout) {
                    badgeView = new SwipeActionBadgeView(activity);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(badgeSizePx, badgeSizePx);
                    lp.gravity = Gravity.TOP | Gravity.START;
                    ((FrameLayout) decor).addView(badgeView, lp);
                }
            } catch (Throwable ignored) {
            }
            return badgeView;
        }

        private void positionBadge(View bubbleView, float slideOffset) {
            SwipeActionBadgeView badge = getOrCreateBadge();
            if (badge == null || bubbleView == null) return;
            int[] loc = new int[2];
            bubbleView.getLocationInWindow(loc);
            // Place badge in the revealed space to the left of the bubble (or at left screen margin)
            float originalLeft = loc[0] - slideOffset;
            float x = Math.max(12f * density, originalLeft - badgeSizePx - 10f * density);
            // If bubble is on the far left, reveal badge smoothly inside the left gap
            if (originalLeft < badgeSizePx + 20f * density) {
                x = 14f * density;
            }
            float y = loc[1] + (bubbleView.getHeight() - badgeSizePx) / 2f;
            badge.setX(x);
            badge.setY(y);
        }

        private void hideBadgeAnimated() {
            if (badgeView == null) return;
            final SwipeActionBadgeView b = badgeView;
            b.animate()
                .alpha(0f)
                .scaleX(0.6f)
                .scaleY(0.6f)
                .setDuration(140)
                .withEndAction(() -> b.setVisibility(View.GONE))
                .start();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            try {
                String swipeAction = MorpheSettings.getSwipeRightAction();
                boolean canSwipe = !"off".equals(swipeAction);

                if (!canSwipe) {
                    return base.dispatchTouchEvent(ev);
                }

                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        activeTv = findBubbleUnder(ev.getRawX(), ev.getRawY());
                        slideView = activeTv != null ? findSlideTarget(activeTv) : null;
                        boundsView = activeTv != null ? findBubbleBoundsView(activeTv) : null;
                        downX = ev.getRawX();
                        downY = ev.getRawY();
                        swipingRight = false;
                        triggered = false;
                        return base.dispatchTouchEvent(ev);

                    case MotionEvent.ACTION_MOVE:
                        if (activeTv != null) {
                            float dx = ev.getRawX() - downX;
                            float dy = ev.getRawY() - downY;
                            if (!swipingRight && dx > slopPx && dx > Math.abs(dy) * 1.5f) {
                                swipingRight = true;
                                MotionEvent cancel = MotionEvent.obtain(ev);
                                cancel.setAction(MotionEvent.ACTION_CANCEL);
                                base.dispatchTouchEvent(cancel);
                                cancel.recycle();

                                SwipeActionBadgeView b = getOrCreateBadge();
                                if (b != null) {
                                    b.animate().cancel();
                                    b.setState(swipeAction, false);
                                    b.setAlpha(0f);
                                    b.setScaleX(0.65f);
                                    b.setScaleY(0.65f);
                                    b.setVisibility(View.VISIBLE);
                                    positionBadge(boundsView != null ? boundsView : slideView, 0f);
                                }
                            }
                            if (swipingRight && slideView != null) {
                                float clamped = Math.max(0f, Math.min(maxSlidePx, dx * 0.72f));
                                slideView.setTranslationX(clamped);

                                float progress = Math.max(0f, Math.min(1f, clamped / triggerPx));
                                boolean nowTriggered = clamped >= triggerPx;
                                if (nowTriggered && !triggered) {
                                    triggered = true;
                                    slideView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                                } else if (!nowTriggered && triggered) {
                                    triggered = false;
                                }

                                SwipeActionBadgeView b = getOrCreateBadge();
                                if (b != null) {
                                    b.setState(swipeAction, triggered);
                                    b.setAlpha(progress);
                                    float s = 0.65f + 0.35f * progress;
                                    b.setScaleX(s);
                                    b.setScaleY(s);
                                    positionBadge(boundsView != null ? boundsView : slideView, clamped);
                                }
                                return true;
                            }
                        }
                        return base.dispatchTouchEvent(ev);

                    case MotionEvent.ACTION_UP:
                        if (swipingRight) {
                            if (slideView != null) {
                                slideView.animate().translationX(0f).setDuration(170).start();
                            }
                            hideBadgeAnimated();
                            TextView target = activeTv;
                            boolean fire = triggered;
                            swipingRight = false;
                            triggered = false;
                            activeTv = null;
                            slideView = null;
                            boundsView = null;
                            if (fire && target != null) {
                                performCustomBubbleAction(target, swipeAction);
                            }
                            return true;
                        }
                        activeTv = null;
                        slideView = null;
                        boundsView = null;
                        return base.dispatchTouchEvent(ev);

                    case MotionEvent.ACTION_CANCEL:
                        if (swipingRight && slideView != null) {
                            slideView.animate().translationX(0f).setDuration(170).start();
                            hideBadgeAnimated();
                        }
                        swipingRight = false;
                        triggered = false;
                        activeTv = null;
                        slideView = null;
                        boundsView = null;
                        return base.dispatchTouchEvent(ev);
                }
            } catch (Throwable ignored) {
            }
            return base.dispatchTouchEvent(ev);
        }

        // Pure pass-through delegations
        @Override public boolean dispatchKeyEvent(KeyEvent event) { return base.dispatchKeyEvent(event); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) { return base.dispatchKeyShortcutEvent(event); }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) { return base.dispatchTrackballEvent(event); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) { return base.dispatchGenericMotionEvent(event); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) { return base.dispatchPopulateAccessibilityEvent(event); }
        @Override public View onCreatePanelView(int featureId) { return base.onCreatePanelView(featureId); }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) { return base.onCreatePanelMenu(featureId, menu); }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) { return base.onPreparePanel(featureId, view, menu); }
        @Override public boolean onMenuOpened(int featureId, Menu menu) { return base.onMenuOpened(featureId, menu); }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) { return base.onMenuItemSelected(featureId, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) { base.onWindowAttributesChanged(attrs); }
        @Override public void onContentChanged() { base.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean hasFocus) { base.onWindowFocusChanged(hasFocus); }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int featureId, Menu menu) { base.onPanelClosed(featureId, menu); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) { return base.onSearchRequested(searchEvent); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) { return base.onWindowStartingActionMode(callback); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) { return base.onWindowStartingActionMode(callback, type); }
        @Override public void onActionModeStarted(ActionMode mode) { base.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { base.onActionModeFinished(mode); }
    }

    private static String getLiveRawText(TextView tv) {
        Object rawObj = tv.getTag(TAG_RAW_TEXT);
        if (rawObj instanceof String && !((String) rawObj).isEmpty()) {
            return (String) rawObj;
        }
        CharSequence cs = tv.getText();
        if (cs == null || cs.length() == 0) return null;
        String s = cs.toString();
        int idx = s.indexOf(TRANS_DIVIDER);
        if (idx > 0) s = s.substring(0, idx);
        tv.setTag(TAG_RAW_TEXT, s);
        tv.setTag(TAG_MSG_KEY, s.length() + "_" + s.hashCode());
        return s;
    }

    private static void performCustomBubbleAction(TextView tv, String action) {
        String raw = getLiveRawText(tv);
        if (raw == null || raw.isEmpty()) return;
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
        String raw = getLiveRawText(tv);
        if (raw == null || raw.isEmpty()) return;
        final String msgKey = raw.length() + "_" + raw.hashCode();
        tv.setTag(TAG_MSG_KEY, msgKey);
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
                    MorpheUiKit.toast(ctx, "번역에 실패했습니다. 네트워크나 API 설정을 확인해 주세요.");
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
            // Primary free endpoint (clients5 dict-chrome-ex)
            try {
                String res = translateGoogleClients5(text, targetLang);
                if (res != null && !res.isEmpty()) return res;
            } catch (Throwable ignored) {
            }
            // Secondary fallback (gtx)
            return translateGoogleGtx(text, targetLang);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String translateGoogleClients5(String text, String targetLang) throws Exception {
        String encoded = URLEncoder.encode(text, "UTF-8");
        URL url = new URL("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl="
            + URLEncoder.encode(targetLang, "UTF-8") + "&q=" + encoded);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15)");
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            String body = sb.toString().trim();
            JSONArray root = new JSONArray(body);
            if (root.length() == 0) return null;
            Object first = root.get(0);
            if (first instanceof String) {
                return ((String) first).trim();
            }
            if (first instanceof JSONArray) {
                JSONArray inner = (JSONArray) first;
                if (inner.length() > 0 && !inner.isNull(0)) {
                    return inner.getString(0).trim();
                }
            }
            return null;
        } finally {
            conn.disconnect();
        }
    }

    private static String translateGoogleGtx(String text, String targetLang) throws Exception {
        String encoded = URLEncoder.encode(text, "UTF-8");
        URL url = new URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
            + URLEncoder.encode(targetLang, "UTF-8") + "&dt=t&q=" + encoded);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15)");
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
    // 1-7: Emoticon tab cleanup (100% type-safe, zero toString() on unknown items)
    // -------------------------------------------------------------------------
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List filterEmoticonTabsIfNeeded(List items) {
        try {
            if (items == null || items.isEmpty() || !MorpheSettings.isFeatureInstalled("p1_emoticon_tabs")) {
                return items;
            }
            Class<?> baseCls = emoticonTabBaseClass;
            if (baseCls == null) return items;

            boolean hideExpired = MorpheSettings.isHideExpiredEmoticonTabsEnabled();
            List<String> pinned = MorpheSettings.getStringList(MorpheSettings.KEY_PINNED_EMOTICON_TABS);
            if (!hideExpired && pinned.isEmpty()) return items;

            Object first = null;
            for (Object o : items) {
                if (o != null) {
                    first = o;
                    break;
                }
            }
            // Strict instanceof check: NEVER touches AdChatItem or any non-EmoticonTabItem list!
            if (first == null || !baseCls.isInstance(first)) {
                return items;
            }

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
            Class<?> itemTabCls = itemBasedTabClass;
            Field f = itemBasedTabItemField;
            if (itemTabCls != null && f != null && itemTabCls.isInstance(tab)) {
                return f.get(tab);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isEmoticonItemExpired(Object itemObj) {
        try {
            Method m = itemExpiredMethod;
            if (m != null && m.getDeclaringClass().isInstance(itemObj)) {
                return Boolean.TRUE.equals(m.invoke(itemObj));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String extractEmoticonTabLabel(Object tab) {
        try {
            Object item = extractEmoticonItem(tab);
            if (item != null) {
                StringBuilder sb = new StringBuilder();
                if (itemTitleField != null) {
                    Object t = itemTitleField.get(item);
                    if (t != null) sb.append(t).append(' ');
                }
                if (itemCodeField != null) {
                    Object c = itemCodeField.get(item);
                    if (c != null) sb.append(c);
                }
                if (sb.length() > 0) return sb.toString();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
