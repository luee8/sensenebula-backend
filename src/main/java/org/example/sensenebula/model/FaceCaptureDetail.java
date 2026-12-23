package org.example.sensenebula.model;


import javax.persistence.*;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 人脸抓拍明细实体（face_capture_detail），与 capture_record 共享主键。
 */
@Entity
@Table(name = "face_capture_detail")
public class FaceCaptureDetail {

    @Id
    @Column(name = "capture_id")
    private Long captureId;

    @Column(name = "face_library_id")
    private Long faceLibraryId;

    @Column(name = "person_id")
    private Long personId;

    @Column(name = "similarity")
    private java.math.BigDecimal similarity;

    @Column(name = "match_result", nullable = false, length = 20)
    private String matchResult = "UNKNOWN";

    @Column(name = "gender", length = 20)
    private String gender;

    @Column(name = "age_group", length = 20)
    private String ageGroup;

    @Column(name = "has_mask")
    private Integer hasMask;

    @Column(name = "has_hat")
    private Integer hasHat;

    @Column(name = "has_glasses")
    private Integer hasGlasses;

    @Column(name = "has_mustache")
    private Integer hasMustache;

    @Column(name = "expression", length = 20)
    private String expression;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private java.time.LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private java.time.LocalDateTime updatedAt;

    public Long getCaptureId() {
        return captureId;
    }

    public void setCaptureId(Long captureId) {
        this.captureId = captureId;
    }

    public Long getFaceLibraryId() {
        return faceLibraryId;
    }

    public void setFaceLibraryId(Long faceLibraryId) {
        this.faceLibraryId = faceLibraryId;
    }

    public Long getPersonId() {
        return personId;
    }

    public void setPersonId(Long personId) {
        this.personId = personId;
    }

    public java.math.BigDecimal getSimilarity() {
        return similarity;
    }

    public void setSimilarity(java.math.BigDecimal similarity) {
        this.similarity = similarity;
    }

    public String getMatchResult() {
        return matchResult;
    }

    public void setMatchResult(String matchResult) {
        this.matchResult = matchResult;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getAgeGroup() {
        return ageGroup;
    }

    public void setAgeGroup(String ageGroup) {
        this.ageGroup = ageGroup;
    }

    public Integer getHasMask() {
        return hasMask;
    }

    public void setHasMask(Integer hasMask) {
        this.hasMask = hasMask;
    }

    public Integer getHasHat() {
        return hasHat;
    }

    public void setHasHat(Integer hasHat) {
        this.hasHat = hasHat;
    }

    public Integer getHasGlasses() {
        return hasGlasses;
    }

    public void setHasGlasses(Integer hasGlasses) {
        this.hasGlasses = hasGlasses;
    }

    public Integer getHasMustache() {
        return hasMustache;
    }

    public void setHasMustache(Integer hasMustache) {
        this.hasMustache = hasMustache;
    }

    public String getExpression() {
        return expression;
    }

    public void setExpression(String expression) {
        this.expression = expression;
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
