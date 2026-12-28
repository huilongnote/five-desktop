package com.five.carhome.core;

import android.content.Context;
import android.content.res.Configuration;

/**
 * v7「山河」主题系统：7 套主题家族 × 日/夜 = 14 套完整令牌（取自 five-desktop-v7-canvas.html 的 CSS 变量）。
 * 所有颜色/圆角/描边都从这里读，业务布局不写死色值。
 */
public final class Theme {
    public static final int FAMILY_COUNT = 7;
    public static final String[] FAMILY_KEYS = {"shanhe", "celadon", "desert", "glacier", "offroad", "amber", "forest"};
    public static final String[] FAMILY_NAMES = {"山河", "青瓷", "大漠", "冰川", "越野", "琥珀夜驾", "森野"};
    public static final String[] FAMILY_TAGS = {"默认 · 长城血统", "雅致 · 克制冷静", "暖砂 · 敦煌意象", "极地 · 高对比", "硬派 · 坦克风", "护眼 · 低蓝光", "露营 · 自然"};
    public static final String[] FAMILY_SCENES = {"日常通勤 / 全场景首选", "城市通勤 / 偏好素雅的车主", "西北日照强 / 秋冬暖调", "雪地 / 冬季 / 清晰优先", "越野 / 山路 / 户外", "长途夜驾 / 深夜通勤", "露营 / 周末出游 / 驻车休息"};
    public static final String[] FAMILY_SHAPES = {"圆角 20/14 · 色条 3px · 1px 描边", "圆角 14/10 · 色条 2px · 1px 描边", "圆角 24/16 · 色条 4px · 1px 描边", "圆角 16/12 · 色条 3px · 1px 描边", "圆角 6/4 · 色条 6px · 2px 粗描边", "圆角 22/14 · 色条 3px · 1px 描边", "圆角 18/12 · 色条 4px · 1px 描边"};

    public final int family;
    public final boolean night;

    public final int bg, bg2, ridge1, ridge2;
    public final int surface, surface2, surface3;
    public final int line, line2;
    public final int txt, txt2, txt3;
    public final int acc, accInk, accSoft;
    public final int ok, warn, danger, route, scrim;
    public final int map0, map1, mapBlock, mapRoad, mapRoad2, mapPark, mapWater, mapLabel;
    public final int rCard, rCtl, barW, cardBw;

    private Theme(int family, boolean night, int[] c, int[] shape) {
        this.family = family;
        this.night = night;
        this.bg = c[0]; this.bg2 = c[1]; this.ridge1 = c[2]; this.ridge2 = c[3];
        this.surface = c[4]; this.surface2 = c[5]; this.surface3 = c[6];
        this.line = c[7]; this.line2 = c[8];
        this.txt = c[9]; this.txt2 = c[10]; this.txt3 = c[11];
        this.acc = c[12]; this.accInk = c[13]; this.accSoft = c[14];
        this.ok = c[15]; this.warn = c[16]; this.danger = c[17]; this.route = c[18]; this.scrim = c[19];
        this.map0 = c[20]; this.map1 = c[21]; this.mapBlock = c[22]; this.mapRoad = c[23]; this.mapRoad2 = c[24];
        this.mapPark = c[25]; this.mapWater = c[26]; this.mapLabel = c[27];
        this.rCard = shape[0]; this.rCtl = shape[1]; this.barW = shape[2]; this.cardBw = shape[3];
    }

    private static final int[][] SHAPE = {
            {20, 14, 3, 1}, {14, 10, 2, 1}, {24, 16, 4, 1}, {16, 12, 3, 1},
            {6, 4, 6, 2}, {22, 14, 3, 1}, {18, 12, 4, 1}};

