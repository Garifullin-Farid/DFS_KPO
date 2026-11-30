package ru.dfs.coordinator.profile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.dfs.coordinator.security.AuthUser;

@Tag(name = "Профиль")
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "Профиль пользователя: квота и занятое место")
    @GetMapping
    public ProfileResponse profile(@Parameter(hidden = true) @AuthenticationPrincipal AuthUser user) {
        return profileService.getProfile(user.id());
    }
}
