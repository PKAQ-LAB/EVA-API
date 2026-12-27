package org.pkaq.eva.auth.session.architecture;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对编译后的类引用验证安全核心与存储适配器的单向依赖。
 *
 * @author Codex
 * @date 2026-10-08
 */
class AuthStorageBoundaryTest {
    private static final List<String> CORE_PACKAGES = List.of(
            "authentication", "authorization", "spi", "openapi/filter", "tenant", "session/model");
    private static final Set<String> FORBIDDEN_REFERENCES = Set.of(
            "com/baomidou/", "org/apache/ibatis/", "org/pkaq/eva/mybatis/",
            "org/pkaq/eva/auth/adapter/", "org/pkaq/eva/auth/session/adapter/",
            "org/pkaq/eva/auth/user/", "org/pkaq/eva/auth/role/", "org/pkaq/eva/auth/rbac/");

    /** 核心类的实际字节码不得依赖存储实现或旧持久化模型。 */
    @Test
    void shouldKeepCoreIndependentOfStorage() throws Exception {
        List<String> violations = new ArrayList<>();
        for (String packageName : CORE_PACKAGES) {
            List<Resource> classes = classesIn(packageName);
            assertFalse(classes.isEmpty(), "安全包不能为空: " + packageName);
            for (Resource classFile : classes) {
                for (String reference : constantPool(classFile)) {
                    if ("spi".equals(packageName) && (reference.contains("org/pkaq/eva/auth/authentication/")
                            || reference.contains("org/pkaq/eva/auth/authorization/")
                            || reference.contains("org/pkaq/eva/auth/session/authentication/"))) {
                        violations.add(classFile.getDescription() + " -> " + reference);
                    }
                    for (String forbidden : FORBIDDEN_REFERENCES) {
                        if (reference.contains(forbidden)) {
                            violations.add(classFile.getDescription() + " -> " + reference);
                        }
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "安全核心引用存储实现: " + violations);
    }

    /** SPI 传输模型不得继承业务实体，也不能携带 SQL 映射注解。 */
    @Test
    void shouldKeepSnapshotsFreeOfEntities() throws Exception {
        List<Resource> models = classesIn("spi/model");
        assertFalse(models.isEmpty(), "SPI 模型不能为空");
        for (Resource model : models) {
            List<String> references = constantPool(model);
            assertFalse(references.stream().anyMatch(value -> value.contains("StdEntity")
                            || value.contains("com/baomidou/") || value.contains("org/apache/ibatis/")),
                    "SPI 模型携带持久化实体依赖: " + model.getFilename());
        }
    }

    /** 迁包后的 XML、别名与 Mapper 方法必须能在无数据库条件下装配。 */
    @Test
    void shouldResolveMovedMapperXmlAndAliases() throws Exception {
        Configuration configuration = new Configuration();
        configuration.getTypeAliasRegistry().registerAlias("authUser", Class.forName(
                "org.pkaq.eva.auth.adapter.user.entity.AuthUserEntity"));
        configuration.getTypeAliasRegistry().registerAlias("authRole", Class.forName(
                "org.pkaq.eva.auth.adapter.role.entity.AuthRoleEntity"));
        for (String resource : List.of("mapper/AuthUser.xml", "mapper/AuthRole.xml", "mapper/AuthRoleResource.xml")) {
            var resources = AuthCodes.class.getClassLoader().getResources(resource);
            assertTrue(resources.hasMoreElements(), "Mapper 资源不存在: " + resource);
            try (var input = resources.nextElement().openStream()) {
                assertFalse(resources.hasMoreElements(), "重复的 Mapper 资源: " + resource);
                new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
            }
        }
        assertTrue(configuration.hasStatement(
                "org.pkaq.eva.auth.adapter.user.mapper.AuthUserMapper.getUserAccount"));
        assertTrue(configuration.hasStatement(
                "org.pkaq.eva.auth.adapter.role.mapper.AuthRoleMapper.selectByUserId"));
    }

    /**
     * 仅扫描认证公共模块和当前协议的主产物，兼容目录和依赖 JAR，避免误扫测试类。
     */
    private List<Resource> classesIn(String packageName) throws IOException {
        URL[] locations = {
                AuthCodes.class.getProtectionDomain().getCodeSource().getLocation(),
                IAuthSessionStore.class.getProtectionDomain().getCodeSource().getLocation()
        };

        try (var loader = new URLClassLoader(locations, null)) {
            var resolver = new PathMatchingResourcePatternResolver(loader);
            String root = "classpath*:org/pkaq/eva/auth/";
            String suffix = packageName + "/**/*.class";
            List<Resource> classes = new ArrayList<>(List.of(resolver.getResources(root + suffix)));
            classes.addAll(List.of(resolver.getResources(root + "session/" + suffix)));
            return classes;
        }
    }

    private List<String> constantPool(Resource classFile) throws IOException {
        List<String> references = new ArrayList<>();
        try (DataInputStream input = new DataInputStream(classFile.getInputStream())) {
            assertTrue(0xCAFEBABE == input.readInt(), "非法字节码文件: " + classFile);
            input.readUnsignedShort();
            input.readUnsignedShort();
            int count = input.readUnsignedShort();
            for (int i = 1; i < count; i++) {
                int tag = input.readUnsignedByte();
                switch (tag) {
                    case 1 -> references.add(input.readUTF());
                    case 3, 4 -> input.skipNBytes(4);
                    case 5, 6 -> {
                        input.skipNBytes(8);
                        i++;
                    }
                    case 7, 8, 16, 19, 20 -> input.skipNBytes(2);
                    case 9, 10, 11, 12, 17, 18 -> input.skipNBytes(4);
                    case 15 -> input.skipNBytes(3);
                    default -> throw new IOException("无法识别字节码常量类型: " + tag);
                }
            }
        }
        return references;
    }
}
