package com.taskorbit.domain.entity;

import com.taskorbit.common.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "company_settings")
public class CompanySettings extends TenantEntity {

    @Column(name = "invoice_prefix", nullable = false, length = 16)
    private String invoicePrefix = "INV";

    @Column(name = "default_gst_mode", nullable = false, length = 20)
    private String defaultGstMode = "TAX_EXCLUSIVE";

    @Column(name = "default_gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal defaultGstRate = new BigDecimal("18.00");

    @Column(name = "tax_registered", nullable = false)
    private boolean taxRegistered = false;

    @Column(name = "place_of_supply_state", length = 100)
    private String placeOfSupplyState;

    @Column(name = "invoice_terms", columnDefinition = "TEXT")
    private String invoiceTerms = "Payment due within 7 days of invoice date. Goods and services provided as agreed.";

    @Column(name = "invoice_footer", columnDefinition = "TEXT")
    private String invoiceFooter = "Thank you for choosing our services!";

    @Column(name = "payment_upi_id", length = 120)
    private String paymentUpiId;

    @Column(name = "bank_account_name", length = 160)
    private String bankAccountName;

    @Column(name = "bank_account_number", length = 40)
    private String bankAccountNumber;

    @Column(name = "bank_ifsc", length = 20)
    private String bankIfsc;

    @Column(name = "razorpay_enabled", nullable = false)
    private boolean razorpayEnabled = false;

    @Column(name = "cash_payment_enabled", nullable = false)
    private boolean cashPaymentEnabled = true;

    @Column(name = "working_days_csv", nullable = false, length = 60)
    private String workingDaysCsv = "MON,TUE,WED,THU,FRI,SAT";

    @Column(name = "working_hours_start", nullable = false, length = 10)
    private String workingHoursStart = "09:00";

    @Column(name = "working_hours_end", nullable = false, length = 10)
    private String workingHoursEnd = "19:00";

    @Column(name = "slot_duration_minutes", nullable = false)
    private int slotDurationMinutes = 60;

    @Column(name = "service_pin_codes", columnDefinition = "TEXT")
    private String servicePinCodes;

    @Column(name = "location_tracking_enabled", nullable = false)
    private boolean locationTrackingEnabled = false;

    @Column(name = "location_retention_days", nullable = false)
    private int locationRetentionDays = 30;

    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = true;

    @Column(name = "whatsapp_opt_in_enabled", nullable = false)
    private boolean whatsappOptInEnabled = false;

    @Column(name = "in_app_notifications_enabled", nullable = false)
    private boolean inAppNotificationsEnabled = true;

    @Column(name = "einvoice_integration_mode", nullable = false, length = 30)
    private String einvoiceIntegrationMode = "DISABLED";

    @Column(nullable = false, length = 40)
    private String timezone = "Asia/Kolkata";

    @Column(nullable = false, length = 10)
    private String currency = "INR";

    public String getInvoicePrefix() { return invoicePrefix; }
    public void setInvoicePrefix(String invoicePrefix) { this.invoicePrefix = invoicePrefix; }
    public String getDefaultGstMode() { return defaultGstMode; }
    public void setDefaultGstMode(String defaultGstMode) { this.defaultGstMode = defaultGstMode; }
    public BigDecimal getDefaultGstRate() { return defaultGstRate; }
    public void setDefaultGstRate(BigDecimal defaultGstRate) { this.defaultGstRate = defaultGstRate; }
    public boolean isTaxRegistered() { return taxRegistered; }
    public void setTaxRegistered(boolean taxRegistered) { this.taxRegistered = taxRegistered; }
    public String getPlaceOfSupplyState() { return placeOfSupplyState; }
    public void setPlaceOfSupplyState(String placeOfSupplyState) { this.placeOfSupplyState = placeOfSupplyState; }
    public String getInvoiceTerms() { return invoiceTerms; }
    public void setInvoiceTerms(String invoiceTerms) { this.invoiceTerms = invoiceTerms; }
    public String getInvoiceFooter() { return invoiceFooter; }
    public void setInvoiceFooter(String invoiceFooter) { this.invoiceFooter = invoiceFooter; }
    public String getPaymentUpiId() { return paymentUpiId; }
    public void setPaymentUpiId(String paymentUpiId) { this.paymentUpiId = paymentUpiId; }
    public String getBankAccountName() { return bankAccountName; }
    public void setBankAccountName(String bankAccountName) { this.bankAccountName = bankAccountName; }
    public String getBankAccountNumber() { return bankAccountNumber; }
    public void setBankAccountNumber(String bankAccountNumber) { this.bankAccountNumber = bankAccountNumber; }
    public String getBankIfsc() { return bankIfsc; }
    public void setBankIfsc(String bankIfsc) { this.bankIfsc = bankIfsc; }
    public boolean isRazorpayEnabled() { return razorpayEnabled; }
    public void setRazorpayEnabled(boolean razorpayEnabled) { this.razorpayEnabled = razorpayEnabled; }
    public boolean isCashPaymentEnabled() { return cashPaymentEnabled; }
    public void setCashPaymentEnabled(boolean cashPaymentEnabled) { this.cashPaymentEnabled = cashPaymentEnabled; }
    public String getWorkingDaysCsv() { return workingDaysCsv; }
    public void setWorkingDaysCsv(String workingDaysCsv) { this.workingDaysCsv = workingDaysCsv; }
    public String getWorkingHoursStart() { return workingHoursStart; }
    public void setWorkingHoursStart(String workingHoursStart) { this.workingHoursStart = workingHoursStart; }
    public String getWorkingHoursEnd() { return workingHoursEnd; }
    public void setWorkingHoursEnd(String workingHoursEnd) { this.workingHoursEnd = workingHoursEnd; }
    public int getSlotDurationMinutes() { return slotDurationMinutes; }
    public void setSlotDurationMinutes(int slotDurationMinutes) { this.slotDurationMinutes = slotDurationMinutes; }
    public String getServicePinCodes() { return servicePinCodes; }
    public void setServicePinCodes(String servicePinCodes) { this.servicePinCodes = servicePinCodes; }
    public boolean isLocationTrackingEnabled() { return locationTrackingEnabled; }
    public void setLocationTrackingEnabled(boolean locationTrackingEnabled) { this.locationTrackingEnabled = locationTrackingEnabled; }
    public int getLocationRetentionDays() { return locationRetentionDays; }
    public void setLocationRetentionDays(int locationRetentionDays) { this.locationRetentionDays = locationRetentionDays; }
    public boolean isEmailNotificationsEnabled() { return emailNotificationsEnabled; }
    public void setEmailNotificationsEnabled(boolean emailNotificationsEnabled) { this.emailNotificationsEnabled = emailNotificationsEnabled; }
    public boolean isWhatsappOptInEnabled() { return whatsappOptInEnabled; }
    public void setWhatsappOptInEnabled(boolean whatsappOptInEnabled) { this.whatsappOptInEnabled = whatsappOptInEnabled; }
    public boolean isInAppNotificationsEnabled() { return inAppNotificationsEnabled; }
    public void setInAppNotificationsEnabled(boolean inAppNotificationsEnabled) { this.inAppNotificationsEnabled = inAppNotificationsEnabled; }
    public String getEinvoiceIntegrationMode() { return einvoiceIntegrationMode; }
    public void setEinvoiceIntegrationMode(String einvoiceIntegrationMode) { this.einvoiceIntegrationMode = einvoiceIntegrationMode; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
}
