package io.github.abdelhakjaafari.transfer.auth;

import java.util.UUID;

import io.github.abdelhakjaafari.transfer.auth.User.Role;
import io.github.abdelhakjaafari.transfer.common.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    // BCrypt reads at most 72 bytes of a password.
    record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String password) {
    }

    record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    record RegisterResponse(UUID id) {
    }

    record LoginResponse(String accessToken, long expiresInSeconds) {
    }

    private final AuthService auth;
    private final AppProperties properties;

    AuthController(AuthService auth, AppProperties properties) {
        this.auth = auth;
        this.properties = properties;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return new RegisterResponse(auth.register(request.email(), request.password(), Role.USER));
    }

    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String token = auth.login(request.email(), request.password(), http.getRemoteAddr());
        return new LoginResponse(token, properties.tokenLifetime().toSeconds());
    }
}
