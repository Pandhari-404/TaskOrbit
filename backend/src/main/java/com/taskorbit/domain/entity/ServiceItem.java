package com.taskorbit.domain.entity;

import com.taskorbit.common.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "services")
public class ServiceItem extends TenantEntity {

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(nullable = false, length = 140)
    private String name;

    @Column(length = 40)
    private String code;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "base_price_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePriceInr = BigDecimal.ZERO;

    @Column(name = "estimated_duration_min", nullable = false)
    private int estimatedDurationMin = 60;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "sac_hsn_code", length = 20)
    private String sacHsnCode;

    @Column(name = "gst_applicable", nullable = false)
    private boolean gstApplicable = true;

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate = new BigDecimal("18.00");

    @Column(name = "tax_mode", nullable = false, length = 20)
    private String taxMode = "TAX_EXCLUSIVE";

    @Column(nullable = false)
    private boolean available = true;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public UUID getCategoryId() { return categoryId; }
    public void setCategoryId(UUID categoryId) { this.categoryId = categoryId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getBasePriceInr() { return basePriceInr; }
    public void setBasePriceInr(BigDecimal basePriceInr) { this.basePriceInr = basePriceInr; }
    public int getEstimatedDurationMin() { return estimatedDurationMin; }
    public void setEstimatedDurationMin(int estimatedDurationMin) { this.estimatedDurationMin = estimatedDurationMin; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getSacHsnCode() { return sacHsnCode; }
    public void setSacHsnCode(String sacHsnCode) { this.sacHsnCode = sacHsnCode; }
    public boolean isGstApplicable() { return gstApplicable; }
    public void setGstApplicable(boolean gstApplicable) { this.gstApplicable = gstApplicable; }
    public BigDecimal getGstRate() { return gstRate; }
    public void setGstRate(BigDecimal gstRate) { this.gstRate = gstRate; }
    public String getTaxMode() { return taxMode; }
    public void setTaxMode(String taxMode) { this.taxMode = taxMode; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
