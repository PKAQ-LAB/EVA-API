package org.pkaq.eva.booter.sys.dict.service;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.dict.service.DictSnapshot;
import org.pkaq.eva.sys.dict.service.DictSourceException;
import org.pkaq.eva.sys.module.service.AuthorizedMenuService;
import org.pkaq.eva.sys.version.ClientVersionAdvice;
import org.pkaq.eva.sys.version.ClientVersionStore;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 真实MVC、安全过滤链与统一Advice的条件字典响应，不启动业务服务或连接外部数据源。
 * @author PKAQ
 * @date 2026-11-01
 */
public abstract class DictSyncHttpTest {
    /** 验证普通业务响应与快照响应走不同的版本读取路径。 */
    @RestController
    static class BusinessProbe {
        @GetMapping("/auth/version-probe")
        Map<String, Boolean> read() {
            return Map.of("ready", true);
        }
    }

    private void registerVersions(AnnotationConfigWebApplicationContext context) {
        ClientVersionStore versions = mock(ClientVersionStore.class);
        when(versions.getVersion(0L)).thenReturn("12.35.8");
        context.addBeanFactoryPostProcessor(factory -> factory.registerSingleton("versions", versions));
        context.register(beanConfiguration(), ClientVersionAdvice.class, BusinessProbe.class);
    }

    protected abstract Class<?> beanConfiguration();

    protected abstract void authenticate(AnnotationConfigWebApplicationContext context);

    @Test
    protected void menuBootstrapReportsIndependentCurrentFlagsOnlyOnSuccess() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "toggle-test", Map.of("project.version", "toggle-test")));
            context.getEnvironment().addActiveProfile("dict-sync-test");
            registerVersions(context);
            context.refresh();
            authenticate(context);
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            AuthConfig config = context.getBean(AuthConfig.class);
            AuthorizedMenuService menus = context.getBean(AuthorizedMenuService.class);
            mvc.perform(get("/auth/version-probe"))
                    .andExpect(header().string("X-EVA-Version", "12.35.8"))
                    .andExpect(header().string("version", "toggle-test"))
                    .andExpect(jsonPath("ready").value(true));
            when(menus.fetchCurrentMenus()).thenReturn(java.util.List.of());
            for (boolean resourceEnabled : new boolean[]{true, false}) {
                for (boolean dataEnabled : new boolean[]{true, false}) {
                    config.getResourcePermission().setEnable(resourceEnabled);
                    config.getDataPermission().setEnable(dataEnabled);
                    mvc.perform(get("/auth/fetchMenus"))
                            .andExpect(status().isOk()).andExpect(jsonPath("success").value(true))
                            .andExpect(header().string("X-EVA-Version", "12.35.8"))
                            .andExpect(jsonPath("resourcePermissionEnabled").value(resourceEnabled))
                            .andExpect(jsonPath("dataPermissionEnabled").value(dataEnabled));
                }
            }
            doThrow(new IllegalStateException("synthetic menu failure")).when(menus).fetchCurrentMenus();
            mvc.perform(get("/auth/fetchMenus")).andExpect(jsonPath("success").value(false))
                    .andExpect(jsonPath("resourcePermissionEnabled").doesNotExist())
                    .andExpect(jsonPath("dataPermissionEnabled").doesNotExist());
        }
    }

    @Test
    protected void conditionalResponsesKeepAuthenticationAndErrorBoundaries() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "sync-test", Map.of("project.version", "sync-test")));
            context.getEnvironment().addActiveProfile("dict-sync-test");
            registerVersions(context);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            DictService service = context.getBean(DictService.class);
            String etag = "W/\"dict-v1-abc\"";
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.IF_NONE_MATCH, etag))
                    .andExpect(jsonPath("success").value(false)).andExpect(header().doesNotExist(HttpHeaders.ETAG));
            verifyNoInteractions(service, context.getBean(ClientVersionStore.class));
            authenticate(context);
            when(service.snapshot()).thenAnswer(call -> {
                assertTrue(UserContext.currentOrNull().getUserId() == 7L);
                return new DictSnapshot(etag, Map.of("DATA_SCOPE", Map.of("0006", "指定岗位")));
            });
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.ORIGIN, "https://example.test"))
                    .andExpect(status().isOk()).andExpect(jsonPath("success").value(true))
                    .andExpect(jsonPath("data.DATA_SCOPE.0006").value("指定岗位"))
                    .andExpect(header().string("X-EVA-Version", "12.35.8"))
                    .andExpect(header().string(HttpHeaders.ETAG, etag))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                            org.hamcrest.Matchers.containsString("ETag")))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                            org.hamcrest.Matchers.containsString("X-EVA-Version")))
                    .andExpect(result -> {
                        String vary = String.join(",", result.getResponse().getHeaders(HttpHeaders.VARY));
                        assertTrue(vary.contains("Origin") && vary.contains("Authorization")
                                && vary.contains("Cookie"));
                    });
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.IF_NONE_MATCH, etag))
                    .andExpect(status().isNotModified()).andExpect(content().string(""))
                    .andExpect(header().string("X-EVA-Version", "12.35.8"))
                    .andExpect(header().string(HttpHeaders.ETAG, etag))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"));
            doThrow(new DictSourceException()).when(service).snapshot();
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.IF_NONE_MATCH, etag))
                    .andExpect(status().isConflict()).andExpect(jsonPath("success").value(false))
                    .andExpect(jsonPath("code").value("0x00303-00002"))
                    .andExpect(jsonPath("message").value("无法加载选项列表，请联系管理员"))
                    .andExpect(header().doesNotExist(HttpHeaders.ETAG));
            doThrow(new DataAccessResourceFailureException("synthetic unavailable")).when(service).snapshot();
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.IF_NONE_MATCH, etag))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("success").value(false))
                    .andExpect(header().doesNotExist(HttpHeaders.ETAG));
            AccountSnapshot frozen = new AccountSnapshot();
            frozen.setFrozen(FrozenEnumm.FROZEN);
            when(context.getBean(IAccountQuery.class).getAccountState(7L)).thenReturn(frozen);
            mvc.perform(get("/auth/fetchDicts").header(HttpHeaders.IF_NONE_MATCH, etag))
                    .andExpect(jsonPath("success").value(false)).andExpect(header().doesNotExist(HttpHeaders.ETAG));
            mvc.perform(options("/auth/fetchDicts").header(HttpHeaders.ORIGIN, "https://example.test")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "If-None-Match"))
                    .andExpect(status().isOk());
            assertNull(UserContext.currentOrNull());
        }
    }
}
