package com.facilityops;

import com.facilityops.config.NeonDatasourceEnvironmentPostProcessor;
import com.facilityops.config.NeonDatasourceEnvironmentPostProcessor.ParsedJdbc;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NeonDatasourceEnvironmentPostProcessorTest {

    @Test
    void convertsPooledAndUnpooledLibpqUrisToJdbcAndDirectFlywayProps() {
        ParsedJdbc pooled = NeonDatasourceEnvironmentPostProcessor.convertLibpqUri(
                "postgresql://demo_user:p%40ssword123@ep-demo-pooler.ap-southeast-1.aws.neon.tech/neondb?channel_binding=require&sslmode=require"
        );
        assertThat(pooled).isNotNull();
        assertThat(pooled.jdbcUrl()).isEqualTo("jdbc:postgresql://ep-demo-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require");
        assertThat(pooled.username()).isEqualTo("demo_user");
        assertThat(pooled.password()).isEqualTo("p@ssword123");

        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("mockEnv", Map.of(
                "DATABASE_URL", "postgresql://demo_user:secret@ep-demo-pooler.aws.neon.tech/neondb?sslmode=require",
                "DATABASE_URL_UNPOOLED", "postgresql://demo_user:secret@ep-demo.aws.neon.tech/neondb?sslmode=require"
        )));

        NeonDatasourceEnvironmentPostProcessor processor = new NeonDatasourceEnvironmentPostProcessor();
        processor.postProcessEnvironment(env, new SpringApplication(FacilityOpsApplication.class));

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-demo-pooler.aws.neon.tech/neondb?sslmode=require");
        assertThat(env.getProperty("spring.flyway.url"))
                .isEqualTo("jdbc:postgresql://ep-demo.aws.neon.tech/neondb?sslmode=require");
        assertThat(env.getProperty("spring.flyway.user")).isEqualTo("demo_user");
    }

    @Test
    void skipsWhenTestProfileIsActive() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        env.getPropertySources().addFirst(new MapPropertySource("mockEnv", Map.of(
                "DATABASE_URL", "postgresql://u:p@ep-demo-pooler.aws.neon.tech/neondb?sslmode=require"
        )));

        new NeonDatasourceEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication(FacilityOpsApplication.class));
        assertThat(env.getProperty("spring.datasource.url")).isNull();
    }
}
