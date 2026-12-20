package com.drivefleet.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end through HTTP against a real PostgreSQL (DB_URL; CI starts one). Every test signs up its own company,
 * so tests never see each other's data, which also checks tenant isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiFlowTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("jwt.secret.value", () -> Base64.getEncoder().encodeToString(key));
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    record Manager(Cookie cookie, long companyId) {
    }

    Manager signUp() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult result = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"companyName":"Acme %1$s","fullName":"Mona","email":"mona-%1$s@example.com",
                         "username":"mona-%1$s","password":"secret-pass-1","phone":"01000000000"}""".formatted(suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.roles[0]").value("MANAGER"))
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("fleet_token");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        return new Manager(cookie, body(result).path("user").path("companyId").asLong());
    }

    @Test
    void managerSetsUpFleetAndDriverUsesApp() throws Exception {
        Manager m = signUp();

        // a write with the cookie needs the CSRF header
        mvc.perform(post("/api/v1/vehicles").cookie(m.cookie()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        long vehicleId = body(mvc.perform(post("/api/v1/vehicles").cookie(m.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"plate":"ص ع 1234","make":"Nissan","model":"Sunny","year":2021,"fuelType":"DIESEL",
                                 "engineLitres":1.6,"odometerKm":120000,"adapterAddress":"00-1d-a5-68-98-8b"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adapterAddress").value("00:1D:A5:68:98:8B"))
                .andReturn()).path("id").asLong();

        // same plate twice in one company
        mvc.perform(post("/api/v1/vehicles").cookie(m.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plate\":\"ص ع 1234\",\"fuelType\":\"PETROL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.plate").value("VALIDATION.DUPLICATE_PLATE"));

        String username = "ali-" + UUID.randomUUID().toString().substring(0, 8);
        long driverId = body(mvc.perform(post("/api/v1/drivers").cookie(m.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Ali","phone":"01111111111","username":"%s","password":"driver-pass-1"}""".formatted(username)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicle").doesNotExist())
                .andReturn()).path("id").asLong();

        // a driver cannot use the dashboard
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("USE_DRIVER_APP"));

        // driver app sign-in
        JsonNode tokens = body(mvc.perform(post("/api/v1/auth/driver/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","password":"driver-pass-1",
                         "device":{"id":"%s","model":"SM-A145F","os":"Android 14","appVersion":"build-57"}}"""
                        .formatted(username.toUpperCase(), UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.driver.id").value(driverId))
                .andReturn());
        String bearer = "Bearer " + tokens.path("accessToken").asText();

        // the driver cannot reach manager endpoints
        mvc.perform(get("/api/v1/vehicles").header("Authorization", bearer)).andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/me/config").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle").isEmpty())
                .andExpect(jsonPath("$.shift.days.length()").value(6))
                .andExpect(jsonPath("$.shift.start").value("08:00"))
                .andExpect(jsonPath("$.company.speedLimitKmh").value(100))
                .andExpect(jsonPath("$.consent.accepted").value(false))
                .andExpect(jsonPath("$.tracking.batchSeconds").value(5));

        String version = body(mvc.perform(get("/api/v1/me/config").header("Authorization", bearer)).andReturn())
                .path("consent").path("version").asText();
        for (int i = 0; i < 2; i++) { // repeating is harmless
            mvc.perform(post("/api/v1/consents").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"version\":\"%s\",\"acceptedAt\":%d}".formatted(version, System.currentTimeMillis())))
                    .andExpect(status().isNoContent());
        }

        mvc.perform(post("/api/v1/me/pair").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adapterAddress\":\"11:22:33:44:55:66\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("UNKNOWN_ADAPTER"));
        mvc.perform(post("/api/v1/me/pair").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adapterAddress\":\"00:1d:a5:68:98:8b\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vehicleId))
                .andExpect(jsonPath("$.fuelType").value("DIESEL"));

        mvc.perform(get("/api/v1/me/config").header("Authorization", bearer))
                .andExpect(jsonPath("$.vehicle.id").value(vehicleId))
                .andExpect(jsonPath("$.consent.accepted").value(true));
        mvc.perform(get("/api/v1/vehicles").cookie(m.cookie()))
                .andExpect(jsonPath("$[0].currentDriver.id").value(driverId));

        // refresh rotates; the old refresh token then fails and ends every session of the driver
        String refresh1 = tokens.path("refreshToken").asText();
        JsonNode tokens2 = body(mvc.perform(post("/api/v1/auth/driver/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(refresh1)))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(post("/api/v1/auth/driver/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(refresh1)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/driver/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(tokens2.path("refreshToken").asText())))
                .andExpect(status().isUnauthorized());

        // disabling the driver stops the app and frees the vehicle
        mvc.perform(put("/api/v1/drivers/" + driverId).cookie(m.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ali\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle").doesNotExist());
        mvc.perform(get("/api/v1/me/config").header("Authorization", bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("DRIVER_DISABLED"));
        mvc.perform(post("/api/v1/auth/driver/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void companiesCannotSeeEachOther() throws Exception {
        Manager a = signUp();
        Manager b = signUp();
        long vehicleId = body(mvc.perform(post("/api/v1/vehicles").cookie(a.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plate\":\"A 1\",\"fuelType\":\"PETROL\"}"))
                .andExpect(status().isCreated()).andReturn()).path("id").asLong();

        mvc.perform(get("/api/v1/vehicles/" + vehicleId).cookie(b.cookie())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/vehicles").cookie(b.cookie())).andExpect(jsonPath("$.length()").value(0));
        // the same plate is fine in another company
        mvc.perform(post("/api/v1/vehicles").cookie(b.cookie()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plate\":\"A 1\",\"fuelType\":\"PETROL\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void wrongPasswordsLockTheAccount() throws Exception {
        signUp();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"companyName":"Lock %1$s","fullName":"Sara","email":"sara-%1$s@example.com",
                 "username":"sara-%1$s","password":"right-pass-1"}""".formatted(suffix))).andExpect(status().isCreated());
        String wrong = "{\"username\":\"sara-%s\",\"password\":\"nope\"}".formatted(suffix);
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(jsonPath("$.message").value("ACCOUNT_LOCKED"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"sara-%s\",\"password\":\"right-pass-1\"}".formatted(suffix)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("ACCOUNT_LOCKED"));
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/vehicles")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me/config")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }
}
