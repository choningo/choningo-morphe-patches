package app.revanced.extension.kakaotalk;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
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

        int padH = dp(context, 20);
        int padV = dp(context, 12);

        ScrollView scroll = new ScrollView(context);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);
        scroll.addView(container);

        addToggle(container, context,
            "삭제된 메시지 보기",
            "상대가 메시지를 삭제해도 [Deleted] 표시와 함께 유지합니다.",
            MorpheSettings.KEY_SHOW_DELETED, true);

        addToggle(container, context,
            "고스트 모드 (입력 중 숨김)",
            "채팅방에서 입력 중(...) 상태를 상대방에게 보내지 않습니다.",
            MorpheSettings.KEY_GHOST_MODE, true);

        addToggle(container, context,
            "광고 제거 (재시작 필요)",
            "비즈보드·네이티브·포커스·대화 탭 광고를 차단합니다.",
            MorpheSettings.KEY_REMOVE_ADS, true);

        addToggle(container, context,
            "쇼핑 탭 제거 (재시작 필요)",
            "하단 네비게이션에서 쇼핑 탭을 숨깁니다.",
            MorpheSettings.KEY_REMOVE_SHOP_TAB, true);

        addToggle(container, context,
            "피드 메시지 답장 허용",
            "피드형 메시지에도 스와이프 답장을 허용합니다.",
            MorpheSettings.KEY_ALLOW_REPLY_FEED, true);

        addToggle(container, context,
            "내 메시지 포함 모든 채팅 가리기",
            "오픈채팅 가리기 권한 시 본인 메시지도 가릴 수 있습니다.",
            MorpheSettings.KEY_ALLOW_HIDE_ANY_CHAT, true);

        TextView footer = new TextView(context);
        footer.setText("\n항상 적용: 99+/300+ 안 읽은 수 제한 해제, 멘션 제한 우회, 무결성/서명 우회 (Choningo Morphe Patches)");
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        footer.setAlpha(0.6f);
        container.addView(footer);

        new AlertDialog.Builder(context)
            .setTitle("Morphe 패치 설정")
            .setView(scroll)
            .setPositiveButton("닫기", null)
            .setNeutralButton("앱 재시작", (dialog, which) -> restartApp(context))
            .show();
    }

    private static void addToggle(
        LinearLayout parent,
        Context context,
        String title,
        String summary,
        String key,
        boolean defaultValue
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(context, 10), 0, dp(context, 10));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginEnd(dp(context, 12));
        textCol.setLayoutParams(textParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvTitle.setTypeface(null, Typeface.BOLD);

        TextView tvSummary = new TextView(context);
        tvSummary.setText(summary);
        tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSummary.setAlpha(0.75f);

        textCol.addView(tvTitle);
        textCol.addView(tvSummary);

        Switch sw = new Switch(context);
        sw.setChecked(MorpheSettings.getBoolean(key, defaultValue));
        sw.setOnCheckedChangeListener((CompoundButton buttonView, boolean isChecked) ->
            MorpheSettings.setBoolean(key, isChecked)
        );

        row.setOnClickListener(v -> sw.toggle());
        row.addView(textCol);
        row.addView(sw);
        parent.addView(row);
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
}
