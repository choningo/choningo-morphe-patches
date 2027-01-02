package app.revanced.extension.kakaotalk;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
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
                proxyItem, titleUiText, descUiText, null, Boolean.TRUE, null, Boolean.TRUE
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

        MorpheUiKit.PageHandle page = MorpheUiKit.createPage(context, MENU_TITLE);

        // Section 1: 기본 패치
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "기본 패치");

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "삭제된 메시지 보기",
            "상대가 메시지를 삭제해도 [Deleted] 표시와 함께 유지합니다.",
            MorpheSettings.KEY_SHOW_DELETED, true);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "고스트 모드 (입력 중 숨김)",
            "채팅방에서 입력 중(...) 상태를 상대방에게 보내지 않습니다.",
            MorpheSettings.KEY_GHOST_MODE, true);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "광고 제거",
            "비즈보드·네이티브·포커스·대화·오픈채팅 탭 광고를 차단합니다. (재시작 필요)",
            MorpheSettings.KEY_REMOVE_ADS, true);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "쇼핑 탭 제거",
            "하단 네비게이션에서 쇼핑 탭을 숨깁니다. (재시작 필요)",
            MorpheSettings.KEY_REMOVE_SHOP_TAB, true);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "피드 메시지 답장 허용",
            "피드형 메시지에도 스와이프 답장을 허용합니다.",
            MorpheSettings.KEY_ALLOW_REPLY_FEED, true);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "내 메시지 포함 모든 채팅 가리기",
            "오픈채팅 가리기 권한 시 본인 메시지도 가릴 수 있습니다.",
            MorpheSettings.KEY_ALLOW_HIDE_ANY_CHAT, true);

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // Section 2: 세부 기능 설정 (Phase-by-phase categories)
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "세부 기능 설정");

        MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "채팅 · 메시지 UX",
            "원본 화질 고정, 장문 접기, 키워드 강조, 스와이프·번역, 이모티콘 정리",
            "",
            () -> showPhase1ChatUxPage(context));

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // Section 3: 앱 및 정보
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "앱 및 정보");

        MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "카카오톡 재시작",
            "광고 제거·쇼핑 탭 변경사항을 바로 반영합니다.",
            "",
            () -> {
                page.dialog.dismiss();
                restartApp(context);
            });

        MorpheUiKit.addInfoRow(page.container, context, page.palette,
            "항상 적용 중인 패치",
            "99+/300+ 안 읽은 수 제한 해제 · 멘션 제한 우회 · 무결성/서명 우회",
            null);

        MorpheUiKit.addInfoRow(page.container, context, page.palette,
            "패치 버전",
            "Choningo Morphe Patches",
            "v2.2.5");

        page.show();
    }

    private static void showPhase1ChatUxPage(Context context) {
        MorpheUiKit.PageHandle page = MorpheUiKit.createPage(context, "채팅 · 메시지 UX");

        // 1-1. 미디어 화질 및 자동 다운로드
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "미디어 화질 및 다운로드");

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "원본 화질 전송 기본값 고정",
            "사진·동영상 전송 시 항상 원본 화질(ORIGINAL)을 기본으로 유지합니다.",
            MorpheSettings.KEY_FORCE_ORIGINAL_QUALITY, false);

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "미디어 자동 다운로드 전체 차단",
            "모든 채팅방에서 사진·파일 자동 다운로드를 차단합니다.",
            MorpheSettings.KEY_DISABLE_AUTO_DOWNLOAD, false);

        TextView[] excludedTrail = new TextView[1];
        excludedTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "자동 다운로드 차단 대화방 목록",
            "특정 대화방(방 이름 포함 키워드)만 자동 다운로드를 끕니다.",
            MorpheSettings.getStringList(MorpheSettings.KEY_AUTO_DOWNLOAD_EXCLUDED_ROOMS).size() + "개",
            () -> MorpheUiKit.showListManagerPage(
                context,
                "자동 다운로드 차단 대화방",
                "채팅방 이름에 포함된 단어(예: 공지방, 오픈채팅)를 추가하면 해당 방에서 자동 다운로드를 차단합니다.",
                "예: 동호회, 오픈채팅",
                MorpheSettings.KEY_AUTO_DOWNLOAD_EXCLUDED_ROOMS,
                () -> excludedTrail[0].setText(
                    MorpheSettings.getStringList(MorpheSettings.KEY_AUTO_DOWNLOAD_EXCLUDED_ROOMS).size() + "개"
                )
            ));

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // 1-2. 장문 / 도배 메시지 자동 접기
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "장문 · 도배 메시지 자동 접기");

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "장문 메시지 자동 접기",
            "설정한 줄 수나 글자 수를 넘는 긴 메시지를 '... 더보기'로 접어 표시합니다.",
            MorpheSettings.KEY_FOLD_LONG_TEXT, false);

        final int[] lineOptions = {6, 8, 10, 12, 15, 20};
        final String[] lineLabels = {"6줄", "8줄", "10줄", "12줄 (기본)", "15줄", "20줄"};
        TextView[] lineTrail = new TextView[1];
        lineTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "접기 기준 줄 수",
            "이 줄 수를 초과하면 자동으로 접습니다.",
            MorpheSettings.getFoldMaxLines() + "줄",
            () -> {
                int cur = MorpheSettings.getFoldMaxLines();
                int sel = 3;
                for (int i = 0; i < lineOptions.length; i++) if (lineOptions[i] == cur) sel = i;
                MorpheUiKit.showSelectorSheet(context, "접기 기준 줄 수", lineLabels, sel, idx -> {
                    MorpheSettings.setInt(MorpheSettings.KEY_FOLD_MAX_LINES, lineOptions[idx]);
                    lineTrail[0].setText(lineOptions[idx] + "줄");
                });
            });

        final int[] charOptions = {200, 300, 400, 600, 800, 1000};
        final String[] charLabels = {"200자", "300자", "400자 (기본)", "600자", "800자", "1000자"};
        TextView[] charTrail = new TextView[1];
        charTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "접기 기준 글자 수",
            "이 글자 수를 초과하면 자동으로 접습니다.",
            MorpheSettings.getFoldMaxChars() + "자",
            () -> {
                int cur = MorpheSettings.getFoldMaxChars();
                int sel = 2;
                for (int i = 0; i < charOptions.length; i++) if (charOptions[i] == cur) sel = i;
                MorpheUiKit.showSelectorSheet(context, "접기 기준 글자 수", charLabels, sel, idx -> {
                    MorpheSettings.setInt(MorpheSettings.KEY_FOLD_MAX_CHARS, charOptions[idx]);
                    charTrail[0].setText(charOptions[idx] + "자");
                });
            });

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // 1-3. 키워드 기반 로컬 하이라이트
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "키워드 로컬 하이라이트");

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "키워드 하이라이트 활성화",
            "설정한 단어 또는 /정규식/이 포함된 부분을 말풍선에서 강조 표시합니다.",
            MorpheSettings.KEY_KEYWORD_HIGHLIGHT, false);

        TextView[] kwTrail = new TextView[1];
        kwTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "하이라이트 키워드 / 정규식 관리",
            "일반 단어 또는 /정규식/ 형식으로 등록할 수 있습니다.",
            MorpheSettings.getStringList(MorpheSettings.KEY_HIGHLIGHT_KEYWORDS).size() + "개",
            () -> MorpheUiKit.showListManagerPage(
                context,
                "하이라이트 키워드",
                "단어(예: 공지, 마감) 또는 슬래시로 감싼 정규식(예: /\\d{4}년/)을 등록하세요.",
                "예: 공지 또는 /긴급|필독/",
                MorpheSettings.KEY_HIGHLIGHT_KEYWORDS,
                () -> kwTrail[0].setText(
                    MorpheSettings.getStringList(MorpheSettings.KEY_HIGHLIGHT_KEYWORDS).size() + "개"
                )
            ));

        final String[] colorLabels = {"카카오 옐로우", "민트 그린", "스카이 블루", "코랄 핑크"};
        TextView[] colorTrail = new TextView[1];
        int initColorIdx = Math.max(0, Math.min(colorLabels.length - 1, MorpheSettings.getHighlightColorIdx()));
        colorTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "강조 색상",
            "키워드 배경 하이라이트 색상을 선택합니다.",
            colorLabels[initColorIdx],
            () -> MorpheUiKit.showSelectorSheet(
                context, "강조 색상", colorLabels, MorpheSettings.getHighlightColorIdx(), idx -> {
                    MorpheSettings.setInt(MorpheSettings.KEY_HIGHLIGHT_COLOR_IDX, idx);
                    colorTrail[0].setText(colorLabels[idx]);
                }
            ));

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // 1-4. 이모티콘 · 링크 미리보기 조절
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "이모티콘 · 링크 미리보기");

        final int[] emoScales = {70, 80, 90, 100, 110, 120};
        final String[] emoLabels = {"70% (작게)", "80%", "90%", "100% (기본)", "110%", "120% (크게)"};
        TextView[] emoTrail = new TextView[1];
        emoTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "채팅방 이모티콘 크기",
            "채팅방에 표시되는 이모티콘 배율을 조절합니다.",
            MorpheSettings.getEmoticonScalePct() + "%",
            () -> {
                int cur = MorpheSettings.getEmoticonScalePct();
                int sel = 3;
                for (int i = 0; i < emoScales.length; i++) if (emoScales[i] == cur) sel = i;
                MorpheUiKit.showSelectorSheet(context, "이모티콘 크기", emoLabels, sel, idx -> {
                    MorpheSettings.setInt(MorpheSettings.KEY_EMOTICON_SCALE_PCT, emoScales[idx]);
                    emoTrail[0].setText(emoScales[idx] + "%");
                });
            });

        final int[] linkScales = {75, 85, 100};
        final String[] linkLabels = {"75% (컴팩트)", "85% (조금 작게)", "100% (기본)"};
        TextView[] linkTrail = new TextView[1];
        linkTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "링크 미리보기 크기",
            "링크 스크랩 카드 크기를 조절합니다.",
            MorpheSettings.getLinkPreviewScalePct() + "%",
            () -> {
                int cur = MorpheSettings.getLinkPreviewScalePct();
                int sel = 2;
                for (int i = 0; i < linkScales.length; i++) if (linkScales[i] == cur) sel = i;
                MorpheUiKit.showSelectorSheet(context, "링크 미리보기 크기", linkLabels, sel, idx -> {
                    MorpheSettings.setInt(MorpheSettings.KEY_LINK_PREVIEW_SCALE_PCT, linkScales[idx]);
                    linkTrail[0].setText(linkScales[idx] + "%");
                });
            });

        TextView[] domainTrail = new TextView[1];
        domainTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "링크 미리보기 숨길 도메인",
            "지정한 도메인의 링크 미리보기 카드를 숨깁니다.",
            MorpheSettings.getStringList(MorpheSettings.KEY_HIDDEN_LINK_DOMAINS).size() + "개",
            () -> MorpheUiKit.showListManagerPage(
                context,
                "미리보기 숨길 도메인",
                "도메인 일부를 등록하세요 (예: youtube.com, instagram.com, x.com).",
                "예: youtube.com",
                MorpheSettings.KEY_HIDDEN_LINK_DOMAINS,
                () -> domainTrail[0].setText(
                    MorpheSettings.getStringList(MorpheSettings.KEY_HIDDEN_LINK_DOMAINS).size() + "개"
                )
            ));

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // 1-5 & 1-6. 말풍선 스와이프 액션 & 한 줄 번역
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "말풍선 스와이프 · 로컬 번역");

        final String[] swipeKeys = {"off", "copy", "translate", "bookmark"};
        final String[] swipeLabels = {"사용 안 함", "텍스트 복사", "한 줄 번역 (원문/번역문 토글)", "북마크 저장"};
        TextView[] swipeTrail = new TextView[1];
        swipeTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "오른쪽 스와이프 액션",
            "답장(왼쪽 스와이프) 반대 방향으로 말풍선을 밀 때 실행할 동작입니다.",
            labelFor(swipeKeys, swipeLabels, MorpheSettings.getSwipeRightAction()),
            () -> {
                int sel = indexOf(swipeKeys, MorpheSettings.getSwipeRightAction());
                MorpheUiKit.showSelectorSheet(context, "오른쪽 스와이프 액션", swipeLabels, sel, idx -> {
                    MorpheSettings.setString(MorpheSettings.KEY_SWIPE_RIGHT_ACTION, swipeKeys[idx]);
                    swipeTrail[0].setText(swipeLabels[idx]);
                });
            });

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "말풍선 한 줄 번역 버튼",
            "텍스트 말풍선 아래에 '번역 / 원문' 전환 버튼을 표시합니다. (빠른 리액션과 충돌 없음)",
            MorpheSettings.KEY_TRANSLATE_ENABLED, false);

        final String[] langKeys = {"ko", "en", "ja", "zh-CN"};
        final String[] langLabels = {"한국어 (ko)", "영어 (en)", "일본어 (ja)", "중국어 간체 (zh-CN)"};
        TextView[] langTrail = new TextView[1];
        langTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "번역 대상 언어",
            "한 줄 번역 시 변환할 목표 언어입니다.",
            labelFor(langKeys, langLabels, MorpheSettings.getTranslateTargetLang()),
            () -> {
                int sel = indexOf(langKeys, MorpheSettings.getTranslateTargetLang());
                MorpheUiKit.showSelectorSheet(context, "번역 대상 언어", langLabels, sel, idx -> {
                    MorpheSettings.setString(MorpheSettings.KEY_TRANSLATE_TARGET_LANG, langKeys[idx]);
                    langTrail[0].setText(langLabels[idx]);
                });
            });

        final String[] provKeys = {"google_free", "deepl", "gemini"};
        final String[] provLabels = {"Google 번역 (무료·키 불필요)", "DeepL API (개인 키)", "Gemini API (개인 키)"};
        TextView[] provTrail = new TextView[1];
        provTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "번역 엔진",
            "기본 무료 번역 또는 개인 API 키 기반 번역을 선택합니다.",
            labelFor(provKeys, provLabels, MorpheSettings.getTranslateProvider()),
            () -> {
                int sel = indexOf(provKeys, MorpheSettings.getTranslateProvider());
                MorpheUiKit.showSelectorSheet(context, "번역 엔진", provLabels, sel, idx -> {
                    MorpheSettings.setString(MorpheSettings.KEY_TRANSLATE_PROVIDER, provKeys[idx]);
                    provTrail[0].setText(provLabels[idx]);
                });
            });

        TextView[] apiTrail = new TextView[1];
        apiTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "번역 API 키 설정",
            "DeepL 또는 Gemini 사용 시 개인 API 키를 입력합니다.",
            MorpheSettings.getTranslateApiKey().isEmpty() ? "미설정" : "설정됨",
            () -> MorpheUiKit.showTextInputSheet(
                context, "번역 API 키", "API 키를 입력하세요",
                MorpheSettings.getTranslateApiKey(), false, val -> {
                    MorpheSettings.setString(MorpheSettings.KEY_TRANSLATE_API_KEY, val);
                    apiTrail[0].setText(val.isEmpty() ? "미설정" : "설정됨");
                }
            ));

        MorpheUiKit.addDivider(page.container, context, page.palette);

        // 1-7. 이모티콘 탭 정리
        MorpheUiKit.addSectionHeader(page.container, context, page.palette, "이모티콘 탭 정리");

        MorpheUiKit.addToggle(page.container, context, page.palette,
            "만료된 이모티콘 탭 숨김",
            "사용 기간이 만료된 이모티콘 탭을 키보드 바에서 자동으로 숨깁니다.",
            MorpheSettings.KEY_HIDE_EXPIRED_EMOTICON_TABS, false);

        TextView[] pinTrail = new TextView[1];
        pinTrail[0] = MorpheUiKit.addNavigationRow(page.container, context, page.palette,
            "자주 쓰는 이모티콘 탭 순서 고정",
            "등록한 이름(또는 코드)의 이모티콘 탭을 앞쪽에 고정 배치합니다.",
            MorpheSettings.getStringList(MorpheSettings.KEY_PINNED_EMOTICON_TABS).size() + "개",
            () -> MorpheUiKit.showListManagerPage(
                context,
                "이모티콘 탭 순서 고정",
                "앞에 고정할 이모티콘 이름 일부를 우선순위 순서대로 추가하세요 (예: 춘식이, 망그러진 곰).",
                "예: 춘식이",
                MorpheSettings.KEY_PINNED_EMOTICON_TABS,
                () -> pinTrail[0].setText(
                    MorpheSettings.getStringList(MorpheSettings.KEY_PINNED_EMOTICON_TABS).size() + "개"
                )
            ));

        page.show();
    }

    private static int indexOf(String[] keys, String value) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(value)) return i;
        }
        return 0;
    }

    private static String labelFor(String[] keys, String[] labels, String value) {
        return labels[indexOf(keys, value)];
    }

    private static void restartApp(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            context.startActivity(intent);
        }
        Runtime.getRuntime().exit(0);
    }
}
