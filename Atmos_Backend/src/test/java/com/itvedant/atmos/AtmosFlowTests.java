package com.itvedant.atmos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.Repo.UserRepository;
import com.itvedant.atmos.Service.EventCleanupTask;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.InetSocketAddress;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

// Runs the real app on a built-in database, with a small local server standing in for the mail script
@SpringBootTest(properties = {
        "DB_URL=jdbc:h2:mem:flows;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER", "DB_USERNAME=sa", "DB_PASSWORD=",
        "MAIL_SECRET=test-secret", "DEMO_PASSWORD=demo-pass", "ADMIN_PASSWORD=admin-pass",
        "RAZORPAY_KEY_ID=", "RAZORPAY_KEY_SECRET="})
@AutoConfigureMockMvc
class AtmosFlowTests {

    static final List<JsonNode> sent = new CopyOnWriteArrayList<>();
    static volatile boolean mailWorks = true;
    static HttpServer mail;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired BookingRepository bookings;
    @Autowired EventCleanupTask cleanup;

    record Reply(int status, JsonNode body) {}

    @DynamicPropertySource
    static void fakeMailScript(DynamicPropertyRegistry registry) throws Exception {
        mail = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // Like Google: take the POST, redirect, then give the answer with status 200 even when it failed
        mail.createContext("/exec", exchange -> {
            JsonNode body = new ObjectMapper().readTree(exchange.getRequestBody());
            if (mailWorks && "test-secret".equals(body.path("secret").asText())) sent.add(body);
            exchange.getResponseHeaders().add("Location", "/answer");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        mail.createContext("/answer", exchange -> {
            byte[] answer = (mailWorks ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"quota\"}").getBytes();
            exchange.sendResponseHeaders("GET".equals(exchange.getRequestMethod()) ? 200 : 405, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        mail.start();
        registry.add("MAIL_SCRIPT_URL", () -> "http://127.0.0.1:" + mail.getAddress().getPort() + "/exec");
    }

    @AfterAll
    static void stop() { mail.stop(0); }

    @BeforeEach
    void reset() { sent.clear(); mailWorks = true; }

    Reply call(String method, String path, Object body, String token) throws Exception {
        MockHttpServletRequestBuilder r = request(org.springframework.http.HttpMethod.valueOf(method), "/api" + path)
                .contentType("application/json");
        if (body != null) r.content(json.writeValueAsString(body));
        if (token != null) r.header("Authorization", "Bearer " + token);
        MockHttpServletResponse response = mvc.perform(r).andReturn().getResponse();
        String text = response.getContentAsString();
        return new Reply(response.getStatus(), text.isBlank() ? null : json.readTree(text));
    }

    JsonNode login(String email, String password) throws Exception {
        Reply r = call("POST", "/auth/login", Map.of("email", email, "password", password), null);
        assertEquals(200, r.status());
        return r.body();
    }

    Reply register(String email, String role) throws Exception {
        return call("POST", "/auth/register", Map.of("username", "Same Name", "email", email, "password", "Abcd@123", "role", role), null);
    }

    String lastCode() {
        Matcher m = Pattern.compile(">(\\d{6})<").matcher(sent.get(sent.size() - 1).get("html").asText());
        assertTrue(m.find());
        return m.group(1);
    }

    JsonNode verifiedUser(String email, String role) throws Exception {
        long id = register(email, role).body().get("id").asLong();
        assertEquals(200, call("POST", "/auth/verify-otp", Map.of("userId", "" + id, "otp", lastCode()), null).status());
        return login(email, "Abcd@123");
    }

    Map<String, Object> newEvent() {
        return Map.of("title", "New night", "energyLevel", 5, "dateTime", "2030-03-01T20:00", "totalCapacity", 50, "price", 10,
                "category", "Jazz", "venue", Map.of("id", 1));
    }

    @Test
    void signUpNeedsTheEmailedCode() throws Exception {
        Reply r = register("a@example.com", "ROLE_USER");
        assertTrue(r.body().get("emailSent").asBoolean());
        assertTrue(r.body().get("token").isNull());
        assertEquals("a@example.com", sent.get(0).get("to").asText());
        assertTrue(login("a@example.com", "Abcd@123").get("token").isNull());

        String id = r.body().get("id").asText();
        assertEquals(400, call("POST", "/auth/verify-otp", Map.of("userId", id, "otp", "nope"), null).status());
        assertEquals(200, call("POST", "/auth/verify-otp", Map.of("userId", id, "otp", lastCode()), null).status());
        assertFalse(login("a@example.com", "Abcd@123").get("token").isNull());

        Reply again = register("a@example.com", "ROLE_USER");
        assertEquals(409, again.status());
        assertFalse(again.body().toString().contains("SQL"));
        assertEquals(200, register("same-name@example.com", "ROLE_USER").status());
    }

    @Test
    void failedEmailIsReportedAndCanBeRetried() throws Exception {
        mailWorks = false;
        Reply r = register("b@example.com", "ROLE_USER");
        assertEquals(200, r.status());
        assertFalse(r.body().get("emailSent").asBoolean());
        String id = r.body().get("id").asText();
        assertEquals(400, call("POST", "/auth/resend-otp", Map.of("userId", id), null).status());
        mailWorks = true;
        assertEquals(200, call("POST", "/auth/resend-otp", Map.of("userId", id), null).status());
        // A second code within the same minute is refused
        assertEquals(400, call("POST", "/auth/resend-otp", Map.of("userId", id), null).status());
        assertEquals(1, sent.size());
    }

    @Test
    void codeStopsWorkingAfterFiveWrongGuesses() throws Exception {
        String id = register("c@example.com", "ROLE_USER").body().get("id").asText();
        for (int i = 0; i < 5; i++) call("POST", "/auth/verify-otp", Map.of("userId", id, "otp", "wrong"), null);
        assertEquals(400, call("POST", "/auth/verify-otp", Map.of("userId", id, "otp", lastCode()), null).status());
    }

    @Test
    void forgottenPasswordCanBeReset() throws Exception {
        verifiedUser("d@example.com", "ROLE_USER");
        assertEquals(200, call("POST", "/auth/forgot-password", Map.of("email", "d@example.com"), null).status());
        assertEquals(200, call("POST", "/auth/reset-password",
                Map.of("email", "d@example.com", "otp", lastCode(), "newPassword", "New@1234"), null).status());
        login("d@example.com", "New@1234");
    }

    @Test
    void organizerIsApprovedThenPublishesAndDeletes() throws Exception {
        JsonNode org = verifiedUser("org@example.com", "ROLE_ORGANIZER");
        String token = org.get("token").asText();
        assertEquals(403, call("POST", "/events", newEvent(), token).status());

        String admin = login("admin@atmos.com", "admin-pass").get("token").asText();
        assertEquals(200, call("PUT", "/users/" + org.get("id"), Map.of("organizerStatus", "APPROVED"), admin).status());
        Reply made = call("POST", "/events", newEvent(), token);
        assertEquals(200, made.status());
        assertEquals(50, made.body().get("availableCapacity").asInt());
        String event = "/events/" + made.body().get("id");

        JsonNode fan = verifiedUser("fan@example.com", "ROLE_USER");
        String fanToken = fan.get("token").asText();
        call("POST", "/wishlist/" + fan.get("id") + "/" + made.body().get("id"), Map.of(), fanToken);
        assertEquals(200, call("POST", event + "/book/" + fan.get("id"), Map.of(), fanToken).status());
        Reply orders = call("GET", "/bookings/organizer/" + org.get("id"), null, token);
        assertFalse(orders.body().toString().contains("otp"));

        assertEquals(200, call("PUT", event, Map.of("title", "Renamed"), token).status());
        assertEquals(200, call("DELETE", event, null, token).status());
        assertEquals(404, call("GET", event, null, null).status());
    }

    @Test
    void freeTicketsSkipPayment() throws Exception {
        JsonNode user = verifiedUser("free@example.com", "ROLE_USER");
        String token = user.get("token").asText();
        Event free = events.findAllByActiveTrue().stream().filter(e -> e.getPrice() == 0).findFirst().orElseThrow();
        Reply booking = call("POST", "/events/" + free.getId() + "/book/" + user.get("id") + "?quantity=2", Map.of(), token);
        String id = booking.body().get("id").asText();
        assertTrue(call("POST", "/payments/create-order/" + id, null, token).body().get("free").asBoolean());
        assertEquals("ACTIVE", bookings.findById(Long.valueOf(id)).orElseThrow().getStatus());

        assertEquals(200, call("PUT", "/bookings/" + id + "/cancel", null, token).status());
        assertEquals(free.getAvailableCapacity(), events.findById(free.getId()).orElseThrow().getAvailableCapacity());
        assertEquals(200, call("DELETE", "/users/" + user.get("id"), null, token).status());
        assertTrue(users.findByEmail("free@example.com").isEmpty());
    }

    @Test
    void nobodyCanTouchOtherPeoplesThings() throws Exception {
        String token = verifiedUser("nosy@example.com", "ROLE_USER").get("token").asText();
        long other = users.findByEmail("testuser@gmail.com").orElseThrow().getId();
        assertEquals(403, call("DELETE", "/events/1", null, token).status());
        assertEquals(403, call("PUT", "/events/1", Map.of("title", "x"), token).status());
        assertEquals(403, call("POST", "/events", newEvent(), token).status());
        assertEquals(403, call("PUT", "/venues/1", Map.of("name", "x"), token).status());
        assertEquals(403, call("DELETE", "/venues/1", null, token).status());
        assertEquals(403, call("GET", "/users/" + other, null, token).status());
        assertEquals(403, call("GET", "/notifications/" + other, null, token).status());
        assertEquals(403, call("GET", "/wishlist/" + other, null, token).status());
        assertEquals(403, call("POST", "/events/1/book/" + other, Map.of(), token).status());

        String owner = login("testuser@gmail.com", "demo-pass").get("token").asText();
        String booking = call("POST", "/events/1/book/" + other, Map.of(), owner).body().get("id").asText();
        assertEquals(403, call("PUT", "/bookings/" + booking + "/cancel", null, token).status());
        assertEquals(403, call("POST", "/payments/create-order/" + booking, null, token).status());
    }

    @Test
    void cleanupReleasesSeatsAndKeepsDemoEventsUpcoming() throws Exception {
        JsonNode user = verifiedUser("slow@example.com", "ROLE_USER");
        int before = events.findById(2L).orElseThrow().getAvailableCapacity();
        long id = call("POST", "/events/2/book/" + user.get("id") + "?quantity=3", Map.of(), user.get("token").asText()).body().get("id").asLong();
        Booking booking = bookings.findById(id).orElseThrow();
        booking.setBookingTime(LocalDateTime.now().minusHours(1));
        bookings.save(booking);
        cleanup.releaseUnpaidSeats();
        assertEquals("EXPIRED", bookings.findById(id).orElseThrow().getStatus());
        assertEquals(before, events.findById(2L).orElseThrow().getAvailableCapacity());

        Event demo = events.findById(2L).orElseThrow();
        demo.setDateTime(LocalDateTime.now().minusDays(70));
        events.save(demo);
        cleanup.updatePastEvents();
        Event moved = events.findById(2L).orElseThrow();
        assertTrue(moved.getActive() && moved.getDateTime().isAfter(LocalDateTime.now()));
    }
}
