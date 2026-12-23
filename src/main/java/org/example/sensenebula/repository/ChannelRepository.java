package org.example.sensenebula.repository;

import org.example.sensenebula.model.Channel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 视频通道数据访问。
 */
public interface ChannelRepository extends JpaRepository<Channel, Long> {
    Optional<Channel> findFirstByChannelNoOrderByChannelIdAsc(String channelNo);

    Optional<Channel> findByEdgeIdAndChannelNo(Long edgeId, String channelNo);

    List<Channel> findByEdgeId(Long edgeId);

    List<Channel> findByFaceLibraryId(Long faceLibraryId);
}
