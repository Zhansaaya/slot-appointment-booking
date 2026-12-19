package com.appointment.booking.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Услуга салона. Класс назван ServiceItem, а не Service, чтобы не конфликтовать
 * с аннотацией Spring @Service. Таблица при этом называется services.
 */
@Entity
@Table(name = "services")
public class ServiceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    /** Деньги храним в BigDecimal: double даёт ошибки округления (0.1 + 0.2 != 0.3). */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    /** Мягкое удаление: false = услуга скрыта от клиентов, но старые записи на неё ссылаются. */
    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
