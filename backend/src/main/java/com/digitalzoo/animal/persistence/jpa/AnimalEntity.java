package com.digitalzoo.animal.persistence.jpa;
import com.digitalzoo.common.MutableEntity;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="animals")
public class AnimalEntity extends MutableEntity {
    @Column(nullable=false,length=32) public String animalCode;
    @Column(nullable=false,length=120) public String name;
    @Column(nullable=false,columnDefinition="char(36)") public String speciesId;
    @Column(nullable=false,length=16) public String gender;
    public LocalDate birthDate;
    public Integer estimatedBirthYear;
    @Column(length=255) public String origin;
    @Column(length=80) public String originCountry;
    @Column(length=16) public String referenceAsset;
    @Column(columnDefinition="text") public String dietNotes;
    @Column(nullable=false) public LocalDate registrationDate;
    @Column(columnDefinition="text") public String operationalDescription;
    @Column(nullable=false,length=24) public String healthStatus="HEALTHY";
    @Column(nullable=false,length=24) public String lifecycleStatus="ACTIVE";
    public Instant archivedAt;
    public boolean isDemo;
}
