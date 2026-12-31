package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/** One person who sleeps in the room. The guest who booked is not always one of them. */
@Entity
@Table(name = "stay_guests")
public class StayGuest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "middle_name", length = 100)
    private String middleName;

    @Column(name = "last_name", length = 100)
    private String lastName;

    /** M or F, the two values the TM30 file takes. */
    @Column(nullable = false, length = 1)
    private String gender;

    /** The country of the passport as three letters, such as THA. */
    @Column(nullable = false, length = 3)
    private String nationality;

    /** Passport number, or the national ID number of a Thai. */
    @tools.jackson.databind.annotation.JsonSerialize(using = com.bfhotel.hotel.security.IdNumberSerializer.class)
    @Column(name = "id_number", nullable = false, length = 20)
    private String idNumber;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(length = 32)
    private String phone;

    /** When staff said that this person has been reported to Immigration. */
    @Column(name = "reported_at")
    private Instant reportedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public StayGuest() {}

    public boolean isForeigner() { return !"THA".equals(nationality); }

    public Long getId() { return id; }
    public Reservation getReservation() { return reservation; }
    public void setReservation(Reservation reservation) { this.reservation = reservation; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getMiddleName() { return middleName; }
    public void setMiddleName(String middleName) { this.middleName = middleName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getNationality() { return nationality; }
    public void setNationality(String nationality) { this.nationality = nationality; }
    public String getIdNumber() { return idNumber; }
    public void setIdNumber(String idNumber) { this.idNumber = idNumber; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public Instant getReportedAt() { return reportedAt; }
    public void setReportedAt(Instant reportedAt) { this.reportedAt = reportedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
