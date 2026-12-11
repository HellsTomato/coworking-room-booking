package ru.coworking.booking.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ru.coworking.booking.domain.User;

/**
 * Выпуск и проверка JWT (HS256) без внешних библиотек: подпись считается через {@link Mac},
 * полезная нагрузка разбирается через Jackson, уже доступный в приложении.
 *
 * <p>Токен содержит email пользователя в {@code sub}, его идентификатор в {@code userId},
 * роль в {@code role} и срок действия в {@code exp}. Подпись проверяется побайтово,
 * просроченный или изменённый токен считается недействительным.</p>
 */
@Service
public class JwtService {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    /** Имя алгоритма подписи в заголовке JWT по RFC 7518. */
    private static final String JWS_ALGORITHM = "HS256";
    /** Имя алгоритма для {@link Mac} в JCA. */
    private static final String MAC_ALGORITHM = "HmacSHA256";
    private static final String SEPARATOR = ".";

    private final ObjectMapper objectMapper;
    private final byte[] secret;
    private final long ttlSeconds;

    public JwtService(ObjectMapper objectMapper,
                      @Value("${app.security.jwt.secret}") String secret,
                      @Value("${app.security.jwt.ttl-seconds}") long ttlSeconds) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(
                    "app.security.jwt.secret must be at least 32 characters long");
        }
        this.objectMapper = objectMapper;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(User user) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.getEmail());
        claims.put("userId", user.getId());
        claims.put("role", user.getRole().name());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plusSeconds(ttlSeconds).getEpochSecond());

        String header = encodeJson(Map.of("alg", JWS_ALGORITHM, "typ", "JWT"));
        String payload = encodeJson(claims);
        return header + SEPARATOR + payload + SEPARATOR + sign(header + SEPARATOR + payload);
    }

    public Optional<JwtClaims> parse(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        String expected = sign(parts[0] + SEPARATOR + parts[1]);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }

        try {
            JsonNode payload = objectMapper.readTree(DECODER.decode(parts[1]));
            String email = payload.path("sub").asText(null);
            String role = payload.path("role").asText(null);
            long expiresAt = payload.path("exp").asLong(0);
            Long userId = payload.hasNonNull("userId") ? payload.get("userId").asLong() : null;
            if (email == null || role == null
                    || expiresAt <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            return Optional.of(new JwtClaims(email, userId, role, expiresAt));
        } catch (IOException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance(MAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, MAC_ALGORITHM));
            return ENCODER.encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot sign JWT token", exception);
        }
    }

    private String encodeJson(Map<String, Object> value) {
        try {
            return ENCODER.encodeToString(objectMapper.writeValueAsBytes(value));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize JWT claims", exception);
        }
    }
}
