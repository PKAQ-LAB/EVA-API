package org.pkaq.eva.mybatis.enums;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedTypes;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.DelEnumm;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.exception.BizException;

/**
 * 通用枚举处理器
 * 自动将数据库中的 code ↔ 枚举对象 映射
 */
@MappedTypes({FrozenEnumm.class, DelEnumm.class})
public class UniversalEnumTypeHandler<E extends Enum<E> & BaseEnum<?>> extends BaseTypeHandler<E> {

    // 需要进行数据库值转换的枚举类型
    private Class<E> type;

    /**
     * ⚠️ 必须要有无参构造，MyBatis 会通过反射调用这个构造函数
     * 采用字段声明中的初始值创建实例。
     */
    public UniversalEnumTypeHandler() {
    }

    /**
     * MyBatis 也可能通过有参构造来传递枚举类型
     * 通过构造参数设置type，供实例后续使用。
     */
    public UniversalEnumTypeHandler(Class<E> type) {
        this.type = type;
    }

    /**
     * 设置非空值参数。
     * 将枚举的业务编码绑定到预编译语句参数。
     */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setObject(i, parameter.getCode());
    }

    /**
     * 读取可为空的枚举结果。
     * 从数据库结果中读取编码，允许字段值为空。
     */
    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
        Object code = rs.getObject(columnName);
        return code == null ? null : codeOf(code);
    }

    /**
     * 读取可为空的枚举结果。
     * 从数据库结果中读取编码，允许字段值为空。
     */
    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        Object code = rs.getObject(columnIndex);
        return code == null ? null : codeOf(code);
    }

    /**
     * 读取可为空的枚举结果。
     * 从数据库结果中读取编码，允许字段值为空。
     */
    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        Object code = cs.getObject(columnIndex);
        return code == null ? null : codeOf(code);
    }

    /**
     * 编码转换。
     * 提取枚举定义的持久化编码。
     */
    private E codeOf(Object code) {
        // 没有目标枚举类型时无法解释数据库编码
        if (type == null) {
            // MyBatis 3.5.9+ 会通过有参构造传递 type，不会走这里
            throw new BizException(CommonCodes.SERVER_ERROR_ENUM_NOTINIT);
        }

        // 逐个检查目标枚举声明的业务编码
        for (E e : type.getEnumConstants()) {
            // 统一比较文本形式的编码，避免依赖枚举序号
            if (String.valueOf(((BaseEnum<?>) e).getCode()).equals(String.valueOf(code))) {
                return e;
            }
        }
        throw new BizException(CommonCodes.SERVER_ERROR_ENUM_404);
    }
}
