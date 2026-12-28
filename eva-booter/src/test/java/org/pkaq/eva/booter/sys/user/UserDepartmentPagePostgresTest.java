package org.pkaq.eva.booter.sys.user;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.List;
import javax.sql.DataSource;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.config.MybatisPlusConfig;
import org.pkaq.eva.mybatis.util.PageResult;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.pkaq.eva.sys.role.entity.RoleEntity;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 验证用户管理分页中的部门下钻。
 * 通过隔离 PostgreSQL 核对部门路径、账号数据范围、筛选条件和分页总数。
 */
class UserDepartmentPagePostgresTest {
    /**
     * 验证实际部门选择与其他筛选组合。
     * 根部门返回自身和多层后代，空选择和角色选人继续按原语义处理。
     */
    @Test
    void includesDepartmentTreeInUserPage() throws Exception {
        try (var postgres = EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1")
                .setPort(0).start()) {
            DataSource source = postgres.getPostgresDatabase();
            JdbcTemplate database = new JdbcTemplate(source);
            seedRecords(database);
            SqlSessionFactory factory = createSessionFactory(source);

            try (var session = factory.openSession()) {
                UserMapper mapper = session.getMapper(UserMapper.class);
                UserQueryBo root = selectDepartment(10L);
                assertPage(mapper, root, List.of(13L, 12L, 3L, 2L, 1L));
                assertPage(mapper, selectDepartment(11L), List.of(13L, 12L, 3L, 2L));
                assertPage(mapper, selectDepartment(12L), List.of(12L, 3L));
                assertPage(mapper, selectDepartment(110L), List.of(4L));
                assertPage(mapper, selectDepartment(20L), List.of(10L, 9L));
                assertPage(mapper, selectDepartment(22L), List.of());
                assertPage(mapper, selectDepartment(24L), List.of(14L));
                assertPage(mapper, selectDepartment(99L), List.of());
                assertPage(mapper, selectDepartment(-1L), List.of());

                List<Long> unfiltered = List.of(14L, 13L, 12L, 11L, 10L, 9L, 8L, 6L, 5L, 4L, 3L, 2L, 1L);
                assertPage(mapper, selectDepartment(0L), unfiltered);
                assertPage(mapper, selectDepartment(null), unfiltered);
                assertPage(mapper, null, unfiltered);
                assertEquals(List.of(1L), userIds(mapper.selectManagedList(root, List.of())));

                root.setName("下级");
                PageResult<UserEntity> secondPage = mapper.selectManagedPage(new PageResult<>(2, 1), root,
                        List.of(101L, 102L));
                assertEquals(2L, secondPage.getTotal());
                assertEquals(List.of(2L), userIds(secondPage.getRecords()));

                // 迁移部门后，新的祖先路径应立即用于筛选。
                database.update("UPDATE SYS_ORGANIZATION SET PATH = '/110/11' WHERE ID = 11");
                database.update("UPDATE SYS_ORGANIZATION SET PATH = '/110/11/12' WHERE ID = 12");
                session.clearCache();
                assertPage(mapper, selectDepartment(10L), List.of(1L));
                assertPage(mapper, selectDepartment(110L), List.of(13L, 12L, 4L, 3L, 2L));
            }
        }
    }

    /**
     * 验证部门筛选与现有数据权限同时生效。
     * 有权限的根节点仍只能返回范围内的账号及部门，子节点可独立选择。
     */
    @Test
    void intersectsDepartmentTreeWithDataPermissions() throws Exception {
        try (var postgres = EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1")
                .setPort(0).start()) {
            DataSource source = postgres.getPostgresDatabase();
            seedRecords(new JdbcTemplate(source));
            SqlSessionFactory factory = createSessionFactory(source);

            UserContext.runWith(withCreatorScope(7L), () -> {
                try (var session = factory.openSession()) {
                    UserMapper mapper = session.getMapper(UserMapper.class);
                    assertPage(mapper, selectDepartment(10L), List.of(3L, 1L));
                    assertPage(mapper, selectDepartment(12L), List.of(3L));
                    assertPage(mapper, selectDepartment(11L), List.of());
                }
            });
            UserContext.runWith(withCreatorScope(8L), () -> {
                try (var session = factory.openSession()) {
                    UserMapper mapper = session.getMapper(UserMapper.class);
                    assertPage(mapper, selectDepartment(10L), List.of());
                    assertPage(mapper, selectDepartment(11L), List.of(2L));
                }
            });
            UserContext.runWith(new CurrentUser().setUserId(7L).setDeptId(10L), () -> {
                try (var session = factory.openSession()) {
                    assertPage(session.getMapper(UserMapper.class), selectDepartment(10L), List.of());
                }
            });
        }
    }

