package com.insar.monitor.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insar.monitor.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class JwtService {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final String secret;
    private final long expireHours;

    public JwtService(
        @Value("${insar.security.jwt-secret}") String secret,
        @Value("${insar.security.jwt-expire-hours}") long expireHours
    ) {
        if (secret == null || secret.length() < 24) {
            throw new BusinessException(500, "JWT_SECRET 长度至少需要 24 个字符");
        }
        this.secret = secret;
        this.expireHours = expireHours;
    }

    public String generate(CurrentUser user) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", user.username());
            payload.put("id", user.id());
            payload.put("realName", user.realName());
            payload.put("role", user.role());
            payload.put("menuPermissions", user.menuPermissions());
            payload.put("iat", Instant.now().getEpochSecond());
            payload.put("exp", Instant.now().plusSeconds(expireHours * 3600).getEpochSecond());

            String head = base64Json(header);
            String body = base64Json(payload);
            String signature = sign(head + "." + body);
            return head + "." + body + "." + signature;
        } catch (Exception ex) {
            throw new BusinessException(500, "令牌生成失败");
        }
    }

    public Optional<CurrentUser> parse(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return Optional.empty();
            }
            String expected = sign(parts[0] + "." + parts[1]);
            if (!constantTimeEquals(expected, parts[2])) {
                return Optional.empty();
            }
            Map<String, Object> payload = MAPPER.readValue(URL_DECODER.decode(parts[1]), new TypeReference<>() {
            });
            Number exp = (Number) payload.get("exp");
            if (exp == null || exp.longValue() < Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            Number id = (Number) payload.get("id");
            Object menuPermissions = payload.get("menuPermissions");
            return Optional.of(new CurrentUser(
                id == null ? null : id.longValue(),
                String.valueOf(payload.get("sub")),
                String.valueOf(payload.getOrDefault("realName", "")),
                String.valueOf(payload.getOrDefault("role", "USER")),
                menuPermissions instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of()
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private static String base64Json(Map<String, Object> values) throws Exception {
        return URL_ENCODER.encodeToString(MAPPER.writeValueAsBytes(values));
    }

    private String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return URL_ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static boolean constantTimeEquals(String left, String right) {
        byte[] a = left.getBytes(StandardCharsets.UTF_8);
        byte[] b = right.getBytes(StandardCharsets.UTF_8);
        if (a.length != b.length) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < a.length; i++) {
            result |= a[i] ^ b[i];
        }
        return result == 0;
    }
}
