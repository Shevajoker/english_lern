package org.od.ing.api;

import org.od.ing.api.dto.DeviceResponse;
import org.od.ing.api.dto.PlayerView;
import org.od.ing.domain.Device;
import org.od.ing.domain.Player;
import org.od.ing.repo.DeviceRepository;
import org.od.ing.repo.PlayerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class PlayerService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final DeviceRepository deviceRepository;
    private final PlayerRepository playerRepository;

    public PlayerService(DeviceRepository deviceRepository, PlayerRepository playerRepository) {
        this.deviceRepository = deviceRepository;
        this.playerRepository = playerRepository;
    }

    @Transactional
    public DeviceResponse register(UUID deviceId, String nickname) {
        UUID deviceKey = deviceId != null ? deviceId : UUID.randomUUID();
        Device device = deviceRepository.findById(deviceKey).orElseGet(() -> {
            Device d = new Device(deviceKey, Instant.now());
            return deviceRepository.save(d);
        });

        Player player = playerRepository.findByDeviceId(device.getId()).orElseGet(() -> {
            Player p = new Player();
            p.setId(UUID.randomUUID());
            p.setDeviceId(device.getId());
            p.setNickname(nickname.trim());
            p.setToken(newToken());
            p.setCreatedAt(Instant.now());
            return playerRepository.save(p);
        });

        return new DeviceResponse(device.getId(), new PlayerView(player.getId(), player.getNickname(), player.getToken()));
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}