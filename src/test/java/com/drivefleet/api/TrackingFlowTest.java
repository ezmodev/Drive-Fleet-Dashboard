package com.drivefleet.api;

import com.drivefleet.api.service.AlertService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A driver's working day through the tracking API, and what the dashboard then shows. Real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
class TrackingFlowTest {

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
    JdbcTemplate jdbc;
    @Autowired
    AlertService alertService;

    record Fleet(Cookie manager, long vehicleId, long driverId, String bearer) {
    }

    @Test
    void driverWorkdayShowsOnTheDashboard() throws Exception {
        Fleet f = fleet();
        long now = System.currentTimeMillis();
        String shiftId = UUID.randomUUID().toString();
        String tripId = UUID.randomUUID().toString();

        // the dashboard opens its live stream
        mvc.perform(get("/api/v1/live/stream").cookie(f.manager())).andExpect(request().asyncStarted());

        for (int i = 0; i < 2; i++) { // a repeat is a duplicate
            driver(f, post("/api/v1/shifts"), """
                    {"id":"%s","vehicleId":%d,"startedAt":%d}""".formatted(shiftId, f.vehicleId(), now - 600_000))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.duplicate").value(i == 1));
        }
        driver(f, post("/api/v1/trips"), """
                {"id":"%s","shiftId":"%s","startedAt":%d}""".formatted(tripId, shiftId, now - 300_000))
                .andExpect(status().isAccepted());

        String batchId = UUID.randomUUID().toString();
        String eventId = UUID.randomUUID().toString();
        String batch = """
                {"batchId":"%s","shiftId":"%s","vehicleId":%d,"tripId":"%s",
                 "points":[{"t":%d,"lat":30.0444,"lon":31.2357,"kmh":42.5,"acc":6.0,"hdg":181.0},
                           {"t":%d,"lat":30.0450,"lon":31.2360,"kmh":44.0,"acc":5.0,"hdg":180.0}],
                 "obd":[{"t":%d,"rpm":1850,"kmh":41,"coolantC":88,"volts":13.9,"lph":3.2,"fuelPct":null}],
                 "events":[{"id":"%s","type":"SPEEDING","t":%d,"lat":30.045,"lon":31.236,"value":112.0,
                            "durationSeconds":12,"code":null}]}"""
                .formatted(batchId, shiftId, f.vehicleId(), tripId, now - 200_000, now - 195_000, now - 200_000,
                        eventId, now - 195_000);
        driver(f, post("/api/v1/telemetry/batch"), batch)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.duplicate").value(false));
        // sent again (gzip this time): stored once, one alert
        mvc.perform(post("/api/v1/telemetry/batch").header("Authorization", f.bearer())
                        .header("Content-Encoding", "gzip").contentType(MediaType.APPLICATION_JSON).content(gzip(batch)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.duplicate").value(true));
        assertThat(jdbc.queryForObject("select count(*) from gps_point where trip_id = ?::uuid", Long.class, tripId))
                .isEqualTo(2);

        // a point from before the shift started
        driver(f, post("/api/v1/telemetry/batch"), """
                {"batchId":"%s","shiftId":"%s","points":[{"t":%d,"lat":30.0,"lon":31.0}]}"""
                .formatted(UUID.randomUUID(), shiftId, now - 3_600_000))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("OUTSIDE_SHIFT"));
        // a shift that is not this driver's
        driver(f, post("/api/v1/telemetry/batch"), """
                {"batchId":"%s","shiftId":"%s","points":[]}""".formatted(UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("UNKNOWN_SHIFT"));

        driver(f, post("/api/v1/heartbeat"), """
                {"t":%d,"shiftId":"%s","vehicleId":%d,"lat":null,"lon":null,"bluetooth":"CONNECTED","gps":"OK",
                 "batteryPct":78,"charging":true,"appVersion":"build-57","queueSize":0,"rejected":0}"""
                .formatted(now - 1_000, shiftId, f.vehicleId()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/live").cookie(f.manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].driverId").value(f.driverId()))
                .andExpect(jsonPath("$[0].plate").value("ق ر 77"))
                .andExpect(jsonPath("$[0].tripId").value(tripId))
                .andExpect(jsonPath("$[0].lat").value(30.0450))
                .andExpect(jsonPath("$[0].batteryPct").value(78))
                .andExpect(jsonPath("$[0].status").value("ON_SHIFT")); // last point is over 2 minutes old

        JsonNode alerts = body(mvc.perform(get("/api/v1/alerts?open=true").cookie(f.manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("SPEEDING"))
                .andExpect(jsonPath("$[0].severity").value("MEDIUM"))
                .andReturn());
        mvc.perform(post("/api/v1/alerts/" + alerts.get(0).path("id").asLong() + "/ack").cookie(f.manager())
                        .header("X-Requested-With", "x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledgedAt").isNotEmpty());
        mvc.perform(get("/api/v1/alerts?open=true").cookie(f.manager())).andExpect(jsonPath("$.length()").value(0));

        // fault codes: a new code raises one alert, reporting it again does not
        for (int i = 0; i < 2; i++) {
            driver(f, post("/api/v1/dtcs"), """
                    {"vehicleId":%d,"t":%d,"mil":true,"codes":[{"code":"P0301","firstSeenAt":%d,"lastSeenAt":%d,"cleared":false}]}"""
                    .formatted(f.vehicleId(), now - 100_000, now - 100_000, now - 100_000))
                    .andExpect(status().isAccepted());
        }
        mvc.perform(get("/api/v1/vehicles/" + f.vehicleId() + "/dtcs").cookie(f.manager()))
                .andExpect(jsonPath("$[0].code").value("P0301"))
                .andExpect(jsonPath("$[0].mil").value(true));
        mvc.perform(get("/api/v1/alerts?open=true").cookie(f.manager()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("DTC"))
                .andExpect(jsonPath("$[0].severity").value("HIGH"));

        // the trip ends; its summary is stored once
        for (int i = 0; i < 2; i++) {
            driver(f, patch("/api/v1/trips/" + tripId), """
                    {"endedAt":%d,"meters":12345.6,"litres":1.23,"fuelMethod":"MAF","maxKmh":96,"harshBrakes":1,
                     "harshAccels":0,"overSpeedCount":2,"overSpeedSeconds":40,"idleSeconds":300,"score":87}"""
                    .formatted(now - 60_000))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.duplicate").value(i == 1));
        }
        driver(f, patch("/api/v1/shifts/" + shiftId), "{\"endedAt\":%d}".formatted(now - 30_000))
                .andExpect(status().isAccepted());

        // data queued on the phone arrives after the shift ended: still inside the shift's own window
        driver(f, post("/api/v1/telemetry/batch"), """
                {"batchId":"%s","shiftId":"%s","tripId":"%s","points":[{"t":%d,"lat":30.05,"lon":31.24,"kmh":10}]}"""
                .formatted(UUID.randomUUID(), shiftId, tripId, now - 120_000))
                .andExpect(status().isAccepted());

        mvc.perform(get("/api/v1/live").cookie(f.manager()))
                .andExpect(jsonPath("$[0].status").value("OFF_SHIFT"));
        mvc.perform(get("/api/v1/shifts").cookie(f.manager()))
                .andExpect(jsonPath("$[0].id").value(shiftId))
                .andExpect(jsonPath("$[0].trips").value(1))
                .andExpect(jsonPath("$[0].meters").value(12345.6));
        mvc.perform(get("/api/v1/trips?driverId=" + f.driverId()).cookie(f.manager()))
                .andExpect(jsonPath("$[0].score").value(87))
                .andExpect(jsonPath("$[0].plate").value("ق ر 77"));
        mvc.perform(get("/api/v1/trips/" + tripId).cookie(f.manager()))
                .andExpect(jsonPath("$.route.length()").value(3))
                .andExpect(jsonPath("$.events[0].type").value("SPEEDING"));

        // another company sees none of it
        Cookie other = signUp();
        mvc.perform(get("/api/v1/trips/" + tripId).cookie(other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/live").cookie(other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/alerts").cookie(other)).andExpect(jsonPath("$.length()").value(0));

        // a driver cannot read the dashboard's data, and a manager cannot send tracking data
        mvc.perform(get("/api/v1/live").header("Authorization", f.bearer())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/heartbeat").cookie(f.manager()).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"t\":%d}".formatted(now)))
                .andExpect(status().isForbidden());
    }

    @Test
    void quietPhoneDuringShiftRaisesOneOfflineAlert() throws Exception {
        Fleet f = fleet();
        long now = System.currentTimeMillis();
        String shiftId = UUID.randomUUID().toString();
        driver(f, post("/api/v1/shifts"), """
                {"id":"%s","startedAt":%d}""".formatted(shiftId, now - 3_600_000))
                .andExpect(status().isAccepted());
        // nothing heard for an hour
        alertService.raiseOffline();
        alertService.raiseOffline();
        mvc.perform(get("/api/v1/alerts?open=true").cookie(f.manager()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("OFFLINE"));
        mvc.perform(get("/api/v1/live").cookie(f.manager()))
                .andExpect(jsonPath("$[0].status").value("OFFLINE"));

        // a new shift closes the one left open
        String next = UUID.randomUUID().toString();
        driver(f, post("/api/v1/shifts"), """
                {"id":"%s","startedAt":%d}""".formatted(next, now - 1_000))
                .andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("select ended_at is not null from shift where id = ?::uuid", Boolean.class,
                shiftId)).isTrue();
        mvc.perform(get("/api/v1/live").cookie(f.manager()))
                .andExpect(jsonPath("$[0].status").value("ON_SHIFT"))
                .andExpect(jsonPath("$[0].shiftId").value(next));

        // times far in the future are refused
        driver(f, post("/api/v1/heartbeat"), "{\"t\":%d}".formatted(Instant.now().plusSeconds(3600).toEpochMilli()))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ setup

    private Fleet fleet() throws Exception {
        Cookie manager = signUp();
        long vehicleId = body(mvc.perform(post("/api/v1/vehicles").cookie(manager).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plate\":\"ق ر 77\",\"fuelType\":\"PETROL\"}"))
                .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        String username = "drv-" + UUID.randomUUID().toString().substring(0, 8);
        long driverId = body(mvc.perform(post("/api/v1/drivers").cookie(manager).header("X-Requested-With", "x")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Omar\",\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        String token = body(mvc.perform(post("/api/v1/auth/driver/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"driver-pass-1\"}".formatted(username)))
                .andExpect(status().isOk()).andReturn()).path("accessToken").asText();
        return new Fleet(manager, vehicleId, driverId, "Bearer " + token);
    }

    private Cookie signUp() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult result = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"companyName":"Fleet %1$s","fullName":"Hana","email":"hana-%1$s@example.com",
                         "username":"hana-%1$s","password":"secret-pass-1"}""".formatted(suffix)))
                .andExpect(status().isCreated()).andReturn();
        return result.getResponse().getCookie("fleet_token");
    }

    private ResultActions driver(Fleet f,
                                 org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                 String content) throws Exception {
        return mvc.perform(request.header("Authorization", f.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(content));
    }

    private static byte[] gzip(String text) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }
}
