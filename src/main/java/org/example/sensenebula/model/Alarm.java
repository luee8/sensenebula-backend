package org.example.sensenebula.model;


import javax.persistence.*;

import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * 告警实体（alarm）。
 */
@Entity
@Table(name = "alarm")
public class Alarm {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "alarm_id")
    private Long alarmId;

    @Column(name = "capture_id", nullable = false)
    private Long captureId;

    @Column(name = "alarm_type", nullable = false, length = 30)
    private String alarmType;

    @Column(name = "alarm_level", nullable = false)
    private Integer alarmLevel = 2;

    @Column(name = "alarm_time", nullable = false)
    private java.time.LocalDateTime alarmTime;

    @Column(name = "alarm_status", nullable = false, length = 20)
    private String alarmStatus = "PENDING";

    @Column(name = "handled_by")
    private Long handledBy;

    @Column(name = "handled_at")
    private java.time.LocalDateTime handledAt;

    @Column(name = "handle_remark", length = 500)
    private String handleRemark;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private java.time.LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private java.time.LocalDateTime updatedAt;

    public Long getAlarmId() {
        return alarmId;
    }

    public void setAlarmId(Long alarmId) {
        this.alarmId = alarmId;
    }

    public Long getCaptureId() {
        return captureId;
    }

    public void setCaptureId(Long captureId) {
        this.captureId = captureId;
    }

    public String getAlarmType() {
        return alarmType;
    }

    public void setAlarmType(String alarmType) {
        this.alarmType = alarmType;
    }

    public Integer getAlarmLevel() {
        return alarmLevel;
    }

    public void setAlarmLevel(Integer alarmLevel) {
        this.alarmLevel = alarmLevel;
    }

    public java.time.LocalDateTime getAlarmTime() {
        return alarmTime;
    }

    public void setAlarmTime(java.time.LocalDateTime alarmTime) {
        this.alarmTime = alarmTime;
    }

    public String getAlarmStatus() {
        return alarmStatus;
    }

    public void setAlarmStatus(String alarmStatus) {
        this.alarmStatus = alarmStatus;
    }

    public Long getHandledBy() {
        return handledBy;
    }

    public void setHandledBy(Long handledBy) {
        this.handledBy = handledBy;
    }

    public java.time.LocalDateTime getHandledAt() {
        return handledAt;
    }

    public void setHandledAt(java.time.LocalDateTime handledAt) {
        this.handledAt = handledAt;
    }

    public String getHandleRemark() {
        return handleRemark;
    }

    public void setHandleRemark(String handleRemark) {
        this.handleRemark = handleRemark;
    }

    public java.time.LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(java.time.LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public java.time.LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(java.time.LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

}
