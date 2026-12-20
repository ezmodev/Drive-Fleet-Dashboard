# Drive Fleet driver app API, v1 (draft, 2026-12-19)

Status (2026-12-20): everything below is built in Drive-Fleet-Dashboard (github.com/ezmodev/Drive-Fleet-Dashboard).
Changed 2026-12-20: fuel fill-ups added (two calls: JSON, then the receipt photo; not one multipart call).

Proposed by the mobile thread for DRIVE-18. The backend thread owns the server side; change it here and tell the mobile thread.

- Base path: `/api/v1`. JSON, UTF-8. Request bodies over 1 KB may be sent with `Content-Encoding: gzip`.
- Times: epoch milliseconds (UTC) as numbers, field names end in `At` or are `t`.
- Ids made on the phone (device, shift, trip, batch, event) are UUID strings, so every write is safe to repeat.
- Ids made by the server (driver, company, vehicle) are numbers.
- Auth: `Authorization: Bearer <accessToken>` on everything except login and refresh.
- Errors (same body as the dashboard): `{"timestamp":"...","status":403,"error":"Forbidden","message":"DRIVER_DISABLED","fieldErrors":{...}}`.
  Switch on `status` + `message`: 401 = token expired/invalid (refresh, then sign in again), 403 `DRIVER_DISABLED` = stop tracking and sign out,
  401 `ACCOUNT_LOCKED` = too many wrong passwords (try later), 429 `TOO_MANY_ATTEMPTS`, 400 `fieldErrors` = field -> problem.
