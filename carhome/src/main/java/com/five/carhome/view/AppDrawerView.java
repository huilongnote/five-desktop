package com.five.carhome.view;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

import java.util.ArrayList;
import java.util.List;

/** P07 全部应用抽屉：左分类 300 + 搜索 1540×80 + 6 列应用网格；行驶中隐藏非驾驶类应用。 */
public final class AppDrawerView extends FrameLayout {
    public interface Listener {
        void onLaunch(Entry e);

        void onClose();
    }

    public static final class Entry {
        public String label = "";
        public String pkg = "";
        public String activity = "";
        public Drawable icon;
        public int category = 0;
    }

    private static final String[] CAT_NAMES = {"常用", "导航出行", "影音娱乐", "通讯", "车辆", "工具", "系统"};
    private static final int[] CAT_ICONS = {R.drawable.ic_grid, R.drawable.ic_map, R.drawable.ic_music, R.drawable.ic_phone,
            R.drawable.ic_car, R.drawable.ic_tools, R.drawable.ic_gear};

    private final Listener listener;
    private Palette p;
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private final LinearLayout[] cats = new LinearLayout[CAT_NAMES.length];
    private final ImageView[] catIcons = new ImageView[CAT_NAMES.length];
    private final TextView[] catLabels = new TextView[CAT_NAMES.length];
    private LinearLayout closeRow;
    private ImageView closeIc;
    private TextView closeTv;
    private EditText search;
    private GridView grid;
    private AppAdapter adapter;
    private TextView hint;
    private int category = 0;
    private boolean driving = false;

    public AppDrawerView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setClickable(true);
        setBackgroundColor(0x00000000);

