package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.ChannelRequest;
import org.example.sensenebula.dto.DeviceRequest;
import org.example.sensenebula.model.Channel;
import org.example.sensenebula.model.Device;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.DeviceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 设备与通道管理接口。
 */
@RestController
@RequestMapping("/api")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @GetMapping("/devices")
    public ApiResponse<List<Device>> devices() {
        return ApiResponse.ok(deviceService.listDevices());
    }

    @PostMapping("/devices")
    @RequireRole({"ADMIN"})
    public ApiResponse<Device> createDevice(@Valid @RequestBody DeviceRequest request) {
        return ApiResponse.ok(deviceService.createDevice(request));
    }

    @PutMapping("/devices/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<Device> updateDevice(@PathVariable Long id, @Valid @RequestBody DeviceRequest request) {
        return ApiResponse.ok(deviceService.updateDevice(id, request));
    }

    @GetMapping("/channels")
    public ApiResponse<List<Channel>> channels() {
        return ApiResponse.ok(deviceService.listChannels());
    }

    @PostMapping("/channels")
    @RequireRole({"ADMIN"})
    public ApiResponse<Channel> createChannel(@Valid @RequestBody ChannelRequest request) {
        return ApiResponse.ok(deviceService.createChannel(request));
    }

    @PutMapping("/channels/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<Channel> updateChannel(@PathVariable Long id, @Valid @RequestBody ChannelRequest request) {
        return ApiResponse.ok(deviceService.updateChannel(id, request));
    }
}
