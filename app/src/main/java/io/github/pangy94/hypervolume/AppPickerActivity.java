package io.github.pangy94.hypervolume;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** User-app picker for the duck allow-list. System (preinstalled) apps are never listed. */
public class AppPickerActivity extends Activity {

    public static final String EXTRA_SELECTED = "selected";

    private static final class Item {
        final String label;
        final String pkg;

        Item(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    private final List<Item> all = new ArrayList<>();
    private final List<Item> filtered = new ArrayList<>();
    private final Set<String> checked = new HashSet<>();
    private final Map<String, Drawable> iconCache = new HashMap<>();
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLog.install(this);
        Ui.syncTheme(this);
        ArrayList<String> preselect = getIntent().getStringArrayListExtra(EXTRA_SELECTED);
        if (preselect != null) {
            checked.addAll(preselect);
        }
        setContentView(buildUi());
        Ui.applySystemBars(this);
        loadApps();
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 20);
        col.setPadding(p, Ui.dp(this, 12), p, 0);
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = Ui.row(this);
        bar.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        ImageView back = Ui.icon(this, R.drawable.ic_arrow_back, Ui.TEXT, 24);
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 32), Ui.dp(this, 32));
        backLp.rightMargin = Ui.dp(this, 6);
        back.setOnClickListener(v -> finish());
        bar.addView(back, backLp);
        bar.addView(Ui.text(this, "选择应用", 20, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView save = Ui.text(this, "保存", 13, Ui.ACCENT, true);
        save.setGravity(Gravity.CENTER);
        save.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        save.setBackground(Ui.roundRect(Ui.alpha(Ui.ACCENT, 0x14), Ui.dp(this, 16), 0, 0));
        save.setOnClickListener(v -> save());
        bar.addView(save);
        col.addView(bar);

        EditText search = new EditText(this);
        search.setHint("搜索应用");
        search.setHintTextColor(Ui.FAINT);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setBackground(Ui.roundRect(Ui.SURFACE, Ui.dp(this, 14), Ui.STROKE, Ui.dp(this, 1)));
        search.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        col.addView(search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (Item item : all) {
                    if (q.isEmpty() || item.label.toLowerCase(Locale.ROOT).contains(q)
                            || item.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                        filtered.add(item);
                    }
                }
                adapter.notifyDataSetChanged();
            }
        });

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setCacheColorHint(android.graphics.Color.TRANSPARENT);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Item item = filtered.get(position);
            if (!checked.remove(item.pkg)) {
                checked.add(item.pkg);
            }
            adapter.notifyDataSetChanged();
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        llp.topMargin = Ui.dp(this, 10);
        col.addView(list, llp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            col.setPadding(Ui.dp(this, 20), Ui.dp(this, 12) + top,
                    Ui.dp(this, 20), bottom);
            return insets;
        });
        return root;
    }

    private void loadApps() {
        try {
            PackageManager pm = getPackageManager();
            List<Item> loaded = new ArrayList<>();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                    continue;
                }
                if (ai.packageName.equals(getPackageName())) {
                    continue;
                }
                if (pm.getLaunchIntentForPackage(ai.packageName) == null) {
                    continue;
                }
                loaded.add(new Item(pm.getApplicationLabel(ai).toString(), ai.packageName));
            }
            Collections.sort(loaded, (a, b) -> a.label.compareToIgnoreCase(b.label));
            all.clear();
            all.addAll(loaded);
            filtered.clear();
            filtered.addAll(all);
            adapter.notifyDataSetChanged();
        } catch (Throwable t) {
            Ui.toast(this, "读取应用列表失败");
        }
    }

    private void save() {
        Intent data = new Intent();
        data.putStringArrayListExtra(EXTRA_SELECTED, new ArrayList<>(checked));
        setResult(RESULT_OK, data);
        finish();
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return filtered.size();
        }

        @Override
        public Object getItem(int position) {
            return filtered.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            CheckBox box;
            TextView label;
            TextView pkgText;
            ImageView icon;
            if (convertView == null) {
                row = Ui.row(AppPickerActivity.this);
                row.setPadding(Ui.dp(AppPickerActivity.this, 6), Ui.dp(AppPickerActivity.this, 10),
                        Ui.dp(AppPickerActivity.this, 6), Ui.dp(AppPickerActivity.this, 10));
                icon = new ImageView(AppPickerActivity.this);
                int size = Ui.dp(AppPickerActivity.this, 38);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(size, size);
                ilp.rightMargin = Ui.dp(AppPickerActivity.this, 12);
                row.addView(icon, ilp);
                LinearLayout texts = Ui.column(AppPickerActivity.this);
                label = Ui.text(AppPickerActivity.this, "", 15, Ui.TEXT, false);
                pkgText = Ui.text(AppPickerActivity.this, "", 11, Ui.FAINT, false);
                texts.addView(label);
                texts.addView(pkgText);
                row.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                box = new CheckBox(AppPickerActivity.this);
                box.setClickable(false);
                box.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
                row.addView(box);
                row.setTag(new Object[]{box, label, pkgText, icon});
            } else {
                row = (LinearLayout) convertView;
                Object[] tag = (Object[]) row.getTag();
                box = (CheckBox) tag[0];
                label = (TextView) tag[1];
                pkgText = (TextView) tag[2];
                icon = (ImageView) tag[3];
            }
            Item item = filtered.get(position);
            label.setText(item.label);
            pkgText.setText(item.pkg);
            box.setChecked(checked.contains(item.pkg));
            Drawable drawable = iconCache.get(item.pkg);
            if (drawable == null) {
                try {
                    drawable = getPackageManager().getApplicationIcon(item.pkg);
                } catch (Throwable ignored) {
                    drawable = null;
                }
                if (drawable != null) {
                    iconCache.put(item.pkg, drawable);
                }
            }
            icon.setImageDrawable(drawable);
            return row;
        }
    }
}