        LinearLayout side = new LinearLayout(ctx);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(Ui.p(16), Ui.p(16), Ui.p(16), Ui.p(16));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(Ui.p(300), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        addView(side, slp);
        for (int i = 0; i < CAT_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.p(20), 0, Ui.p(20), 0);
            ImageView ic = Ui.icon(ctx, CAT_ICONS[i], 0xFFA6B4C6, 26);
            row.addView(ic);
            TextView tv = Ui.tv(ctx, CAT_NAMES[i], 22, 0xFFA6B4C6, 0);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = Ui.p(14);
            row.addView(tv, tlp);
            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    category = idx;
                    rebuild();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(80));
            if (i > 0) rlp.topMargin = Ui.p(10);
            side.addView(row, rlp);
            cats[i] = row;
            catIcons[i] = ic;
            catLabels[i] = tv;
        }

        side.addView(new View(ctx), new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        closeRow = new LinearLayout(ctx);
        closeRow.setOrientation(LinearLayout.HORIZONTAL);
        closeRow.setGravity(Gravity.CENTER_VERTICAL);
        closeRow.setPadding(Ui.p(20), 0, Ui.p(20), 0);
        closeIc = Ui.icon(ctx, R.drawable.ic_back, 0xFFA6B4C6, 26);
        closeRow.addView(closeIc);
        closeTv = Ui.tv(ctx, "返回桌面", 22, 0xFFA6B4C6, 0);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        ctlp.leftMargin = Ui.p(14);
        closeRow.addView(closeTv, ctlp);
        closeRow.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onClose();
            }
        });
        side.addView(closeRow, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(80)));

        LinearLayout searchBox = new LinearLayout(ctx);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(Ui.p(24), 0, Ui.p(24), 0);
        FrameLayout.LayoutParams sblp = new FrameLayout.LayoutParams(Ui.p(1540), Ui.p(80), Gravity.TOP | Gravity.START);
        sblp.leftMargin = Ui.p(316);
        addView(searchBox, sblp);
        ImageView sic = Ui.icon(ctx, R.drawable.ic_search, 0xFF718196, 26);
        searchBox.addView(sic);
        search = new EditText(ctx);
        search.setBackground(null);
        search.setHint("搜索应用名称或拼音首字母…");
        search.setHintTextColor(0xFF718196);
        search.setTextColor(0xFFEBF0F6);
        search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.p(21));
        search.setSingleLine(true);
        search.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        elp.leftMargin = Ui.p(14);
        searchBox.addView(search, elp);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                rebuild();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        hint = Ui.tv(ctx, "", 18, 0xFFF2B84B, 0);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        hlp.topMargin = Ui.p(104);
        hlp.rightMargin = Ui.p(24);
        addView(hint, hlp);

        grid = new GridView(ctx);
        grid.setNumColumns(6);
        grid.setVerticalSpacing(Ui.p(16));
        grid.setHorizontalSpacing(Ui.p(16));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(android.R.color.transparent);
        grid.setClipToPadding(false);
        grid.setPadding(0, 0, 0, Ui.p(8));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(Ui.p(1540), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        glp.leftMargin = Ui.p(316);
        glp.topMargin = Ui.p(96);
        addView(grid, glp);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
    }

    public void setEntries(List<Entry> list) {
        all.clear();
        if (list != null) all.addAll(list);
        rebuild();
    }

    public void setDriving(boolean d) {
        driving = d;
        rebuild();
    }

    public void open() {
        setVisibility(VISIBLE);
        rebuild();
    }

    public void close() {
        setVisibility(GONE);
    }

    public boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    private void rebuild() {
        shown.clear();
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase();
        for (Entry e : all) {
            if (driving && isNonDriving(e.pkg)) continue;
            if (category != 0 && e.category != category) continue;
            if (!q.isEmpty()) {
                if (!e.label.toLowerCase().contains(q) && !e.pkg.toLowerCase().contains(q)) continue;
            }
            shown.add(e);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (hint != null) {
            hint.setText(driving ? "行驶中已隐藏视频 / 浏览器 / 游戏类应用，停车后可用" : "");
        }
        if (p != null) applyPalette(p);
    }

    private static boolean isNonDriving(String pkg) {
        if (pkg == null) return false;
        String s = pkg.toLowerCase();
        return s.contains("video") || s.contains("browser") || s.contains("game") || s.contains("iqiyi")
                || s.contains("youku") || s.contains("bilibili") || s.contains("douyin") || s.contains("kuaishou")
                || s.contains("tv") || s.contains("musicvideo");
    }

    public static int classify(String pkg, String label) {
        String s = (pkg + " " + label).toLowerCase();
        if (s.contains("map") || s.contains("navi") || s.contains("amap") || s.contains("autonavi")) return 1;
        if (s.contains("media") || s.contains("music") || s.contains("kugou") || s.contains("radio") || s.contains("fm")
                || s.contains("bluetooth") || s.contains("audio") || s.contains("video") || s.contains("tv")) return 2;
        if (s.contains("phone") || s.contains("dial") || s.contains("contact") || s.contains("sms") || s.contains("message")) return 3;
        if (s.contains("car") || s.contains("vehicle") || s.contains("launcher") || s.contains("dvr") || s.contains("camera")
                || s.contains("行车") || s.contains("车辆")) return 4;
        if (s.contains("settings") || s.contains("system") || s.contains("android") || s.contains("设置")) return 6;
        return 5;
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackgroundColor(p.bg);
        for (int i = 0; i < CAT_NAMES.length; i++) {
            boolean on = i == category;
            cats[i].setBackground(Ui.round(on ? p.accSoft : 0x00000000, Ui.p(p.rCtl)));
            catIcons[i].setColorFilter(on ? p.acc : p.txt2);
            catLabels[i].setTextColor(on ? p.acc : p.txt2);
            catLabels[i].setTypeface(Ui.tf(on ? 2 : 0));
        }
        if (closeRow != null) {
            closeRow.setBackground(Ui.round(0x00000000, Ui.p(p.rCtl)));
            closeIc.setColorFilter(p.txt2);
            closeTv.setTextColor(p.txt2);
        }
        View side = getChildAt(0);
        side.setBackground(Ui.card(p, Ui.p(p.rCard)));
        View searchBox = getChildAt(1);
        searchBox.setBackground(Ui.card(p, Ui.p(p.rCard)));
        search.setTextColor(p.txt);
        search.setHintTextColor(p.txt3);
        hint.setTextColor(p.warn);
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final Entry e = shown.get(position);
            LinearLayout box = new LinearLayout(getContext());
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(Ui.p(8), Ui.p(8), Ui.p(8), Ui.p(8));
            box.setBackground(Ui.card(p == null ? Palette.get(getContext()) : p, Ui.p(p == null ? 20 : p.rCard)));
            FrameLayout icBox = new FrameLayout(getContext());
            icBox.setBackground(Ui.round(p == null ? 0xFF1F2A39 : p.surface2, Ui.p(20)));
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (e.icon != null) iv.setImageDrawable(e.icon);
            icBox.addView(iv, new FrameLayout.LayoutParams(Ui.p(52), Ui.p(52), Gravity.CENTER));
            box.addView(icBox, new LinearLayout.LayoutParams(Ui.p(76), Ui.p(76)));
            TextView tv = Ui.tv(getContext(), e.label, 20, p == null ? 0xFFA6B4C6 : p.txt2, 0);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.p(12);
            box.addView(tv, tlp);
            box.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onLaunch(e);
                }
            });
            box.setLayoutParams(new android.widget.AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(180)));
            return box;
        }
    }
}