    private static final int[][] NIGHT = {
            // 山河
            {0xFF0C1119, 0xFF111824, 0xFF141E2B, 0xFF192534, 0xFF17202C, 0xFF1F2A39, 0xFF263344,
                    0x17EBF0F6, 0x29EBF0F6, 0xFFEBF0F6, 0xFFA6B4C6, 0xFF718196,
                    0xFFE0A860, 0xFF1A1309, 0x24E0A860, 0xFF4BC2A6, 0xFFF2B84B, 0xFFE55B54, 0xFF5AA9F5, 0xB8060A10,
                    0xFF121D2B, 0xFF0D1621, 0xFF1A2838, 0xFF263A50, 0xFF324C68, 0xFF15302A, 0xFF102B42, 0xFF7992AE},
            // 青瓷
            {0xFF0E1516, 0xFF121B1C, 0xFF162324, 0xFF1B2B2C, 0xFF182526, 0xFF203032, 0xFF283A3C,
                    0x17E4F0EE, 0x2EE4F0EE, 0xFFEAF3F1, 0xFFA4BCB9, 0xFF6F8A87,
                    0xFF8FD3C4, 0xFF0B1E1B, 0x248FD3C4, 0xFF57C79A, 0xFFF0BF66, 0xFFE4645C, 0xFF63B0E8, 0xB8060E0E,
                    0xFF142324, 0xFF0F1C1D, 0xFF1C3031, 0xFF294142, 0xFF345253, 0xFF18352B, 0xFF10323A, 0xFF7BA19E},
            // 大漠
            {0xFF15100D, 0xFF1B1410, 0xFF241A14, 0xFF2D2119, 0xFF211913, 0xFF2B2119, 0xFF352920,
                    0x17F6E8D4, 0x2BF6E8D4, 0xFFF5EADB, 0xFFC0AA93, 0xFF8E7965,
                    0xFFE8A95C, 0xFF241405, 0x26E8A95C, 0xFF79C7A3, 0xFFF2C05C, 0xFFE46355, 0xFF78B4E0, 0xBD0C0805,
                    0xFF241A13, 0xFF1A130E, 0xFF302318, 0xFF423123, 0xFF503B2B, 0xFF263624, 0xFF16303A, 0xFFA78C72},
            // 冰川
            {0xFF0A121C, 0xFF0E1A28, 0xFF132337, 0xFF1A2F47, 0xFF152536, 0xFF1D3045, 0xFF253C54,
                    0x1AE2F3FF, 0x30E2F3FF, 0xFFEDF7FF, 0xFFA5C3DA, 0xFF6E90AC,
                    0xFF6FD0FF, 0xFF061E2C, 0x246FD0FF, 0xFF52D3B2, 0xFFF5C15C, 0xFFF16A63, 0xFF4FA6FF, 0xBD050C14,
                    0xFF102132, 0xFF0C1826, 0xFF172D42, 0xFF25435E, 0xFF315474, 0xFF163830, 0xFF0E344F, 0xFF7EA8C7},
            // 越野
            {0xFF111310, 0xFF171A15, 0xFF1E221B, 0xFF262B22, 0xFF1A1D18, 0xFF242821, 0xFF2F342B,
                    0x1FEBEEE1, 0x3DEBEEE1, 0xFFEEF0E6, 0xFFADB4A2, 0xFF7E8674,
                    0xFFF08A2E, 0xFF1C0D00, 0x29F08A2E, 0xFF76C98F, 0xFFF0C24B, 0xFFE55245, 0xFF6BB4E8, 0xC2080A07,
                    0xFF1B2018, 0xFF141811, 0xFF262D22, 0xFF394232, 0xFF47523E, 0xFF233624, 0xFF18303A, 0xFF8A9780},
            // 琥珀夜驾
            {0xFF100C08, 0xFF16110B, 0xFF1E160E, 0xFF261C12, 0xFF19130C, 0xFF231A10, 0xFF2E2215,
                    0x17FFD699, 0x2EFFD699, 0xFFF6DEC0, 0xFFC7A47A, 0xFF947451,
                    0xFFF2B45A, 0xFF231203, 0x26F2B45A, 0xFFA8C46A, 0xFFF2C858, 0xFFE06A48, 0xFFEBB268, 0xC70A0603,
                    0xFF21170E, 0xFF181009, 0xFF2B1E13, 0xFF3B2A1A, 0xFF4A3521, 0xFF2A2C17, 0xFF221D13, 0xFFA88862},
            // 森野
            {0xFF0B1410, 0xFF101B15, 0xFF16261D, 0xFF1D3025, 0xFF14221A, 0xFF1C2E23, 0xFF243A2C,
                    0x17E2F0E2, 0x2BE2F0E2, 0xFFE8F2E8, 0xFFA3BCA6, 0xFF6E8A73,
                    0xFFD9B46A, 0xFF1E1606, 0x26D9B46A, 0xFF6FD19C, 0xFFEFC163, 0xFFE36055, 0xFF6CB8DC, 0xBD050C08,
                    0xFF14241A, 0xFF0F1B13, 0xFF1B3022, 0xFF2A4632, 0xFF35573D, 0xFF1F4329, 0xFF12343C, 0xFF7BA184}};

