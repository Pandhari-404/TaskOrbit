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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantIsolationAndSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/customers"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/platform/companies"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void strictTenantIsolationPreventsCrossCompanyAccess() throws Exception {
        String tokenA = registerCompanyAndGetToken("Alpha Cooling", "alpha@example.in");
        String tokenB = registerCompanyAndGetToken("Beta Plumbing", "beta@example.in");

        // Company A creates a customer
        String createBody = """
                {
                  "fullName": "Ramesh Sharma",
                  "phone": "9822001122",
                  "email": "ramesh@example.in",
                  "customerType": "INDIVIDUAL",
                  "addressLine": "Station Road",
                  "city": "Parbhani",
                  "state": "Maharashtra",
                  "pinCode": "431401"
                }
                """;
        String resA = mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String customerAId = objectMapper.readTree(resA).path("data").path("id").asText();

        // Company B MUST NOT be able to view Company A's customer
        mockMvc.perform(get("/api/customers/" + customerAId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Company B's customer list must be empty
        String listB = mockMvc.perform(get("/api/customers")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(0, objectMapper.readTree(listB).path("data").path("totalElements").asInt());

        // Company A CANNOT access Super Admin platform endpoints
        mockMvc.perform(get("/api/platform/companies")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
    }

    private String registerCompanyAndGetToken(String name, String email) throws Exception {
        String body = """
                {
                  "companyName": "%s",
                  "ownerName": "Test Owner",
                  "email": "%s",
                  "mobileNumber": "9822012345",
                  "password": "Password@123",
                  "businessCategory": "HVAC",
                  "businessAddress": "Main Road",
                  "pinCode": "431401",
                  "state": "Maharashtra",
                  "city": "Parbhani",
                  "planCode": "FREE"
                }
                """.formatted(name, email);
        String response = mockMvc.perform(post("/api/auth/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode root = objectMapper.readTree(response);
        return root.path("data").path("accessToken").asText();
    }
}
