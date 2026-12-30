package io.github.abdelhakjaafari.transfer.auth;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import io.github.abdelhakjaafari.transfer.auth.User.Role;
import io.github.abdelhakjaafari.transfer.common.ApiException;
import io.github.abdelhakjaafari.transfer.common.AppProperties;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final LoginLimiter limiter;
    private final AppProperties properties;

    AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder tokens, LoginLimiter limiter,
            AppProperties properties) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.limiter = limiter;
        this.properties = properties;
    }

    UUID register(String email, String password, Role role) {
        String normalized = normalize(email);
        if (users.findByEmail(normalized).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This email is already registered");
        }
        return users.save(new User(normalized, passwords.encode(password), role)).getId();
    }

    String login(String email, String password, String address) {
        String normalized = normalize(email);
        if (limiter.isBlocked(normalized, address)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts, try again in 15 minutes");
        }
        User user = users.findByEmail(normalized)
                .filter(found -> passwords.matches(password, found.getPasswordHash()))
                .orElse(null);
        if (user == null) {
            limiter.recordFailure(normalized, address);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
        }
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.tokenLifetime()))
                .claim("roles", List.of(user.getRole().name()))
                .build();
        return tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    boolean exists(String email) {
        return users.findByEmail(normalize(email)).isPresent();
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
