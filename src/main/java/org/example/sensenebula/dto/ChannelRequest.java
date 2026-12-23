package org.example.sensenebula.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 通道配置/绑定请求。
 */
public class ChannelRequest {

    @NotNull(message = "所属边缘节点不能为空")
    private Long edgeId;

    private Long cameraId;

    @NotBlank(message = "通道编号不能为空")
    private String channelNo;

    @NotBlank(message = "通道名称不能为空")
    private String channelName;

    private Long faceLibraryId;
    private String streamUrl;
    private Integer status;

    public Long getEdgeId() {
        return edgeId;
    }

    public void setEdgeId(Long edgeId) {
        this.edgeId = edgeId;
    }

    public Long getCameraId() {
        return cameraId;
    }

    public void setCameraId(Long cameraId) {
        this.cameraId = cameraId;
    }

    public String getChannelNo() {
        return channelNo;
    }

    public void setChannelNo(String channelNo) {
        this.channelNo = channelNo;
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public Long getFaceLibraryId() {
        return faceLibraryId;
    }

    public void setFaceLibraryId(Long faceLibraryId) {
        this.faceLibraryId = faceLibraryId;
    }

    public String getStreamUrl() {
        return streamUrl;
    }

    public void setStreamUrl(String streamUrl) {
        this.streamUrl = streamUrl;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
