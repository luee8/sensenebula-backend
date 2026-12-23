package org.example.sensenebula.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * 人员新增/修改请求。
 */
public class PersonRequest {

    @NotNull(message = "所属人脸库不能为空")
    private Long libraryId;

    @NotBlank(message = "人员编号不能为空")
    private String personNo;

    @NotBlank(message = "姓名不能为空")
    private String name;

    private String gender;
    private String ageGroup;
    private String phone;
    private String photoUrl;
    private LocalDate validFrom;
    private LocalDate validTo;
    private Integer status;
    private Boolean syncEdge;

    public Long getLibraryId() {
        return libraryId;
    }

    public void setLibraryId(Long libraryId) {
        this.libraryId = libraryId;
    }

    public String getPersonNo() {
        return personNo;
    }

    public void setPersonNo(String personNo) {
        this.personNo = personNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Boolean getSyncEdge() {
        return syncEdge;
    }

    public void setSyncEdge(Boolean syncEdge) {
        this.syncEdge = syncEdge;
    }
}
