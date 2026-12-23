package org.example.sensenebula.dto;

import javax.validation.constraints.NotBlank;

/**
 * 人脸库新增/修改请求。
 */
public class LibraryRequest {

    @NotBlank(message = "人脸库名称不能为空")
    private String libraryName;

    @NotBlank(message = "人脸库类型不能为空")
    private String libraryType;

    private String description;
    private Integer status;
    /** 是否立即调用边缘节点接口同步；默认为 true。 */
    private Boolean syncEdge;

    public String getLibraryName() {
        return libraryName;
    }

    public void setLibraryName(String libraryName) {
        this.libraryName = libraryName;
    }

    public String getLibraryType() {
        return libraryType;
    }

    public void setLibraryType(String libraryType) {
        this.libraryType = libraryType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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
