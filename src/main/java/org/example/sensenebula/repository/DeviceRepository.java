package org.example.sensenebula.repository;

import org.example.sensenebula.model.Device;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 设备数据访问。
 */
public interface DeviceRepository extends JpaRepository<Device, Long> {
    Optional<Device> findByDeviceCode(String deviceCode);

    Optional<Device> findFirstByDeviceTypeOrderByDeviceIdAsc(String deviceType);

    Optional<Device> findFirstByDeviceName(String deviceName);

    List<Device> findByDeviceType(String deviceType);
}
