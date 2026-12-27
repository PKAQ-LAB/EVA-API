package org.pkaq.eva.core.util;

import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Enumeration;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;

/**
 * 用时间、节点和序号生成分布式唯一标识。
 * Distributed Sequence Generator.
 * Inspired by Twitter snowflake: https://github.com/twitter/snowflake/tree/snowflake-2010
 * <p>
 * This class should be used as a Singleton.
 * Make sure that you create and reuse a Single instance of Snowflake per node in your distributed system cluster.
 */
public class Snowflake {
    private static final int UNUSED_BITS = 1; // Sign bit, Unused (always set to 0)
    private static final int EPOCH_BITS = 41;
    private static final int NODE_ID_BITS = 10;
    private static final int SEQUENCE_BITS = 12;

    private static final long maxNodeId = (1L << NODE_ID_BITS) - 1;
    private static final long maxSequence = (1L << SEQUENCE_BITS) - 1;

    // Custom Epoch (January 1, 2015 Midnight UTC = 2015-01-01T00:00:00Z)
    private static final long DEFAULT_CUSTOM_EPOCH = 1420070400000L;

    // 分布式 ID 生成节点编号
    private final long nodeId;

    // 分布式 ID 的起始时间戳
    private final long customEpoch;

    // 上次生成 ID 的时间戳
    private volatile long lastTimestamp = -1L;

    // 同一毫秒内的递增序号
    private volatile long sequence = 0L;

    // Create Snowflake with a nodeId and custom epoch
    /**
     * 初始化雪花编号。
     * 通过构造参数设置nodeId、customEpoch，供实例后续使用。
     */
    public Snowflake(long nodeId, long customEpoch) {
        // 节点编号必须落在分配的位宽范围内
        if (nodeId < 0 || nodeId > maxNodeId) {
            throw new BizException(CommonCodes.SERVER_ERROR_IDGET_LREM,
                    new IllegalArgumentException("节点编号超出有效范围 0 至 " + maxNodeId), 0, maxNodeId);
        }
        this.nodeId = nodeId;
        this.customEpoch = customEpoch;
    }

    // Create Snowflake with a nodeId
    /**
     * 初始化雪花编号。
     * 按构造参数初始化雪花编号的实例状态。
     */
    public Snowflake(long nodeId) {
        this(nodeId, DEFAULT_CUSTOM_EPOCH);
    }

    // Let Snowflake generate a nodeId
    /**
     * 初始化雪花编号。
     * 通过构造参数设置nodeId、customEpoch，供实例后续使用。
     */
    public Snowflake() {
        this.nodeId = createNodeId();
        this.customEpoch = DEFAULT_CUSTOM_EPOCH;
    }

    /**
     * 下一个编号。
     * 组合当前时间、节点标识和同毫秒内的序号。
     */
    public synchronized long nextId() {
        long currentTimestamp = timestamp();

        // 检测时钟回拨，防止生成已使用过的编号
        if (currentTimestamp < lastTimestamp) {
            throw new BizException(CommonCodes.SERVER_ERROR_IDGET_ISC,
                    new IllegalStateException("服务器时间回拨 " + (lastTimestamp - currentTimestamp) + " 毫秒，暂停生成编号"));
        }

        // 同一毫秒的请求用递增序号区分
        if (currentTimestamp == lastTimestamp) {
            sequence = (sequence + 1) & maxSequence;

            // 序号耗尽后等待下一个时间片以免重复
            if (sequence == 0) {
                // Sequence Exhausted, wait till next millisecond.
                currentTimestamp = waitNextMillis(currentTimestamp);
            }
        } else {
            // reset sequence to start with zero for the next millisecond
            sequence = 0;
        }

        lastTimestamp = currentTimestamp;

        long id = currentTimestamp << (NODE_ID_BITS + SEQUENCE_BITS)
                | (nodeId << SEQUENCE_BITS)
                | sequence;

        return id;
    }


    // Get current timestamp in milliseconds, adjust for the custom epoch.
    /**
     * 读取编号生成时间。
     * 取当前时钟的毫秒值作为编号的时间来源。
     */
    private long timestamp() {
        return Instant.now().toEpochMilli() - customEpoch;
    }

    // Block and wait till next millisecond
    /**
     * 等待下一个毫秒。
     * 在同毫秒序号用尽时等待时钟进入下一毫秒。
     */
    private long waitNextMillis(long currentTimestamp) {
        // 等系统时间越过上一批编号的毫秒边界
        while (currentTimestamp == lastTimestamp) {
            currentTimestamp = timestamp();
        }
        return currentTimestamp;
    }

    /**
     * 创建节点编号。
     * 为当前节点计算分布式编号使用的机器标识。
     */
    private long createNodeId() {
        long nodeId;
        try {
            StringBuilder sb = new StringBuilder();
            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();

            // 遍历本机网卡以收集节点标识的来源
            while (networkInterfaces.hasMoreElements()) {
                NetworkInterface networkInterface = networkInterfaces.nextElement();
                byte[] mac = networkInterface.getHardwareAddress();

                // 只使用具备硬件地址的接口
                if (mac != null) {
                    // 依次把硬件地址的各字节纳入节点编号计算
                    for (byte macPort : mac) {
                        sb.append(String.format("%02X", macPort));
                    }
                }
            }
            nodeId = sb.toString().hashCode();
        } catch (Exception ex) {
            nodeId = (new SecureRandom().nextInt());
        }
        nodeId = nodeId & maxNodeId;
        return nodeId;
    }

    /**
     * 拆解分布式编号。
     * 按位提取编号携带的时间、节点和序列信息。
     */
    public long[] parse(long id) {
        long maskNodeId = ((1L << NODE_ID_BITS) - 1) << SEQUENCE_BITS;
        long maskSequence = (1L << SEQUENCE_BITS) - 1;

        long timestamp = (id >> (NODE_ID_BITS + SEQUENCE_BITS)) + customEpoch;
        long nodeId = (id & maskNodeId) >> SEQUENCE_BITS;
        long sequence = id & maskSequence;

        return new long[]{timestamp, nodeId, sequence};
    }

    /**
     * 展示编号的组成信息。
     * 将解析出的编号信息拼成便于定位的字符串。
     */
    @Override
    public String toString() {
        return "Snowflake Settings [EPOCH_BITS=" + EPOCH_BITS + ", NODE_ID_BITS=" + NODE_ID_BITS
                + ", SEQUENCE_BITS=" + SEQUENCE_BITS + ", CUSTOM_EPOCH=" + customEpoch
                + ", NodeId=" + nodeId + "]";
    }
}