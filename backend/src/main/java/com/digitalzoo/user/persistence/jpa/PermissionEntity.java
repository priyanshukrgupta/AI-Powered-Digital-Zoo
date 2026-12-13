package com.digitalzoo.user.persistence.jpa;

import jakarta.persistence.*;

@Entity @Table(name="permissions")
public class PermissionEntity {
    @Id @Column(length=36,columnDefinition="char(36)") public String id;
    @Column(nullable=false,length=80) public String code;
    @Column(nullable=false) public String description;
}
