package org.example.sensenebula.model;


import javax.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 人脸抓拍记录主表实体（capture_record）。
 */
@Entity
@Table(name = "capture_record")
public class CaptureRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "capture_id")
    private Long captureId;

    @Column(name = "channel_id", nullable = false)
    private Long channelId;

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType = "EDGE_API";

    @Column(name = "source_record_id", nullable = false, length = 80)
    private String sourceRecordId;

    @Column(name = "capture_time", nullable = false)
    private java.time.LocalDateTime captureTime;

    @Column(name = "trigger_type", length = 50)
    private String triggerType;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "quality_score")
    private java.math.BigDecimal qualityScore;

    @Column(name = "status", nullable = false)
    private Integer status = 1;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private java.time.LocalDateTime createdAt;

    public Long getCaptureId() {
        return captureId;
    }

    public void setCaptureId(Long captureId) {
        this.captureId = captureId;
    }

    public Long getChannelId() {
        return channelId;
    }

    public void setChannelId(Long channelId) {
        this.channelId = channelId;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public String getSourceRecordId() {
        return sourceRecordId;
    }

    public void setSourceRecordId(String sourceRecordId) {
        this.sourceRecordId = sourceRecordId;
    }

    public java.time.LocalDateTime getCaptureTime() {
        return captureTime;
    }

    public void setCaptureTime(java.time.LocalDateTime captureTime) {
        this.captureTime = captureTime;
    }

    public String getTriggerType() {
        return triggerType;
    }

    public void setTriggerType(String triggerType) {
        this.triggerType = triggerType;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public java.math.BigDecimal getQualityScore() {
        return qualityScore;
    }

    public void setQualityScore(java.math.BigDecimal qualityScore) {
        this.qualityScore = qualityScore;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public java.time.LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(java.time.LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
