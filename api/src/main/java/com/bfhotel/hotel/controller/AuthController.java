package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.User;
import com.bfhotel.hotel.repository.UserRepository;
import com.bfhotel.hotel.security.JwtService;
import com.bfhotel.hotel.security.LoginAttemptService;
import com.bfhotel.hotel.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;
    private final LoginAttemptService loginAttempts;
    private final String unknownUserHash;

    public AuthController(UserRepository userRepo, PasswordEncoder passwordEncoder,
                          JwtService jwtService, AuditLogService auditLogService,
                          LoginAttemptService loginAttempts) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
        this.loginAttempts = loginAttempts;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public record LoginRequest(@NotBlank @Size(max = 64) String username, @NotBlank String password) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        String address = http.getRemoteAddr();
        if (loginAttempts.isBlocked(req.username(), address)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("message", "เข้าสู่ระบบผิดหลายครั้งเกินไป กรุณารอ " + LoginAttemptService.LOCK_MINUTES + " นาทีแล้วลองใหม่"));
        }
        User user = userRepo.findByUsername(req.username()).orElse(null);
        // Always check a hash, so the response time does not reveal whether the username exists.
        boolean passwordOk = passwordEncoder.matches(req.password(), user != null ? user.getPasswordHash() : unknownUserHash);
        if (user == null || !user.isActive() || !passwordOk) {
            boolean nowBlocked = loginAttempts.recordFailure(req.username(), address);
            if (user != null) {
                auditLogService.logWithActor(null, nowBlocked ? "LOGIN_BLOCKED" : "LOGIN_FAILED", "USER",
                        String.valueOf(user.getId()),
                        "เข้าสู่ระบบไม่สำเร็จ (" + user.getUsername() + ") จาก " + address);
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "ชื่อผู้ใช้หรือรหัสผ่านไม่ถูกต้อง"));
        }
        loginAttempts.recordSuccess(req.username(), address);
        user.setLastLoginAt(Instant.now());
        userRepo.save(user);
        auditLogService.logWithActor(user.getId(), "LOGIN", "USER", String.valueOf(user.getId()),
                "เข้าสู่ระบบสำเร็จ (" + user.getUsername() + ")");

        String token = jwtService.generateToken(user);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", token);
        body.put("user", Map.of(
                "id", user.getId(),
                "username", user.getUsername(),
                "fullName", user.getFullName(),
                "email", user.getEmail(),
                "role", user.getRole().getCode(),
                "roleName", user.getRole().getName()
        ));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth) {
        if (auth == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        User user = userRepo.findByUsername(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        return ResponseEntity.ok(Map.of(
                "id", user.getId(),
                "username", user.getUsername(),
                "fullName", user.getFullName(),
                "email", user.getEmail(),
                "role", user.getRole().getCode(),
                "roleName", user.getRole().getName()
        ));
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(Authentication auth, @Valid @RequestBody ChangePasswordRequest req) {
        if (auth == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        User user = userRepo.findByUsername(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", "รหัสผ่านปัจจุบันไม่ถูกต้อง"));
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.revokeTokens();
        user = userRepo.save(user);
        auditLogService.log("CHANGE_PASSWORD", "USER", String.valueOf(user.getId()),
                "เปลี่ยนรหัสผ่านบัญชี " + user.getUsername());
        return ResponseEntity.ok(Map.of(
                "message", "เปลี่ยนรหัสผ่านเรียบร้อยแล้ว",
                "token", jwtService.generateToken(user)));
    }
}
