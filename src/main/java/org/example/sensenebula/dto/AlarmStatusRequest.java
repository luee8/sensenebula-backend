package org.example.sensenebula.dto;

import javax.validation.constraints.NotBlank;

/**
 * 告警处置状态更新请求。
 * status 允许值：PROCESSING / HANDLED / IGNORED / PENDING（重新打开）。
 */
public class AlarmStatusRequest {

    @NotBlank(message = "目标状态不能为空")
    private String status;

    private String remark;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
