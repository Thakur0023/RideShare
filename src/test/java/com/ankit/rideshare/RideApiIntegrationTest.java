package com.ankit.rideshare;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1")
class RideApiIntegrationTest {
    private static final String ROUTE = """
            {"pickupLat":28.61,"pickupLng":77.21,"pickupName":"Station",
             "dropLat":28.66,"dropLng":77.23,"dropName":"Market"}
            """;
    private static final String PROFILE = "/drivers/me";
    private static final String ONLINE = PROFILE + "/availability?available=true";
    private static final String ACTIVE = "/rides/active";

    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private JsonNode call(String method, String path, String token, String body, int status) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), () -> method + " " + path + " " + response.body());
        return status == 204 ? null : mapper.readTree(response.body());
    }

    private String account(String phone, String role) throws Exception {
        String registration = """
                {"name":"Test %s","phone":"%s","password":"demo1234","role":"%s","vehicleType":"Sedan"}
                """.formatted(role, phone, role);
        var user = call("POST", "/auth/register", null, registration, 201);
        assertEquals(role, user.get("role").asString());
        String login = """
                {"phone":"%s","password":"demo1234"}
                """.formatted(phone);
        var auth = call("POST", "/auth/login", null, login, 200);
        assertEquals(user.get("id"), auth.get("user").get("id"));
        return auth.get("token").asString();
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.ankit.rideshare.service.LoginSms sms;

    @Autowired com.ankit.rideshare.repository.UserRepository users;

    @Test
    void smsChallengeChecksPasswordCooldownExpiryAndReplay() throws Exception {
        for (String role : new String[]{"RIDER", "DRIVER"}) {
            String phone = role.equals("RIDER") ? "9000000004" : "9000000005";
            account(phone, role);
            String login = """
                    {"phone":"%s","password":"demo1234","sms":true}
                    """.formatted(phone);
            call("POST", "/auth/login", null, login.replace("demo1234", "wrong"), 401);
            var challenge = call("POST", "/auth/login", null, login, 202);
            assertFalse(challenge.has("token"));
            assertFalse(challenge.has("otp"));
            assertEquals(300, challenge.get("retryAfterSeconds").asInt());
            var again = call("POST", "/auth/login", null, login, 202);
            assertEquals(challenge.get("challengeId"), again.get("challengeId"));
            var codes = org.mockito.ArgumentCaptor.forClass(String.class);
            org.mockito.Mockito.verify(sms).send(org.mockito.Mockito.eq("+91" + phone), codes.capture());
            String body = """
                    {"challengeId":"%s","otp":"%s"}
                    """.formatted(challenge.get("challengeId").asString(), codes.getValue());
            String wrong = body.replace(codes.getValue(), codes.getValue().equals("000000") ? "111111" : "000000");
            for (int i = 0; i < 5; i++) call("POST", "/auth/verify", null, wrong, 400);
            call("POST", "/auth/verify", null, body, 400);

            var user = users.findByPhone(phone).orElseThrow();
            user.setResendAt(java.time.Instant.now().minusSeconds(1));
            users.saveAndFlush(user);
            call("POST", "/auth/verify", null, body, 400);
            var fresh = call("POST", "/auth/login", null, login, 202);
            assertNotEquals(challenge.get("challengeId"), fresh.get("challengeId"));
            org.mockito.Mockito.verify(sms, org.mockito.Mockito.times(2)).send(org.mockito.Mockito.eq("+91" + phone), codes.capture());
            String verify = """
                    {"challengeId":"%s","otp":"%s"}
                    """.formatted(fresh.get("challengeId").asString(), codes.getValue());
            call("POST", "/auth/verify", null, body, 400);
            var result = call("POST", "/auth/verify", null, verify, 200);
            assertTrue(result.has("token"));
            assertEquals(role, result.get("user").get("role").asString());
            call("POST", "/auth/verify", null, verify, 400);
            call("POST", "/auth/login", null, login, 400);
        }
    }

    @Test
    void invalidInputAndEmptySearch() throws Exception {
        assertEquals("UP", call("GET", "/health", null, null, 200).get("status").asString());
        call("GET", ACTIVE, null, null, 401);
        call("POST", "/auth/register", null, "{}", 400);
        call("POST", "/auth/login", null, """
                {"phone":"9999999999","password":"unregistered"}
                """, 401);
        String rider = account("9000000001", "RIDER");
        call("POST", "/auth/register", null, """
                {"name":"Duplicate","phone":"9000000001","password":"demo1234","role":"RIDER"}
                """, 409);
        call("GET", PROFILE, rider, null, 403);
        call("GET", "/rides/99999", rider, null, 404);
        call("POST", "/rides", rider, "{}", 400);
        call("POST", "/rides/estimate", rider, ROUTE.replace("28.61", "92"), 400);
        call("POST", "/rides", rider, ROUTE.replace("28.66","28.61").replace("77.23","77.21"), 400);
        var unmatched = call("POST", "/rides", rider, ROUTE.replace("28.61", "22.51"), 200);
        assertEquals("NO_DRIVER_FOUND", unmatched.get("status").asString());
        call("GET", ACTIVE, rider, null, 204);
    }

    @Test
    void bookingTrackingCompletionAndCancellation() throws Exception {
        String rider = account("9000000002", "RIDER");
        String driver = account("9000000003", "DRIVER");
        assertFalse(call("GET", PROFILE, driver, null, 200).get("available").asBoolean());
        call("PATCH", PROFILE + "/location", driver, "{\"lat\":28.61,\"lng\":181}", 400);
        call("PATCH", PROFILE + "/location", driver, "{\"lat\":28.61,\"lng\":77.21}", 204);
        call("PATCH", ONLINE, driver, null, 204);
        call("POST", "/rides", driver, ROUTE, 403);
        var quote = call("POST", "/rides/estimate", rider, ROUTE, 200);
        assertTrue(quote.get("total").asDouble() > 0);
        call("GET", ACTIVE, rider, null, 204);
        var ride = call("POST", "/rides", rider, ROUTE, 200);
        assertEquals("ACCEPTED", ride.get("status").asString());
        assertEquals(quote.get("total"), ride.get("estimatedFare"));
        long id = ride.get("id").asLong();
        String trip = "/rides/" + id;
        String status = trip + "/status?target=";
        assertEquals(id, call("GET", ACTIVE, driver, null, 200).get("id").asLong());
        assertEquals(id, call("GET", ACTIVE, rider, null, 200).get("id").asLong());
        call("POST", "/rides", rider, ROUTE, 409);
        call("PATCH", ONLINE, driver, null, 409);
        call("PATCH", status + "DRIVER_ARRIVED", rider, null, 403);
        call("PATCH", status + "COMPLETED", driver, null, 409);
        checkTracking(trip, rider, driver);
        String otp = ride.get("startOtp").asString();
        assertTrue(otp.matches("[0-9]{6}"));
        assertTrue(call("GET", ACTIVE, driver, null, 200).get("startOtp").isNull());
        assertTrue(call("GET", trip, driver, null, 200).get("startOtp").isNull());
        String valid = "{\"otp\":\"" + otp + "\"}";
        String wrong = valid.replace(otp, otp.equals("000000") ? "111111" : "000000");
        String start = status + "IN_PROGRESS";
        call("PATCH", start, driver, valid, 409);
        assertTrue(call("PATCH", status + "DRIVER_ARRIVED", driver, null, 200).get("startOtp").isNull());
        assertEquals(otp, call("GET", ACTIVE, rider, null, 200).get("startOtp").asString());
        call("PATCH", start, rider, valid, 403);
        call("PATCH", start, driver, null, 400);
        call("PATCH", start, driver, wrong, 400);
        assertEquals("IN_PROGRESS", call("PATCH", start, driver, valid, 200).get("status").asString());
        assertTrue(call("GET", ACTIVE, rider, null, 200).get("startOtp").isNull());
        call("PATCH", start, driver, valid, 409);
        call("PATCH", status + "COMPLETED", driver, null, 200);
        var completed = call("GET", trip, rider, null, 200);
        assertEquals(quote.get("total"), completed.get("finalFare"));
        assertTrue(call("GET", PROFILE, driver, null, 200).get("available").asBoolean());
        call("GET", ACTIVE, rider, null, 204);
        var next = call("POST", "/rides", rider, ROUTE, 200);
        String cancel = "/rides/" + next.get("id").asLong() + "/status?target=CANCELLED";
        assertEquals("CANCELLED", call("PATCH", cancel, rider, null, 200).get("status").asString());
        call("GET", ACTIVE, driver, null, 204);
        call("PATCH", PROFILE + "/availability?available=false", driver, null, 204);
    }

    private WebSocket connect(String trip, String token, WebSocket.Listener listener) throws Exception {
        var uri = URI.create("ws://127.0.0.1:" + port + "/ws" + trip + "/location");
        return client.newWebSocketBuilder().header("Authorization", "Bearer " + token)
                .buildAsync(uri, listener).get(5, TimeUnit.SECONDS);
    }

    private void checkTracking(String trip, String rider, String driver) throws Exception {
        var ready = new CompletableFuture<Void>();
        var received = new CompletableFuture<String>();
        var receiver = connect(trip, rider, new WebSocket.Listener() {
            private final StringBuilder buffer = new StringBuilder();

            @Override
            public CompletionStage<?> onPong(WebSocket ws, ByteBuffer data) {
                ready.complete(null);
                return WebSocket.Listener.super.onPong(ws, data);
            }

            @Override
            public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                buffer.append(data);
                if (last) received.complete(buffer.toString());
                return WebSocket.Listener.super.onText(ws, data, last);
            }
        });
        try {
            // Wait until the server has registered the rider in the room before sending a fix.
            receiver.sendPing(ByteBuffer.wrap(new byte[]{1})).get(5, TimeUnit.SECONDS);
            ready.get(5, TimeUnit.SECONDS);
            var sender = connect(trip, driver, new WebSocket.Listener() {});
            try {
                sender.sendText("{\"lat\":92,\"lng\":77.21}", true).get(5, TimeUnit.SECONDS);
                String fix = "{\"lat\":28.612,\"lng\":77.214}";
                sender.sendText(fix, true).get(5, TimeUnit.SECONDS);
                assertEquals(mapper.readTree(fix), mapper.readTree(received.get(5, TimeUnit.SECONDS)));
                assertEquals(28.612, call("GET", PROFILE, driver, null, 200).get("lat").asDouble(), 1e-6);
            } finally {
                sender.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            }
        } finally {
            receiver.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }
}
