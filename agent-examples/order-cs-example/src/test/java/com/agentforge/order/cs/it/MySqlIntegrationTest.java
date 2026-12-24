package com.agentforge.order.cs.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * MySQL 集成测试（Testcontainers）：CI 环境有 Docker 时运行，
 * 本地无 Docker 时自动跳过，不阻塞开发。
 */
@Testcontainers(disabledWithoutDocker = true)
class MySqlIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
        .withDatabaseName("order_agent_demo")
        .withUsername("test")
        .withPassword("test");

    @Test
    void canConnectAndRunDdl() throws Exception {
        try (Connection conn = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE t_probe (id BIGINT PRIMARY KEY, name VARCHAR(64))");
            stmt.execute("INSERT INTO t_probe VALUES (1, 'agentforge')");
            try (ResultSet rs = stmt.executeQuery("SELECT name FROM t_probe WHERE id = 1")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("agentforge");
            }
        }
    }
}
