package org.pkaq.core.util;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;

/**
 * 获取当前主机的网卡地址，用于设备身份校验。
 */
public class NetUtils {

    /**
     * 获取指定 IP 对应的网卡 MAC 地址
     * 用网络地址查找网卡，将硬件地址的字节转换为文本。
     *
     * @param inetAddress IP 地址
     * @return MAC 地址字符串，例如 "00-1A-2B-3C-4D-5E"，无法获取返回 null
     */
    public static String getMacAddress(InetAddress inetAddress) {
        // 没有可解析的本机地址时停止查找
        if (inetAddress == null) return null;
        try {
            NetworkInterface network = NetworkInterface.getByInetAddress(inetAddress);

            // 当前地址未关联网络接口时不读取硬件地址
            if (network == null) return null;

            byte[] macBytes = network.getHardwareAddress();

            // 没有硬件地址时不生成设备标识
            if (macBytes == null || macBytes.length == 0) return null;

            StringBuilder sb = new StringBuilder();

            // 逐字节格式化网络接口的硬件地址
            for (int i = 0; i < macBytes.length; i++) {
                sb.append(String.format("%02X%s", macBytes[i], (i < macBytes.length - 1) ? "-" : ""));
            }
            return sb.toString();
        } catch (SocketException e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * 启动应用。
     * 调用网络接口查询逻辑以便本机诊断。
     */
    public static void main(String[] args) throws UnknownHostException {
        InetAddress local = InetAddress.getLocalHost();
        String mac = getMacAddress(local);
        System.out.println("MAC 地址: " + mac);
    }
}
