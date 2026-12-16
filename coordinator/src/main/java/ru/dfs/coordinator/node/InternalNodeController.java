package ru.dfs.coordinator.node;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.dfs.coordinator.common.ApiException;
import ru.dfs.coordinator.config.StorageProperties;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Tag(name = "Узлы хранения")
@SecurityRequirements
@RestController
@RequestMapping("/api/internal/nodes")
public class InternalNodeController {

    private final NodeRegistry registry;
    private final byte[] secret;

    public InternalNodeController(NodeRegistry registry, StorageProperties props) {
        this.registry = registry;
        this.secret = props.nodeSecret().getBytes(StandardCharsets.UTF_8);
    }

    @Operation(summary = "Сигнал жизни узла хранения: регистрирует узел и обновляет его состояние")
    @PostMapping("/heartbeat")
    public void heartbeat(@RequestHeader(value = "X-Node-Secret", required = false) String given,
                          @Valid @RequestBody HeartbeatRequest request) {
        byte[] actual = given == null ? new byte[0] : given.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(secret, actual)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Неверный секрет узла");
        }
        registry.heartbeat(request.address(), request.capacityBytes(), request.usedBytes());
    }
}
