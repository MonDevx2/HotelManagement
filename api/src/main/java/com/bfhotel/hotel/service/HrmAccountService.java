package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Role;
import com.bfhotel.hotel.domain.User;
import com.bfhotel.hotel.repository.RoleRepository;
import com.bfhotel.hotel.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Keeps the accounts of staff who sign in with BF-HRM the same as BF-HRM has them. */
@Service
public class HrmAccountService {
    private static final Logger log = LoggerFactory.getLogger(HrmAccountService.class);

    private final HrmClient hrm;
    private final UserRepository userRepo;
    private final RoleRepository roleRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLog;
    private final String emergencyUsername;

    public HrmAccountService(HrmClient hrm, UserRepository userRepo, RoleRepository roleRepo,
                             PasswordEncoder passwordEncoder, AuditLogService auditLog,
                             @Value("${app.hrm.emergency-username}") String emergencyUsername) {
        this.hrm = hrm;
        this.userRepo = userRepo;
        this.roleRepo = roleRepo;
        this.passwordEncoder = passwordEncoder;
        this.auditLog = auditLog;
        this.emergencyUsername = emergencyUsername;
    }

    public boolean isEnabled() {
        return hrm.isEnabled();
    }

    /** The one local account that still works with BF-HRM connected, for when BF-HRM is down. */
    public boolean isEmergency(String username) {
        return emergencyUsername.equalsIgnoreCase(username.trim());
    }

    /** The account of the person who signed in, created the first time. */
    public User signedIn(HrmClient.Person person) {
        User user = userRepo.findByHrmEmployeeId(person.employeeId()).orElse(null);
        if (user != null) return apply(user, person);

        if (userRepo.existsByEmailIgnoreCase(person.email())) {
            throw new IllegalStateException("มีบัญชีเดิมที่ใช้อีเมลนี้อยู่แล้ว ให้ผู้ดูแลระบบกด \"ผูกกับ BF-HRM\" ที่หน้าพนักงานก่อน");
        }
        user = new User();
        user.setUsername(userRepo.existsByUsername(person.code()) ? "hrm-" + person.employeeId() : person.code());
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString())); // never used to sign in
        user.setHrmEmployeeId(person.employeeId());
        user.setHrmSessionVersion(person.sessionVersion());
        user = apply(user, person);
        auditLog.logWithActor(user.getId(), "CREATE_USER", "USER", String.valueOf(user.getId()),
                "สร้างบัญชีจาก BF-HRM " + user.getUsername() + " (" + user.getRole().getCode() + ")");
        return user;
    }

    /** Gives an account from before BF-HRM to the person with the same email, so its history stays with them. */
    public User link(Long userId) {
        User user = userRepo.findById(userId).orElseThrow(() -> new NoSuchElementException("ไม่พบผู้ใช้งาน"));
        if (user.isHrmLinked()) throw new IllegalStateException("บัญชีนี้ผูกกับ BF-HRM อยู่แล้ว");
        if (isEmergency(user.getUsername())) {
            throw new IllegalStateException("บัญชีฉุกเฉินต้องใช้ได้ตอน BF-HRM ล่ม จึงผูกกับ BF-HRM ไม่ได้");
        }
        HrmClient.Person person = hrm.people().stream()
                .filter(p -> p.email().equalsIgnoreCase(user.getEmail()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException(
                        "ไม่พบพนักงานที่ใช้อีเมล " + user.getEmail() + " และมีสิทธิ์ BFhotel ใน BF-HRM"));
        user.setHrmEmployeeId(person.employeeId());
        user.setHrmSessionVersion(person.sessionVersion());
        user.revokeTokens();
        User linked = apply(user, person);
        auditLog.log("LINK_HRM", "USER", String.valueOf(linked.getId()),
                "ผูกบัญชี " + linked.getUsername() + " กับ BF-HRM " + person.code() + " " + person.fullName());
        return linked;
    }

    /** While BF-HRM does not answer nothing changes, so people who are signed in can go on working. */
    @Scheduled(initialDelay = 10_000, fixedDelay = 30_000)
    public void sync() {
        if (!hrm.isEnabled()) return;
        Map<String, HrmClient.Person> people;
        try {
            people = hrm.people().stream().collect(Collectors.toMap(HrmClient.Person::employeeId, Function.identity()));
        } catch (HrmClient.UnavailableException e) {
            log.warn("Staff accounts were not updated: {}", e.getMessage());
            return;
        }
        for (User user : userRepo.findByHrmEmployeeIdIsNotNull()) {
            try {
                HrmClient.Person person = people.get(user.getHrmEmployeeId());
                if (person != null) apply(user, person);
                else if (user.isActive()) disable(user);
            } catch (RuntimeException e) {
                log.warn("Could not update account {} from BF-HRM", user.getId(), e); // the rest still need theirs
            }
        }
    }

    private void disable(User user) {
        user.setActive(false);
        user.revokeTokens();
        userRepo.save(user);
        auditLog.logWithActor(null, "DISABLE_USER", "USER", String.valueOf(user.getId()),
                "ปิดบัญชี " + user.getUsername() + " เพราะไม่มีสิทธิ์ BFhotel ใน BF-HRM แล้ว");
    }

    /** Copies what BF-HRM says. Saves only when something differs. */
    private User apply(User user, HrmClient.Person person) {
        boolean changed = user.getId() == null || !user.isActive();
        user.setActive(true);
        if (user.getHrmSessionVersion() != person.sessionVersion()) {
            user.setHrmSessionVersion(person.sessionVersion());
            user.revokeTokens();
            changed = true;
        }
        if (user.getRole() == null || !user.getRole().getCode().equals(person.role())) {
            Role role = roleRepo.findByCode(person.role())
                    .orElseThrow(() -> new IllegalStateException("BF-HRM ส่งบทบาทที่ไม่รู้จัก: " + person.role()));
            if (user.getId() != null) {
                auditLog.logWithActor(null, "UPDATE_USER", "USER", String.valueOf(user.getId()),
                        "BF-HRM เปลี่ยนบทบาทของ " + user.getUsername() + " เป็น " + role.getCode());
            }
            user.setRole(role);
            changed = true;
        }
        if (!person.fullName().equals(user.getFullName())) {
            user.setFullName(person.fullName());
            changed = true;
        }
        if (!person.email().equals(user.getEmail())) {
            user.setEmail(person.email());
            changed = true;
        }
        if (person.phone() != null && !person.phone().equals(user.getPhone())) {
            user.setPhone(person.phone());
            changed = true;
        }
        return changed ? userRepo.save(user) : user;
    }
}
