package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.User;
import com.bfhotel.hotel.repository.UserRepository;
import com.bfhotel.hotel.security.JwtService;
import com.bfhotel.hotel.service.AuditLogService;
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

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;

    public AuthController(UserRepository userRepo, PasswordEncoder passwordEncoder,
                          JwtService jwtService, AuditLogService auditLogService) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 6) String newPassword) {}

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req) {
        User user = userRepo.findByUsername(req.username()).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "ชื่อผู้ใช้หรือรหัสผ่านไม่ถูกต้อง"));
        }
        user.setLastLoginAt(Instant.now());
        userRepo.save(user);
        auditLogService.logWithActor(user.getId(), "LOGIN", "USER", String.valueOf(user.getId()),
                "เข้าสู่ระบบสำเร็จ (" + user.getUsername() + ")");

        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRole().getCode(), user.getFullName());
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
        userRepo.save(user);
        auditLogService.log("CHANGE_PASSWORD", "USER", String.valueOf(user.getId()),
                "เปลี่ยนรหัสผ่านบัญชี " + user.getUsername());
        return ResponseEntity.ok(Map.of("message", "เปลี่ยนรหัสผ่านเรียบร้อยแล้ว"));
    }
}
