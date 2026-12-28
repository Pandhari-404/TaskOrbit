package com.taskorbit.seed;

import com.taskorbit.common.IstTime;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.invoice.InvoiceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Component
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final boolean demoEnabled;
    private final RoleRepository roleRepository;
    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final CompanyRepository companyRepository;
    private final CompanySettingsRepository settingsRepository;
    private final UserAccountRepository userRepository;
    private final CustomerRepository customerRepository;
    private final TechnicianRepository technicianRepository;
    private final TechnicianSkillRepository skillRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final ServiceItemRepository serviceRepository;
    private final SupplierRepository supplierRepository;
    private final InventoryItemRepository inventoryRepository;
    private final InventoryTransactionRepository invTxRepository;
    private final BookingRepository bookingRepository;
    private final JobRepository jobRepository;
    private final JobStatusHistoryRepository historyRepository;
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceSequenceRepository seqRepository;
    private final PaymentRepository paymentRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationRepository notificationRepository;
    private final SupportTicketRepository supportRepository;
    private final PlatformSettingRepository platformSettingRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            @Value("${taskorbit.seed.demo-enabled:false}") boolean demoEnabled,
            RoleRepository roleRepository,
            SubscriptionPlanRepository planRepository,
            SubscriptionRepository subscriptionRepository,
            CompanyRepository companyRepository,
            CompanySettingsRepository settingsRepository,
            UserAccountRepository userRepository,
            CustomerRepository customerRepository,
            TechnicianRepository technicianRepository,
            TechnicianSkillRepository skillRepository,
            ServiceCategoryRepository categoryRepository,
            ServiceItemRepository serviceRepository,
            SupplierRepository supplierRepository,
            InventoryItemRepository inventoryRepository,
            InventoryTransactionRepository invTxRepository,
            BookingRepository bookingRepository,
            JobRepository jobRepository,
            JobStatusHistoryRepository historyRepository,
            AppointmentRepository appointmentRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            InvoiceSequenceRepository seqRepository,
            PaymentRepository paymentRepository,
            ReviewRepository reviewRepository,
            NotificationRepository notificationRepository,
            SupportTicketRepository supportRepository,
            PlatformSettingRepository platformSettingRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.demoEnabled = demoEnabled;
        this.roleRepository = roleRepository;
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.companyRepository = companyRepository;
        this.settingsRepository = settingsRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.technicianRepository = technicianRepository;
        this.skillRepository = skillRepository;
        this.categoryRepository = categoryRepository;
        this.serviceRepository = serviceRepository;
        this.supplierRepository = supplierRepository;
        this.inventoryRepository = inventoryRepository;
        this.invTxRepository = invTxRepository;
        this.bookingRepository = bookingRepository;
        this.jobRepository = jobRepository;
        this.historyRepository = historyRepository;
        this.appointmentRepository = appointmentRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.seqRepository = seqRepository;
        this.paymentRepository = paymentRepository;
        this.reviewRepository = reviewRepository;
        this.notificationRepository = notificationRepository;
        this.supportRepository = supportRepository;
        this.platformSettingRepository = platformSettingRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        ensureReferenceData();
        if (!demoEnabled) return;
        if (companyRepository.findBySlug("parbhani-home-services").isPresent()) {
            return;
        }
        log.info("Seeding TaskOrbit realistic Indian demo data (Parbhani Home Services)...");

        Role superRole = role("SUPER_ADMIN", "Platform Super Admin");
        Role ownerRole = role("COMPANY_OWNER", "Company Owner");
        Role adminRole = role("ADMIN", "Admin");
        Role dispRole = role("DISPATCHER", "Dispatcher");
        Role techRole = role("TECHNICIAN", "Technician");
        Role custRole = role("CUSTOMER", "Customer");

        // 1. Platform Super Admin
        createUser(null, "TaskOrbit Super Admin", "superadmin@taskorbit.in", "+919000000001", "Admin@1234", Set.of(superRole));

        // 2. Demo Company: Parbhani Home Services
        Company phs = new Company();
        phs.setName("Parbhani Home Services");
        phs.setSlug("parbhani-home-services");
        phs.setBusinessCategory("AC, HVAC & Home Maintenance");
        phs.setOwnerName("Rajesh Deshmukh");
        phs.setEmail("owner@parbhaniservices.in");
        phs.setPhone("+919822012345");
        phs.setGstin("27AABCP1234F1Z5");
        phs.setAddressLine("Shop 12, Station Road, Near Shivaji Chowk");
        phs.setCity("Parbhani");
        phs.setDistrict("Parbhani");
        phs.setState("Maharashtra");
        phs.setStateCode("27");
        phs.setPinCode("431401");
        phs.setStatus("ACTIVE");
        phs.setOnboardingCompleted(true);
        phs.setTrialEndsAt(Instant.now().plus(30, ChronoUnit.DAYS));
        phs = companyRepository.save(phs);

        CompanySettings st = new CompanySettings();
        st.setCompanyId(phs.getId());
        st.setInvoicePrefix("PHS");
        st.setTaxRegistered(true);
        st.setDefaultGstMode("TAX_EXCLUSIVE");
        st.setDefaultGstRate(new BigDecimal("18.00"));
        st.setPlaceOfSupplyState("Maharashtra");
        st.setPaymentUpiId("parbhaniservices@upi");
        st.setServicePinCodes("431401,431402,431501,431512");
        st.setCashPaymentEnabled(true);
        st.setRazorpayEnabled(false);
        st.setEmailNotificationsEnabled(true);
        st.setLocationTrackingEnabled(true);
        settingsRepository.save(st);

        SubscriptionPlan proPlan = planRepository.findByCode("PROFESSIONAL").orElseThrow();
        Subscription sub = new Subscription();
        sub.setCompanyId(phs.getId());
        sub.setPlanId(proPlan.getId());
        sub.setStatus("ACTIVE");
        sub.setBillingCycle("MONTHLY");
        sub.setStartDate(IstTime.today().minusDays(10));
        sub.setEndDate(IstTime.today().plusDays(20));
        sub.setRenewalDate(IstTime.today().plusDays(20));
        sub.setAmountInr(proPlan.getMonthlyPriceInr());
        subscriptionRepository.save(sub);

        // Staff users
        UserAccount ownerUser = createUser(phs.getId(), "Rajesh Deshmukh", "owner@parbhaniservices.in", "+919822012345", "Demo@1234", Set.of(ownerRole));
        createUser(phs.getId(), "Sneha Kulkarni", "admin@parbhaniservices.in", "+919822012346", "Demo@1234", Set.of(adminRole));
        createUser(phs.getId(), "Vikram Jadhav", "dispatcher@parbhaniservices.in", "+919822012347", "Demo@1234", Set.of(dispRole));

        // Technicians
        UserAccount techUser1 = createUser(phs.getId(), "Amit Shinde", "tech.amit@parbhaniservices.in", "+919822020001", "Demo@1234", Set.of(techRole));
        UserAccount techUser2 = createUser(phs.getId(), "Sagar Patil", "tech.sagar@parbhaniservices.in", "+919822020002", "Demo@1234", Set.of(techRole));
        UserAccount techUser3 = createUser(phs.getId(), "Imran Shaikh", "tech.imran@parbhaniservices.in", "+919822020003", "Demo@1234", Set.of(techRole));

        Technician t1 = createTech(phs.getId(), techUser1.getId(), "Amit Shinde", "+919822020001", "tech.amit@parbhaniservices.in", "4.5", "Station Road & Vasmat Road", "431401,431402", "AVAILABLE", 19.2608, 76.7748, true, List.of("AC Repair", "AC Installation", "HVAC"));
        Technician t2 = createTech(phs.getId(), techUser2.getId(), "Sagar Patil", "+919822020002", "tech.sagar@parbhaniservices.in", "6.0", "Jintur Road & Krishi Nagar", "431401,431501", "BUSY", 19.2712, 76.7891, true, List.of("Plumbing", "Electrical Repair"));
        Technician t3 = createTech(phs.getId(), techUser3.getId(), "Imran Shaikh", "+919822020003", "tech.imran@parbhaniservices.in", "3.5", "Gangakhed Road & MIDC", "431401,431512", "AVAILABLE", null, null, false, List.of("Refrigerator Repair", "Appliance Repair", "AC Repair"));

        // Customers
        UserAccount custUser1 = createUser(phs.getId(), "Priya Joshi", "customer@parbhaniservices.in", "+919822030001", "Demo@1234", Set.of(custRole));
        Customer c1 = createCustomer(phs.getId(), custUser1.getId(), "Priya Joshi", "+919822030001", "customer@parbhaniservices.in", "INDIVIDUAL", "Flat 302, Sai Residency, Vasmat Road", "Parbhani", "Maharashtra", "431401", 19.2640, 76.7810, null);
        Customer c2 = createCustomer(phs.getId(), null, "Hotel Anand Palace", "+919822030002", "manager@anandpalace.in", "BUSINESS", "Plot 5, Jintur Highway", "Parbhani", "Maharashtra", "431401", 19.2730, 76.7720, "27AAACH7409R1ZZ");
        Customer c3 = createCustomer(phs.getId(), null, "Mahesh Pawar", "+919822030003", "mahesh.pawar@example.in", "INDIVIDUAL", "B-14, Krishi Nagar", "Parbhani", "Maharashtra", "431402", 19.2580, 76.7680, null);
        Customer c4 = createCustomer(phs.getId(), null, "Sunita More", "+919822030004", "sunita.more@example.in", "INDIVIDUAL", "12, Vidya Nagar, Station Road", "Parbhani", "Maharashtra", "431401", 19.2615, 76.7755, null);

        // Categories & Services
        ServiceCategory catHvac = createCat(phs.getId(), "AC & HVAC", "Cooling, gas refill, installation", 1);
        ServiceCategory catPlumb = createCat(phs.getId(), "Plumbing", "Leak repair, fittings, bathroom work", 2);
        ServiceCategory catElec = createCat(phs.getId(), "Electrical", "Wiring, MCB, switches, inverter", 3);
        ServiceCategory catApp = createCat(phs.getId(), "Appliance Repair", "Refrigerator, washing machine, geyser", 4);

        ServiceItem sAcRepair = createService(phs.getId(), catHvac.getId(), "AC Repair & Diagnostics", "AC-REP", "Split/window AC troubleshooting and cooling check", "599.00", 60, "998719", "18.00", "TAX_EXCLUSIVE");
        ServiceItem sAcInstall = createService(phs.getId(), catHvac.getId(), "AC Installation", "AC-INS", "Complete split AC indoor/outdoor mounting & testing", "1499.00", 120, "998719", "18.00", "TAX_EXCLUSIVE");
        ServiceItem sPlumbing = createService(phs.getId(), catPlumb.getId(), "Plumbing Repair", "PLB-REP", "Pipe leakage, tap replacement, block removal", "399.00", 45, "998714", "18.00", "TAX_EXCLUSIVE");
        ServiceItem sElectrical = createService(phs.getId(), catElec.getId(), "Electrical Repair", "ELC-REP", "MCB tripping, wiring fault, switchboard repair", "449.00", 60, "998711", "18.00", "TAX_EXCLUSIVE");
        ServiceItem sFridge = createService(phs.getId(), catApp.getId(), "Refrigerator Repair", "REF-REP", "Compressor check, gas charging, thermostat replacement", "549.00", 75, "998719", "18.00", "TAX_EXCLUSIVE");

        // Supplier & Inventory
        Supplier sup = new Supplier();
        sup.setCompanyId(phs.getId());
        sup.setName("Deccan Cooling Spares");
        sup.setContactPerson("Nitin Chavan");
        sup.setPhone("+919822040001");
        sup.setEmail("sales@deccancooling.in");
        sup.setGstin("27BBBCD1122K1Z3");
        sup.setAddress("MIDC Area, Parbhani");
        sup = supplierRepository.save(sup);

        InventoryItem inv1 = createInv(phs.getId(), sup.getId(), "R32 Refrigerant Gas (1 Kg)", "GAS-R32-1KG", "HVAC", "CAN", "14", "5", "420.00", "750.00");
        createInv(phs.getId(), sup.getId(), "AC Capacitor 45uF", "CAP-45UF", "HVAC", "PCS", "3", "6", "140.00", "320.00");
        createInv(phs.getId(), sup.getId(), "Copper Pipe 1/4 inch (per ft)", "COP-PIPE-14", "HVAC", "FT", "60", "20", "85.00", "160.00");
        createInv(phs.getId(), sup.getId(), "PVC Elbow 1 inch", "PLB-ELB-1", "Plumbing", "PCS", "4", "10", "18.00", "45.00");
        createInv(phs.getId(), sup.getId(), "MCB Single Pole 16A", "ELC-MCB-16", "Electrical", "PCS", "18", "5", "165.00", "290.00");

        LocalDate today = IstTime.today();
        // Bookings & Jobs
        Booking b1 = createBooking(phs.getId(), "BK-PHS101", c1.getId(), sAcRepair.getId(), today, "10:00 - 11:00", c1, "Split AC not cooling in bedroom", "ASSIGNED");
        Booking b2 = createBooking(phs.getId(), "BK-PHS102", c2.getId(), sAcInstall.getId(), today, "13:00 - 15:00", c2, "New 2-Ton split AC installation in conference room", "CONFIRMED");
        Booking b3 = createBooking(phs.getId(), "BK-PHS103", c3.getId(), sPlumbing.getId(), today.minusDays(2), "11:00 - 12:00", c3, "Kitchen sink pipe leaking continuously", "COMPLETED");
        createBooking(phs.getId(), "BK-PHS104", c4.getId(), sFridge.getId(), today.plusDays(1), "15:00 - 16:30", c4, "Double-door fridge frosting issue", "PENDING");

        Job j1 = createJob(phs.getId(), "JOB-PHS201", b1.getId(), c1, sAcRepair, t1.getId(), today, "10:00", "HIGH", "ASSIGNED", new BigDecimal("599.00"), null);
        createJob(phs.getId(), "JOB-PHS202", b2.getId(), c2, sAcInstall, null, today, "13:00", "URGENT", "OPEN", new BigDecimal("1499.00"), null);
        Job j3 = createJob(phs.getId(), "JOB-PHS203", b3.getId(), c3, sPlumbing, t2.getId(), today.minusDays(2), "11:00", "MEDIUM", "COMPLETED", new BigDecimal("399.00"), new BigDecimal("549.00"));
        Job j4 = createJob(phs.getId(), "JOB-PHS204", null, c2, sElectrical, t2.getId(), today, "16:00", "HIGH", "IN_PROGRESS", new BigDecimal("449.00"), null);
        Job j5 = createJob(phs.getId(), "JOB-PHS205", null, c4, sAcRepair, t1.getId(), today.minusDays(15), "09:30", "MEDIUM", "COMPLETED", new BigDecimal("599.00"), new BigDecimal("1349.00"));

        // Invoices & Payments
        String fy = IstTime.currentFinancialYear();
        InvoiceSequence seq = new InvoiceSequence();
        seq.setCompanyId(phs.getId());
        seq.setFinancialYear(fy);
        seq.setLastNumber(2);
        seqRepository.save(seq);

        Invoice invoice1 = createSeedInvoice(phs, c3, j3, "PHS/" + fy + "/0001", fy, "Plumbing Repair", new BigDecimal("549.00"), "18.00", today.minusDays(2), "PAID");
        createSeedPayment(phs.getId(), invoice1.getId(), c3.getId(), "RCP-PHS001", invoice1.getTotalAmount(), "UPI", today.minusDays(2).atStartOfDay(IstTime.IST).toInstant().plusSeconds(45000));

        Invoice invoice2 = createSeedInvoice(phs, c4, j5, "PHS/" + fy + "/0002", fy, "AC Repair + R32 Gas Refill", new BigDecimal("1349.00"), "18.00", today.minusDays(15), "PAID");
        createSeedPayment(phs.getId(), invoice2.getId(), c4.getId(), "RCP-PHS002", invoice2.getTotalAmount(), "RAZORPAY_TEST", today.minusDays(15).atStartOfDay(IstTime.IST).toInstant().plusSeconds(50000));

        Invoice invoice3 = createSeedInvoice(phs, c2, j4, "PHS/" + fy + "/0003", fy, "Electrical Inspection & MCB Replacement", new BigDecimal("1850.00"), "18.00", today, "ISSUED");

        // Verified Review on completed job
        Review rev = new Review();
        rev.setCompanyId(phs.getId());
        rev.setJobId(j3.getId());
        rev.setCustomerId(c3.getId());
        rev.setTechnicianId(t2.getId());
        rev.setServiceId(sPlumbing.getId());
        rev.setOverallRating(5);
        rev.setTechnicianRating(5);
        rev.setServiceRating(5);
        rev.setComment("Quick arrival and clean plumbing repair. Highly recommended!");
        rev.setStatus("PUBLISHED");
        reviewRepository.save(rev);

        // Welcome notification & sample ticket
        Notification n = new Notification();
        n.setCompanyId(phs.getId());
        n.setUserId(ownerUser.getId());
        n.setType("LOW_STOCK");
        n.setChannel("IN_APP");
        n.setTitle("Low Inventory Alert");
        n.setMessage("AC Capacitor 45uF (3 PCS) and PVC Elbow 1 inch (4 PCS) are below minimum stock level.");
        notificationRepository.save(n);

        SupportTicket ticket = new SupportTicket();
        ticket.setCompanyId(phs.getId());
        ticket.setTicketNumber("SUP-PHS101");
        ticket.setCreatedById(ownerUser.getId());
        ticket.setCategory("Integrations");
        ticket.setPriority("LOW");
        ticket.setSubject("Enable WhatsApp Business API templates");
        ticket.setDescription("Please share steps to connect our approved Meta WhatsApp Business number.");
        ticket.setStatus("OPEN");
        supportRepository.save(ticket);

        // Keep unused warning quiet
        if (inv1 != null && invoice3 != null) {
            log.info("Demo data ready for Parbhani Home Services (slug: parbhani-home-services).");
        }
    }

    private void ensureReferenceData() {
        role("SUPER_ADMIN", "Platform Super Admin");
        role("COMPANY_OWNER", "Company Owner");
        role("ADMIN", "Admin");
        role("DISPATCHER", "Dispatcher");
        role("TECHNICIAN", "Technician");
        role("CUSTOMER", "Customer");

        ensurePlan("FREE", "Free", "0.00", "0.00", 3, 50, 100, 5, false, false, false, false, false, 1,
                "[\"Up to 3 technicians\",\"50 monthly jobs\",\"100 customers\",\"Basic dashboard\"]");
        ensurePlan("STARTER", "Starter", "999.00", "9990.00", 10, 250, 1000, 15, false, false, false, true, false, 2,
                "[\"Up to 10 technicians\",\"250 monthly jobs\",\"IST scheduling\",\"GST invoicing & PDF\",\"Reports\"]");
        ensurePlan("PROFESSIONAL", "Professional", "2499.00", "24990.00", 35, 1500, 5000, 50, true, true, true, true, true, 3,
                "[\"Up to 35 technicians\",\"1,500 monthly jobs\",\"Smart dispatch & maps\",\"Inventory\",\"WhatsApp ready\",\"Analytics\"]");
        ensurePlan("ENTERPRISE", "Enterprise", "5999.00", "59990.00", 500, 50000, 100000, 500, true, true, true, true, true, 4,
                "[\"Up to 500 technicians\",\"50,000 monthly jobs\",\"All features\",\"Priority support\",\"Custom integrations\"]");

        if (platformSettingRepository.findBySettingKey("PLATFORM_NAME").isEmpty()) {
            PlatformSetting ps = new PlatformSetting();
            ps.setSettingKey("PLATFORM_NAME");
            ps.setSettingValue("TaskOrbit");
            ps.setDescription("Platform brand name");
            platformSettingRepository.save(ps);
        }
    }

    private Role role(String name, String desc) {
        return roleRepository.findByName(name).orElseGet(() -> roleRepository.save(new Role(name, desc)));
    }

    private void ensurePlan(String code, String name, String monthly, String yearly, int techs, int jobs, int custs, int users,
                            boolean maps, boolean inv, boolean wa, boolean analytics, boolean smart, int order, String features) {
        if (planRepository.findByCode(code).isPresent()) return;
        SubscriptionPlan p = new SubscriptionPlan();
        p.setCode(code);
        p.setName(name);
        p.setDescription(name + " plan for TaskOrbit field service teams.");
        p.setMonthlyPriceInr(new BigDecimal(monthly));
        p.setYearlyPriceInr(new BigDecimal(yearly));
        p.setMaxTechnicians(techs);
        p.setMaxMonthlyJobs(jobs);
        p.setMaxCustomers(custs);
        p.setMaxUsers(users);
        p.setMapsEnabled(maps);
        p.setInventoryEnabled(inv);
        p.setWhatsappEnabled(wa);
        p.setAnalyticsEnabled(analytics);
        p.setDispatchSmartEnabled(smart);
        p.setSortOrder(order);
        p.setFeaturesJson(features);
        p.setActive(true);
        planRepository.save(p);
    }

    private UserAccount createUser(java.util.UUID companyId, String name, String email, String phone, String rawPwd, Set<Role> roles) {
        return userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseGet(() -> {
            UserAccount u = new UserAccount();
            u.setCompanyId(companyId);
            u.setFullName(name);
            u.setEmail(email);
            u.setPhone(phone);
            u.setPasswordHash(passwordEncoder.encode(rawPwd));
            u.setStatus("ACTIVE");
            u.setEmailVerified(true);
            u.setRoles(roles);
            return userRepository.save(u);
        });
    }

    private Technician createTech(java.util.UUID companyId, java.util.UUID userId, String name, String phone, String email,
                                  String exp, String area, String pins, String avail, Double lat, Double lng, boolean consent, List<String> skills) {
        Technician t = new Technician();
        t.setCompanyId(companyId);
        t.setUserId(userId);
        t.setFullName(name);
        t.setPhone(phone);
        t.setEmail(email);
        t.setExperienceYears(new BigDecimal(exp));
        t.setWorkingArea(area);
        t.setPinCodesServed(pins);
        t.setAvailabilityStatus(avail);
        t.setLocationTrackingConsent(consent);
        if (consent) {
            t.setConsentGrantedAt(Instant.now());
            t.setLastLatitude(lat);
            t.setLastLongitude(lng);
            t.setLastLocationUpdatedAt(Instant.now());
        }
        t.setRatingAvg(new BigDecimal("4.80"));
        t = technicianRepository.save(t);
        for (String sk : skills) {
            TechnicianSkill s = new TechnicianSkill();
            s.setCompanyId(companyId);
            s.setTechnicianId(t.getId());
            s.setSkillName(sk);
            s.setProficiency("CERTIFIED");
            skillRepository.save(s);
        }
        return t;
    }

    private Customer createCustomer(java.util.UUID companyId, java.util.UUID userId, String name, String phone, String email,
                                    String type, String addr, String city, String state, String pin, Double lat, Double lng, String gstin) {
        Customer c = new Customer();
        c.setCompanyId(companyId);
        c.setUserId(userId);
        c.setFullName(name);
        c.setPhone(phone);
        c.setEmail(email);
        c.setCustomerType(type);
        c.setAddressLine(addr);
        c.setCity(city);
        c.setDistrict(city);
        c.setState(state);
        c.setPinCode(pin);
        c.setLatitude(lat);
        c.setLongitude(lng);
        c.setGstin(gstin);
        c.setWhatsappOptIn(true);
        return customerRepository.save(c);
    }

    private ServiceCategory createCat(java.util.UUID companyId, String name, String desc, int order) {
        ServiceCategory cat = new ServiceCategory();
        cat.setCompanyId(companyId);
        cat.setName(name);
        cat.setDescription(desc);
        cat.setSortOrder(order);
        return categoryRepository.save(cat);
    }

    private ServiceItem createService(java.util.UUID companyId, java.util.UUID catId, String name, String code, String desc,
                                      String price, int dur, String sac, String gst, String mode) {
        ServiceItem s = new ServiceItem();
        s.setCompanyId(companyId);
        s.setCategoryId(catId);
        s.setName(name);
        s.setCode(code);
        s.setDescription(desc);
        s.setBasePriceInr(new BigDecimal(price));
        s.setEstimatedDurationMin(dur);
        s.setSacHsnCode(sac);
        s.setGstApplicable(true);
        s.setGstRate(new BigDecimal(gst));
        s.setTaxMode(mode);
        s.setAvailable(true);
        return serviceRepository.save(s);
    }

    private InventoryItem createInv(java.util.UUID companyId, java.util.UUID supId, String name, String sku, String cat,
                                    String unit, String qty, String min, String buy, String sell) {
        InventoryItem i = new InventoryItem();
        i.setCompanyId(companyId);
        i.setSupplierId(supId);
        i.setName(name);
        i.setSku(sku);
        i.setCategory(cat);
        i.setUnit(unit);
        i.setAvailableQuantity(new BigDecimal(qty));
        i.setMinStockLevel(new BigDecimal(min));
        i.setPurchasePrice(new BigDecimal(buy));
        i.setSellingPrice(new BigDecimal(sell));
        i = inventoryRepository.save(i);

        InventoryTransaction tx = new InventoryTransaction();
        tx.setCompanyId(companyId);
        tx.setItemId(i.getId());
        tx.setTransactionType("PURCHASE");
        tx.setQuantityDelta(new BigDecimal(qty));
        tx.setBalanceAfter(new BigDecimal(qty));
        tx.setUnitCost(new BigDecimal(buy));
        tx.setReferenceNote("Initial demo stock");
        invTxRepository.save(tx);
        return i;
    }

    private Booking createBooking(java.util.UUID companyId, String ref, java.util.UUID custId, java.util.UUID svcId,
                                  LocalDate date, String slot, Customer c, String desc, String status) {
        Booking b = new Booking();
        b.setCompanyId(companyId);
        b.setBookingRef(ref);
        b.setCustomerId(custId);
        b.setServiceId(svcId);
        b.setScheduledDate(date);
        b.setPreferredTimeSlot(slot);
        b.setServiceAddress(c.getAddressLine());
        b.setCity(c.getCity());
        b.setState(c.getState());
        b.setPinCode(c.getPinCode());
        b.setLatitude(c.getLatitude());
        b.setLongitude(c.getLongitude());
        b.setProblemDescription(desc);
        b.setEstimatedAmount(serviceRepository.findById(svcId).map(ServiceItem::getBasePriceInr).orElse(BigDecimal.ZERO));
        b.setStatus(status);
        b.setSource("PORTAL");
        return bookingRepository.save(b);
    }

    private Job createJob(java.util.UUID companyId, String code, java.util.UUID bookingId, Customer c, ServiceItem s,
                          java.util.UUID techId, LocalDate date, String time, String priority, String status,
                          BigDecimal est, BigDecimal fin) {
        Job j = new Job();
        j.setCompanyId(companyId);
        j.setJobCode(code);
        j.setBookingId(bookingId);
        j.setCustomerId(c.getId());
        j.setServiceId(s.getId());
        j.setTechnicianId(techId);
        j.setScheduledDate(date);
        j.setScheduledTime(time);
        j.setDurationMinutes(s.getEstimatedDurationMin());
        j.setPriority(priority);
        j.setServiceAddress(c.getAddressLine());
        j.setCity(c.getCity());
        j.setState(c.getState());
        j.setPinCode(c.getPinCode());
        j.setLatitude(c.getLatitude());
        j.setLongitude(c.getLongitude());
        j.setProblemDescription(s.getName() + " request");
        j.setStatus(status);
        j.setEstimatedCost(est);
        j.setFinalCost(fin);
        if ("COMPLETED".equals(status)) j.setCompletedAt(Instant.now());
        j = jobRepository.save(j);

        JobStatusHistory h = new JobStatusHistory();
        h.setCompanyId(companyId);
        h.setJobId(j.getId());
        h.setToStatus(status);
        h.setChangedByName("System Seed");
        h.setNote("Demo job initialized");
        historyRepository.save(h);

        Instant start = ZonedDateTime.of(date, LocalTime.parse(time), IstTime.IST).toInstant();
        Appointment a = new Appointment();
        a.setCompanyId(companyId);
        a.setJobId(j.getId());
        a.setTechnicianId(techId);
        a.setCustomerId(c.getId());
        a.setTitle(code + " · " + s.getName());
        a.setStartTime(start);
        a.setEndTime(start.plusSeconds(s.getEstimatedDurationMin() * 60L));
        a.setStatus(status);
        appointmentRepository.save(a);
        return j;
    }

    private Invoice createSeedInvoice(Company co, Customer c, Job j, String num, String fy, String desc,
                                      BigDecimal price, String gstRate, LocalDate date, String status) {
        var calc = InvoiceService.calculateLine(BigDecimal.ONE, price, BigDecimal.ZERO, "TAX_EXCLUSIVE", new BigDecimal(gstRate), false);
        Invoice inv = new Invoice();
        inv.setCompanyId(co.getId());
        inv.setInvoiceNumber(num);
        inv.setFinancialYear(fy);
        inv.setDocumentType("TAX_INVOICE");
        inv.setJobId(j.getId());
        inv.setCustomerId(c.getId());
        inv.setCompanyNameSnapshot(co.getName());
        inv.setCompanyAddressSnapshot(co.getAddressLine() + ", " + co.getCity() + ", " + co.getState());
        inv.setCompanyGstinSnapshot(co.getGstin());
        inv.setCustomerNameSnapshot(c.getFullName());
        inv.setCustomerAddressSnapshot(c.getAddressLine() + ", " + c.getCity() + ", " + c.getState());
        inv.setCustomerGstinSnapshot(c.getGstin());
        inv.setPlaceOfSupplyState(c.getState());
        inv.setInterState(false);
        inv.setInvoiceDate(date);
        inv.setDueDate(date.plusDays(7));
        inv.setSubtotalAmount(calc.gross());
        inv.setTaxableAmount(calc.taxable());
        inv.setCgstAmount(calc.cgst());
        inv.setSgstAmount(calc.sgst());
        inv.setIgstAmount(BigDecimal.ZERO);
        inv.setTotalTaxAmount(calc.totalTax());
        inv.setTotalAmount(calc.lineTotal());
        inv.setPaidAmount("PAID".equals(status) ? calc.lineTotal() : BigDecimal.ZERO);
        inv.setBalanceAmount("PAID".equals(status) ? BigDecimal.ZERO : calc.lineTotal());
        inv.setStatus(status);
        inv = invoiceRepository.save(inv);

        InvoiceItem it = new InvoiceItem();
        it.setCompanyId(co.getId());
        it.setInvoiceId(inv.getId());
        it.setDescription(desc);
        it.setSacHsnCode("998719");
        it.setQuantity(BigDecimal.ONE);
        it.setUnitPrice(price);
        it.setTaxMode("TAX_EXCLUSIVE");
        it.setGstRate(calc.gstRate());
        it.setTaxableAmount(calc.taxable());
        it.setCgstRate(calc.cgstRate());
        it.setCgstAmount(calc.cgst());
        it.setSgstRate(calc.sgstRate());
        it.setSgstAmount(calc.sgst());
        it.setIgstRate(BigDecimal.ZERO);
        it.setIgstAmount(BigDecimal.ZERO);
        it.setLineTotal(calc.lineTotal());
        invoiceItemRepository.save(it);
        return inv;
    }

    private void createSeedPayment(java.util.UUID companyId, java.util.UUID invoiceId, java.util.UUID customerId,
                                   String receipt, BigDecimal amt, String method, Instant paidAt) {
        Payment p = new Payment();
        p.setCompanyId(companyId);
        p.setInvoiceId(invoiceId);
        p.setCustomerId(customerId);
        p.setReceiptNumber(receipt);
        p.setAmountInr(amt);
        p.setCurrency("INR");
        p.setPaymentMethod(method);
        p.setGatewayProvider("INTERNAL");
        p.setStatus("PAID");
        p.setPaidAt(paidAt);
        paymentRepository.save(p);
    }
}
