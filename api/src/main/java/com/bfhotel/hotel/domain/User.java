package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(length = 32)
    private String phone;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** Copied into every JWT; bumping it signs the user out everywhere. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    /** Set when the person signs in with BF-HRM, which then decides the role, name and active state. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "hrm_employee_id", unique = true, length = 36)
    private String hrmEmployeeId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "hrm_session_version", nullable = false)
    private int hrmSessionVersion = 0;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public User() {}

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public boolean isHrmLinked() { return hrmEmployeeId != null; }
    public String getHrmEmployeeId() { return hrmEmployeeId; }
    public void setHrmEmployeeId(String hrmEmployeeId) { this.hrmEmployeeId = hrmEmployeeId; }
    public int getHrmSessionVersion() { return hrmSessionVersion; }
    public void setHrmSessionVersion(int hrmSessionVersion) { this.hrmSessionVersion = hrmSessionVersion; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getTokenVersion() { return tokenVersion; }
    public void revokeTokens() { this.tokenVersion++; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