- Writes that repeat an id already stored answer `202 {"accepted":true,"duplicate":true}`; the phone treats that as sent.
- 422 = the server will never store this write; drop it from the queue (count it in heartbeat `rejected`). Codes:
  `UNKNOWN_SHIFT` (not this driver's shift, or never sent), `UNKNOWN_TRIP`, `UNKNOWN_VEHICLE` (not in the company),
  `OUTSIDE_SHIFT` (a time outside the shift's window, see Telemetry), `UNKNOWN_FILLUP` (receipt for a fill-up this
  driver never sent).
- 409 `ID_TAKEN`: a phone-made id that another driver already used (should never happen with random UUIDs).
- 400: a time more than 5 minutes in the future, or before 2025.

## Auth
POST /auth/driver/login
  {"username":"ali","password":"...","device":{"id":"<install uuid>","model":"SM-A145F","os":"Android 14","appVersion":"build-57"}}
  200 {"accessToken":"...","refreshToken":"...","expiresIn":900,"driver":{"id":17,"name":"Ali"}}
  401 wrong user name or password (or message ACCOUNT_LOCKED) · 403 message DRIVER_DISABLED

POST /auth/driver/refresh   {"refreshToken":"..."} -> 200 same shape as login. Each refresh token works ONCE: keep the new one.
                            Using an old one again ends every session of the driver (401).
POST /auth/driver/logout    {"refreshToken":"..."} -> 204

## Config
GET /me/config -> 200
{"driver":{"id":17,"name":"Ali"},
 "company":{"id":3,"name":"Acme","speedLimitKmh":100,"speedLimitCityKmh":80,"timezone":"Africa/Cairo"},
 "vehicle":{"id":42,"plate":"ص ع 1234","fuelType":"PETROL|DIESEL","engineLitres":1.6,"adapterAddress":"00:1D:A5:68:98:8B"} | null,
 "shift":{"start":"08:00","end":"17:00","days":[6,7,1,2,3,4]} | null,   (ISO days 1=Mon..7=Sun, company timezone)
 "consent":{"version":"2026-12-19","accepted":false},
 "tracking":{"batchSeconds":5,"heartbeatSeconds":60,"tripEndStillSeconds":120}}

POST /consents {"version":"2026-12-19","acceptedAt":1766170000000} -> 204
POST /me/pair {"adapterAddress":"00:1D:A5:68:98:8B"} -> 200 vehicle object (as in config) | 404 message UNKNOWN_ADAPTER
  The driver is on that vehicle from now on (its previous driver is released).

## Shift and trips
POST  /shifts        {"id":"uuid","vehicleId":42|null,"startedAt":...} -> 202
                     A shift of this driver that was never ended is ended at this startedAt.
PATCH /shifts/{id}   {"endedAt":...} -> 202   (also ends the shift's trips that are still open; their PATCH may still follow)
POST  /trips         {"id":"uuid","shiftId":"uuid","vehicleId":42|null,"startedAt":...} -> 202   (vehicleId null = the shift's)
PATCH /trips/{id}    {"endedAt":...,"meters":12345.6,"litres":1.23,"fuelMethod":"RATE|MAF|SPEED_DENSITY|NONE",
                      "maxKmh":96,"harshBrakes":1,"harshAccels":0,"overSpeedCount":2,"overSpeedSeconds":40,"idleSeconds":300,"score":87} -> 202

## Telemetry (every 5 s while a trip runs)
POST /telemetry/batch
{"batchId":"uuid","shiftId":"uuid","vehicleId":42,"tripId":"uuid"|null,
 "points":[{"t":...,"lat":30.0444,"lon":31.2357,"kmh":42.5,"acc":6.0,"hdg":181.0}],
 "obd":[{"t":...,"rpm":1850,"kmh":41,"coolantC":88,"volts":13.9,"lph":3.2,"fuelPct":61}],      (any field may be null)
 "events":[{"id":"uuid","type":"HARSH_BRAKE|HARSH_ACCEL|SPEEDING|IDLING|FAULT|TRACKING_GAP|CRASH","t":...,"lat":..,"lon":..,"value":14.2,"durationSeconds":null,"code":"P0301 (FAULT only)"}]}
-> 202 {"accepted":true,"duplicate":false}
Up to 720 points, 720 obd readings and 200 events per batch.
Queued batches may arrive late (after the shift ended, or hours later): the server checks every time against the
shift's OWN window, from startedAt - 2 min to endedAt + 2 min (or now + 5 min while the shift is open). If any time is
outside it, the whole batch gets 422 OUTSIDE_SHIFT. tripId must be a trip of the same shift (else 422 UNKNOWN_TRIP).
Events (except IDLING) become dashboard alerts, once per event id.

## Fault codes
POST /dtcs {"vehicleId":42,"t":...,"mil":true,"codes":[{"code":"P0301","firstSeenAt":...,"lastSeenAt":...,"cleared":false}]} -> 202
  Kept per vehicle and code. A code that is new, or back after being cleared, raises one alert.

## Heartbeat (every 60 s during the shift, also parked)
POST /heartbeat
{"t":...,"shiftId":"uuid"|null,"vehicleId":42|null,"lat":..|null,"lon":..|null,
 "bluetooth":"CONNECTED|SEARCHING|OFF|NO_PERMISSION","gps":"OK|WEAK|OFF|NO_PERMISSION","batteryPct":78,"charging":true,
 "appVersion":"build-57","queueSize":3,"rejected":0}
-> 204
No heartbeat or point for 5 minutes during an open shift = the dashboard shows the driver OFFLINE and raises one alert.

## Fuel fill-ups (with receipt photo)
Two separate calls, each queued and retried on its own, so a slow photo never holds back the fill-up:

POST /fuel-fillups
{"id":"uuid","vehicleId":42|null,"filledAt":...,"litres":38.5,"amount":789.25|null,"odometerKm":120500|null,
 "fullTank":true,"station":"Wataniya Nasr City"|null,"note":"..."|null,"lat":30.05|null,"lon":31.24|null}
-> 202 {"accepted":true,"duplicate":false}
  vehicleId null = the driver's current vehicle (422 UNKNOWN_VEHICLE if the driver has none). litres 0.5..2000,
  amount = money paid (EGP), station up to 80 chars, note up to 300. filledAt: not in the future, not before 2025;
  no shift needed (fill-ups may happen off shift). fullTank: default true; say false when the driver did not fill to
  full, because only full-to-full fill-ups can be compared with the engine. A repeat of the id is a duplicate.

PUT /fuel-fillups/{id}/receipt     body = the photo itself, Content-Type image/jpeg (or image/png, image/webp)
-> 204   Send it after the POST above was accepted. Sending it again replaces it.
  At most 5 MB, but please send a JPEG of at most 1600 px on the long side, quality ~80 (about 200-400 KB).
  400 RECEIPT_TOO_LARGE / RECEIPT_NOT_IMAGE (checked by content, not by the header) and 422 UNKNOWN_FILLUP:
  drop it from the queue. 415 = wrong Content-Type.

What the server does with it: the dashboard's Fuel page compares the litres paid for with (a) the fuel the trips
measured since the vehicle's previous full-tank fill-up and (b) how much the OBD fuel level (`fuelPct`, times the
vehicle's tank size set by the manager) rose within 2 hours around filledAt. Paying more than the company's fuel gap %
above either one raises one FUEL_GAP alert, 2 hours after filledAt. So the phone should keep reading `fuelPct`
(PID 2F) when the car supports it, and send trip litres.

## Dashboard side (manager cookie; for reference)
GET /fuel-fillups (?vehicleId&driverId&from&to, default last 30 days: fill-ups with their check + per-vehicle totals) ·
GET /fuel-fillups/{id}/receipt · DELETE /fuel-fillups/{id} · POST /fuel-fillups also works from the dashboard (vehicleId
required, driverId optional) · GET /live (drivers with status DRIVING|ON_SHIFT|OFFLINE|OFF_SHIFT and last position) · GET /live/stream (SSE events
"driver" and "alert") · GET /alerts?open=true · POST /alerts/{id}/ack · GET /shifts, /trips (?driverId&vehicleId&from&to,
ISO times, default last 7 days) · GET /trips/{id} (route + events) · GET /vehicles/{id}/dtcs
