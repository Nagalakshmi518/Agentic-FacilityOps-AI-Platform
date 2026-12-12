package com.facilityops.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates Neon-style libpq URLs (DATABASE_URL for pooled app queries and
 * DATABASE_URL_UNPOOLED for direct Flyway migrations) into Spring JDBC and
 * Flyway properties without modifying or storing credentials in source files.
 */
public class NeonDatasourceEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "neonEnvironmentProperties";

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.acceptsProfiles(Profiles.of("test"))) {
            return;
        }

        Map<String, String> dotEnvValues = loadLocalEnvFiles();
        Map<String, Object> overrides = new LinkedHashMap<>();

        String explicitJdbc = firstNonBlank(
                environment.getProperty("SPRING_DATASOURCE_URL"),
                dotEnvValues.get("SPRING_DATASOURCE_URL")
        );
        String pooledLibpq = firstNonBlank(
                environment.getProperty("DATABASE_URL"),
                dotEnvValues.get("DATABASE_URL")
        );
        String unpooledLibpq = firstNonBlank(
                environment.getProperty("DATABASE_URL_UNPOOLED"),
                dotEnvValues.get("DATABASE_URL_UNPOOLED")
        );
        String explicitFlywayJdbc = firstNonBlank(
                environment.getProperty("FLYWAY_URL"),
                dotEnvValues.get("FLYWAY_URL")
        );

        // Configure primary pooled datasource
        if (explicitJdbc != null) {
            applyRawJdbc(explicitJdbc,
                    firstNonBlank(environment.getProperty("POSTGRES_USER"), dotEnvValues.get("POSTGRES_USER")),
                    firstNonBlank(environment.getProperty("POSTGRES_PASSWORD"), dotEnvValues.get("POSTGRES_PASSWORD")),
                    "spring.datasource.", overrides);
        } else if (pooledLibpq != null) {
            ParsedJdbc parsed = convertLibpqUri(pooledLibpq);
            if (parsed != null) {
                overrides.put("spring.datasource.url", parsed.jdbcUrl());
                if (parsed.username() != null) overrides.put("spring.datasource.username", parsed.username());
                if (parsed.password() != null) overrides.put("spring.datasource.password", parsed.password());
            }
        }

        // Configure direct unpooled datasource specifically for Flyway advisory locks & DDL migrations
        if (explicitFlywayJdbc != null) {
            applyRawJdbc(explicitFlywayJdbc,
                    firstNonBlank(environment.getProperty("FLYWAY_USER"), environment.getProperty("POSTGRES_USER"), dotEnvValues.get("FLYWAY_USER")),
                    firstNonBlank(environment.getProperty("FLYWAY_PASSWORD"), environment.getProperty("POSTGRES_PASSWORD"), dotEnvValues.get("FLYWAY_PASSWORD")),
                    "spring.flyway.", overrides);
            if (overrides.containsKey("spring.flyway.username")) {
                overrides.put("spring.flyway.user", overrides.remove("spring.flyway.username"));
            }
        } else if (unpooledLibpq != null) {
            ParsedJdbc parsedUnpooled = convertLibpqUri(unpooledLibpq);
            if (parsedUnpooled != null) {
                overrides.put("spring.flyway.url", parsedUnpooled.jdbcUrl());
                if (parsedUnpooled.username() != null) overrides.put("spring.flyway.user", parsedUnpooled.username());
                if (parsedUnpooled.password() != null) overrides.put("spring.flyway.password", parsedUnpooled.password());
            }
        }

        if (!overrides.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, overrides));
        }
    }

    private static void applyRawJdbc(String url, String user, String password, String prefix, Map<String, Object> target) {
        if (url.startsWith("postgres://") || url.startsWith("postgresql://")) {
            ParsedJdbc parsed = convertLibpqUri(url);
            if (parsed != null) {
                target.put(prefix + "url", parsed.jdbcUrl());
                if (parsed.username() != null) target.put(prefix + "username", parsed.username());
                if (parsed.password() != null) target.put(prefix + "password", parsed.password());
                return;
            }
        }
        target.put(prefix + "url", url);
        if (user != null) target.put(prefix + "username", user);
        if (password != null) target.put(prefix + "password", password);
    }

    public record ParsedJdbc(String jdbcUrl, String username, String password) {}

    public static ParsedJdbc convertLibpqUri(String rawUri) {
        if (rawUri == null || rawUri.isBlank()) {
            return null;
        }
        String trimmed = rawUri.trim();
        if (trimmed.startsWith("jdbc:postgresql://")) {
            return new ParsedJdbc(trimmed, null, null);
        }
        if (!trimmed.startsWith("postgres://") && !trimmed.startsWith("postgresql://")) {
            return null;
        }

        URI uri = URI.create(trimmed);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }
        int port = uri.getPort();
        String path = uri.getPath();
        if (path == null || path.isBlank() || "/".equals(path)) {
            path = "/neondb";
        }

        String user = null;
        String password = null;
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isBlank()) {
            int colon = userInfo.indexOf(':');
            if (colon >= 0) {
                user = decode(userInfo.substring(0, colon));
                password = decode(userInfo.substring(colon + 1));
            } else {
                user = decode(userInfo);
            }
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
        if (port > 0) {
            jdbc.append(':').append(port);
        }
        jdbc.append(path);

        String normalizedQuery = normalizeJdbcQuery(uri.getRawQuery());
        if (!normalizedQuery.isEmpty()) {
            jdbc.append('?').append(normalizedQuery);
        }
        return new ParsedJdbc(jdbc.toString(), user, password);
    }

    private static String normalizeJdbcQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "sslmode=require";
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isBlank()) continue;
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            String v = eq >= 0 ? pair.substring(eq + 1) : "";
            // libpq channel_binding is not a standard pgjdbc URL property; keep sslmode=require
            if ("channel_binding".equalsIgnoreCase(k)) {
                continue;
            }
            params.put(k, v);
        }
        params.putIfAbsent("sslmode", "require");
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (!out.isEmpty()) out.append('&');
            out.append(e.getKey()).append('=').append(e.getValue());
        }
        return out.toString();
    }

    private static Map<String, String> loadLocalEnvFiles() {
        Map<String, String> result = new LinkedHashMap<>();
        List<Path> candidates = List.of(
                Path.of("..", ".env"),
                Path.of("..", ".env.local"),
                Path.of(".env"),
                Path.of(".env.local")
        );
        for (Path p : candidates) {
            if (!Files.isRegularFile(p)) continue;
            try {
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    String s = line.trim();
                    if (s.isEmpty() || s.startsWith("#")) continue;
                    int eq = s.indexOf('=');
                    if (eq <= 0) continue;
                    String key = s.substring(0, eq).trim();
                    String val = unquote(s.substring(eq + 1).trim());
                    if (!val.isEmpty()) {
                        result.put(key, val);
                    }
                }
            } catch (IOException ignored) {
                // Skip unreadable local env file
            }
        }
        return result;
    }

    private static String unquote(String val) {
        if (val.length() >= 2 && ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'")))) {
            return val.substring(1, val.length() - 1);
        }
        return val;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }
}
