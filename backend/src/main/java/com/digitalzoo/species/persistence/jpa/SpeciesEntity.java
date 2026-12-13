package com.digitalzoo.species.persistence.jpa;
import com.digitalzoo.common.MutableEntity;
import jakarta.persistence.*;
@Entity @Table(name="species")
public class SpeciesEntity extends MutableEntity {
    @Column(length=32,nullable=false) public String speciesCode;
    @Column(length=120,nullable=false) public String commonName;
    @Column(length=180,nullable=false) public String scientificName;
    @Column(length=32,nullable=false) public String category;
    @Column(length=32,nullable=false) public String dietType;
    @Column(length=32,nullable=false) public String conservationStatus;
    @Column(columnDefinition="text") public String description;
    public boolean active=true;
    public boolean isDemo;
}