    private static final int[][] DAY = {
            // 山河
            {0xFFE7ECF1, 0xFFDCE4EC, 0xFFD2DCE7, 0xFFC6D3E0, 0xFFF7F9FB, 0xFFECF1F6, 0xFFDFE7F0,
                    0x1C132030, 0x33132030, 0xFF132030, 0xFF4B5D72, 0xFF72849A,
                    0xFF9A5D1A, 0xFFFFFFFF, 0x1F9A5D1A, 0xFF147D68, 0xFFB87410, 0xFFC5302B, 0xFF2A6FD1, 0x6B132030,
                    0xFFE9EFF5, 0xFFDFE8F1, 0xFFD4E0EC, 0xFFFFFFFF, 0xFFF7FAFD, 0xFFCBE4D6, 0xFFBCD8EF, 0xFF6C839E},
            // 青瓷
            {0xFFE6ECEA, 0xFFDAE3E0, 0xFFCFDCD8, 0xFFC2D2CE, 0xFFF6FAF8, 0xFFEBF2EF, 0xFFDDE8E4,
                    0x1C122C28, 0x33122C28, 0xFF122622, 0xFF45615C, 0xFF6C8782,
                    0xFF1E7C6E, 0xFFFFFFFF, 0x1F1E7C6E, 0xFF15785A, 0xFFA87112, 0xFFC23831, 0xFF246BB8, 0x66122622,
                    0xFFE8F0ED, 0xFFDDE8E4, 0xFFD1E1DC, 0xFFFFFFFF, 0xFFF6FAF8, 0xFFC7E3D5, 0xFFBEDCE3, 0xFF65857F},
            // 大漠
            {0xFFF0E6D8, 0xFFE8DAC7, 0xFFDFCDAF, 0xFFD4BE9C, 0xFFFBF6EE, 0xFFF3EADB, 0xFFE8DBC7,
                    0x1F3F2814, 0x363F2814, 0xFF2B1D10, 0xFF65503B, 0xFF8C745C,
                    0xFFA55B17, 0xFFFFFFFF, 0x1FA55B17, 0xFF1A7A5B, 0xFFA86F10, 0xFFBC3B2D, 0xFF2668A8, 0x662B1D10,
                    0xFFF2E8D9, 0xFFE9DDCB, 0xFFE0CEB4, 0xFFFFFDF9, 0xFFF8F0E4, 0xFFD6E2C5, 0xFFC7DCE3, 0xFF8C7360},
            // 冰川
            {0xFFE8F1F8, 0xFFDCE9F4, 0xFFCEDFEE, 0xFFBFD5E8, 0xFFF8FBFE, 0xFFECF4FA, 0xFFDEEBF5,
                    0x1C0F304E, 0x330F304E, 0xFF0F2438, 0xFF455F77, 0xFF6B87A0,
                    0xFF0D69A8, 0xFFFFFFFF, 0x1F0D69A8, 0xFF0F7C68, 0xFFAD710D, 0xFFC5342C, 0xFF1C6FC7, 0x660F2438,
                    0xFFEAF3FA, 0xFFDFEBF5, 0xFFD2E3F0, 0xFFFFFFFF, 0xFFF4F9FD, 0xFFCBE5D8, 0xFFBFDCEF, 0xFF6286A4},
            // 越野
            {0xFFE5E7DF, 0xFFD9DCD2, 0xFFCBD0C3, 0xFFBCC3B3, 0xFFF5F7F1, 0xFFEAEDE4, 0xFFDCE1D5,
                    0x241C2216, 0x421C2216, 0xFF1A1F15, 0xFF4E5746, 0xFF737D6A,
                    0xFFB8540A, 0xFFFFFFFF, 0x21B8540A, 0xFF1D7548, 0xFFA9700A, 0xFFBE352A, 0xFF2365A6, 0x6B1A1F15,
                    0xFFE6EADF, 0xFFDAE0D2, 0xFFC9D2BE, 0xFFFFFFFF, 0xFFF3F7EC, 0xFFC7DEC0, 0xFFC1D9DF, 0xFF657463},
            // 琥珀夜驾（日间暖阳）
            {0xFFF4ECE0, 0xFFEADFD0, 0xFFDED0BC, 0xFFD1C0A7, 0xFFFCF8F1, 0xFFF4EBDC, 0xFFEADCC6,
                    0x1C3C2610, 0x333C2610, 0xFF2A1B0C, 0xFF664E34, 0xFF8D7356,
                    0xFF9C5A10, 0xFFFFFFFF, 0x1F9C5A10, 0xFF5D7A1E, 0xFFAE7511, 0xFFBF402B, 0xFF9C5A10, 0x662A1B0C,
                    0xFFF3E9DA, 0xFFEADCC9, 0xFFDECBB0, 0xFFFFFDF8, 0xFFF8F0E2, 0xFFDCE3C4, 0xFFD8D6C4, 0xFF8B7153},
            // 森野
            {0xFFE9EFE6, 0xFFDDE6D8, 0xFFD0DCC8, 0xFFC2D1B7, 0xFFF7FAF4, 0xFFEDF3E8, 0xFFE0EAD9,
                    0x1C16301C, 0x3316301C, 0xFF152718, 0xFF49604C, 0xFF6E8570,
                    0xFF8B651B, 0xFFFFFFFF, 0x1F8B651B, 0xFF19784E, 0xFFA87110, 0xFFC2382E, 0xFF246FA8, 0x66152718,
                    0xFFEAF1E6, 0xFFDFE9D8, 0xFFD2E0C7, 0xFFFFFFFF, 0xFFF5FAF1, 0xFFC6E2C4, 0xFFC1DFE3, 0xFF66856B}};

    private static final Theme[][] CACHE = new Theme[FAMILY_COUNT][2];

    public static Theme byIndex(int family, boolean night) {
        if (family < 0 || family >= FAMILY_COUNT) family = 0;
        int m = night ? 1 : 0;
        Theme t = CACHE[family][m];
        if (t == null) {
            t = new Theme(family, night, night ? NIGHT[family] : DAY[family], SHAPE[family]);
            CACHE[family][m] = t;
        }
        return t;
    }

    /** 当前生效主题：家族来自 Prefs.themeFamily，日/夜来自 Prefs.themeMode（0 跟随系统 / 1 夜间 / 2 日间）。 */
    public static Theme get(Context c) {
        int family = Prefs.themeFamily(c);
        int mode = Prefs.themeMode(c);
        boolean night;
        if (mode == 1) {
            night = true;
        } else if (mode == 2) {
            night = false;
        } else {
            night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            if (DriveState.get().headlight) night = true;
        }
        return byIndex(family, night);
    }

    public static String familyName(int family) {
        if (family < 0 || family >= FAMILY_COUNT) family = 0;
        return FAMILY_NAMES[family];
    }

    /** 给颜色套一个透明度（0..255）。 */
    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }
}
