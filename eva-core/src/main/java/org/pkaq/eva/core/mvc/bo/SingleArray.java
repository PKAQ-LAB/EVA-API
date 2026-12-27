package org.pkaq.eva.core.mvc.bo;

import java.io.Serializable;
import java.util.Set;
import lombok.Data;

/**
 * 用于接收数组参数的虚拟对象
 *
 * @author S.PKAQ
 */
@Data
public class SingleArray<T> implements Serializable {
    // 请求传入的参数
    private Set<T> param;
}
