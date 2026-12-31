package app.revanced.extension.kakaotalk;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public final class MorpheSettingsDialog {
    public static final String MENU_TITLE = "Morphe";

    private MorpheSettingsDialog() {}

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
