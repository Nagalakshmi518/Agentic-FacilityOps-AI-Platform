package com.facilityops.facility;

import com.facilityops.common.model.AuditableEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "facilities")
public class Facility extends AuditableEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "facility_type", nullable = false, length = 40)
    private String facilityType;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(name = "total_area_sqft", nullable = false)
    private double totalAreaSqft;

    @Column(nullable = false)
    private int floors;

    @Column(name = "max_occupancy", nullable = false)
    private int maxOccupancy;

    @Column(nullable = false, length = 32)
    private String status;

    public Facility() {}

    public Facility(UUID id, String code, String name, String facilityType, String city, String address,
                    double totalAreaSqft, int floors, int maxOccupancy, String status) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.facilityType = facilityType;
        this.city = city;
        this.address = address;
        this.totalAreaSqft = totalAreaSqft;
        this.floors = floors;
        this.maxOccupancy = maxOccupancy;
        this.status = status;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getFacilityType() { return facilityType; }
    public void setFacilityType(String facilityType) { this.facilityType = facilityType; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public double getTotalAreaSqft() { return totalAreaSqft; }
    public void setTotalAreaSqft(double totalAreaSqft) { this.totalAreaSqft = totalAreaSqft; }
    public int getFloors() { return floors; }
    public void setFloors(int floors) { this.floors = floors; }
    public int getMaxOccupancy() { return maxOccupancy; }
    public void setMaxOccupancy(int maxOccupancy) { this.maxOccupancy = maxOccupancy; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
