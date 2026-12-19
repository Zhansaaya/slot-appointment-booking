package com.appointment.booking.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Одна строка истории записи: кто, когда и что изменил. */
@Entity
@Table(name = "appointment_history")
public class AppointmentHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HistoryAction action;

    @Column(name = "old_start")
    private LocalDateTime oldStart;

    @Column(name = "old_end")
    private LocalDateTime oldEnd;

    @Column(name = "new_start")
    private LocalDateTime newStart;

    @Column(name = "new_end")
    private LocalDateTime newEnd;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    private User changedBy;

    @Column(length = 255)
    private String comment;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @PrePersist
    void onCreate() {
        if (changedAt == null) {
            changedAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public HistoryAction getAction() { return action; }
    public void setAction(HistoryAction action) { this.action = action; }
    public LocalDateTime getOldStart() { return oldStart; }
    public void setOldStart(LocalDateTime oldStart) { this.oldStart = oldStart; }
    public LocalDateTime getOldEnd() { return oldEnd; }
    public void setOldEnd(LocalDateTime oldEnd) { this.oldEnd = oldEnd; }
    public LocalDateTime getNewStart() { return newStart; }
    public void setNewStart(LocalDateTime newStart) { this.newStart = newStart; }
    public LocalDateTime getNewEnd() { return newEnd; }
    public void setNewEnd(LocalDateTime newEnd) { this.newEnd = newEnd; }
    public User getChangedBy() { return changedBy; }
    public void setChangedBy(User changedBy) { this.changedBy = changedBy; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public void setChangedAt(LocalDateTime changedAt) { this.changedAt = changedAt; }
}
