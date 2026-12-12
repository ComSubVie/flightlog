package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TransferPreviewTokens {
    private static final long LIFETIME_SECONDS = 600;
    private static final int MAX_TOKEN_LENGTH = 2048;
    private static final int CLAIM_COUNT = 6;
    private static final int USER_ID_INDEX = 0;
    private static final int USERNAME_INDEX = 1;
    private static final int MODE_INDEX = 2;
    private static final int FILE_DIGEST_INDEX = 3;
    private static final int STATE_DIGEST_INDEX = 4;
    private static final int EXPIRATION_INDEX = 5;
    private static final String INVALID_TOKEN = "Preview token is invalid or expired";
    private final byte[] secret;

    public TransferPreviewTokens(@Value("${flightlog.jwt.secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String create(UserAccount user, String fileDigest, String stateDigest) {
        return create(user, fileDigest, stateDigest, "merge");
    }

    public String create(UserAccount user, String fileDigest, String stateDigest, String mode) {
        String payload = String.join("\n", Long.toString(user.getId()), user.getUsername(), mode,
                fileDigest, stateDigest, Long.toString(Instant.now().getEpochSecond() + LIFETIME_SECONDS));
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encoded + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(encoded));
    }

    public void verify(String token, UserAccount user, String fileDigest, String stateDigest) {
        verify(token, user, fileDigest, stateDigest, "merge");
    }

    public void verify(String token, UserAccount user, String fileDigest, String stateDigest, String mode) {
        try {
            Claims claims = parse(token);
            if (!matchesUserAndMode(claims, user, mode) || !matchesDigests(claims, fileDigest, stateDigest)) {
                throw invalidToken();
            }
            if (claims.expiration() <= Instant.now().getEpochSecond()) {
                throw invalidToken();
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (IllegalArgumentException exception) {
            throw invalidToken();
        }
    }

    private boolean matchesUserAndMode(Claims claims, UserAccount user, String mode) {
        return claims.userId().equals(Long.toString(user.getId()))
                && claims.username().equals(user.getUsername()) && claims.mode().equals(mode);
    }

    private boolean matchesDigests(Claims claims, String fileDigest, String stateDigest) {
        return claims.fileDigest().equals(fileDigest) && claims.stateDigest().equals(stateDigest);
    }

    private Claims parse(String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH) {
            throw invalidToken();
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 2 || !MessageDigest.isEqual(sign(parts[0]), decode(parts[1]))) {
            throw invalidToken();
        }
        String[] fields = new String(decode(parts[0]), StandardCharsets.UTF_8).split("\n", -1);
        if (fields.length != CLAIM_COUNT) {
            throw invalidToken();
        }
        return new Claims(fields[USER_ID_INDEX], fields[USERNAME_INDEX], fields[MODE_INDEX],
                fields[FILE_DIGEST_INDEX], fields[STATE_DIGEST_INDEX],
                Long.parseLong(fields[EXPIRATION_INDEX]));
    }

    private ApiException invalidToken() {
        return ApiException.conflict(INVALID_TOKEN);
    }

    private byte[] sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("Preview token signing is unavailable", exception);
        }
    }

    private byte[] decode(String value) {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            return new byte[0];
        }
    }

    private record Claims(String userId, String username, String mode, String fileDigest,
            String stateDigest, long expiration) {
    }
}
