package com.insar.monitor.security;

import java.util.List;

public record CurrentUser(Long id, String username, String realName, String role, List<String> menuPermissions) {
}
