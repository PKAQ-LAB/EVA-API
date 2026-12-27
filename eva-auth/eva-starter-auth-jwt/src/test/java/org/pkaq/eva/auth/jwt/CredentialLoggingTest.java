package org.pkaq.eva.auth.jwt;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.jwt.authentication.vo.LoginSuccessVo;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.advice.WebLogAdvice;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.web.bind.annotation.RestController;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 以合成标记检查响应工厂、控制器和异常日志。 */
class CredentialLoggingTest {
    private static final String MARKER = "synthetic-log-marker-only";

    @Test
    void responseBodiesArgumentsAndExceptionMessagesStayOutOfLogs() {
        Logger advice = (Logger) LoggerFactory.getLogger(WebLogAdvice.class);
        Logger response = (Logger) LoggerFactory.getLogger(Response.class);
        Level previousAdviceLevel = advice.getLevel();
        Level previousResponseLevel = response.getLevel();
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        advice.addAppender(events);
        response.addAppender(events);
        advice.setLevel(Level.DEBUG);
        response.setLevel(Level.DEBUG);
        try {
            var factory = new AspectJProxyFactory(new FixtureController());
            factory.addAspect(WebLogAdvice.class);
            FixtureController controller = factory.getProxy();
            var reply = controller.issue(MARKER);
            assertTrue(reply.getData().containsValue(MARKER));
            assertFalse(reply.toString().contains(MARKER));
            assertThrows(IllegalArgumentException.class, () -> controller.fail(MARKER));
            assertTrue(events.list.stream().anyMatch(event -> event.getLevel() == Level.DEBUG));
            assertTrue(events.list.stream().anyMatch(event -> event.getLevel() == Level.ERROR));
            for (var event : events.list) {
                assertFalse(event.getFormattedMessage().contains(MARKER));
                if (event.getThrowableProxy() != null) {
                    assertFalse(ThrowableProxyUtil.asString(event.getThrowableProxy()).contains(MARKER));
                }
            }
        } finally {
            advice.detachAppender(events);
            response.detachAppender(events);
            advice.setLevel(previousAdviceLevel);
            response.setLevel(previousResponseLevel);
            events.stop();
        }
    }

    @Test
    void nativeLoginPairHasNoPrintableSecrets() {
        var login = new LoginSuccessVo();
        login.setAccessToken(MARKER);
        login.setRefreshToken(MARKER);
        assertFalse(login.toString().contains(MARKER));
    }

    @RestController
    static class FixtureController {
        public Response<Map<String, String>> issue(String marker) {
            var pair = Map.of("access_token", marker, "refresh_token", marker);
            Response.success(pair, CommonCodes.OPERATE_SUCCESS, marker);
            return Response.success(pair);
        }

        public void fail(String marker) {
            Response.failure(CommonCodes.SERVER_ERROR, marker, marker);
            throw new IllegalArgumentException(marker);
        }
    }
}
