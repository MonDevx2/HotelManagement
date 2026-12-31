package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Role;
import com.bfhotel.hotel.domain.User;
import com.bfhotel.hotel.repository.RoleRepository;
import com.bfhotel.hotel.repository.UserRepository;
import com.bfhotel.hotel.service.AuditLogService;
import com.bfhotel.hotel.service.HrmAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserRepository userRepo;
    private final RoleRepository roleRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final HrmAccountService hrmAccounts;

    public UserController(UserRepository userRepo, RoleRepository roleRepo,
                          PasswordEncoder passwordEncoder, AuditLogService auditLogService,
                          HrmAccountService hrmAccounts) {
        this.userRepo = userRepo;
        this.roleRepo = roleRepo;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.hrmAccounts = hrmAccounts;
    }

    public record CreateUserRequest(
            @NotBlank String username,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank String fullName,
            String phone,
            @NotBlank String roleCode
    ) {}

    public record UpdateUserRequest(String fullName, String email, String phone, String roleCode, Boolean active) {}
    public record ResetPasswordRequest(@NotBlank @Size(min = 8, max = 72) String newPassword) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<User> list() {
        return userRepo.findAll();
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<Role> listRoles() {
        return roleRepo.findAll();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public User create(@Valid @RequestBody CreateUserRequest req) {
        if (hrmAccounts.isEnabled()) {
            throw new IllegalStateException("เพิ่มพนักงานและให้สิทธิ์ BFhotel ที่ BF-HRM บัญชีจะถูกสร้างเมื่อเข้าสู่ระบบครั้งแรก");
        }
        if (userRepo.existsByUsername(req.username().trim())) {
            throw new IllegalStateException("มีชื่อผู้ใช้ " + req.username() + " อยู่แล้ว");
        }
        Role role = roleRepo.findByCode(req.roleCode().trim().toUpperCase())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบบทบาท " + req.roleCode()));
        User u = new User();
        u.setUsername(req.username().trim());
        u.setEmail(req.email().trim());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setFullName(req.fullName().trim());
        u.setPhone(req.phone());
        u.setRole(role);
        u.setActive(true);
        u = userRepo.save(u);
        auditLogService.log("CREATE_USER", "USER", String.valueOf(u.getId()),
                "สร้างผู้ใช้ " + u.getUsername() + " (" + role.getCode() + ")");
        return u;
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public User update(@PathVariable Long id, @RequestBody UpdateUserRequest req) {
        User u = localUser(id);
        boolean losesAdmin = Boolean.FALSE.equals(req.active())
                || (req.roleCode() != null && !req.roleCode().isBlank() && !"ADMIN".equalsIgnoreCase(req.roleCode().trim()));
        if (losesAdmin && id.equals(auditLogService.currentUserId())) {
            throw new IllegalStateException("ปิดบัญชีหรือลดสิทธิ์ของตัวเองไม่ได้ ให้ผู้ดูแลระบบคนอื่นทำแทน");
        }
        if (req.fullName() != null && !req.fullName().isBlank()) u.setFullName(req.fullName().trim());
        if (req.email() != null && !req.email().isBlank()) u.setEmail(req.email().trim());
        if (req.phone() != null) u.setPhone(req.phone());
        if (req.roleCode() != null && !req.roleCode().isBlank()) {
            Role role = roleRepo.findByCode(req.roleCode().trim().toUpperCase())
                    .orElseThrow(() -> new NoSuchElementException("ไม่พบบทบาท " + req.roleCode()));
            u.setRole(role);
        }
        if (req.active() != null) {
            if (u.isActive() && !req.active()) u.revokeTokens();
            u.setActive(req.active());
        }
        u = userRepo.save(u);
        auditLogService.log("UPDATE_USER", "USER", String.valueOf(u.getId()),
                "อัปเดตผู้ใช้ " + u.getUsername() + " (active=" + u.isActive() + ")");
        return u;
    }

    @PostMapping("/{id}/link-hrm")
    @PreAuthorize("hasRole('ADMIN')")
    public User linkHrm(@PathVariable Long id) {
        if (!hrmAccounts.isEnabled()) throw new IllegalStateException("ยังไม่ได้เชื่อมกับ BF-HRM");
        return hrmAccounts.link(id);
    }

    private User localUser(Long id) {
        User u = userRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบผู้ใช้งาน"));
        if (u.isHrmLinked()) {
            throw new IllegalStateException("บัญชีนี้มาจาก BF-HRM แก้ข้อมูล สิทธิ์ และรหัสผ่านได้ที่ BF-HRM");
        }
        return u;
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest req) {
        User u = localUser(id);
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        u.revokeTokens();
        userRepo.save(u);
        auditLogService.log("RESET_PASSWORD", "USER", String.valueOf(u.getId()),
                "รีเซ็ตรหัสผ่านบัญชี " + u.getUsername());
        return Map.of("reset", true, "username", u.getUsername());
    }
}
