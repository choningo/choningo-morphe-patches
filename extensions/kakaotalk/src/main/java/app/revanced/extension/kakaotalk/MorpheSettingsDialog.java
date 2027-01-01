package app.revanced.extension.kakaotalk;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public final class MorpheSettingsDialog {
    public static final String MENU_TITLE = "Morphe";
    private static final String MORPHE_ITEM_KEY = "main.morphe";
    private static volatile WeakReference<Activity> currentActivityRef;
    private static volatile Object morpheItemProxy;

    private MorpheSettingsDialog() {}

    public static void registerActivity(Activity activity) {
        if (activity != null) {
            MorpheSettings.init(activity);
            currentActivityRef = new WeakReference<>(activity);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List appendNativeItem(List items, Class<?> plainTextClass) {
        if (items == null || items.isEmpty() || plainTextClass == null) {
            return items;
        }
        try {
            // SettingMainScreen emits List<SettingPage> where Group entries have
            // field a (UiText header) and field b (List<SettingItemData>).
            int targetGroupIdx = -1;
            int labRowIdx = -1;
            Object sampleBasicData = null;
            Field targetListField = null;
            Field targetHeaderField = null;

            for (int g = 0; g < items.size(); g++) {
                Object page = items.get(g);
                if (page == null) continue;
                Field listField = findListField(page.getClass());
                if (listField == null) continue;
                Object listObj = listField.get(page);
                if (!(listObj instanceof List)) continue;
                List groupList = (List) listObj;
                for (int i = 0; i < groupList.size(); i++) {
                    Object entry = groupList.get(i);
                    if (entry == null) continue;
                    String s = entry.toString();
                    if (s != null && s.startsWith("BasicData(")) {
                        if (entryKeyEquals(entry, MORPHE_ITEM_KEY)) {
                            return items;
                        }
                        if (sampleBasicData == null || targetGroupIdx == -1) {
                            sampleBasicData = entry;
                            targetGroupIdx = g;
                            targetListField = listField;
                            targetHeaderField = findNonListField(page.getClass(), listField);
                        }
                        if (entryKeyEquals(entry, "main.laboratory")) {
                            sampleBasicData = entry;
                            targetGroupIdx = g;
                            labRowIdx = i;
                            targetListField = listField;
                            targetHeaderField = findNonListField(page.getClass(), listField);
                        }
                    }
                }
            }

            if (sampleBasicData == null || targetGroupIdx < 0 || targetListField == null) {
                return items;
            }

            Object morpheRow = buildMorpheBasicData(sampleBasicData, plainTextClass);
            if (morpheRow == null) {
                return items;
            }

            Object targetGroup = items.get(targetGroupIdx);
            List oldGroupList = (List) targetListField.get(targetGroup);
            ArrayList newGroupList = new ArrayList(oldGroupList);
            int insertIdx = labRowIdx >= 0 ? labRowIdx + 1 : newGroupList.size();
            newGroupList.add(insertIdx, morpheRow);

            Object headerVal = targetHeaderField != null ? targetHeaderField.get(targetGroup) : null;
            Constructor<?> groupCtor = null;
            for (Constructor<?> c : targetGroup.getClass().getDeclaredConstructors()) {
                Class<?>[] pts = c.getParameterTypes();
                if (pts.length == 2 && List.class.isAssignableFrom(pts[1])) {
                    groupCtor = c;
                    break;
                }
            }
            if (groupCtor == null) {
                return items;
            }
            groupCtor.setAccessible(true);
            Object newGroup = groupCtor.newInstance(headerVal, newGroupList);

            ArrayList result = new ArrayList(items);
            result.set(targetGroupIdx, newGroup);
            return result;
        } catch (Throwable ignored) {
            return items;
        }
    }

    private static Field findListField(Class<?> cls) {
        for (Field f : cls.getDeclaredFields()) {
            if (List.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static Field findNonListField(Class<?> cls, Field exclude) {
        for (Field f : cls.getDeclaredFields()) {
            if (!f.equals(exclude) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static Object buildMorpheBasicData(Object sampleBasicData, Class<?> plainTextClass) {
        try {
            Class<?> basicDataClass = sampleBasicData.getClass();
            Method getItemMethod = basicDataClass.getMethod("getItem");
            Object sampleItem = getItemMethod.invoke(sampleBasicData);
            if (sampleItem == null) return null;

            Class<?>[] ifaces = sampleItem.getClass().getInterfaces();
            if (ifaces.length == 0) return null;
            Class<?> settingItemIface = ifaces[0];

            int iconResId = (Integer) sampleItem.getClass().getMethod("getIconResId").invoke(sampleItem);
            int titleResId = (Integer) sampleItem.getClass().getMethod("getTitleResId").invoke(sampleItem);

            Object proxyItem = morpheItemProxy;
            if (proxyItem == null || !settingItemIface.isInstance(proxyItem)) {
                proxyItem = Proxy.newProxyInstance(
                    settingItemIface.getClassLoader(),
                    new Class<?>[]{settingItemIface},
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if ("getKey".equals(name)) return MORPHE_ITEM_KEY;
                        if ("getIconResId".equals(name)) return iconResId;
                        if ("getTitleResId".equals(name)) return titleResId;
                        if ("toString".equals(name)) return "Morphe";
                        if ("hashCode".equals(name)) return MORPHE_ITEM_KEY.hashCode();
                        if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                        Class<?> rt = method.getReturnType();
                        if (rt == boolean.class) return false;
                        if (rt == int.class) return 0;
                        return null;
                    }
                );
                morpheItemProxy = proxyItem;
            }

            Constructor<?> plainCtor = plainTextClass.getConstructor(String.class);
            Object titleUiText = plainCtor.newInstance(MENU_TITLE);
            Object descUiText = plainCtor.newInstance("");

            Constructor<?> basicCtor = null;
            for (Constructor<?> c : basicDataClass.getDeclaredConstructors()) {
                if (c.getParameterTypes().length == 7) {
                    basicCtor = c;
                    break;
                }
            }
            if (basicCtor == null) return null;
            basicCtor.setAccessible(true);

            return basicCtor.newInstance(
                proxyItem,
                titleUiText,
                descUiText,
                null,
                Boolean.TRUE,
                null,
                Boolean.TRUE
            );
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean entryKeyEquals(Object entry, String expectedKey) {
        try {
            Object item = entry.getClass().getMethod("getItem").invoke(entry);
            if (item == null) return false;
            Object key = item.getClass().getMethod("getKey").invoke(item);
            return expectedKey.equals(key);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean handleAdaptiveClick(Object settingItem) {
        if (settingItem == null) return false;
        boolean isMorphe = (settingItem == morpheItemProxy);
        if (!isMorphe) {
            try {
                Object key = settingItem.getClass().getMethod("getKey").invoke(settingItem);
                isMorphe = MORPHE_ITEM_KEY.equals(key);
            } catch (Throwable ignored) {
            }
        }
        if (!isMorphe) return false;

        Activity activity = currentActivityRef != null ? currentActivityRef.get() : null;
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            new Handler(Looper.getMainLooper()).post(() -> show(activity));
        }
        return true;
    }

    public static boolean handleClick(Context context, String title) {
        if (MENU_TITLE.equals(title)) {
            show(context);
            return true;
        }
        return false;
    }

    public static void show(Context context) {
        if (context == null) return;
        MorpheSettings.init(context);

        final boolean isNight = isNightMode(context);
        final int bgColor = resolveKakaoColor(context, "daynight_white000s", isNight ? 0xFF080808 : 0xFFFFFFFF);
        final int textPrimary = resolveKakaoColor(context, "daynight_gray900s", isNight ? 0xFFF2F2F2 : 0xFF191919);
        final int textSecondary = resolveKakaoColor(context, "daynight_gray500s", isNight ? 0xFF828282 : 0xFF949494);
        final int dividerColor = resolveKakaoColor(context, "setting_divider", isNight ? 0x14FFFFFF : 0x12000000);
        final int rippleColor = resolveKakaoColor(context, "daynight_gray100a", isNight ? 0x1FFFFFFF : 0x14000000);
        final int switchOnColor = resolveKakaoColor(context, "daynight_yellow500s", 0xFFFEE500);
        final int switchOffColor = resolveKakaoColor(context, "daynight_gray200a", isNight ? 0x38FFFFFF : 0x24000000);

        final Dialog dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_NoActionBar);
        Window window = dialog.getWindow();
        if (window != null) {
            window.requestFeature(Window.FEATURE_NO_TITLE);
            window.setBackgroundDrawable(new ColorDrawable(bgColor));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(bgColor);
            window.setNavigationBarColor(bgColor);

            boolean lightBg = Color.luminance(bgColor) > 0.5f;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false);
            } else {
                int flags = window.getDecorView().getSystemUiVisibility();
                if (lightBg) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                window.getDecorView().setSystemUiVisibility(flags);
            }
        }

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor);
        root.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Top App Bar (matches KakaoTalk Settings subpages)
        LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(bgColor);
        topBar.setMinimumHeight(dp(context, 56));
        topBar.setPadding(dp(context, 4), 0, dp(context, 16), 0);

        BackArrowView backBtn = new BackArrowView(context, textPrimary);
        backBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        backBtn.setBackground(makeRipple(rippleColor, Color.TRANSPARENT));
        backBtn.setContentDescription("뒤로가기");
        backBtn.setOnClickListener(v -> dialog.dismiss());

        TextView titleView = new TextView(context);
        titleView.setText(MENU_TITLE);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        titleLp.setMarginStart(dp(context, 6));
        titleView.setLayoutParams(titleLp);

        topBar.addView(backBtn);
        topBar.addView(titleView);
        root.addView(topBar);

        // Scrollable Settings Body
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, dp(context, 4), 0, dp(context, 32));
        scroll.addView(container);
        root.addView(scroll);

        // Section 1: 채팅 기능
        addSectionHeader(container, context, "채팅 기능", textSecondary);

        addToggle(container, context,
            "삭제된 메시지 보기",
            "상대가 메시지를 삭제해도 [Deleted] 표시와 함께 유지합니다.",
            MorpheSettings.KEY_SHOW_DELETED, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addToggle(container, context,
            "고스트 모드 (입력 중 숨김)",
            "채팅방에서 입력 중(...) 상태를 상대방에게 보내지 않습니다.",
            MorpheSettings.KEY_GHOST_MODE, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addToggle(container, context,
            "피드 메시지 답장 허용",
            "피드형 메시지에도 스와이프 답장을 허용합니다.",
            MorpheSettings.KEY_ALLOW_REPLY_FEED, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addToggle(container, context,
            "내 메시지 포함 모든 채팅 가리기",
            "오픈채팅 가리기 권한 시 본인 메시지도 가릴 수 있습니다.",
            MorpheSettings.KEY_ALLOW_HIDE_ANY_CHAT, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addDivider(container, context, dividerColor);

        // Section 2: 화면 및 광고
        addSectionHeader(container, context, "화면 및 광고", textSecondary);

        addToggle(container, context,
            "광고 제거",
            "비즈보드·네이티브·포커스·대화·오픈채팅 탭 광고를 차단합니다. (재시작 필요)",
            MorpheSettings.KEY_REMOVE_ADS, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addToggle(container, context,
            "쇼핑 탭 제거",
            "하단 네비게이션에서 쇼핑 탭을 숨깁니다. (재시작 필요)",
            MorpheSettings.KEY_REMOVE_SHOP_TAB, true,
            textPrimary, textSecondary, rippleColor, switchOnColor, switchOffColor);

        addDivider(container, context, dividerColor);

        // Section 3: 앱 및 정보
        addSectionHeader(container, context, "앱 및 정보", textSecondary);

        addActionRow(container, context,
            "카카오톡 재시작",
            "광고 제거·쇼핑 탭 변경사항을 바로 반영합니다.",
            textPrimary, textSecondary, rippleColor,
            () -> {
                dialog.dismiss();
                restartApp(context);
            });

        addInfoRow(container, context,
            "항상 적용 중인 패치",
            "99+/300+ 안 읽은 수 제한 해제 · 멘션 제한 우회 · 무결성/서명 우회",
            null, textPrimary, textSecondary);

        addInfoRow(container, context,
            "패치 버전",
            "Choningo Morphe Patches",
            "v2.1.8", textPrimary, textSecondary);

        // Edge-to-edge WindowInsets handling (StatusBar + NavigationBar)
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                topInset = bars.top;
                bottomInset = bars.bottom;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
            }
            topBar.setPadding(dp(context, 4), topInset, dp(context, 16), 0);
            container.setPadding(0, dp(context, 4), 0, dp(context, 32) + bottomInset);
            return insets;
        });

        dialog.setContentView(root);
        if (window != null) {
            window.getDecorView().setPadding(0, 0, 0, 0);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        dialog.show();

        // Apply light/dark system bar icon appearance and insets after show()
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                boolean lightBg = Color.luminance(bgColor) > 0.5f;
                WindowInsetsController controller = window.getInsetsController();
                if (controller != null) {
                    int appearance = lightBg
                        ? (WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
                        : 0;
                    controller.setSystemBarsAppearance(
                        appearance,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    );
                }
            }
            root.requestApplyInsets();
        }
    }

    private static boolean isNightMode(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int resolveKakaoColor(Context context, String resName, int fallbackColor) {
        try {
            int id = context.getResources().getIdentifier(resName, "color", context.getPackageName());
            if (id != 0) {
                return context.getResources().getColor(id, context.getTheme());
            }
        } catch (Throwable ignored) {
        }
        return fallbackColor;
    }

    private static RippleDrawable makeRipple(int rippleColor, int bgColor) {
        ColorDrawable content = bgColor == Color.TRANSPARENT ? null : new ColorDrawable(bgColor);
        ColorDrawable mask = new ColorDrawable(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private static void addSectionHeader(
        LinearLayout parent,
        Context context,
        String title,
        int textColor
    ) {
        TextView header = new TextView(context);
        header.setText(title);
        header.setTextColor(textColor);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.setPadding(dp(context, 20), dp(context, 16), dp(context, 20), dp(context, 6));
        parent.addView(header);
    }

    private static void addDivider(LinearLayout parent, Context context, int dividerColor) {
        View divider = new View(context);
        divider.setBackgroundColor(dividerColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, dp(context, 1))
        );
        lp.setMargins(dp(context, 20), dp(context, 8), dp(context, 20), dp(context, 4));
        divider.setLayoutParams(lp);
        parent.addView(divider);
    }

    private static void addToggle(
        LinearLayout parent,
        Context context,
        String title,
        String summary,
        String key,
        boolean defaultValue,
        int textPrimary,
        int textSecondary,
        int rippleColor,
        int switchOnColor,
        int switchOffColor
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 64));
        row.setPadding(dp(context, 20), dp(context, 13), dp(context, 20), dp(context, 13));
        row.setBackground(makeRipple(rippleColor, Color.TRANSPARENT));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginEnd(dp(context, 16));
        textCol.setLayoutParams(textParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));

        TextView tvSummary = new TextView(context);
        tvSummary.setText(summary);
        tvSummary.setTextColor(textSecondary);
        tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvSummary.setLineSpacing(dp(context, 2), 1f);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sumLp.topMargin = dp(context, 3);
        tvSummary.setLayoutParams(sumLp);

        textCol.addView(tvTitle);
        textCol.addView(tvSummary);

        KakaoToggleSwitch sw = new KakaoToggleSwitch(context, switchOnColor, switchOffColor);
        sw.setChecked(MorpheSettings.getBoolean(key, defaultValue), false);
        sw.setOnCheckedChangeListener(isChecked -> MorpheSettings.setBoolean(key, isChecked));

        row.setOnClickListener(v -> sw.toggle());
        row.addView(textCol);
        row.addView(sw);
        parent.addView(row);
    }

    private static void addActionRow(
        LinearLayout parent,
        Context context,
        String title,
        String summary,
        int textPrimary,
        int textSecondary,
        int rippleColor,
        Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 60));
        row.setPadding(dp(context, 20), dp(context, 13), dp(context, 20), dp(context, 13));
        row.setBackground(makeRipple(rippleColor, Color.TRANSPARENT));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginEnd(dp(context, 12));
        textCol.setLayoutParams(textParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));

        TextView tvSummary = new TextView(context);
        tvSummary.setText(summary);
        tvSummary.setTextColor(textSecondary);
        tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sumLp.topMargin = dp(context, 3);
        tvSummary.setLayoutParams(sumLp);

        textCol.addView(tvTitle);
        textCol.addView(tvSummary);

        ChevronRightView chevron = new ChevronRightView(context, textSecondary);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)));

        row.addView(textCol);
        row.addView(chevron);
        parent.addView(row);
    }

    private static void addInfoRow(
        LinearLayout parent,
        Context context,
        String title,
        String summary,
        String trailingText,
        int textPrimary,
        int textSecondary
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 56));
        row.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 12));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        if (trailingText != null) {
            textParams.setMarginEnd(dp(context, 12));
        }
        textCol.setLayoutParams(textParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));

        TextView tvSummary = new TextView(context);
        tvSummary.setText(summary);
        tvSummary.setTextColor(textSecondary);
        tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvSummary.setLineSpacing(dp(context, 2), 1f);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sumLp.topMargin = dp(context, 3);
        tvSummary.setLayoutParams(sumLp);

        textCol.addView(tvTitle);
        textCol.addView(tvSummary);
        row.addView(textCol);

        if (trailingText != null) {
            TextView tvTrail = new TextView(context);
            tvTrail.setText(trailingText);
            tvTrail.setTextColor(textSecondary);
            tvTrail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            row.addView(tvTrail);
        }

        parent.addView(row);
    }

    private static final class BackArrowView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        BackArrowView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpF(context, 1.9f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float len = dpF(getContext(), 9.5f);
            float head = dpF(getContext(), 6.5f);

            path.reset();
            path.moveTo(cx + len, cy);
            path.lineTo(cx - len + dpF(getContext(), 1f), cy);
            path.moveTo(cx - len + head, cy - head);
            path.lineTo(cx - len, cy);
            path.lineTo(cx - len + head, cy + head);
            canvas.drawPath(path, paint);
        }
    }

    private static final class ChevronRightView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ChevronRightView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpF(context, 1.7f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float d = dpF(getContext(), 4.5f);

            path.reset();
            path.moveTo(cx - d * 0.5f, cy - d);
            path.lineTo(cx + d * 0.5f, cy);
            path.lineTo(cx - d * 0.5f, cy + d);
            canvas.drawPath(path, paint);
        }
    }

    private static final class KakaoToggleSwitch extends View {
        interface OnCheckedChangeListener {
            void onCheckedChanged(boolean isChecked);
        }

        private final int onColor;
        private final int offColor;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final ArgbEvaluator colorEvaluator = new ArgbEvaluator();
        private boolean checked;
        private float progress;
        private ValueAnimator animator;
        private OnCheckedChangeListener listener;

        KakaoToggleSwitch(Context context, int onColor, int offColor) {
            super(context);
            this.onColor = onColor;
            this.offColor = offColor;
            this.thumbPaint.setColor(Color.WHITE);
            this.shadowPaint.setColor(0x22000000);
            setClickable(true);
            setOnClickListener(v -> toggle());
        }

        void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
            this.listener = listener;
        }

        void setChecked(boolean isChecked, boolean animate) {
            this.checked = isChecked;
            float target = isChecked ? 1f : 0f;
            if (animator != null) {
                animator.cancel();
            }
            if (animate) {
                animator = ValueAnimator.ofFloat(progress, target);
                animator.setDuration(180);
                animator.setInterpolator(new DecelerateInterpolator());
                animator.addUpdateListener(a -> {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                });
                animator.start();
            } else {
                progress = target;
                invalidate();
            }
        }

        void toggle() {
            setChecked(!checked, true);
            if (listener != null) {
                listener.onCheckedChanged(checked);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(getContext(), 46), dp(getContext(), 26));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float radius = h / 2f;

            int trackColor = (Integer) colorEvaluator.evaluate(progress, offColor, onColor);
            trackPaint.setColor(trackColor);
            trackRect.set(0f, 0f, w, h);
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            float inset = dpF(getContext(), 3f);
            float thumbR = radius - inset;
            float startX = inset + thumbR;
            float endX = w - inset - thumbR;
            float thumbX = startX + (endX - startX) * progress;
            float thumbY = radius;

            canvas.drawCircle(thumbX, thumbY + dpF(getContext(), 0.8f), thumbR, shadowPaint);
            canvas.drawCircle(thumbX, thumbY, thumbR, thumbPaint);
        }
    }

    private static void restartApp(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            context.startActivity(intent);
        }
        Runtime.getRuntime().exit(0);
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.getResources().getDisplayMetrics()
        );
    }

    private static float dpF(Context context, float value) {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.getResources().getDisplayMetrics()
        );
    }
}
