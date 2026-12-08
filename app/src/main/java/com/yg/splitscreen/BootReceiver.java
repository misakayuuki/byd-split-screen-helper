package com.yg.splitscreen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;

public class BootReceiver extends BroadcastReceiver {

    private static final String PREFS_NAME = "split_screen_prefs";
    private static final String KEY_THREE = "three_split_list";
    private static final String KEY_SEVEN = "seven_split_list";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;

        if (action.equals(Intent.ACTION_BOOT_COMPLETED)
            || action.equals(Intent.ACTION_LOCKED_BOOT_COMPLETED)
            || action.equals(Intent.ACTION_USER_UNLOCKED)) {

            // 延迟几秒等 system_server 完全启动
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                restoreWhitelist(context);
            }, 8000);
        }
    }

    private void restoreWhitelist(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        List<String> threeList = getListFromString(prefs.getString(KEY_THREE, ""));
        List<String> sevenList = getListFromString(prefs.getString(KEY_SEVEN, ""));

        int restored = 0;
        for (String pkg : threeList) {
            if (SplitScreenHelper.addToThreeSplit(pkg)) {
                restored++;
            }
        }
        for (String pkg : sevenList) {
            if (SplitScreenHelper.addToThreeSplit(pkg)) {
                restored++;
            }
        }

        android.util.Log.d("SplitScreen", "BootReceiver restored " + restored + " packages");
    }

    static void saveWhitelist(Context context, List<String> threeList, List<String> sevenList) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putString(KEY_THREE, joinList(threeList))
            .putString(KEY_SEVEN, joinList(sevenList))
            .apply();
    }

    static List<String> getThreeList(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return getListFromString(prefs.getString(KEY_THREE, ""));
    }

    static List<String> getSevenList(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return getListFromString(prefs.getString(KEY_SEVEN, ""));
    }

    private static String joinList(List<String> list) {
        return String.join("|", list);
    }

    private static List<String> getListFromString(String s) {
        List<String> result = new ArrayList<>();
        if (s == null || s.isEmpty()) return result;
        for (String item : s.split("\\|")) {
            if (!item.trim().isEmpty()) result.add(item.trim());
        }
        return result;
    }
}
