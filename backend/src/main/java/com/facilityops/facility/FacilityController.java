package com.facilityops.facility;

import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import com.facilityops.common.exception.ApiException;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Transactional
public class FacilityController {

    public record FacilityDto(UUID id, String code, String name, String facilityType, String city, String address,
                              double totalAreaSqft, int floors, int maxOccupancy, String status) {
        public static FacilityDto from(Facility f) {
            return new FacilityDto(f.getId(), f.getCode(), f.getName(), f.getFacilityType(), f.getCity(),
                    f.getAddress(), f.getTotalAreaSqft(), f.getFloors(), f.getMaxOccupancy(), f.getStatus());
        }
    }

    public record CreateFacilityRequest(
            @NotBlank String code, @NotBlank String name, @NotBlank String facilityType,
            @NotBlank String city, @NotBlank String address,
            @Positive double totalAreaSqft, @Min(1) int floors, @Min(1) int maxOccupancy, String status
    ) {}

    public record AssetDto(UUID id, UUID facilityId, String facilityName, String assetTag, String name,
                           String assetType, String zoneName, String manufacturer, double ratedPowerKw, String status) {
        public static AssetDto from(Asset a) {
            return new AssetDto(a.getId(), a.getFacility().getId(), a.getFacility().getName(), a.getAssetTag(),
                    a.getName(), a.getAssetType(), a.getZoneName(), a.getManufacturer(), a.getRatedPowerKw(), a.getStatus());
        }
    }

    public record CreateAssetRequest(
            @NotNull UUID facilityId, @NotBlank String assetTag, @NotBlank String name, @NotBlank String assetType,
            @NotBlank String zoneName, String manufacturer, @Min(0) double ratedPowerKw, String status
    ) {}

    private final FacilityRepository facilityRepository;
    private final AssetRepository assetRepository;

    public FacilityController(FacilityRepository facilityRepository, AssetRepository assetRepository) {
        this.facilityRepository = facilityRepository;
        this.assetRepository = assetRepository;
    }

    @GetMapping("/facilities")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<FacilityDto>> listFacilities(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<Facility> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (city != null && !city.isBlank()) p.add(cb.equal(cb.lower(root.get("city")), city.toLowerCase()));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status.toUpperCase()));
            if (search != null && !search.isBlank()) {
                String like = "%" + search.toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like), cb.like(cb.lower(root.get("code")), like)));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = facilityRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, FacilityDto::from));
    }

    @PostMapping("/facilities")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<FacilityDto> createFacility(@Valid @RequestBody CreateFacilityRequest req) {
        if (facilityRepository.findByCode(req.code()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "FACILITY_CODE_EXISTS", "Facility code already exists");
        }
        String st = req.status() != null && !req.status().isBlank() ? req.status().toUpperCase() : "ACTIVE";
        Facility saved = facilityRepository.save(new Facility(
                UUID.randomUUID(), req.code().toUpperCase(), req.name(), req.facilityType().toUpperCase(),
                req.city(), req.address(), req.totalAreaSqft(), req.floors(), req.maxOccupancy(), st
        ));
        return ApiResponse.ok(FacilityDto.from(saved));
    }

    @PutMapping("/facilities/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<FacilityDto> updateFacility(@PathVariable UUID id, @Valid @RequestBody CreateFacilityRequest req) {
        Facility f = facilityRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        f.setName(req.name());
        f.setFacilityType(req.facilityType().toUpperCase());
        f.setCity(req.city());
        f.setAddress(req.address());
        f.setTotalAreaSqft(req.totalAreaSqft());
        f.setFloors(req.floors());
        f.setMaxOccupancy(req.maxOccupancy());
        if (req.status() != null && !req.status().isBlank()) f.setStatus(req.status().toUpperCase());
        return ApiResponse.ok(FacilityDto.from(facilityRepository.save(f)));
    }

    @GetMapping("/assets")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<AssetDto>> listAssets(
            @RequestParam(required = false) UUID facilityId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String assetType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Specification<Asset> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (facilityId != null) p.add(cb.equal(root.get("facility").get("id"), facilityId));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status.toUpperCase()));
            if (assetType != null && !assetType.isBlank()) p.add(cb.equal(root.get("assetType"), assetType.toUpperCase()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        var pg = assetRepository.findAll(spec, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending()));
        return ApiResponse.ok(PageResponse.from(pg, AssetDto::from));
    }

    @PostMapping("/assets")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACILITY_MANAGER')")
    public ApiResponse<AssetDto> createAsset(@Valid @RequestBody CreateAssetRequest req) {
        Facility f = facilityRepository.findById(req.facilityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FACILITY_NOT_FOUND", "Facility not found"));
        if (assetRepository.findByAssetTag(req.assetTag()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "ASSET_TAG_EXISTS", "Asset tag already exists");
        }
        String st = req.status() != null && !req.status().isBlank() ? req.status().toUpperCase() : "OPERATIONAL";
        Asset saved = assetRepository.save(new Asset(
                UUID.randomUUID(), f, req.assetTag().toUpperCase(), req.name(), req.assetType().toUpperCase(),
                req.zoneName(), req.manufacturer(), req.ratedPowerKw(), st, Instant.now()
        ));
        return ApiResponse.ok(AssetDto.from(saved));
    }
}
