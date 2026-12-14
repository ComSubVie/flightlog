package com.flightlog.backend.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private static final String HEADER = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9";
    private static final int SESSION_EPOCH_GROUP = 4;
    private static final Pattern CLAIMS = Pattern.compile(
            "\\{\\\"sub\\\":\\\"([A-Za-z0-9._@-]+)\\\",\\\"exp\\\":([0-9]+),\\\"ver\\\":([0-9]+)"
                    + "(?:,\\\"session\\\":([0-9]+))?}");

    private final byte[] secret;
    private final long expirationSeconds;

    public JwtService(@Value("${flightlog.jwt.secret}") String secret,
            @Value("${flightlog.jwt.expiration-seconds}") long expirationSeconds) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationSeconds = expirationSeconds;
    }

    public String createToken(String username) {
        return createToken(username, 0);
    }

    public String createToken(String username, long version) {
        return createToken(username, version, 0);
    }

    public String createToken(String username, long version, long sessionEpoch) {
        long expiresAt = Instant.now().getEpochSecond() + expirationSeconds;
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"" + username + "\",\"exp\":" + expiresAt + ",\"ver\":" + version
                        + ",\"session\":" + sessionEpoch + "}")
                        .getBytes(StandardCharsets.UTF_8));
        String unsigned = HEADER + "." + payload;
        return unsigned + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(unsigned));
    }

    public String username(String token) {
        Claims claims = claims(token);
        return claims == null ? null : claims.username();
    }

    public Long version(String token) {
        Claims claims = claims(token);
        return claims == null ? null : claims.version();
    }

    public Long sessionEpoch(String token) {
        Claims claims = claims(token);
        return claims == null ? null : claims.sessionEpoch();
    }

    private Claims claims(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !MessageDigest.isEqual(sign(parts[0] + "." + parts[1]), decode(parts[2]))) {
            return null;
        }
        Matcher matcher = CLAIMS.matcher(new String(decode(parts[1]), StandardCharsets.UTF_8));
        if (!matcher.matches() || Long.parseLong(matcher.group(2)) <= Instant.now().getEpochSecond()) {
            return null;
        }
        long sessionEpoch = matcher.group(SESSION_EPOCH_GROUP) == null
                ? 0 : Long.parseLong(matcher.group(SESSION_EPOCH_GROUP));
        return new Claims(matcher.group(1), Long.parseLong(matcher.group(3)), sessionEpoch);
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    private byte[] sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("JWT signing is unavailable", exception);
        }
    }

    private byte[] decode(String value) {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            return new byte[0];
        }
    }

    private record Claims(String username, long version, long sessionEpoch) {
    }
}