    /**
     * 写入部门与用户测试数据。
     * 构造不同创建人、层级、删除状态和岗位关联，时间顺序与账号编号一致。
     */
    private static void seedRecords(JdbcTemplate database) {
        database.execute("""
                CREATE TABLE SYS_ORGANIZATION (
                    ID BIGINT PRIMARY KEY, PATH TEXT, DELETED BIGINT, CREATE_ID BIGINT, MODIFY_ID BIGINT
                )
                """);
        database.execute("""
                CREATE TABLE SYS_ACCOUNT (
                    ID BIGINT PRIMARY KEY, DELETED BIGINT, UTC_MODIFY TIMESTAMP, CREATE_ID BIGINT, MODIFY_ID BIGINT
                )
                """);
        database.execute("""
                CREATE TABLE SYS_ACCOUNT_PROFILE (
                    ACCOUNT_ID BIGINT PRIMARY KEY, CODE TEXT, NAME TEXT, DEPT_ID BIGINT
                )
                """);
        database.execute("CREATE TABLE SYS_POSTUSER_REF (USER_ID BIGINT, POST_ID BIGINT)");
        database.update("""
                INSERT INTO SYS_ORGANIZATION VALUES
                    (10, '/10', 0, 7, NULL), (11, '/10/11', 0, 8, NULL), (12, '/10/11/12', NULL, 7, NULL),
                    (13, '/10/13', 1, 7, NULL), (110, '/110', 0, 7, NULL), (20, NULL, 0, 7, NULL),
                    (21, '/20/21', 0, 7, NULL), (22, '/22', 1, 7, NULL), (23, '/22/23', 0, 7, NULL),
                    (24, '', 0, 7, NULL)
                """);
        database.update("""
                INSERT INTO SYS_ACCOUNT
                SELECT ID, CASE WHEN ID = 7 THEN 1 ELSE 0 END, TIMESTAMP '2026-01-01' + ID * INTERVAL '1 second',
                    CASE WHEN ID IN (2, 12) THEN 8 ELSE 7 END, NULL
                FROM GENERATE_SERIES(1, 14) ID
                """);
        database.update("""
                INSERT INTO SYS_ACCOUNT_PROFILE (ACCOUNT_ID, NAME, DEPT_ID) VALUES
                    (1, '根部门', 10), (2, '下级部门', 11), (3, '下级部门孙节点', 12), (4, '其他根部门', 110),
                    (6, '部门已删除', 13), (7, '账号已删除', 12), (8, '部门已不存在', 99), (9, '根路径为空', 20),
                    (10, '部门有路径', 21), (11, '根部门已删除', 23), (12, '账号不可见', 12), (13, '部门不可见', 11),
                    (14, '路径为空字符串', 24)
                """);
        database.update("INSERT INTO SYS_POSTUSER_REF VALUES (1, 101), (2, 101), (3, 101), (3, 102), (12, 109)");
    }

    /**
     * 创建独立的 Mapper 测试会话工厂。
     * 加载实际用户查询和生产使用的数据权限及分页拦截器。
     */
    private static SqlSessionFactory createSessionFactory(DataSource source) throws Exception {
        EvaConfig config = new EvaConfig();
        config.getDataPermission().setEnable(true);
        MybatisConfiguration mybatis = new MybatisConfiguration();
        mybatis.setEnvironment(new Environment("user-department-page", new JdbcTransactionFactory(), source));
        mybatis.setMapUnderscoreToCamelCase(true);
        mybatis.addInterceptor(new MybatisPlusConfig(config).mybatisPlusInterceptor());
        mybatis.getTypeAliasRegistry().registerAlias("user", UserEntity.class);
        mybatis.getTypeAliasRegistry().registerAlias("role", RoleEntity.class);
        mybatis.getTypeAliasRegistry().registerAlias("module", ModuleEntity.class);
        String resource = "mapper/User.xml";
        try (var input = UserDepartmentPagePostgresTest.class.getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, mybatis, resource, mybatis.getSqlFragments()).parse();
        }
        return new MybatisSqlSessionFactoryBuilder().build(mybatis);
    }

    /**
     * 创建按创建人授权的测试身份。
     * 用于区分组织可见性和人员可见性。
     */
    private static CurrentUser withCreatorScope(long userId) {
        return new CurrentUser().setUserId(userId).setDeptId(10L)
                .setDataScopes(List.of(new CurrentUser.DataScope("0007", List.of())));
    }

    /**
     * 构造部门查询参数。
     * 保留空值与零值以验证未选中实际组织的请求。
     */
    private static UserQueryBo selectDepartment(Long deptId) {
        UserQueryBo query = new UserQueryBo();
        query.setDeptId(deptId);
        return query;
    }

    /**
     * 核对分页结果。
     * 比较 SQL 得出的总数、顺序及实际账号编号。
     */
    private static void assertPage(UserMapper mapper, UserQueryBo query, List<Long> ids) {
        PageResult<UserEntity> page = mapper.selectManagedPage(new PageResult<>(1, 30), query, List.of());
        assertEquals((long) ids.size(), page.getTotal());
        assertEquals(ids, userIds(page.getRecords()));
    }

    /**
     * 提取账号编号。
     * 依照 Mapper 返回顺序比较人员集合。
     */
    private static List<Long> userIds(List<UserEntity> users) {
        return users.stream().map(UserEntity::getId).toList();
    }
}
