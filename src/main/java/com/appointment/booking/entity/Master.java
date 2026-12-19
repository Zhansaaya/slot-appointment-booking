package com.appointment.booking.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Мастер салона: у каждого свои услуги и своё недельное расписание. */
@Entity
@Table(name = "masters")
public class Master {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(nullable = false, length = 120)
    private String specialization;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, precision = 2, scale = 1)
    private BigDecimal rating = new BigDecimal("5.0");

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Многие-ко-многим: мастер делает несколько услуг, услугу делают несколько мастеров.
     * Связь хранится в промежуточной таблице master_services.
     * LAZY (по умолчанию для ManyToMany): услуги загружаются только при обращении к ним.
     */
    @ManyToMany
    @JoinTable(name = "master_services",
            joinColumns = @JoinColumn(name = "master_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    private Set<ServiceItem> services = new HashSet<>();

    /**
     * Один-ко-многим: расписание по дням недели.
     * mappedBy = "master": внешний ключ хранится в MasterSchedule.master.
     * orphanRemoval: если убрать день из списка, строка удалится из базы.
     */
    @OneToMany(mappedBy = "master", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MasterSchedule> schedules = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getRating() { return rating; }
    public void setRating(BigDecimal rating) { this.rating = rating; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Set<ServiceItem> getServices() { return services; }
    public void setServices(Set<ServiceItem> services) { this.services = services; }
    public List<MasterSchedule> getSchedules() { return schedules; }
    public void setSchedules(List<MasterSchedule> schedules) { this.schedules = schedules; }
}
