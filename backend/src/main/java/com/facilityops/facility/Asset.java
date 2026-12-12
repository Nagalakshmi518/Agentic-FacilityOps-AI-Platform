package com.facilityops.facility;

import com.facilityops.common.model.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "assets")
public class Asset extends AuditableEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "asset_tag", nullable = false, unique = true, length = 60)
    private String assetTag;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "asset_type", nullable = false, length = 40)
    private String assetType;

    @Column(name = "zone_name", nullable = false, length = 100)
    private String zoneName;

    @Column(length = 100)
    private String manufacturer;

    @Column(name = "rated_power_kw", nullable = false)
    private double ratedPowerKw;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "installed_at")
    private Instant installedAt;

    public Asset() {}

    public Asset(UUID id, Facility facility, String assetTag, String name, String assetType, String zoneName,
                 String manufacturer, double ratedPowerKw, String status, Instant installedAt) {
        this.id = id;
        this.facility = facility;
        this.assetTag = assetTag;
        this.name = name;
        this.assetType = assetType;
        this.zoneName = zoneName;
        this.manufacturer = manufacturer;
        this.ratedPowerKw = ratedPowerKw;
        this.status = status;
        this.installedAt = installedAt;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getAssetTag() { return assetTag; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAssetType() { return assetType; }
    public String getZoneName() { return zoneName; }
    public String getManufacturer() { return manufacturer; }
    public double getRatedPowerKw() { return ratedPowerKw; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getInstalledAt() { return installedAt; }
}
