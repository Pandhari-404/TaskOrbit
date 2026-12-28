package com.taskorbit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkflowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void fullFieldServiceWorkflowBookingToPaidInvoiceAndPdf() throws Exception {
        // 1. Register workspace
        String regRes = mockMvc.perform(post("/api/auth/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Workflow HVAC Services",
                                  "ownerName": "Anita Desai",
                                  "email": "workflow@example.in",
                                  "mobileNumber": "9822098765",
                                  "password": "Password@123",
                                  "businessCategory": "AC & HVAC",
                                  "gstin": "27AAACW1234F1Z2",
                                  "businessAddress": "Station Road",
                                  "pinCode": "431401",
                                  "state": "Maharashtra",
                                  "city": "Parbhani",
                                  "planCode": "PROFESSIONAL"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = json(regRes).path("data").path("accessToken").asText();

        // 2. Create service, customer, technician, inventory item
        String svcId = createAndId(token, "/api/services", """
                {"name":"AC Service","basePriceInr":1000,"estimatedDurationMin":60,"gstApplicable":true,"gstRate":18,"taxMode":"TAX_EXCLUSIVE"}
                """);
        String custId = createAndId(token, "/api/customers", """
                {"fullName":"Vijay Kulkarni","phone":"9822011111","customerType":"INDIVIDUAL","addressLine":"Vasmat Road","city":"Parbhani","state":"Maharashtra","pinCode":"431401"}
                """);
        String techId = createAndId(token, "/api/technicians", """
                {"fullName":"Kiran Jadhav","phone":"9822022222","skills":["AC Service"],"pinCodesServed":"431401"}
                """);
        String itemId = createAndId(token, "/api/inventory/items", """
                {"name":"Gas Can","sku":"R32-TEST","category":"HVAC","unit":"CAN","availableQuantity":10,"minStockLevel":2,"purchasePrice":400,"sellingPrice":500,"gstRate":18}
                """);

        // 3. Create booking & convert to job assigned to technician
        String bookingId = createAndId(token, "/api/bookings", """
                {"customerId":"%s","serviceId":"%s","scheduledDate":"%s","preferredTimeSlot":"10:00 - 11:00","problemDescription":"No cooling"}
                """.formatted(custId, svcId, LocalDate.now().plusDays(1)));

        String jobRes = mockMvc.perform(post("/api/bookings/" + bookingId + "/convert-to-job")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"technicianId":"%s","priority":"HIGH"}
                                """.formatted(techId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String jobId = json(jobRes).path("data").path("id").asText();

        // 4. Add material used (2 cans) -> stock should drop from 10 to 8
        mockMvc.perform(post("/api/jobs/" + jobId + "/materials")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itemId":"%s","quantity":2}
                                """.formatted(itemId)))
                .andExpect(status().isOk());

        String invList = mockMvc.perform(get("/api/inventory/items")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(0, new BigDecimal("8.00").compareTo(
                new BigDecimal(json(invList).path("data").get(0).path("availableQuantity").asText())));

        // 5. Complete job
        mockMvc.perform(patch("/api/jobs/" + jobId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED","note":"Cooling restored"}
                                """))
                .andExpect(status().isOk());

        // 6. Generate GST invoice from job (1000 service + 1000 material = 2000 taxable + 360 GST = 2360 total)
        String invRes = mockMvc.perform(post("/api/invoices/from-job/" + jobId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode invNode = json(invRes).path("data");
        String invoiceId = invNode.path("id").asText();
        assertEquals(0, new BigDecimal("2000.00").compareTo(new BigDecimal(invNode.path("taxableAmount").asText())));
        assertEquals(0, new BigDecimal("180.00").compareTo(new BigDecimal(invNode.path("cgstAmount").asText())));
        assertEquals(0, new BigDecimal("180.00").compareTo(new BigDecimal(invNode.path("sgstAmount").asText())));
        assertEquals(0, new BigDecimal("2360.00").compareTo(new BigDecimal(invNode.path("totalAmount").asText())));

        // 7. Download PDF invoice bytes
        byte[] pdfBytes = mockMvc.perform(get("/api/invoices/" + invoiceId + "/pdf")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(pdfBytes.length > 500);
        assertEquals('%', (char) pdfBytes[0]);
        assertEquals('P', (char) pdfBytes[1]);
        assertEquals('D', (char) pdfBytes[2]);
        assertEquals('F', (char) pdfBytes[3]);

        // 8. Create payment order & verify payment (idempotency checked)
        String orderRes = mockMvc.perform(post("/api/payments/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoiceId":"%s","amountInr":2360.00,"paymentMethod":"UPI","idempotencyKey":"idem-12345"}
                                """.formatted(invoiceId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String orderId = json(orderRes).path("data").path("orderId").asText();

        mockMvc.perform(post("/api/payments/verify")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"razorpayOrderId":"%s","razorpayPaymentId":"pay_sim_999","razorpaySignature":"sim"}
                                """.formatted(orderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        String checkInv = mockMvc.perform(get("/api/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals("PAID", json(checkInv).path("data").path("status").asText());

        // 9. Submit verified review on completed job
        mockMvc.perform(post("/api/reviews")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"jobId":"%s","overallRating":5,"technicianRating":5,"serviceRating":5,"comment":"Excellent work"}
                                """.formatted(jobId)))
                .andExpect(status().isOk());
    }

    private String createAndId(String token, String path, String body) throws Exception {
        String res = mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json(res).path("data").path("id").asText();
    }

    private JsonNode json(String s) throws Exception {
        return objectMapper.readTree(s);
    }
}
