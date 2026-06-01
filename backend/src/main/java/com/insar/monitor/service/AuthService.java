package com.insar.monitor.service;

import com.insar.monitor.common.BusinessException;
import com.insar.monitor.security.CurrentUser;
import com.insar.monitor.security.JwtService;
import com.insar.monitor.security.PasswordService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
public class AuthService {
    private static final Set<String> ROLES = Set.of("SUPERADMIN", "ADMIN", "USER");
    private static final List<String> SUPERADMIN_MENUS = List.of("/dashboard", "/projects", "/products", "/dem", "/profile-analysis", "/points", "/warnings", "/users");
    private static final List<String> ADMIN_MENUS = List.of("/dashboard", "/projects", "/products", "/dem", "/profile-analysis", "/points", "/warnings");
    private static final List<String> USER_MENUS = List.of("/dashboard", "/profile-analysis", "/points", "/warnings");

    private final JdbcTemplate jdbcTemplate;
    private final PasswordService passwordService;
    private final JwtService jwtService;

    public AuthService(JdbcTemplate jdbcTemplate, PasswordService passwordService, JwtService jwtService) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordService = passwordService;
        this.jwtService = jwtService;
    }

    public Map<String, Object> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BusinessException("用户名和密码不能为空");
        }
        Map<String, Object> user;
        try {
            user = jdbcTemplate.queryForMap(
                "SELECT id, username, password, real_name, role, menu_permissions FROM sys_user WHERE username = ? AND status = 1",
                username.trim()
            );
        } catch (EmptyResultDataAccessException ex) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (!passwordService.matches(password, String.valueOf(user.get("password")))) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        CurrentUser currentUser = new CurrentUser(
            ((Number) user.get("id")).longValue(),
            String.valueOf(user.get("username")),
            String.valueOf(user.getOrDefault("real_name", "")),
            String.valueOf(user.getOrDefault("role", "USER")),
            resolveMenuPermissions(String.valueOf(user.getOrDefault("role", "USER")), asString(user.get("menu_permissions")))
        );
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", jwtService.generate(currentUser));
        result.put("user", info(currentUser));
        return result;
    }

    public Map<String, Object> info(CurrentUser user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.id());
        result.put("username", user.username());
        result.put("realName", user.realName());
        result.put("role", user.role());
        result.put("menuPermissions", user.menuPermissions());
        return result;
    }

    public List<Map<String, Object>> listUsers() {
        List<Map<String, Object>> users = jdbcTemplate.queryForList("""
            SELECT id, username, real_name, role, phone, email, status, create_time
                   , menu_permissions
            FROM sys_user
            ORDER BY FIELD(role, 'SUPERADMIN', 'ADMIN', 'USER'), id
            """);
        users.forEach(this::attachMenuPermissionList);
        return users;
    }

    public Map<String, Object> createUser(Map<String, Object> body) {
        String username = requiredText(body, "username");
        String password = requiredText(body, "password");
        String role = normalizeRole(text(body, "role", "USER"));
        String menuPermissions = normalizeMenuPermissions(role, value(body, "menu_permissions", "menuPermissions"));
        Long id = insert("""
            INSERT INTO sys_user(username, password, real_name, role, phone, email, status, menu_permissions)
            VALUES (?, ?, ?, ?, ?, ?, COALESCE(?, 1), ?)
            """,
            username,
            passwordService.encode(password),
            text(body, "real_name", "realName"),
            role,
            text(body, "phone"),
            text(body, "email"),
            integer(body, "status"),
            menuPermissions
        );
        return getUser(id);
    }

    public Map<String, Object> updateUser(long id, Map<String, Object> body) {
        String password = text(body, "password");
        String role = text(body, "role");
        String normalizedRole = role == null ? null : normalizeRole(role);
        String currentRole = jdbcTemplate.queryForObject("SELECT role FROM sys_user WHERE id = ?", String.class, id);
        String targetRole = normalizedRole == null ? currentRole : normalizedRole;
        String menuPermissions = normalizeMenuPermissions(targetRole, value(body, "menu_permissions", "menuPermissions"));
        if (password == null) {
            jdbcTemplate.update("""
                UPDATE sys_user
                SET real_name = ?, role = COALESCE(?, role), phone = ?, email = ?,
                    status = COALESCE(?, status), menu_permissions = ?
                WHERE id = ?
                """,
                text(body, "real_name", "realName"),
                normalizedRole,
                text(body, "phone"),
                text(body, "email"),
                integer(body, "status"),
                menuPermissions,
                id
            );
        } else {
            jdbcTemplate.update("""
                UPDATE sys_user
                SET password = ?, real_name = ?, role = COALESCE(?, role), phone = ?, email = ?,
                    status = COALESCE(?, status), menu_permissions = ?
                WHERE id = ?
                """,
                passwordService.encode(password),
                text(body, "real_name", "realName"),
                normalizedRole,
                text(body, "phone"),
                text(body, "email"),
                integer(body, "status"),
                menuPermissions,
                id
            );
        }
        return getUser(id);
    }

    public void deleteUser(long id) {
        Integer superAdminCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sys_user WHERE role = 'SUPERADMIN' AND status = 1",
            Integer.class
        );
        String role = jdbcTemplate.queryForObject("SELECT role FROM sys_user WHERE id = ?", String.class, id);
        if ("SUPERADMIN".equals(role) && superAdminCount != null && superAdminCount <= 1) {
            throw new BusinessException("至少保留一个启用的超级管理员");
        }
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", id);
    }

    private Map<String, Object> getUser(long id) {
        try {
            Map<String, Object> user = jdbcTemplate.queryForMap("""
                SELECT id, username, real_name, role, phone, email, status, create_time, menu_permissions
                FROM sys_user
                WHERE id = ?
                """, id);
            attachMenuPermissionList(user);
            return user;
        } catch (EmptyResultDataAccessException ex) {
            throw new BusinessException(404, "用户不存在");
        }
    }

    private Long insert(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new BusinessException(500, "新增用户失败");
        }
        return key.longValue();
    }

    private String normalizeRole(String role) {
        String normalized = role == null ? "USER" : role.trim().toUpperCase();
        if (!ROLES.contains(normalized)) {
            throw new BusinessException("角色只能是 SUPERADMIN、ADMIN 或 USER");
        }
        return normalized;
    }

    private String normalizeMenuPermissions(String role, Object value) {
        if ("SUPERADMIN".equals(role)) {
            return String.join(",", SUPERADMIN_MENUS);
        }
        List<String> requested = parseMenuPermissions(value);
        List<String> fallback = defaultMenus(role);
        if (requested.isEmpty()) {
            requested = fallback;
        }
        Set<String> allowed = Set.copyOf(fallback);
        List<String> invalid = requested.stream().filter(menu -> !allowed.contains(menu)).toList();
        if (!invalid.isEmpty()) {
            throw new BusinessException("所选菜单超出该角色允许范围：" + String.join(",", invalid));
        }
        return String.join(",", requested);
    }

    private List<String> resolveMenuPermissions(String role, String stored) {
        if ("SUPERADMIN".equals(role)) {
            return SUPERADMIN_MENUS;
        }
        List<String> parsed = parseMenuPermissions(stored);
        return parsed.isEmpty() ? defaultMenus(role) : parsed;
    }

    private List<String> defaultMenus(String role) {
        if ("ADMIN".equals(role)) {
            return ADMIN_MENUS;
        }
        if ("SUPERADMIN".equals(role)) {
            return SUPERADMIN_MENUS;
        }
        return USER_MENUS;
    }

    private List<String> parseMenuPermissions(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).map(String::trim).filter(item -> !item.isBlank()).distinct().toList();
        }
        String text = String.valueOf(value).trim();
        if (text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.split(","))
            .map(String::trim)
            .filter(item -> !item.isBlank())
            .distinct()
            .toList();
    }

    private void attachMenuPermissionList(Map<String, Object> user) {
        String role = String.valueOf(user.getOrDefault("role", "USER"));
        List<String> permissions = resolveMenuPermissions(role, asString(user.get("menu_permissions")));
        user.put("menu_permission_list", permissions);
        user.put("menuPermissions", permissions);
        user.put("menu_permissions", String.join(",", permissions));
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String requiredText(Map<String, Object> body, String key) {
        String value = text(body, key);
        if (value == null) {
            throw new BusinessException(key + " 不能为空");
        }
        return value;
    }

    private String text(Map<String, Object> body, String... keys) {
        Object value = value(body, keys);
        if (value != null && !String.valueOf(value).isBlank()) {
            return String.valueOf(value).trim();
        }
        return null;
    }

    private Object value(Map<String, Object> body, String... keys) {
        if (body == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    private Integer integer(Map<String, Object> body, String key) {
        if (body == null || !body.containsKey(key) || body.get(key) == null || String.valueOf(body.get(key)).isBlank()) {
            return null;
        }
        Object value = body.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }
}
