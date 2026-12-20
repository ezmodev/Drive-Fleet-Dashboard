package com.drivefleet.api;

import com.drivefleet.api.service.FuelService;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fuel fill-ups with a receipt photo, from the driver app and the dashboard, and the fuel gap check. */
@SpringBootTest
@AutoConfigureMockMvc
class FuelFlowTest {

    /** The smallest thing that starts like a JPEG. */
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0};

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
    @Autowired
    FuelService fuelService;

    record Fleet(Cookie manager, long vehicleId, long driverId, String bearer) {
    }

    @Test
    void receiptsAreComparedWithWhatTheEngineUsed() throws Exception {
        Fleet f = fleet();
        long now = System.currentTimeMillis();
        long hour = 3_600_000;
        String shiftId = UUID.randomUUID().toString();
        String tripId = UUID.randomUUID().toString();
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();

        // full tank in the morning, one trip that burned 10 L, then 40 L paid for
        driver(f, post("/api/v1/shifts"), """
                {"id":"%s","vehicleId":%d,"startedAt":%d}""".formatted(shiftId, f.vehicleId(), now - 10 * hour))
                .andExpect(status().isAccepted());
        for (int i = 0; i < 2; i++) { // a repeat is a duplicate
            driver(f, post("/api/v1/fuel-fillups"), """
                    {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":30,"amount":600,"fullTank":true}"""
                    .formatted(first, f.vehicleId(), now - 9 * hour - hour / 2))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.duplicate").value(i == 1));
        }
        driver(f, post("/api/v1/trips"), """
                {"id":"%s","shiftId":"%s","startedAt":%d}""".formatted(tripId, shiftId, now - 9 * hour))
                .andExpect(status().isAccepted());
        driver(f, patch("/api/v1/trips/" + tripId), """
                {"endedAt":%d,"meters":95000,"litres":10.0,"fuelMethod":"MAF","score":90}""".formatted(now - 8 * hour))
                .andExpect(status().isAccepted());
        driver(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":40,"amount":800,"odometerKm":120500,
                 "fullTank":true,"station":"Wataniya","lat":30.05,"lon":31.24}"""
                .formatted(second, f.vehicleId(), now - 3 * hour))
                .andExpect(status().isAccepted());

        // the receipt photo, sent on its own
        mvc.perform(put("/api/v1/fuel-fillups/" + second + "/receipt").header("Authorization", f.bearer())
                        .contentType(MediaType.IMAGE_JPEG).content(JPEG))
                .andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/fuel-fillups/" + second + "/receipt").header("Authorization", f.bearer())
                        .contentType(MediaType.IMAGE_JPEG).content("<script>".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("RECEIPT_NOT_IMAGE"));
        mvc.perform(put("/api/v1/fuel-fillups/" + UUID.randomUUID() + "/receipt").header("Authorization", f.bearer())
                        .contentType(MediaType.IMAGE_JPEG).content(JPEG))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("UNKNOWN_FILLUP"));
        mvc.perform(put("/api/v1/fuel-fillups/" + second + "/receipt").header("Authorization", f.bearer())
                        .contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType());

        // no vehicle given and none assigned
        driver(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","filledAt":%d,"litres":20}""".formatted(UUID.randomUUID(), now))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("UNKNOWN_VEHICLE"));

        // the dashboard: 40 L paid, 10 L measured since the last full tank
        mvc.perform(get("/api/v1/fuel-fillups").cookie(f.manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gapPct").value(15))
                .andExpect(jsonPath("$.fillups.length()").value(2))
                .andExpect(jsonPath("$.fillups[0].id").value(second))
                .andExpect(jsonPath("$.fillups[0].source").value("APP"))
                .andExpect(jsonPath("$.fillups[0].driverName").value("Omar"))
                .andExpect(jsonPath("$.fillups[0].hasReceipt").value(true))
                .andExpect(jsonPath("$.fillups[0].pricePerLitre").value(20.0))
                .andExpect(jsonPath("$.fillups[0].check.status").value("GAP"))
                .andExpect(jsonPath("$.fillups[0].check.engineLitres").value(10.0))
                .andExpect(jsonPath("$.fillups[0].check.gapLitres").value(30.0))
                .andExpect(jsonPath("$.fillups[1].check.status").value("UNKNOWN"))
                .andExpect(jsonPath("$.fillups[1].hasReceipt").value(false))
                .andExpect(jsonPath("$.vehicles[0].litres").value(70.0))
                .andExpect(jsonPath("$.vehicles[0].amount").value(1400.0))
                .andExpect(jsonPath("$.vehicles[0].engineLitres").value(10.0))
                .andExpect(jsonPath("$.vehicles[0].km").value(95.0));
        mvc.perform(get("/api/v1/fuel-fillups/" + second + "/receipt").cookie(f.manager()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(JPEG));

        // the gap alert comes once, after the phone had time to send everything
        fuelService.checkGaps(Instant.now());
        fuelService.checkGaps(Instant.now());
        mvc.perform(get("/api/v1/alerts?open=true").cookie(f.manager()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("FUEL_GAP"))
                .andExpect(jsonPath("$[0].value").value(30.0))
                .andExpect(jsonPath("$[0].plate").value("ن ق 12"));

        // a manager enters a fill-up by hand
        String manual = UUID.randomUUID().toString();
        manager(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"driverId":%d,"filledAt":%d,"litres":12.5,"fullTank":false}"""
                .formatted(manual, f.vehicleId(), f.driverId(), now - hour))
                .andExpect(status().isAccepted());
        manager(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","filledAt":%d,"litres":12.5}""".formatted(UUID.randomUUID(), now))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.vehicleId").value("VALIDATION.REQUIRED"));
        manager(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":12.5}"""
                .formatted(UUID.randomUUID(), f.vehicleId(), now + 3_600_000))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.filledAt").value("VALIDATION.FUTURE"));
        mvc.perform(get("/api/v1/fuel-fillups?driverId=" + f.driverId()).cookie(f.manager()))
                .andExpect(jsonPath("$.fillups.length()").value(3))
                .andExpect(jsonPath("$.fillups[0].source").value("DASHBOARD"))
                .andExpect(jsonPath("$.fillups[0].check.status").value("UNKNOWN")); // not a full tank

        // another company sees none of it, and may not reuse the id
        Fleet other = fleet();
        mvc.perform(get("/api/v1/fuel-fillups/" + second + "/receipt").cookie(other.manager()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/fuel-fillups").cookie(other.manager()))
                .andExpect(jsonPath("$.fillups.length()").value(0));
        driver(other, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":40}""".formatted(second, other.vehicleId(), now))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("ID_TAKEN"));
        manager(other, delete("/api/v1/fuel-fillups/" + second), null).andExpect(status().isNotFound());

        // drivers cannot read the fuel page
        mvc.perform(get("/api/v1/fuel-fillups").header("Authorization", f.bearer())).andExpect(status().isForbidden());

        // a wrong entry is deleted with its receipt
        manager(f, delete("/api/v1/fuel-fillups/" + second), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/fuel-fillups/" + second + "/receipt").cookie(f.manager()))
                .andExpect(status().isNotFound());
    }

    @Test
    void tankLevelThatBarelyRoseIsAGap() throws Exception {
        Fleet f = fleet(); // tank 80 L
        long now = System.currentTimeMillis();
        long min = 60_000;
        String shiftId = UUID.randomUUID().toString();
        driver(f, post("/api/v1/shifts"), """
                {"id":"%s","vehicleId":%d,"startedAt":%d}""".formatted(shiftId, f.vehicleId(), now - 120 * min))
                .andExpect(status().isAccepted());
        // fuel level 30 % before the station, 40 % after: the tank took 8 L, but 40 L were paid for
        driver(f, post("/api/v1/telemetry/batch"), """
                {"batchId":"%s","shiftId":"%s","vehicleId":%d,
                 "obd":[{"t":%d,"fuelPct":31},{"t":%d,"fuelPct":30},{"t":%d,"fuelPct":40},{"t":%d,"fuelPct":39}]}"""
                .formatted(UUID.randomUUID(), shiftId, f.vehicleId(), now - 100 * min, now - 70 * min,
                        now - 55 * min, now - 40 * min))
                .andExpect(status().isAccepted());
        String fillup = UUID.randomUUID().toString();
        driver(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":40}""".formatted(fillup, f.vehicleId(), now - 60 * min))
                .andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/fuel-fillups").cookie(f.manager()))
                .andExpect(jsonPath("$.fillups[0].check.status").value("GAP"))
                .andExpect(jsonPath("$.fillups[0].check.tankRiseLitres").value(8.0))
                .andExpect(jsonPath("$.fillups[0].check.gapLitres").value(32.0));

        // the same, but the tank really took the fuel
        driver(f, post("/api/v1/telemetry/batch"), """
                {"batchId":"%s","shiftId":"%s","vehicleId":%d,
                 "obd":[{"t":%d,"fuelPct":20},{"t":%d,"fuelPct":69}]}"""
                .formatted(UUID.randomUUID(), shiftId, f.vehicleId(), now - 30 * min, now - 10 * min))
                .andExpect(status().isAccepted());
        driver(f, post("/api/v1/fuel-fillups"), """
                {"id":"%s","vehicleId":%d,"filledAt":%d,"litres":40}"""
                .formatted(UUID.randomUUID(), f.vehicleId(), now - 20 * min))
                .andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/fuel-fillups").cookie(f.manager()))
                .andExpect(jsonPath("$.fillups[0].check.status").value("OK"));
    }

    // ------------------------------------------------------------------ setup

    private Fleet fleet() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult signUp = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"companyName":"Fuel %1$s","fullName":"Hana","email":"fuel-%1$s@example.com",
                         "username":"fuel-%1$s","password":"secret-pass-1"}""".formatted(suffix)))
                .andExpect(status().isCreated()).andReturn();
        Cookie manager = signUp.getResponse().getCookie("fleet_token");
        long vehicleId = body(mvc.perform(post("/api/v1/vehicles").cookie(manager).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plate\":\"ن ق 12\",\"fuelType\":\"DIESEL\",\"tankLitres\":80}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tankLitres").value(80))
                .andReturn()).path("id").asLong();
        String username = "fdrv-" + suffix;
        long driverId = body(mvc.perform(post("/api/v1/drivers").cookie(manager).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Omar\",\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        String token = body(mvc.perform(post("/api/v1/auth/driver/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isOk()).andReturn()).path("accessToken").asText();
        return new Fleet(manager, vehicleId, driverId, "Bearer " + token);
    }

    private ResultActions driver(Fleet f, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.header("Authorization", f.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions manager(Fleet f, MockHttpServletRequestBuilder request, String body) throws Exception {
        request = request.cookie(f.manager()).header("X-Requested-With", "x");
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }
}
