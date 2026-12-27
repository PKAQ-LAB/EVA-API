package org.pkaq.eva.web.properties;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * 客户端信息采集配置。
 *
 * @author PKAQ
 */
@Data
public class ClientInfoProperties {

    // 允许提供转发IP请求头的可信代理IP或CIDR
    private List<String> trustedProxies = new ArrayList<>();

}
