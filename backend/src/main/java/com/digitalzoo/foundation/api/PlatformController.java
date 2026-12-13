package com.digitalzoo.foundation.api;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformController {
    private final org.springframework.core.env.Environment environment;
    public PlatformController(org.springframework.core.env.Environment environment){this.environment=environment;}
    @GetMapping
    @Operation(summary = "Read non-sensitive foundation build information")
    public PlatformResponse platform() {
        var profiles=java.util.Arrays.asList(environment.getActiveProfiles());
        return new PlatformResponse("AI-Powered Digital Zoo", "0.1.0", "STAGE_1", true,profiles.contains("integration")?"TEST":profiles.contains("dev")?"LOCAL":"PRODUCTION");
    }

    public record PlatformResponse(String name, String version, String phase, boolean authenticationImplemented,String environment) { }
}
