package io.github.abdelhakjaafari.transfer.notification;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NotificationController {

    record NotificationResponse(UUID transferId, String message, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;

    NotificationController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/notifications")
    List<NotificationResponse> findAll(@AuthenticationPrincipal Jwt user) {
        return jdbc.sql("""
                select transfer_id, message, created_at from notification
                where user_id = ? order by id desc limit 50
                """).param(UUID.fromString(user.getSubject())).query(NotificationResponse.class).list();
    }
}
