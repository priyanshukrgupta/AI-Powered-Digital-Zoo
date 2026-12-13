package com.digitalzoo.user.persistence.jpa;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

@Entity @Table(name="roles")
public class RoleEntity {
    @Id @Column(length=36,columnDefinition="char(36)") public String id;
    @Column(nullable=false,length=32) public String code;
    @Column(nullable=false,length=80) public String name;
    @ManyToMany @JoinTable(name="role_permissions",joinColumns=@JoinColumn(name="role_id"),inverseJoinColumns=@JoinColumn(name="permission_id"))
    public Set<PermissionEntity> permissions=new HashSet<>();
}
