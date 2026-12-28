package com.taskorbit.domain.entity;

import com.taskorbit.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan extends BaseEntity {

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "monthly_price_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyPriceInr = BigDecimal.ZERO;

    @Column(name = "yearly_price_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal yearlyPriceInr = BigDecimal.ZERO;

    @Column(name = "max_technicians", nullable = false)
    private int maxTechnicians = 3;

    @Column(name = "max_monthly_jobs", nullable = false)
    private int maxMonthlyJobs = 50;

    @Column(name = "max_customers", nullable = false)
    private int maxCustomers = 100;

    @Column(name = "max_users", nullable = false)
    private int maxUsers = 5;

    @Column(name = "features_json", columnDefinition = "TEXT")
    private String featuresJson;

    @Column(name = "maps_enabled", nullable = false)
    private boolean mapsEnabled;

    @Column(name = "inventory_enabled", nullable = false)
    private boolean inventoryEnabled;

    @Column(name = "whatsapp_enabled", nullable = false)
    private boolean whatsappEnabled;

    @Column(name = "analytics_enabled", nullable = false)
    private boolean analyticsEnabled;

    @Column(name = "dispatch_smart_enabled", nullable = false)
    private boolean dispatchSmartEnabled;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getMonthlyPriceInr() { return monthlyPriceInr; }
    public void setMonthlyPriceInr(BigDecimal monthlyPriceInr) { this.monthlyPriceInr = monthlyPriceInr; }
    public BigDecimal getYearlyPriceInr() { return yearlyPriceInr; }
    public void setYearlyPriceInr(BigDecimal yearlyPriceInr) { this.yearlyPriceInr = yearlyPriceInr; }
    public int getMaxTechnicians() { return maxTechnicians; }
    public void setMaxTechnicians(int maxTechnicians) { this.maxTechnicians = maxTechnicians; }
    public int getMaxMonthlyJobs() { return maxMonthlyJobs; }
    public void setMaxMonthlyJobs(int maxMonthlyJobs) { this.maxMonthlyJobs = maxMonthlyJobs; }
    public int getMaxCustomers() { return maxCustomers; }
    public void setMaxCustomers(int maxCustomers) { this.maxCustomers = maxCustomers; }
    public int getMaxUsers() { return maxUsers; }
    public void setMaxUsers(int maxUsers) { this.maxUsers = maxUsers; }
    public String getFeaturesJson() { return featuresJson; }
    public void setFeaturesJson(String featuresJson) { this.featuresJson = featuresJson; }
    public boolean isMapsEnabled() { return mapsEnabled; }
    public void setMapsEnabled(boolean mapsEnabled) { this.mapsEnabled = mapsEnabled; }
    public boolean isInventoryEnabled() { return inventoryEnabled; }
    public void setInventoryEnabled(boolean inventoryEnabled) { this.inventoryEnabled = inventoryEnabled; }
    public boolean isWhatsappEnabled() { return whatsappEnabled; }
    public void setWhatsappEnabled(boolean whatsappEnabled) { this.whatsappEnabled = whatsappEnabled; }
    public boolean isAnalyticsEnabled() { return analyticsEnabled; }
    public void setAnalyticsEnabled(boolean analyticsEnabled) { this.analyticsEnabled = analyticsEnabled; }
    public boolean isDispatchSmartEnabled() { return dispatchSmartEnabled; }
    public void setDispatchSmartEnabled(boolean dispatchSmartEnabled) { this.dispatchSmartEnabled = dispatchSmartEnabled; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
