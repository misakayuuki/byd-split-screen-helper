package com.yg.splitscreen;

import android.os.IBinder;
import android.os.Parcel;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class SplitScreenHelper {

    private static final int TXN_GET_LIST = 109;
    private static final int TXN_SET_APP = 115;
    private static final String INTERFACE = "android.app.IActivityTaskManager";

    static {
        // 绕过 Android 隐藏 API 限制
        try {
            Method forName = Class.class.getDeclaredMethod("forName", String.class);
            Method getDeclaredMethod = Class.class.getDeclaredMethod("getDeclaredMethod", String.class, Class[].class);
            Class<?> vmRuntimeClass = (Class<?>) forName.invoke(null, "dalvik.system.VMRuntime");
            Method getRuntime = (Method) getDeclaredMethod.invoke(vmRuntimeClass, "getRuntime", null);
            Method setHiddenApiExemptions = (Method) getDeclaredMethod.invoke(vmRuntimeClass, "setHiddenApiExemptions", new Class[]{String[].class});
            Object vmRuntime = getRuntime.invoke(null);
            setHiddenApiExemptions.invoke(vmRuntime, new Object[]{new String[]{"L"}});
        } catch (Exception e) {
            // ignore
        }
    }

    private static IBinder getActivityTaskBinder() {
        try {
            Class<?> smClass = Class.forName("android.os.ServiceManager");
            Method getService = smClass.getMethod("getService", String.class);
            return (IBinder) getService.invoke(null, "activity_task");
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 读取分屏白名单
     * @param areaId 1=三分屏, 2=七分屏
     */
    public static List<String> getSplitScreenList(int areaId) {
        // 先尝试 Binder 直接调用
        List<String> result = getSplitScreenListViaBinder(areaId);
        if (!result.isEmpty()) return result;
        // 失败则用 service call 命令
        return getSplitScreenListViaCmd(areaId);
    }

    private static List<String> getSplitScreenListViaBinder(int areaId) {
        List<String> result = new ArrayList<>();
        IBinder binder = getActivityTaskBinder();
        if (binder == null) return result;

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(INTERFACE);
            data.writeInt(areaId);
            binder.transact(TXN_GET_LIST, data, reply, 0);
            reply.readException();
            reply.readStringList(result);
        } catch (Exception e) {
            // ignore
        } finally {
            data.recycle();
            reply.recycle();
        }
        return result;
    }

    /**
     * 添加应用到三分屏
     */
    public static boolean addToThreeSplit(String packageName) {
        // 先尝试 Binder
        if (addToThreeSplitViaBinder(packageName)) return true;
        // 失败则用 service call 命令
        return addToThreeSplitViaCmd(packageName);
    }

    private static boolean addToThreeSplitViaBinder(String packageName) {
        IBinder binder = getActivityTaskBinder();
        if (binder == null) return false;

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(INTERFACE);
            data.writeString(packageName);
            binder.transact(TXN_SET_APP, data, reply, 0);
            reply.readException();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    // ===== service call 命令方式 =====

    private static List<String> getSplitScreenListViaCmd(int areaId) {
        List<String> result = new ArrayList<>();
        try {
            String cmd = String.format("service call activity_task %d i32 %d", TXN_GET_LIST, areaId);
            String output = execCommand(cmd);
            if (output != null && !output.isEmpty()) {
                result = parseParcelHex(output);
            }
        } catch (Exception e) {
            // ignore
        }
        return result;
    }

    private static boolean addToThreeSplitViaCmd(String packageName) {
        try {
            String cmd = String.format("service call activity_task %d s16 \"%s\"", TXN_SET_APP, packageName);
            String output = execCommand(cmd);
            return output != null && output.contains("Result: Parcel");
        } catch (Exception e) {
            return false;
        }
    }

    private static String execCommand(String cmd) {
        StringBuilder sb = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            BufferedReader errReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            while ((line = errReader.readLine()) != null) {
                sb.append("ERR:").append(line).append("\n");
            }
            process.waitFor();
        } catch (Exception e) {
            sb.append("EXCEPTION:").append(e.getMessage());
        }
        return sb.toString().trim();
    }

    private static List<String> parseParcelHex(String output) {
        List<String> result = new ArrayList<>();
        try {
            StringBuilder hexStr = new StringBuilder();
            String[] lines = output.split("\n");
            for (String line : lines) {
                if (!line.contains("0x")) continue;
                int quoteIdx = line.indexOf("'");
                String hexPart = quoteIdx > 0 ? line.substring(0, quoteIdx).trim() : line.trim();
                String[] parts = hexPart.split("\\s+");
                if (parts.length < 2) continue;
                for (int i = 1; i < parts.length; i++) {
                    String w = parts[i].trim();
                    if (w.matches("[0-9a-fA-F]{8}")) {
                        hexStr.append(w.substring(6, 8));
                        hexStr.append(w.substring(4, 6));
                        hexStr.append(w.substring(2, 4));
                        hexStr.append(w.substring(0, 2));
                    }
                }
            }

            if (hexStr.length() == 0) return result;

            byte[] data = hexToBytes(hexStr.toString());
            int pos = 4;
            if (data.length < pos + 4) return result;

            int count = readInt32LE(data, pos);
            pos += 4;

            for (int i = 0; i < count && pos + 4 <= data.length; i++) {
                int slen = readInt32LE(data, pos);
                pos += 4;
                if (slen <= 0 || slen > 512) break;
                int totalBytes = (slen + 1) * 2;
                int padded = ((totalBytes + 3) / 4) * 4;
                if (pos + slen * 2 > data.length) break;
                String s = new String(data, pos, slen * 2, "UTF-16LE");
                result.add(s);
                pos += padded;
            }
        } catch (Exception e) {
            // ignore
        }
        return result;
    }

    private static int readInt32LE(byte[] data, int offset) {
        return (data[offset] & 0xFF) |
               ((data[offset + 1] & 0xFF) << 8) |
               ((data[offset + 2] & 0xFF) << 16) |
               ((data[offset + 3] & 0xFF) << 24);
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}
