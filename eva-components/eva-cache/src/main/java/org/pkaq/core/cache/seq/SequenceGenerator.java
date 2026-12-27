package org.pkaq.core.cache.seq;

import lombok.RequiredArgsConstructor;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * 按业务编码规则生成带有周期序号的流水号。
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class SequenceGenerator {
    // 公共函数只解析一次，取号函数在求值时绑定本次调用的租户。
    private static final MethodHandle PREFIX;
    private static final MethodHandle DATE;
    private static final MethodHandle SEQ;

    static {
        var lookup = MethodHandles.lookup();
        var textFunction = MethodType.methodType(String.class, String.class);
        var sequenceFunction = MethodType.methodType(String.class, int.class, int.class, String.class);
        try {
            PREFIX = lookup.findStatic(RuleFunction.class, "prefix", textFunction);
            DATE = lookup.findStatic(RuleFunction.class, "date", textFunction);
            SEQ = lookup.findVirtual(RuleFunction.class, "seq", sequenceFunction);
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    // 流水号序列存储
    private final SequenceRepository sequenceRepository;

    // 流水号规则表达式解析器
    private final ExpressionParser parser = new SpelExpressionParser();

    /**
     * 生成业务流水号。
     * 按可信的 SpEL 配置拼接前缀、日期和序号，兼容旧规则中的 #s 调用。
     * 例如 {@code #prefix('ORD') + '-' + #date('yyMM') + '-' + #seq(1,5,'MONTHLY')}。
     * #seq 参数依次为起始值、最小位数、周期。日用 D 或 DAILY，月用 M 或 MONTHLY，
     * 年用 Y、YEARLY 或 YY。同一租户同一周期共用计数，起始值在周期内应保持一致。
     */
    public String generateSeqNum(String tenantId, String rule) {
        var context = new StandardEvaluationContext();
        var functions = new RuleFunction(tenantId, sequenceRepository);
        context.setVariable("s", functions);
        context.registerFunction("prefix", PREFIX);
        context.registerFunction("date", DATE);
        context.registerFunction("seq", SEQ.bindTo(functions));

        return parser.parseExpression(rule).getValue(context, String.class);
    }
}
