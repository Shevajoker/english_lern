package org.od.ing.api;

import jakarta.validation.Valid;
import org.od.ing.api.dto.DeviceRequest;
import org.od.ing.api.dto.DeviceResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DeviceController {

    private final PlayerService playerService;

    public DeviceController(PlayerService playerService) {
        this.playerService = playerService;
    }

    @PostMapping("/device")
    public DeviceResponse register(@Valid @RequestBody DeviceRequest request) {
        return playerService.register(request.deviceId(), request.nickname());
    }
}