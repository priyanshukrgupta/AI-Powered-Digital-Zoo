package com.digitalzoo.enclosure.persistence.jpa;
import com.digitalzoo.common.MutableEntity;
import jakarta.persistence.*;
@Entity @Table(name="enclosures")
public class EnclosureEntity extends MutableEntity {
    @Column(nullable=false,length=32) public String code;
    @Column(nullable=false,length=120) public String name;
    @Column(nullable=false,length=40) public String enclosureType;
    @Column(nullable=false,columnDefinition="char(36)") public String locationId;
    public int maxCapacity;
    @Column(nullable=false,columnDefinition="text") public String habitatDescription;
    @Column(columnDefinition="text") public String environmentRequirements;
    @Column(nullable=false,length=24) public String maintenanceStatus="OPEN";
    public boolean active=true;
    public boolean isDemo;
}
