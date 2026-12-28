package com.five.carhome.core;

import android.content.Context;

import java.util.Calendar;

/**
 * F9 限行提醒：按车牌尾号 + 星期几计算今日是否限行（周一 1/6、周二 2/7、周三 3/8、周四 4/9、周五 5/0，周末不限）。
 * 车牌尾号在设置里配置，空串 = 关闭提醒。
 */
public final class PlateLimit {
    private static final int[][] WEEK_DIGITS = {
            {1, 6}, {2, 7}, {3, 8}, {4, 9}, {5, 0}};

    private PlateLimit() {
    }

    /** 今日限行的两个尾号；周末返回 null。 */
    public static int[] todayDigits() {
        Calendar c = Calendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK); // 1=周日 .. 7=周六
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return null;
        return WEEK_DIGITS[dow - Calendar.MONDAY];
    }

    public static String todayText() {
        int[] d = todayDigits();
        if (d == null) return "";
        return "限行 " + d[0] + "/" + d[1];
    }

    /** 车牌尾号（取最后一位数字；字母按 0 处理）。 */
    public static int tailDigit(String plate) {
        if (plate == null) return -1;
        String s = plate.trim();
        for (int i = s.length() - 1; i >= 0; i--) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') return ch - '0';
        }
        return -1;
    }

    /** 今日是否限行（未配置车牌返回 false）。 */
    public static boolean restricted(Context c) {
        int d = tailDigit(Prefs.plateTail(c));
        if (d < 0) return false;
        int[] today = todayDigits();
        if (today == null) return false;
        return d == today[0] || d == today[1];
    }
}
