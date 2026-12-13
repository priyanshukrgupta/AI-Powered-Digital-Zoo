package com.digitalzoo.user.persistence.jpa;

import com.digitalzoo.common.MutableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity @Table(name="users")
public class UserEntity extends MutableEntity {
    @Column(nullable=false,length=254) public String email;
    @Column(nullable=false,length=254) public String emailNormalized;
    @Column(nullable=false,length=100) public String passwordHash;
    @Column(nullable=false,length=120) public String displayName;
    @Column(length=32) public String phone;
    @Column(nullable=false,length=24) public String status="ACTIVE";
    public long securityVersion;
    public Instant lastLoginAt;
    @ManyToMany @JoinTable(name="user_roles",joinColumns=@JoinColumn(name="user_id"),inverseJoinColumns=@JoinColumn(name="role_id"))
    public Set<RoleEntity> roles=new HashSet<>();
    @ManyToMany @JoinTable(name="user_permissions",joinColumns=@JoinColumn(name="user_id"),inverseJoinColumns=@JoinColumn(name="permission_id"))
    public Set<PermissionEntity> permissions=new HashSet<>();
}
