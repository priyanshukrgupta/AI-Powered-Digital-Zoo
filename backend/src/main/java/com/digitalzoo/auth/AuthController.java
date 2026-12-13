package com.digitalzoo.auth;

import com.digitalzoo.common.ApiException;
import com.digitalzoo.security.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/auth")
public class AuthController {
    public static final String REFRESH_COOKIE="ZOO_REFRESH";
    private final AuthService auth;private final AuthSettings settings;
    public AuthController(AuthService auth,AuthSettings settings) { this.auth=auth;this.settings=settings; }
    @GetMapping("/csrf") public Map<String,String> csrf(CsrfToken csrf) { return Map.of("headerName",csrf.getHeaderName(),"token",csrf.getToken()); }
    @PostMapping("/register") public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.Register body,HttpServletResponse response) {
        return ResponseEntity.status(201).body(issue(auth.register(body),response));
    }
    @PostMapping("/login") public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.Login body,HttpServletResponse response) { return issue(auth.login(body),response); }
    @PostMapping("/refresh") public AuthDtos.AuthResponse refresh(@CookieValue(name=REFRESH_COOKIE,required=false) String token,HttpServletResponse response) { return issue(auth.refresh(token),response); }
    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name=REFRESH_COOKIE,required=false) String token,HttpServletResponse response) { auth.logout(token);cookie(response,"",true); }
    @GetMapping("/me") public AuthDtos.UserView me(@AuthenticationPrincipal CurrentUser user) { return auth.me(user.id()); }
    @PatchMapping("/profile") public AuthDtos.UserView update(@AuthenticationPrincipal CurrentUser user,@Valid @RequestBody AuthDtos.ProfileUpdate body) { return auth.update(user.id(),body); }
    @PostMapping("/change-password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@AuthenticationPrincipal CurrentUser user,@Valid @RequestBody AuthDtos.ChangePassword body,HttpServletResponse response) { auth.changePassword(user.id(),body);cookie(response,"",true); }
    @PostMapping("/forgot-password") @ResponseStatus(HttpStatus.ACCEPTED)
    public AuthDtos.Message forgot(@Valid @RequestBody AuthDtos.Forgot body) { auth.forgot(body.email());return new AuthDtos.Message("If an eligible account exists, password-reset instructions will be delivered through the configured mail channel."); }
    @PostMapping("/reset-password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody AuthDtos.Reset body) { auth.reset(body,"PASSWORD_RESET"); }
    @PostMapping("/activate-staff") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void activate(@Valid @RequestBody AuthDtos.Reset body) { auth.reset(body,"STAFF_ACTIVATION"); }
    private AuthDtos.AuthResponse issue(AuthService.Issue result,HttpServletResponse response) {
        if(result.error()!=null) { cookie(response,"",true);throw new ApiException(401,"AUTHENTICATION_FAILED",result.error()); }
        cookie(response,result.refreshToken(),false);return result.response();
    }
    private void cookie(HttpServletResponse response,String value,boolean clear) {
        response.addHeader(HttpHeaders.SET_COOKIE,ResponseCookie.from(REFRESH_COOKIE,value).httpOnly(true).secure(settings.cookieSecure())
                .sameSite("Strict").path("/api/v1/auth").maxAge(clear?Duration.ZERO:Duration.ofDays(settings.refreshDays())).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store");
    }
}
