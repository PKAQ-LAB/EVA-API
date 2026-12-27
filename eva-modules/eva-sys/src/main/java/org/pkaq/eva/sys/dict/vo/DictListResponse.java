package org.pkaq.eva.sys.dict.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Getter;
import org.pkaq.eva.core.mvc.vo.Response;

/**
 * 字典管理列表的当前请求维护能力，不改变通用响应。
 * @author PKAQ
 * @date 2026-10-31
 */
public final class DictListResponse extends Response<List<DictViewVo>> {
    // 当前身份是否允许维护业务字典
    @Getter
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final boolean businessWritable;

    /**
     * 构建字典管理列表响应。
     * 在原有列表结果上附加业务字典写入资格。
     */
    private DictListResponse(boolean businessWritable) {
        this.businessWritable = businessWritable;
    }

    /**
     * 保留原成功响应全部业务字段，能力位即使false也显式输出。
     * 保留统一响应字段并传递当前用户的维护能力。
     */
    public static DictListResponse fromSuccess(Response<List<DictViewVo>> original, boolean writable) {
        // 只有成功的字典查询才能附加业务写入标志
        if (original == null || !original.isSuccess()) {
            throw new IllegalArgumentException("只允许成功字典响应附加维护能力");
        }
        DictListResponse response = new DictListResponse(writable);
        response.setSuccess(original.isSuccess());
        response.setCode(original.getCode());
        response.setMessage(original.getMessage());
        response.setMtype(original.getMtype());
        response.setArgs(original.getArgs());
        response.setData(original.getData());
        return response;
    }
}
