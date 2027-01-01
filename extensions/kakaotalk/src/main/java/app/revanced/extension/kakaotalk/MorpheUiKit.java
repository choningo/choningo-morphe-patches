package app.revanced.extension.kakaotalk;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * Reusable KakaoTalk-native UI Kit built strictly on KakaoTalk's daynight_* design tokens.
 * Supports Day Mode, Night Mode (#080808), and KakaoTalk in-app themes seamlessly.
 */
public final class MorpheUiKit {
    private MorpheUiKit() {}

    public static final class Palette {
        public final boolean isNight;
        public final int bg;
        public final int surface;
        public final int surfaceAlt;
        public final int textPrimary;
        public final int textSecondary;
        public final int divider;
        public final int ripple;
        public final int yellow;
        public final int switchOff;

        private Palette(Context context) {
            this.isNight = isNightMode(context);
            this.bg = resolveKakaoColor(context, "daynight_white000s", isNight ? 0xFF080808 : 0xFFFFFFFF);
            this.surface = resolveKakaoColor(context, "daynight_white001s", isNight ? 0xFF202020 : 0xFFFFFFFF);
            this.surfaceAlt = resolveKakaoColor(context, "daynight_gray050s", isNight ? 0xFF1A1A1A : 0xFFF5F5F5);
            this.textPrimary = resolveKakaoColor(context, "daynight_gray900s", isNight ? 0xFFF2F2F2 : 0xFF191919);
            this.textSecondary = resolveKakaoColor(context, "daynight_gray500s", isNight ? 0xFF828282 : 0xFF949494);
            this.divider = resolveKakaoColor(context, "setting_divider", isNight ? 0x14FFFFFF : 0x12000000);
            this.ripple = resolveKakaoColor(context, "daynight_gray100a", isNight ? 0x1FFFFFFF : 0x14000000);
            this.yellow = resolveKakaoColor(context, "daynight_yellow500s", 0xFFFEE500);
            this.switchOff = resolveKakaoColor(context, "daynight_gray200a", isNight ? 0x38FFFFFF : 0x24000000);
        }
    }

    public static Palette palette(Context context) {
        return new Palette(context);
    }

    public static final class PageHandle {
        public final Dialog dialog;
        public final LinearLayout container;
        public final Palette palette;

        PageHandle(Dialog dialog, LinearLayout container, Palette palette) {
            this.dialog = dialog;
            this.container = container;
            this.palette = palette;
        }

        public void show() {
            Window window = dialog.getWindow();
            dialog.show();
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    boolean lightBg = Color.luminance(palette.bg) > 0.5f;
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
                View decor = window.getDecorView();
                if (decor != null) decor.requestApplyInsets();
            }
        }
    }

    public static PageHandle createPage(Context context, String title) {
        Palette p = palette(context);
        Dialog dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_NoActionBar);
        Window window = dialog.getWindow();
        if (window != null) {
            window.requestFeature(Window.FEATURE_NO_TITLE);
            window.setBackgroundDrawable(new ColorDrawable(p.bg));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(p.bg);
            window.setNavigationBarColor(p.bg);

            boolean lightBg = Color.luminance(p.bg) > 0.5f;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false);
            } else {
                int flags = window.getDecorView().getSystemUiVisibility();
                if (lightBg) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                }
                window.getDecorView().setSystemUiVisibility(flags);
            }
        }

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);
        root.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(p.bg);
        topBar.setMinimumHeight(dp(context, 56));
        topBar.setPadding(dp(context, 4), 0, dp(context, 16), 0);

        BackArrowView backBtn = new BackArrowView(context, p.textPrimary);
        backBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        backBtn.setBackground(makeRipple(p.ripple, Color.TRANSPARENT));
        backBtn.setContentDescription("뒤로가기");
        backBtn.setOnClickListener(v -> dialog.dismiss());

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(p.textPrimary);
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
        return new PageHandle(dialog, container, p);
    }

    public static void addSectionHeader(LinearLayout parent, Context context, Palette p, String title) {
        TextView header = new TextView(context);
        header.setText(title);
        header.setTextColor(p.textSecondary);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.setPadding(dp(context, 20), dp(context, 16), dp(context, 20), dp(context, 6));
        parent.addView(header);
    }

    public static void addDivider(LinearLayout parent, Context context, Palette p) {
        View divider = new View(context);
        divider.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, dp(context, 1))
        );
        lp.setMargins(dp(context, 20), dp(context, 8), dp(context, 20), dp(context, 4));
        divider.setLayoutParams(lp);
        parent.addView(divider);
    }

    public static void addToggle(
        LinearLayout parent,
        Context context,
        Palette p,
        String title,
        String summary,
        String key,
        boolean defaultValue
    ) {
        addToggle(parent, context, p, title, summary, key, defaultValue, null);
    }

    public static void addToggle(
        LinearLayout parent,
        Context context,
        Palette p,
        String title,
        String summary,
        String key,
        boolean defaultValue,
        ToggleCallback onChanged
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 62));
        row.setPadding(dp(context, 20), dp(context, 13), dp(context, 20), dp(context, 13));
        row.setBackground(makeRipple(p.ripple, Color.TRANSPARENT));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout textCol = buildTextColumn(context, p, title, summary, 16);
        KakaoToggleSwitch sw = new KakaoToggleSwitch(context, p.yellow, p.switchOff);
        sw.setChecked(MorpheSettings.getBoolean(key, defaultValue), false);
        sw.setOnCheckedChangeListener(isChecked -> {
            MorpheSettings.setBoolean(key, isChecked);
            if (onChanged != null) onChanged.onChanged(isChecked);
        });

        row.setOnClickListener(v -> sw.toggle());
        row.addView(textCol);
        row.addView(sw);
        parent.addView(row);
    }

    public static TextView addNavigationRow(
        LinearLayout parent,
        Context context,
        Palette p,
        String title,
        String summary,
        String trailingValue,
        Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 58));
        row.setPadding(dp(context, 20), dp(context, 13), dp(context, 20), dp(context, 13));
        row.setBackground(makeRipple(p.ripple, Color.TRANSPARENT));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        LinearLayout textCol = buildTextColumn(context, p, title, summary, 12);
        row.addView(textCol);

        TextView tvTrail = new TextView(context);
        tvTrail.setText(trailingValue != null ? trailingValue : "");
        tvTrail.setTextColor(p.textSecondary);
        tvTrail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams trailLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        trailLp.setMarginEnd(dp(context, 6));
        tvTrail.setLayoutParams(trailLp);
        row.addView(tvTrail);

        ChevronRightView chevron = new ChevronRightView(context, p.textSecondary);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 18), dp(context, 18)));
        row.addView(chevron);

        parent.addView(row);
        return tvTrail;
    }

    public static void addInfoRow(
        LinearLayout parent,
        Context context,
        Palette p,
        String title,
        String summary,
        String trailingText
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 54));
        row.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 12));

        LinearLayout textCol = buildTextColumn(context, p, title, summary, trailingText != null ? 12 : 0);
        row.addView(textCol);

        if (trailingText != null) {
            TextView tvTrail = new TextView(context);
            tvTrail.setText(trailingText);
            tvTrail.setTextColor(p.textSecondary);
            tvTrail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            row.addView(tvTrail);
        }
        parent.addView(row);
    }

    /**
     * KakaoTalk-styled rounded bottom sheet for selecting one option from a list.
     */
    public static void showSelectorSheet(
        Context context,
        String title,
        String[] labels,
        int selectedIndex,
        IntCallback onSelect
    ) {
        Palette p = palette(context);
        Dialog sheet = createBottomSheetDialog(context, p);

        LinearLayout card = createSheetCard(context, p);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(p.textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvTitle.setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 12));
        card.addView(tvTitle);

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(context, 52));
            row.setPadding(dp(context, 22), dp(context, 12), dp(context, 22), dp(context, 12));
            row.setBackground(makeRipple(p.ripple, Color.TRANSPARENT));
            row.setClickable(true);
            row.setOnClickListener(v -> {
                sheet.dismiss();
                if (onSelect != null) onSelect.onSelected(idx);
            });

            TextView tv = new TextView(context);
            tv.setText(labels[i]);
            tv.setTextColor(i == selectedIndex ? p.textPrimary : p.textSecondary);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setTypeface(Typeface.create(i == selectedIndex ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);

            if (i == selectedIndex) {
                TextView check = new TextView(context);
                check.setText("✓");
                check.setTextColor(p.isNight ? p.yellow : 0xFF191919);
                check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                check.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(check);
            }
            card.addView(row);
        }

        sheet.setContentView(card);
        sheet.show();
    }

    /**
     * KakaoTalk-styled rounded bottom sheet for text input (API key, regex keyword, domain, etc.).
     */
    public static void showTextInputSheet(
        Context context,
        String title,
        String hint,
        String initialValue,
        boolean numericOnly,
        StringCallback onConfirm
    ) {
        Palette p = palette(context);
        Dialog sheet = createBottomSheetDialog(context, p);

        LinearLayout card = createSheetCard(context, p);
        card.setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 22));

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(p.textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        card.addView(tvTitle);

        EditText input = new EditText(context);
        input.setHint(hint);
        input.setHintTextColor(p.textSecondary);
        input.setTextColor(p.textPrimary);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setText(initialValue != null ? initialValue : "");
        input.setSelection(input.getText().length());
        if (numericOnly) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
        } else {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(p.surfaceAlt);
        inputBg.setCornerRadius(dpF(context, 10));
        input.setBackground(inputBg);
        input.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        inputLp.topMargin = dp(context, 14);
        input.setLayoutParams(inputLp);
        card.addView(input);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        btnRowLp.topMargin = dp(context, 16);
        btnRow.setLayoutParams(btnRowLp);

        TextView btnCancel = makeSheetButton(context, "취소", p.surfaceAlt, p.textPrimary);
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(context, 46), 1f);
        cancelLp.setMarginEnd(dp(context, 8));
        btnCancel.setLayoutParams(cancelLp);
        btnCancel.setOnClickListener(v -> sheet.dismiss());

        TextView btnOk = makeSheetButton(context, "저장", p.yellow, 0xFF191919);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, dp(context, 46), 1f);
        btnOk.setLayoutParams(okLp);
        btnOk.setOnClickListener(v -> {
            String val = input.getText().toString().trim();
            sheet.dismiss();
            if (onConfirm != null) onConfirm.onResult(val);
        });

        btnRow.addView(btnCancel);
        btnRow.addView(btnOk);
        card.addView(btnRow);

        sheet.setContentView(card);
        Window w = sheet.getWindow();
        if (w != null) {
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        sheet.show();
    }

    /**
     * Full-screen native KakaoTalk list manager page (for keywords, blocked domains, pinned tabs, etc.).
     */
    public static void showListManagerPage(
        Context context,
        String title,
        String description,
        String addHint,
        String prefKey,
        Runnable onChanged
    ) {
        PageHandle page = createPage(context, title);
        Runnable[] rebuildRef = new Runnable[1];

        rebuildRef[0] = () -> {
            page.container.removeAllViews();
            if (description != null && !description.isEmpty()) {
                addInfoRow(page.container, context, page.palette, "안내", description, null);
                addDivider(page.container, context, page.palette);
            }

            // Add button row
            TextView addBtn = makeSheetButton(context, "+ 항목 추가", page.palette.yellow, 0xFF191919);
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 46)
            );
            addLp.setMargins(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 12));
            addBtn.setLayoutParams(addLp);
            addBtn.setOnClickListener(v -> showTextInputSheet(
                context, title + " 추가", addHint, "", false, val -> {
                    if (!val.isEmpty()) {
                        List<String> list = new ArrayList<>(MorpheSettings.getStringList(prefKey));
                        if (!list.contains(val)) {
                            list.add(val);
                            MorpheSettings.setStringList(prefKey, list);
                            if (onChanged != null) onChanged.run();
                            rebuildRef[0].run();
                        }
                    }
                }
            ));
            page.container.addView(addBtn);

            List<String> items = MorpheSettings.getStringList(prefKey);
            if (items.isEmpty()) {
                addInfoRow(page.container, context, page.palette, "등록된 항목 없음", "위 버튼을 눌러 항목을 추가해 주세요.", null);
            } else {
                addSectionHeader(page.container, context, page.palette, "등록된 항목 (" + items.size() + ")");
                for (int i = 0; i < items.size(); i++) {
                    final int index = i;
                    final String item = items.get(i);
                    LinearLayout row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(dp(context, 52));
                    row.setPadding(dp(context, 20), dp(context, 10), dp(context, 16), dp(context, 10));

                    TextView tv = new TextView(context);
                    tv.setText(item);
                    tv.setTextColor(page.palette.textPrimary);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    row.addView(tv);

                    TextView del = new TextView(context);
                    del.setText("삭제");
                    del.setTextColor(0xFFE5484D);
                    del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    del.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
                    del.setBackground(makeRipple(page.palette.ripple, Color.TRANSPARENT));
                    del.setOnClickListener(v -> {
                        List<String> updated = new ArrayList<>(MorpheSettings.getStringList(prefKey));
                        if (index >= 0 && index < updated.size()) {
                            updated.remove(index);
                            MorpheSettings.setStringList(prefKey, updated);
                            if (onChanged != null) onChanged.run();
                            rebuildRef[0].run();
                        }
                    });
                    row.addView(del);
                    page.container.addView(row);
                }
            }
        };

        rebuildRef[0].run();
        page.show();
    }

    public static void toast(Context context, String msg) {
        if (context == null || msg == null) return;
        Toast.makeText(context.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
    }

    private static Dialog createBottomSheetDialog(Context context, Palette p) {
        Dialog sheet = new Dialog(context, android.R.style.Theme_DeviceDefault_Dialog);
        Window w = sheet.getWindow();
        if (w != null) {
            w.requestFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.dimAmount = 0.45f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        return sheet;
    }

    private static LinearLayout createSheetCard(Context context, Palette p) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.surface);
        float r = dpF(context, 18);
        bg.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});
        card.setBackground(bg);
        card.setPadding(0, 0, 0, dp(context, 24));
        return card;
    }

    private static TextView makeSheetButton(Context context, String label, int bgColor, int textColor) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dpF(context, 10));
        btn.setBackground(bg);
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    private static LinearLayout buildTextColumn(
        Context context,
        Palette p,
        String title,
        String summary,
        int marginEndDp
    ) {
        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        if (marginEndDp > 0) {
            textParams.setMarginEnd(dp(context, marginEndDp));
        }
        textCol.setLayoutParams(textParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(p.textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textCol.addView(tvTitle);

        if (summary != null && !summary.isEmpty()) {
            TextView tvSummary = new TextView(context);
            tvSummary.setText(summary);
            tvSummary.setTextColor(p.textSecondary);
            tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tvSummary.setLineSpacing(dp(context, 2), 1f);
            LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            sumLp.topMargin = dp(context, 3);
            tvSummary.setLayoutParams(sumLp);
            textCol.addView(tvSummary);
        }
        return textCol;
    }

    public static boolean isNightMode(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int resolveKakaoColor(Context context, String resName, int fallbackColor) {
        try {
            int id = context.getResources().getIdentifier(resName, "color", context.getPackageName());
            if (id != 0) {
                return context.getResources().getColor(id, context.getTheme());
            }
        } catch (Throwable ignored) {
        }
        return fallbackColor;
    }

    public static RippleDrawable makeRipple(int rippleColor, int bgColor) {
        ColorDrawable content = bgColor == Color.TRANSPARENT ? null : new ColorDrawable(bgColor);
        ColorDrawable mask = new ColorDrawable(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        );
    }

    public static float dpF(Context context, float value) {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        );
    }

    public interface ToggleCallback {
        void onChanged(boolean isChecked);
    }

    public interface IntCallback {
        void onSelected(int index);
    }

    public interface StringCallback {
        void onResult(String value);
    }

    public static final class BackArrowView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public BackArrowView(Context context, int color) {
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

    public static final class ChevronRightView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public ChevronRightView(Context context, int color) {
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

    public static final class KakaoToggleSwitch extends View {
        public interface OnCheckedChangeListener {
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

        public KakaoToggleSwitch(Context context, int onColor, int offColor) {
            super(context);
            this.onColor = onColor;
            this.offColor = offColor;
            this.thumbPaint.setColor(Color.WHITE);
            this.shadowPaint.setColor(0x22000000);
            setClickable(true);
            setOnClickListener(v -> toggle());
        }

        public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
            this.listener = listener;
        }

        public void setChecked(boolean isChecked, boolean animate) {
            this.checked = isChecked;
            float target = isChecked ? 1f : 0f;
            if (animator != null) animator.cancel();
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

        public void toggle() {
            setChecked(!checked, true);
            if (listener != null) listener.onCheckedChanged(checked);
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
}
