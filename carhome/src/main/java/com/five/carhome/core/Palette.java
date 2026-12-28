package com.five.carhome.core;

import android.content.Context;

/**
 * v7 调色板：由 {@link Theme} 的 14 套令牌派生，保留旧字段名（供既有视图复用），
 * 并补充新令牌（surface/accInk/warn/danger/route/圆角/描边等）。
 */
public final class Palette {
    public boolean dark;
    public int family;
    public int rCard, rCtl, barW, cardBw;

    // 壁纸
    public int wall0, wall1, wall2, glow1, glow2, glow3;
    public int bg, bg2, ridge1, ridge2;
    // 通用
    public int panel, panel2, line, line2;
    public int surface, surface2, surface3;
    public int txt, txt2, txt3, txtStrong;
    public int acc, accTxt, accSoft, accSoftH, accLine, accInk;
    public int ok, okTxt, okSoft, okLine;
    public int warn, danger, route, scrim;
    public int chip, chipLine;
    public int ctrlBg, ctrlLine, ctrlFg, ctrlHover;
    public int rail;
    public int tileBg, tileLine;
    public int smBtnBg;
    // 地图卡片
    public int mapBg, mapLine;
    public int mapFallback0, mapFallback1;
    public int mapBlock, mapRoad, mapRoad2, mapPark, mapWater, mapLabel;
    // 迷你条
    public int minibarBg, minibarLine, minibarCollapsed;
    // 空闲封面
    public int coverIdleBg, coverIdleLine, coverIdleGlyph;
    // 浮层
    public int toastBg, overlayBg, drawerBg, dialogBg;
    // 标签
    public int tagBg, tagLine, tagBlueFg, tagBlueBg, tagBlueLine;
    public int idleBtnFg;
    // 强调按钮渐变
    public int btnGrad0 = 0xFF5A97FF, btnGrad1 = 0xFF2F6BE0;

    private Palette() {
    }

    public static Palette get(Context c) {
        return build(Theme.get(c));
    }

    public static final Palette DARK = build(Theme.byIndex(0, true));
    public static final Palette LIGHT = build(Theme.byIndex(0, false));

    public static Palette build(Theme t) {
        Palette p = new Palette();
        p.dark = t.night;
        p.family = t.family;
        p.rCard = t.rCard;
        p.rCtl = t.rCtl;
        p.barW = t.barW;
        p.cardBw = t.cardBw;

        p.bg = t.bg;
        p.bg2 = t.bg2;
        p.ridge1 = t.ridge1;
        p.ridge2 = t.ridge2;
        p.wall0 = t.bg;
        p.wall1 = t.bg2;
        p.wall2 = t.ridge1;
        p.glow1 = 0;
        p.glow2 = 0;
        p.glow3 = 0;

        p.surface = t.surface;
        p.surface2 = t.surface2;
        p.surface3 = t.surface3;
        p.panel = t.surface;
        p.panel2 = t.surface2;
        p.line = t.line;
        p.line2 = t.line2;
        p.txt = t.txt;
        p.txt2 = t.txt2;
        p.txt3 = t.txt3;
        p.txtStrong = t.txt;

        p.acc = t.acc;
        p.accTxt = t.acc;
        p.accSoft = t.accSoft;
        p.accSoftH = Theme.alpha(t.acc, 0x40);
        p.accLine = Theme.alpha(t.acc, 0x99);
        p.accInk = t.accInk;
        p.ok = t.ok;
        p.okTxt = t.ok;
        p.okSoft = Theme.alpha(t.ok, 0x24);
        p.okLine = Theme.alpha(t.ok, 0x88);
        p.warn = t.warn;
        p.danger = t.danger;
        p.route = t.route;
        p.scrim = t.scrim;

        p.chip = t.surface2;
        p.chipLine = t.line;
        p.ctrlBg = t.surface2;
        p.ctrlLine = t.line;
        p.ctrlFg = t.txt;
        p.ctrlHover = t.surface3;
        p.rail = t.line2;
        p.tileBg = t.surface2;
        p.tileLine = t.line;
        p.smBtnBg = t.surface2;

        p.mapBg = t.map0;
        p.mapLine = t.line;
        p.mapFallback0 = t.map0;
        p.mapFallback1 = t.map1;
        p.mapBlock = t.mapBlock;
        p.mapRoad = t.mapRoad;
        p.mapRoad2 = t.mapRoad2;
        p.mapPark = t.mapPark;
        p.mapWater = t.mapWater;
        p.mapLabel = t.mapLabel;

        p.minibarBg = t.surface;
        p.minibarLine = t.line;
        p.minibarCollapsed = t.surface;
        p.coverIdleBg = t.surface2;
        p.coverIdleLine = t.line;
        p.coverIdleGlyph = t.txt3;

        p.toastBg = t.surface2;
        p.overlayBg = t.scrim;
        p.drawerBg = t.bg;
        p.dialogBg = t.surface;

        p.tagBg = t.surface2;
        p.tagLine = t.line;
        p.tagBlueFg = t.acc;
        p.tagBlueBg = t.accSoft;
        p.tagBlueLine = Theme.alpha(t.acc, 0x99);
        p.idleBtnFg = t.accInk;
        p.btnGrad0 = t.acc;
        p.btnGrad1 = t.acc;
        return p;
    }
}
