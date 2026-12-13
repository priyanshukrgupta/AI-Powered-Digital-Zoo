package com.digitalzoo.integration;

import com.digitalzoo.auth.FirstAdminCheck;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.assertj.core.api.Assertions.*;

/** Session-local temporary tables shadow the two identity tables. No permanent
 * tables/accounts are changed, even in the existing dedicated test schema. */
class FirstAdminCheckIT {
    Connection connection;
    @BeforeEach void isolatedTemporaryTables() throws Exception {
        String database=System.getenv("TEST_MYSQL_DATABASE");
        assertThat(database).isEqualTo("digital_zoo_test");
        String host=Objects.toString(System.getenv("TEST_MYSQL_HOST"),"127.0.0.1");
        String port=Objects.toString(System.getenv("TEST_MYSQL_PORT"),"3307");
        connection=DriverManager.getConnection("jdbc:mysql://"+host+":"+port+"/"+database+"?sslMode=PREFERRED&allowPublicKeyRetrieval=false",System.getenv("TEST_MYSQL_MIGRATION_USER"),System.getenv("TEST_MYSQL_MIGRATION_PASSWORD"));
        try(var sql=connection.createStatement()) {
            try(var result=sql.executeQuery("SELECT DATABASE()")) { result.next();assertThat(result.getString(1)).isEqualTo("digital_zoo_test"); }
            sql.execute("CREATE TEMPORARY TABLE roles(id VARCHAR(36),code VARCHAR(32))");
            sql.execute("CREATE TEMPORARY TABLE user_roles(user_id VARCHAR(36),role_id VARCHAR(36))");
            sql.execute("CREATE TEMPORARY TABLE users(id VARCHAR(36),status VARCHAR(24))");
            sql.execute("INSERT INTO roles VALUES('admin-role','ADMIN'),('visitor-role','VISITOR')");
        }
    }
    @AfterEach void closeSession() throws Exception { if(connection!=null) connection.close(); }
    int inspect() { return FirstAdminCheck.inspect(new SingleConnectionDataSource(connection,true)); }
    @ParameterizedTest @ValueSource(strings={"ACTIVE","INACTIVE","PENDING_ACTIVATION"})
    void anyExistingAdminBlocksRegardlessOfAccountStatus(String status) throws Exception {
        try(var sql=connection.createStatement()) {
            sql.execute("INSERT INTO users VALUES('fixture-admin','"+status+"')");
            sql.execute("INSERT INTO user_roles VALUES('fixture-admin','admin-role')");
        }
        assertThat(inspect()).isEqualTo(FirstAdminCheck.EXISTS);
        assertThat(connection.isReadOnly()).isTrue();
        try(var sql=connection.createStatement();var rows=sql.executeQuery("SELECT COUNT(*) FROM user_roles")) { rows.next();assertThat(rows.getInt(1)).isEqualTo(1); }
    }
    @Test void noAdminAllowsSetupAndUsesReadOnlySession() throws Exception {
        try(var sql=connection.createStatement()) { sql.execute("INSERT INTO user_roles VALUES('fixture-visitor','visitor-role')"); }
        assertThat(inspect()).isEqualTo(FirstAdminCheck.NONE);
        try(var sql=connection.createStatement();var rows=sql.executeQuery("SELECT @@session.transaction_read_only")) { rows.next();assertThat(rows.getInt(1)).isEqualTo(1); }
    }
    @Test void databaseQueryFailureFailsClosed() throws Exception {
        try(var sql=connection.createStatement()) {
            sql.execute("DROP TEMPORARY TABLE user_roles");
            sql.execute("CREATE TEMPORARY TABLE user_roles(unrelated_column VARCHAR(36))");
        }
        assertThat(inspect()).isEqualTo(FirstAdminCheck.FAILED);
    }
    @Test void connectionFailureFailsClosed() throws Exception {
        connection.close();
        assertThat(inspect()).isEqualTo(FirstAdminCheck.FAILED);
    }
}
