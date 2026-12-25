package org.example.sensenebula.service;

import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.dto.ChannelRequest;
import org.example.sensenebula.dto.DeviceRequest;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.Channel;
import org.example.sensenebula.model.Device;
import org.example.sensenebula.model.FaceLibrary;
import org.example.sensenebula.repository.ChannelRepository;
import org.example.sensenebula.repository.DeviceRepository;
import org.example.sensenebula.repository.FaceLibraryRepository;
import org.example.sensenebula.util.AesUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.List;

/**
 * 设备与通道服务。
 *
 * <p>设备管理是边缘数据入库的前置条件：边缘抓拍/告警只带 channel 数字和 camera_name，
 * 因此同步服务需要把它们解析为本系统的 channel_id。若通道尚未登记，本服务会按默认边缘节点
 * 自动补建一条通道，保证首次接入时数据不丢失。</p>
 */
@Service
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final ChannelRepository channelRepository;
    private final FaceLibraryRepository faceLibraryRepository;
    private final AppProperties properties;

    public DeviceService(DeviceRepository deviceRepository,
                         ChannelRepository channelRepository,
                         FaceLibraryRepository faceLibraryRepository,
                         AppProperties properties) {
        this.deviceRepository = deviceRepository;
        this.channelRepository = channelRepository;
        this.faceLibraryRepository = faceLibraryRepository;
        this.properties = properties;
    }

    public List<Device> listDevices() {
        return deviceRepository.findAll();
    }

    public List<Channel> listChannels() {
        return channelRepository.findAll();
    }

    public Device getDefaultEdgeDevice() {
        return deviceRepository.findFirstByDeviceTypeOrderByDeviceIdAsc("EDGE_NODE")
                .orElseGet(this::createDefaultEdgeDevice);
    }

    private Device createDefaultEdgeDevice() {
        Device device = new Device();
        device.setDeviceCode(properties.getEdge().getDeviceCode());
        device.setDeviceName(properties.getEdge().getDeviceName());
        device.setDeviceType("EDGE_NODE");
        device.setModel("SenseNebula-AIE");
        device.setPort(80);
        device.setProtocol("HTTP");
        device.setAccessUser(properties.getEdge().getUsername());
        device.setOnlineStatus(0);
        try {
            URI uri = URI.create(properties.getEdge().getBaseUrl());
            device.setIpAddress(uri.getHost() == null ? "127.0.0.1" : uri.getHost());
            if (uri.getPort() > 0) {
                device.setPort(uri.getPort());
            }
        } catch (Exception e) {
            device.setIpAddress("127.0.0.1");
        }
        return deviceRepository.save(device);
    }

    public Device createDevice(DeviceRequest request) {
        if (deviceRepository.findByDeviceCode(request.getDeviceCode()).isPresent()) {
            throw new BusinessException(409, "设备编码已存在：" + request.getDeviceCode());
        }
        Device device = new Device();
        applyDeviceFields(device, request);
        device.setOnlineStatus(0);
        return deviceRepository.save(device);
    }

    public Device updateDevice(Long id, DeviceRequest request) {
        Device device = deviceRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "设备不存在"));
        if (!device.getDeviceCode().equals(request.getDeviceCode())
                && deviceRepository.findByDeviceCode(request.getDeviceCode()).isPresent()) {
            throw new BusinessException(409, "设备编码已存在：" + request.getDeviceCode());
        }
        applyDeviceFields(device, request);
        return deviceRepository.save(device);
    }

    private void applyDeviceFields(Device device, DeviceRequest request) {
        device.setDeviceCode(request.getDeviceCode().trim());
        device.setDeviceName(request.getDeviceName().trim());
        device.setDeviceType(request.getDeviceType().trim());
        device.setModel(request.getModel());
        device.setIpAddress(request.getIpAddress().trim());
        device.setPort(request.getPort() == null ? 80 : request.getPort());
        device.setProtocol(StringUtils.hasText(request.getProtocol()) ? request.getProtocol() : "HTTP");
        device.setAccessUser(request.getAccessUser());
        // 课程项目中设备口令只用于运维记录；真正调用边缘接口的口令在 app.edge 配置中。
        if (StringUtils.hasText(request.getAccessSecret())) {
            String aesKey = properties.getSecurity().getAesKey();
            if (!StringUtils.hasText(aesKey) || aesKey.length() < 16) {
                throw new BusinessException(500, "AES_KEY 未配置或长度不足 16 位，无法安全保存设备口令");
            }
            // 设备口令入库前用 AES-GCM 加密；接口响应通过 @JsonIgnore 隐藏。
            device.setAccessSecret(AesUtils.encrypt(request.getAccessSecret(), aesKey));
        }
        device.setRemark(request.getRemark());
    }

    public Channel createChannel(ChannelRequest request) {
        if (channelRepository.findByEdgeIdAndChannelNo(request.getEdgeId(), request.getChannelNo()).isPresent()) {
            throw new BusinessException(409, "该边缘节点下通道编号已存在");
        }
        Channel channel = new Channel();
        channel.setEdgeId(request.getEdgeId());
        applyChannelFields(channel, request);
        return channelRepository.save(channel);
    }

    public Channel updateChannel(Long id, ChannelRequest request) {
        Channel channel = channelRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "通道不存在"));
        applyChannelFields(channel, request);
        return channelRepository.save(channel);
    }

    private void applyChannelFields(Channel channel, ChannelRequest request) {
        Device edge = deviceRepository.findById(request.getEdgeId())
                .orElseThrow(() -> new BusinessException(404, "所属边缘节点不存在"));
        if (!"EDGE_NODE".equals(edge.getDeviceType())) {
            throw new BusinessException(400, "edgeId 必须是边缘节点类型");
        }
        if (request.getCameraId() != null) {
            Device camera = deviceRepository.findById(request.getCameraId())
                    .orElseThrow(() -> new BusinessException(404, "摄像头不存在"));
            if (!"CAMERA".equals(camera.getDeviceType())) {
                throw new BusinessException(400, "cameraId 必须是摄像头类型");
            }
        }
        if (request.getFaceLibraryId() != null && !faceLibraryRepository.existsById(request.getFaceLibraryId())) {
            throw new BusinessException(404, "绑定的人脸库不存在");
        }
        channel.setEdgeId(request.getEdgeId());
        channel.setCameraId(request.getCameraId());
        channel.setChannelNo(request.getChannelNo().trim());
        channel.setChannelName(request.getChannelName().trim());
        channel.setFaceLibraryId(request.getFaceLibraryId());
        channel.setStreamUrl(request.getStreamUrl());
        channel.setStatus(request.getStatus() == null ? 1 : request.getStatus());
    }

    /**
     * 解析边缘抓拍/告警中的通道号；找不到时自动补建。
     * 边缘只返回通道数字（1、2...），这里转成字符串匹配。
     */
    @Transactional
    public Channel resolveChannel(String edgeChannelNo, String cameraName) {
        if (!StringUtils.hasText(edgeChannelNo)) {
            throw new BusinessException(500, "边缘记录缺少通道号");
        }
        String channelNo = edgeChannelNo.trim();
        Channel channel = channelRepository.findFirstByChannelNoOrderByChannelIdAsc(channelNo).orElse(null);

        Device camera = null;
        if (StringUtils.hasText(cameraName)) {
            camera = deviceRepository.findFirstByDeviceName(cameraName.trim()).orElse(null);
        }

        if (channel == null) {
            Device edge = getDefaultEdgeDevice();
            channel = new Channel();
            channel.setEdgeId(edge.getDeviceId());
            channel.setChannelNo(channelNo);
            channel.setChannelName(StringUtils.hasText(cameraName) ? cameraName.trim() : "边缘通道" + channelNo);
            channel.setCameraId(camera == null ? null : camera.getDeviceId());
            channel.setStatus(1);
            channel = channelRepository.save(channel);
        } else if (channel.getCameraId() == null && camera != null) {
            channel.setCameraId(camera.getDeviceId());
            channel = channelRepository.save(channel);
        }
        return channel;
    }

    /** 更新边缘节点在线状态和最后心跳时间。 */
    public void markEdgeOnline(boolean online) {
        Device edge = getDefaultEdgeDevice();
        edge.setOnlineStatus(online ? 1 : 0);
        if (online) {
            edge.setLastHeartbeatAt(java.time.LocalDateTime.now());
        }
        deviceRepository.save(edge);
    }
}
