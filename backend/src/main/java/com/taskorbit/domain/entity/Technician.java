package com.taskorbit.domain.entity;

import com.taskorbit.common.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "technicians")
public class Technician extends TenantEntity {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "full_name", nullable = false, length = 140)
    private String fullName;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(length = 160)
    private String email;

    @Column(name = "profile_image_url", length = 500)
    private String profileImageUrl;

    @Column(name = "experience_years", nullable = false, precision = 4, scale = 1)
    private BigDecimal experienceYears = BigDecimal.ZERO;

    @Column(name = "working_area", length = 200)
    private String workingArea;

    @Column(name = "pin_codes_served", columnDefinition = "TEXT")
    private String pinCodesServed;

    @Column(name = "service_categories_csv", columnDefinition = "TEXT")
    private String serviceCategoriesCsv;

    @Column(name = "availability_status", nullable = false, length = 24)
    private String availabilityStatus = "AVAILABLE";

    @Column(name = "working_status", nullable = false, length = 24)
    private String workingStatus = "ON_DUTY";

    @Column(name = "location_tracking_consent", nullable = false)
    private boolean locationTrackingConsent = false;

    @Column(name = "consent_granted_at")
    private Instant consentGrantedAt;

    @Column(name = "last_latitude")
    private Double lastLatitude;

    @Column(name = "last_longitude")
    private Double lastLongitude;

    @Column(name = "last_location_updated_at")
    private Instant lastLocationUpdatedAt;

    @Column(name = "rating_avg", nullable = false, precision = 3, scale = 2)
    private BigDecimal ratingAvg = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getProfileImageUrl() { return profileImageUrl; }
    public void setProfileImageUrl(String profileImageUrl) { this.profileImageUrl = profileImageUrl; }
    public BigDecimal getExperienceYears() { return experienceYears; }
    public void setExperienceYears(BigDecimal experienceYears) { this.experienceYears = experienceYears; }
    public String getWorkingArea() { return workingArea; }
    public void setWorkingArea(String workingArea) { this.workingArea = workingArea; }
    public String getPinCodesServed() { return pinCodesServed; }
    public void setPinCodesServed(String pinCodesServed) { this.pinCodesServed = pinCodesServed; }
    public String getServiceCategoriesCsv() { return serviceCategoriesCsv; }
    public void setServiceCategoriesCsv(String serviceCategoriesCsv) { this.serviceCategoriesCsv = serviceCategoriesCsv; }
    public String getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(String availabilityStatus) { this.availabilityStatus = availabilityStatus; }
    public String getWorkingStatus() { return workingStatus; }
    public void setWorkingStatus(String workingStatus) { this.workingStatus = workingStatus; }
    public boolean isLocationTrackingConsent() { return locationTrackingConsent; }
    public void setLocationTrackingConsent(boolean locationTrackingConsent) { this.locationTrackingConsent = locationTrackingConsent; }
    public Instant getConsentGrantedAt() { return consentGrantedAt; }
    public void setConsentGrantedAt(Instant consentGrantedAt) { this.consentGrantedAt = consentGrantedAt; }
    public Double getLastLatitude() { return lastLatitude; }
    public void setLastLatitude(Double lastLatitude) { this.lastLatitude = lastLatitude; }
    public Double getLastLongitude() { return lastLongitude; }
    public void setLastLongitude(Double lastLongitude) { this.lastLongitude = lastLongitude; }
    public Instant getLastLocationUpdatedAt() { return lastLocationUpdatedAt; }
    public void setLastLocationUpdatedAt(Instant lastLocationUpdatedAt) { this.lastLocationUpdatedAt = lastLocationUpdatedAt; }
    public BigDecimal getRatingAvg() { return ratingAvg; }
    public void setRatingAvg(BigDecimal ratingAvg) { this.ratingAvg = ratingAvg; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
