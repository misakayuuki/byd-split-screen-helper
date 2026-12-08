package com.yg.splitscreen;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.HashSet;

public class MainActivity extends Activity {

    private PackageManager pm;
    private ListView listView;
    private List<AppItem> appList = new ArrayList<>();
    private AppAdapter adapter;
    private Set<String> threeSplitSet = new HashSet<>();
    private Set<String> sevenSplitSet = new HashSet<>();
    // 用户自定义添加的包（持久化）
    private Set<String> customThreeSet = new HashSet<>();
    private Set<String> customSevenSet = new HashSet<>();
    private TextView tvStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        pm = getPackageManager();
        listView = findViewById(R.id.list_view);
        tvStats = findViewById(R.id.tv_stats);

        // 读取持久化的自定义列表
        customThreeSet.addAll(BootReceiver.getThreeList(this));
        customSevenSet.addAll(BootReceiver.getSevenList(this));

        // 恢复自定义白名单到系统
        restoreCustomWhitelist();

        refreshWhitelist();
        loadApps();

        findViewById(R.id.btn_refresh).setOnClickListener(v -> {
            refreshWhitelist();
            loadApps();
        });
    }

    private void restoreCustomWhitelist() {
        new Thread(() -> {
            int restored = 0;
            for (String pkg : customThreeSet) {
                if (SplitScreenHelper.addToThreeSplit(pkg)) restored++;
            }
            for (String pkg : customSevenSet) {
                if (SplitScreenHelper.addToThreeSplit(pkg)) restored++;
            }
            if (restored > 0) {
                android.util.Log.d("SplitScreen", "Restored " + restored + " custom packages");
            }
        }).start();
    }

    private void refreshWhitelist() {
        new Thread(() -> {
            List<String> three = SplitScreenHelper.getSplitScreenList(1);
            List<String> seven = SplitScreenHelper.getSplitScreenList(2);
            runOnUiThread(() -> {
                threeSplitSet.clear();
                threeSplitSet.addAll(three);
                sevenSplitSet.clear();
                sevenSplitSet.addAll(seven);
                updateStats();
                if (adapter != null) adapter.notifyDataSetChanged();
            });
        }).start();
    }

    private void updateStats() {
        tvStats.setText(String.format("三分屏:%d  七分屏:%d  应用:%d  自定义:%d",
            threeSplitSet.size(), sevenSplitSet.size(), appList.size(),
            customThreeSet.size() + customSevenSet.size()));
    }

    private void loadApps() {
        new Thread(() -> {
            List<AppItem> items = new ArrayList<>();
            try {
                Intent intent = new Intent(Intent.ACTION_MAIN, null);
                intent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> resolveInfos = pm.queryIntentActivities(intent, 0);

                Set<String> added = new HashSet<>();
                for (ResolveInfo ri : resolveInfos) {
                    String pkg = ri.activityInfo.packageName;
                    if (added.contains(pkg)) continue;
                    added.add(pkg);
                    String label = ri.loadLabel(pm).toString();
                    Drawable icon = null;
                    try { icon = ri.loadIcon(pm); } catch (Exception e) { /* ignore */ }
                    boolean isSystem = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    items.add(new AppItem(label, pkg, icon, isSystem));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            Collections.sort(items, (a, b) -> {
                if (a.isSystem != b.isSystem) return a.isSystem ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            });
            final List<AppItem> finalItems = items;
            runOnUiThread(() -> {
                appList.clear();
                appList.addAll(finalItems);
                adapter = new AppAdapter(appList);
                listView.setAdapter(adapter);
                updateStats();
            });
        }).start();
    }

    private void addToThreeSplit(AppItem item) {
        boolean ok = SplitScreenHelper.addToThreeSplit(item.packageName);
        if (ok) {
            threeSplitSet.add(item.packageName);
            customThreeSet.add(item.packageName);
            saveCustomList();
            toast("✅ 已添加到三分屏: " + item.label);
            adapter.notifyDataSetChanged();
            updateStats();
        } else {
            toast("❌ 添加失败");
        }
    }

    private void addToSevenSplit(AppItem item) {
        boolean ok = SplitScreenHelper.addToThreeSplit(item.packageName);
        if (ok) {
            sevenSplitSet.add(item.packageName);
            customSevenSet.add(item.packageName);
            saveCustomList();
            toast("✅ 已添加到七分屏: " + item.label);
            adapter.notifyDataSetChanged();
            updateStats();
        } else {
            toast("❌ 添加失败");
        }
    }

    private void saveCustomList() {
        BootReceiver.saveWhitelist(this,
            new ArrayList<>(customThreeSet),
            new ArrayList<>(customSevenSet));
    }

    private void showWhitelistDialog() {
        StringBuilder sb = new StringBuilder();
        sb.append("【三分屏白名单】\n");
        for (String p : threeSplitSet) {
            sb.append("  ").append(p);
            if (customThreeSet.contains(p)) sb.append(" ⭐");
            sb.append("\n");
        }
        sb.append("\n【七分屏白名单】\n");
        for (String p : sevenSplitSet) {
            sb.append("  ").append(p);
            if (customSevenSet.contains(p)) sb.append(" ⭐");
            sb.append("\n");
        }
        sb.append("\n⭐ = 自定义添加（重启后自动恢复）");

        new AlertDialog.Builder(this)
            .setTitle("当前白名单")
            .setMessage(sb.toString())
            .setPositiveButton("确定", null)
            .show();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    static class AppItem {
        String label;
        String packageName;
        Drawable icon;
        boolean isSystem;

        AppItem(String label, String packageName, Drawable icon, boolean isSystem) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isSystem = isSystem;
        }
    }

    class AppAdapter extends BaseAdapter {
        private List<AppItem> items;

        AppAdapter(List<AppItem> items) {
            this.items = items;
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(MainActivity.this)
                    .inflate(R.layout.item_app, parent, false);
            }
            AppItem item = items.get(position);

            ImageView icon = convertView.findViewById(R.id.app_icon);
            TextView name = convertView.findViewById(R.id.app_name);
            TextView pkg = convertView.findViewById(R.id.app_pkg);
            TextView tag = convertView.findViewById(R.id.app_tag);
            Button btnThree = convertView.findViewById(R.id.btn_add_three);
            Button btnSeven = convertView.findViewById(R.id.btn_add_seven);

            icon.setImageDrawable(item.icon != null ? item.icon : getResources().getDrawable(R.drawable.ic_launcher));
            name.setText(item.label);
            pkg.setText(item.packageName);

            boolean inThree = threeSplitSet.contains(item.packageName);
            boolean inSeven = sevenSplitSet.contains(item.packageName);
            boolean isCustomThree = customThreeSet.contains(item.packageName);
            boolean isCustomSeven = customSevenSet.contains(item.packageName);

            if (inThree) {
                btnThree.setText(isCustomThree ? "✅⭐" : "✅已在");
                btnThree.setEnabled(false);
                btnThree.setAlpha(0.5f);
            } else {
                btnThree.setText("➕三分屏");
                btnThree.setEnabled(true);
                btnThree.setAlpha(1.0f);
            }

            if (inSeven) {
                btnSeven.setText(isCustomSeven ? "✅⭐" : "✅已在");
                btnSeven.setEnabled(false);
                btnSeven.setAlpha(0.5f);
            } else {
                btnSeven.setText("➕七分屏");
                btnSeven.setEnabled(true);
                btnSeven.setAlpha(1.0f);
            }

            StringBuilder tagText = new StringBuilder();
            if (inThree) tagText.append("[三分屏] ");
            if (inSeven) tagText.append("[七分屏]");
            if (item.isSystem && tagText.length() == 0) tagText.append("[系统]");
            tag.setText(tagText.toString());
            tag.setVisibility(tagText.length() > 0 ? View.VISIBLE : View.GONE);

            btnThree.setOnClickListener(v -> addToThreeSplit(item));
            btnSeven.setOnClickListener(v -> addToSevenSplit(item));

            return convertView;
        }
    }
}
