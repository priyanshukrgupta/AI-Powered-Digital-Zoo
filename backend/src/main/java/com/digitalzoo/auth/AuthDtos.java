package com.digitalzoo.auth;

import com.digitalzoo.security.CurrentUser;
import jakarta.validation.constraints.*;
import java.util.Set;

public final class AuthDtos {
    private AuthDtos() { }
    public record Register(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=120) String displayName,@NotBlank @Size(min=12,max=72) String password) { }
    public record Login(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=72) String password) { }
    public record Forgot(@NotBlank @Email @Size(max=254) String email) { }
    public record Reset(@NotBlank @Size(max=256) String token,@NotBlank @Size(min=12,max=72) String password) { }
    public record ChangePassword(@NotBlank @Size(max=72) String currentPassword,@NotBlank @Size(min=12,max=72) String newPassword) { }
    public record ProfileUpdate(@NotBlank @Size(min=2,max=120) String displayName,@Size(max=32) String phone,@Pattern(regexp="en|hi|kn") String preferredLanguage) { }
    public record UserView(String id,String email,String displayName,String phone,String preferredLanguage,String status,Set<String> roles,Set<String> permissions,Set<String> directPermissions,long version) { }
    public record AuthResponse(String accessToken,long expiresIn,UserView user) { }
    public record Message(String message) { }
}
