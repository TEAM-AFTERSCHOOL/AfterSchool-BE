package com.teamafterschool.afterschool.global.migration;

import com.teamafterschool.afterschool.domain.application.entity.Period;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import com.teamafterschool.afterschool.global.config.JpaAuditingConfig;
import java.time.LocalDateTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 빈 스키마에 마이그레이션을 처음부터 적용하고, 결과가 엔티티와 맞는지 검증한다. PostgreSQL이 필요하다.
 * 개발 DB의 데이터를 건드리지 않도록 전용 임시 스키마만 쓰고 끝나면 삭제한다.
 * 컨텍스트 로딩이 실패하면 스키마가 남을 수 있어 시작할 때도 삭제한다.
 * ddl-auto=validate이므로 엔티티의 테이블이나 컬럼이 마이그레이션에 없으면 컨텍스트 로딩부터 실패한다.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaAuditingConfig.class, FlywayMigrationTest.CleanSchemaConfig.class})
class FlywayMigrationTest {

    private static final String SCHEMA = "migration_test";
    private static final String DROP_SCHEMA = "DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE";
    private static final LocalDateTime START = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 3, 4, 18, 0, 0);
    private static final String INSERT_PERIOD = "INSERT INTO period (type, start_at, end_at) VALUES (?, ?, ?)";

    @Autowired
    private Flyway flyway;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void useTemporarySchema(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.datasource.hikari.schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterAll
    static void dropTemporarySchema(@Autowired JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute(DROP_SCHEMA);
    }

    @Test
    void 모든_마이그레이션이_임시_스키마에_적용된다() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_schema()", String.class)).isEqualTo(SCHEMA);
        assertThat(flyway.info().applied()).isNotEmpty();
        assertThat(flyway.info().pending()).isEmpty();
    }

    // PeriodType에 값을 추가하고 ck_period_type을 갱신하지 않으면 실패한다.
    @ParameterizedTest
    @EnumSource(PeriodType.class)
    void period는_모든_타입을_저장하고_조회할_수_있다(PeriodType type) {
        entityManager.persistAndFlush(Period.of(type, START, END));
        entityManager.clear();

        Period found = entityManager.find(Period.class, type);

        assertThat(found.getStartAt()).isEqualTo(START);
        assertThat(found.getEndAt()).isEqualTo(END);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
    }

    @Test
    void period는_정의되지_않은_타입을_거부한다() {
        assertRejected("ck_period_type", "UNKNOWN", START, END);
    }

    @Test
    void period는_같은_타입을_두_번_저장할_수_없다() {
        jdbcTemplate.update(INSERT_PERIOD, "APPLICATION", START, END);

        assertRejected("pk_period", "APPLICATION", START, END);
    }

    @Test
    void period는_시작_일시가_없으면_거부한다() {
        assertRejected("start_at", "APPLICATION", null, END);
    }

    @Test
    void period는_종료_일시가_없으면_거부한다() {
        assertRejected("end_at", "APPLICATION", START, null);
    }

    private void assertRejected(String expectedCause, String type, LocalDateTime startAt, LocalDateTime endAt) {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_PERIOD, type, startAt, endAt))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedCause);
    }

    @TestConfiguration
    static class CleanSchemaConfig {

        @Bean
        FlywayMigrationStrategy migrateFromEmptySchema() {
            return flyway -> {
                new JdbcTemplate(flyway.getConfiguration().getDataSource()).execute(DROP_SCHEMA);
                flyway.migrate();
            };
        }
    }
}
