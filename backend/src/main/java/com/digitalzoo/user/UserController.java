package com.digitalzoo.user;

import com.digitalzoo.auth.*;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('user.manage')")
public class UserController {
    public record StaffRequest(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=120) String displayName,
            @NotBlank @Size(max=32) String staffNumber,@Pattern(regexp="VETERINARIAN|ANIMAL_KEEPER|MAINTENANCE|VISITOR_GUIDE|SECURITY") @NotNull String designation,
            @NotNull LocalDate employmentStart,@NotNull @Size(max=100) Set<String> permissions) { }
    public record StatusRequest(@NotNull @Pattern(regexp="ACTIVE|INACTIVE") String status) { }
    public record AdminRequest(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=2,max=120) String displayName) { }
    public record Grants(@NotNull @Size(max=100) Set<String> codes) { }
    private final UserAdministration admin;private final AuthService auth;private final JdbcTemplate jdbc;private final StaffInvitationService invitations;private final AuthMailService mail;
    public UserController(UserAdministration admin,AuthService auth,JdbcTemplate jdbc,StaffInvitationService invitations,AuthMailService mail) { this.admin=admin;this.auth=auth;this.jdbc=jdbc;this.invitations=invitations;this.mail=mail; }
    @GetMapping("/users") public Map<String,Object> users(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="displayName") String sort) {
        if(page<0||size<1||size>100||search.length()>120) throw new ApiException(400,"INVALID_PAGE","Page, size or search is invalid");
        String order=Map.of("displayName","u.display_name","email","u.email_normalized","createdAt","u.created_at").get(sort);
        if(order==null) throw new ApiException(400,"INVALID_SORT","Unsupported sort field");
        String filter=" WHERE (?='' OR u.display_name LIKE ? OR u.email_normalized LIKE ? OR EXISTS (SELECT 1 FROM user_roles search_ur JOIN roles search_r ON search_r.id=search_ur.role_id WHERE search_ur.user_id=u.id AND search_r.code LIKE ?)) AND (?='' OR u.status=?)";
        Object[] parameters={search,"%"+search+"%","%"+search+"%","%"+search+"%",status,status};
        Long count=jdbc.queryForObject("SELECT COUNT(*) FROM users u"+filter,Long.class,parameters);
        var args=new ArrayList<Object>(List.of(parameters));args.add(size);args.add((long)page*size);
        var items=jdbc.queryForList("SELECT u.id,u.email,u.display_name AS displayName,u.status,u.version,s.staff_number AS staffNumber,s.designation,"
                +"(SELECT GROUP_CONCAT(r.code ORDER BY r.code) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id) AS roles "
                +"FROM users u LEFT JOIN staff_profiles s ON s.user_id=u.id"+filter+" ORDER BY "+order+",u.id LIMIT ? OFFSET ?",args.toArray());
        invitations.addStatuses(items);
        return Map.of("items",items,"page",page,"size",size,"totalElements",count==null?0:count);
    }
    @GetMapping("/users/{id}") public AuthDtos.UserView user(@PathVariable String id) { return auth.me(id); }
    @PostMapping("/admin/staff") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public AuthDtos.UserView staff(@AuthenticationPrincipal CurrentUser actor,@Valid @RequestBody StaffRequest body) { return admin.staff(actor.id(),body); }
    @PostMapping("/admin/admins") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public AuthDtos.UserView administrator(@AuthenticationPrincipal CurrentUser actor,@Valid @RequestBody AdminRequest body) { return admin.administrator(actor.id(),body); }
    @GetMapping("/admin/staff/invitations/delivery") public AuthMailService.DeliveryConfiguration delivery() { return mail.configuration(); }
    @PostMapping("/admin/staff/{id}/invitation") @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public AuthDtos.Message resend(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id) { invitations.resend(actor.id(),id);return new AuthDtos.Message("A replacement activation message is queued; previous activation links are invalid."); }
    @PostMapping("/admin/admins/{id}/invitation") @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public AuthDtos.Message resendAdmin(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id) { return resend(actor,id); }
    @PatchMapping("/users/{id}/status") public AuthDtos.UserView status(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id,@Valid @RequestBody StatusRequest body) { return admin.status(actor.id(),id,body.status()); }
    @PutMapping("/users/{id}/roles") public AuthDtos.UserView roles(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id,@Valid @RequestBody Grants body) { return admin.grants(actor.id(),id,body.codes(),null); }
    @PutMapping("/users/{id}/permissions") public AuthDtos.UserView grants(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id,@Valid @RequestBody Grants body) { return admin.grants(actor.id(),id,null,body.codes()); }
    @GetMapping("/permissions") public List<Map<String,Object>> permissions() { return jdbc.queryForList("SELECT id,code,description FROM permissions ORDER BY code"); }
    @GetMapping("/roles") public List<Map<String,Object>> roles() { return jdbc.queryForList("SELECT r.id,r.code,r.name,GROUP_CONCAT(p.code ORDER BY p.code) AS permissions FROM roles r LEFT JOIN role_permissions rp ON rp.role_id=r.id LEFT JOIN permissions p ON p.id=rp.permission_id GROUP BY r.id,r.code,r.name ORDER BY r.code"); }
    @PutMapping("/roles/{id}/permissions") public void rolePermissions(@AuthenticationPrincipal CurrentUser actor,@PathVariable String id,@Valid @RequestBody Grants body) { admin.rolePermissions(actor.id(),id,body.codes()); }
}
