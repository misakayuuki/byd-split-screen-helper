# BYD DiLink 分屏白名单管理器

比亚迪 DiLink 车机系统三分屏/七分屏白名单动态管理工具。

## 功能

- 列出所有已安装应用（含图标、名称、包名）
- 一键添加应用到三分屏白名单
- 开机自动恢复自定义白名单（无需 root）
- 实时显示当前白名单状态

## 原理

BYD DiLink 的分屏白名单存储在 `system_server` 进程的 `BydSmartMultiIviController.mPrimaryActivityList` 中，通过 `IActivityTaskManager.setSplitScreenPersistentApp(String)` Binder 接口（transaction code 115）可以动态添加包名。

调用链路：
```
App → ServiceManager.getService("activity_task")
    → IBinder.transact(115, {interfaceToken + packageName})
    → ActivityTaskManagerService.setSplitScreenPersistentApp()
    → BydSmartMultiController.setSplitScreenPersistentApp()
    → BydSmartMultiIviController.setPrimaryListApp()
    → mPrimaryActivityList.add(packageName)
```

## 限制

- 三分屏：✅ 支持动态添加
- 七分屏：⚠️ 系统未暴露独立接口（`mSecondAppList` 仅硬编码初始化）
- 持久化：通过 SharedPreferences 保存 + BOOT_COMPLETED 广播恢复
- 重启后系统会重置白名单，App 在开机后自动恢复自定义列表

## 兼容性

- 比亚迪 DiLink 5.0+（Android 14，SDK 34）
- 车型：海洋网 OCEAN 系列（Di150VCP）
- 其他 DiLink 车型理论上通用，需验证 transaction code

## 构建

```bash
# 使用 Android SDK 工具链手动编译
aapt2 compile --dir app/src/main/res -o build/compiled
aapt2 link -o build/base.apk -I android.jar --manifest AndroidManifest.xml --java gen/ *.flat
javac -source 1.8 -target 1.8 -classpath android.jar -d obj/ **/*.java
d8 --output dex/ **/*.class
# 合并 + 签名
```

## License

MIT
