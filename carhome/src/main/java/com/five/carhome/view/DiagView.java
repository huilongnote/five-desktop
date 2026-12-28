package com.five.carhome.view;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.AmapBroadcast;
import com.five.carhome.core.CarBus;
import com.five.carhome.core.Diag;
import com.five.carhome.core.Events;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Prefs;
import com.five.carhome.core.SystemHome;
import com.five.carhome.core.Ui;

/** P11 诊断与自检：左服务状态 + 中实时事件监视器 + 右自检与一键全量导出。 */
public final class DiagView extends FrameLayout {
    public interface Listener {
        void onBack();

        void onExport();
    }

    private final Listener listener;
    private Palette p;
    private final TextView[] statusVal = new TextView[7];
    private final TextView[] selfVal = new TextView[4];
    private final TextView[] deviceVal = new TextView[2];
    private TextView logTv, exportBtn;
    private LinearLayout leftCol, rightCol, midCol;

    public DiagView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setClickable(true);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(88), Gravity.TOP | Gravity.START);
        addView(head, hlp);
        LinearLayout back = new LinearLayout(ctx);
        back.setOrientation(LinearLayout.HORIZONTAL);
        back.setGravity(Gravity.CENTER);
        ImageView bic = Ui.icon(ctx, R.drawable.ic_back, 0xFFEBF0F6, 24);
        back.addView(bic);
        TextView btv = Ui.tv(ctx, "返回", 21, 0xFFEBF0F6, 0);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        btlp.leftMargin = Ui.p(10);
        back.addView(btv, btlp);
        back.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onBack();
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(Ui.p(130), Ui.p(72)));
        TextView title = Ui.tv(ctx, "诊断与自检", 32, 0xFFEBF0F6, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.p(18);
        head.addView(title, tlp);
        TextView sub = Ui.tv(ctx, "排障信息一次看全", 19, 0xFFA6B4C6, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Ui.p(18);
        head.addView(sub, slp);

        // 左列
        leftCol = new LinearLayout(ctx);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(Ui.p(620), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        llp.topMargin = Ui.p(104);
        addView(leftCol, llp);
        LinearLayout box1 = diagBox(ctx, "服务连接状态");
        leftCol.addView(box1, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        String[] names = {"高德地图卡片", "AmapAuto 引导广播", "AmapAuto 车道 / 红绿灯", "原厂多媒体播放器", "GWM Adapter 服务", "系统桌面风格", "安全区"};
        for (int i = 0; i < names.length; i++) {
            statusVal[i] = diagRow(ctx, box1, names[i], "—");
        }
        LinearLayout box2 = diagBox(ctx, "设备信息");
        LinearLayout.LayoutParams b2lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        b2lp.topMargin = Ui.p(16);
        leftCol.addView(box2, b2lp);
        deviceVal[0] = diagRow(ctx, box2, "GWM 车机 · Android 11 · arm64-v8a", "1920×1080");
        deviceVal[1] = diagRow(ctx, box2, "five 桌面", "1.2 MB");

        // 中列
        midCol = new LinearLayout(ctx);
        midCol.setOrientation(LinearLayout.VERTICAL);
        midCol.setPadding(Ui.p(24), Ui.p(20), Ui.p(24), Ui.p(20));
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(Ui.p(620), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        mlp.leftMargin = Ui.p(636);
        mlp.topMargin = Ui.p(104);
        addView(midCol, mlp);
        TextView lt = Ui.tv(ctx, "实时事件监视器", 19, 0xFFEBF0F6, 1);
        midCol.addView(lt);
        logTv = Ui.tv(ctx, "", 17, 0xFFA6B4C6, 0);
        logTv.setSingleLine(false);
        logTv.setEllipsize(null);
        logTv.setLineSpacing(Ui.p(10), 1f);
        LinearLayout.LayoutParams ltlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        ltlp.topMargin = Ui.p(10);
        midCol.addView(logTv, ltlp);

        // 右列
        rightCol = new LinearLayout(ctx);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(Ui.p(584), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        rlp.leftMargin = Ui.p(1272);
        rlp.topMargin = Ui.p(104);
        addView(rightCol, rlp);
        LinearLayout box3 = diagBox(ctx, "自检");
        rightCol.addView(box3, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        String[] selfNames = {"地图自检", "多媒体状态", "车控协议回读", "首帧黑屏兜底"};
        for (int i = 0; i < selfNames.length; i++) {
            selfVal[i] = diagRow(ctx, box3, selfNames[i], "—");
        }
        exportBtn = Ui.tv(ctx, "⤓ 一键全量导出", 26, 0xFF1A1309, 2);
        exportBtn.setGravity(Gravity.CENTER);
        exportBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onExport();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(112));
        elp.topMargin = Ui.p(16);
        rightCol.addView(exportBtn, elp);
        LinearLayout box4 = diagBox(ctx, "导出内容");
        LinearLayout.LayoutParams b4lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        b4lp.topMargin = Ui.p(16);
        rightCol.addView(box4, b4lp);
        TextView note = Ui.tv(ctx, "设备信息 / 布局配置 / 事件记录 / 自检结果 / 运行日志\n打包为单个文本文件，可保存到 U 盘或下载目录。", 18, 0xFFA6B4C6, 0);
        note.setSingleLine(false);
        note.setLineSpacing(Ui.p(10), 1f);
        box4.addView(note, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private LinearLayout diagBox(Context ctx, String title) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.p(24), Ui.p(20), Ui.p(24), Ui.p(20));
        TextView t = Ui.tv(ctx, title, 19, 0xFFA6B4C6, 1);
        box.addView(t, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return box;
    }

    private TextView diagRow(Context ctx, LinearLayout box, String name, String val) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = Ui.tv(ctx, name, 19, 0xFFEBF0F6, 0);
        row.addView(n, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView v = Ui.tv(ctx, val, 18, 0xFF4BC2A6, 0);
        row.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(54));
        box.addView(row, lp);
        return v;
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackgroundColor(p.bg);
        leftCol.setBackground(Ui.card(p, Ui.p(p.rCard)));
        midCol.setBackground(Ui.card(p, Ui.p(p.rCard)));
        rightCol.setBackground(Ui.card(p, Ui.p(p.rCard)));
        exportBtn.setBackground(Ui.round(p.acc, Ui.p(p.rCard)));
        exportBtn.setTextColor(p.accInk);
        logTv.setTextColor(p.txt2);
        for (TextView v : statusVal) if (v != null) v.setTextColor(p.ok);
        for (TextView v : selfVal) if (v != null) v.setTextColor(p.ok);
        for (TextView v : deviceVal) if (v != null) v.setTextColor(p.ok);
    }

    private static String versionText(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return "v" + pi.versionName + "（versionCode " + pi.versionCode + "）";
        } catch (Throwable t) {
            return "v?";
        }
    }

    public void refresh() {
        Context c = getContext();
        statusVal[0].setText("已加载");
        statusVal[1].setText(AmapBroadcast.navValid() ? "10001 在线" : "10001 无数据");
        statusVal[1].setTextColor(AmapBroadcast.navValid() ? p.ok : p.warn);
        boolean lane = AmapBroadcast.laneValid(), light = AmapBroadcast.lightValid();
        statusVal[2].setText((lane ? "13012 在线" : "13012 无") + " / " + (light ? "60073 在线" : "60073 无"));
        statusVal[2].setTextColor(lane || light ? p.ok : p.warn);
        statusVal[3].setText("已连接");
        statusVal[4].setText(CarBus.available(c) ? "已连接 · 回读正常" : "未连接");
        statusVal[4].setTextColor(CarBus.available(c) ? p.ok : p.warn);
        statusVal[5].setText(SystemHome.describe(c));
        statusVal[6].setText("顶部 " + Prefs.safeTop(c) + "px / 底部 " + Prefs.safeBottom(c) + "px");
        statusVal[6].setTextColor(p.warn);
        deviceVal[1].setText(versionText(c));
        for (int i = 0; i < 4; i++) {
            Diag.Step s = Diag.step(i == 0 ? "map" : i == 1 ? "media" : i == 2 ? "car" : "firstframe", "");
            selfVal[i].setText(s.state == Diag.OK ? "通过" : (s.state == Diag.FAIL ? "失败" : (s.state == Diag.WARN ? "警告" : "待检")));
            selfVal[i].setTextColor(s.state == Diag.OK ? p.ok : (s.state == Diag.FAIL ? p.danger : p.warn));
        }
        String ev = Events.dump(9);
        logTv.setText(ev == null || ev.isEmpty() ? "暂无事件" : ev);
    }
}
