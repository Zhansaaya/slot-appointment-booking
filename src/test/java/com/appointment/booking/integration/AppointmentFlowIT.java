package com.appointment.booking.integration;

import com.appointment.booking.dto.AppointmentRequest;
import com.appointment.booking.entity.Appointment;
import com.appointment.booking.entity.AppointmentStatus;
import com.appointment.booking.entity.Master;
import com.appointment.booking.entity.ServiceItem;
import com.appointment.booking.entity.User;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.repository.AppointmentRepository;
import com.appointment.booking.repository.MasterRepository;
import com.appointment.booking.repository.ServiceItemRepository;
import com.appointment.booking.repository.UserRepository;
import com.appointment.booking.service.AppointmentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Интеграционные тесты: настоящий Spring-контекст, настоящий PostgreSQL, HTTP-запросы через MockMvc.
 * Проверяют то, что unit-тесты проверить не могут: SQL-запросы, Flyway-схему, Spring Security,
 * транзакции, блокировки и EXCLUDE-ограничение при одновременных запросах.
 *
 * "Сейчас" зафиксировано (Clock.fixed): понедельник 2030-01-07 08:00 по Ташкенту,
 * поэтому тесты не зависят от реальной даты.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppointmentFlowIT {

    static final ZoneId ZONE = ZoneId.of("Asia/Tashkent");
    static final LocalDate MONDAY = LocalDate.of(2030, 1, 7);
    static final LocalDate TUESDAY = MONDAY.plusDays(1);

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(MONDAY.atTime(8, 0).atZone(ZONE).toInstant(), ZONE);
        }

        /** Тестовая база каждый запуск пересоздаётся миграциями с нуля (до создания администратора). */
        @Bean
        FlywayMigrationStrategy cleanMigrate() {
            return flyway -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired AppointmentService appointmentService;
    @Autowired AppointmentRepository appointmentRepository;
    @Autowired MasterRepository masterRepository;
    @Autowired ServiceItemRepository serviceRepository;
    @Autowired UserRepository userRepository;

    long aigerimId;      // мастер: пн–пт 09:00–18:00, перерыв 13:00–14:00 (из V2-миграции)
    long haircutId;      // "Женская стрижка", 60 мин — её делает Айгерим
    long manicureId;     // "Маникюр с покрытием" — Айгерим его НЕ делает
    int userCounter = 0;

    @BeforeAll
    void findCatalog() {
        aigerimId = masterRepository.findAll().stream().filter(m -> m.getName().startsWith("Aigerim")).findFirst().orElseThrow().getId();
        haircutId = serviceRepository.findAll().stream().filter(s -> s.getName().equals("Women's haircut")).findFirst().orElseThrow().getId();
        manicureId = serviceRepository.findAll().stream().filter(s -> s.getName().startsWith("Manicure")).findFirst().orElseThrow().getId();
    }

    @BeforeEach
    void cleanData() {
        jdbc.execute("TRUNCATE appointment_history, appointments RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM users WHERE role = 'USER'");
    }

    // ------------------------------------------------------------------ helpers

    private String register() throws Exception {
        String name = "client" + (++userCounter) + System.nanoTime() % 100000;
        MvcResult r = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", name, "email", name + "@test.kz", "password", "secret123"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private String login(String login, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("login", login, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private MvcResult book(String token, LocalDate date, String time, int expectedStatus) throws Exception {
        return mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("masterId", aigerimId, "serviceId", haircutId,
                                "date", date.toString(), "startTime", time))))
                .andExpect(status().is(expectedStatus)).andReturn();
    }

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    // ------------------------------------------------------------------ tests

    @Test
    @DisplayName("Регистрация -> вход -> запись -> мои записи -> перенос -> история -> отмена")
    void fullUserFlow() throws Exception {
        String token = register();
        JsonNode created = body(book(token, TUESDAY, "10:00", 201));
        long id = created.get("id").asLong();
        assertThat(created.get("bookingCode").asText()).startsWith("SL-");
        assertThat(created.get("endTime").asText()).isEqualTo("11:00");

        mvc.perform(get("/api/appointments/my").param("scope", "upcoming").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(patch("/api/appointments/{id}/reschedule", id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + TUESDAY + "\",\"startTime\":\"15:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("15:00"));

        // после переноса старое время 10:00 снова свободно
        mvc.perform(get("/api/appointments/available").param("masterId", String.valueOf(aigerimId))
                        .param("serviceId", String.valueOf(haircutId)).param("date", TUESDAY.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[?(@.start == '10:00')].available").value(true))
                .andExpect(jsonPath("$.slots[?(@.start == '15:00')].available").value(false));

        mvc.perform(patch("/api/appointments/{id}/cancel", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/appointments/{id}/history", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("CREATED"))
                .andExpect(jsonPath("$[1].action").value("RESCHEDULED"))
                .andExpect(jsonPath("$[2].action").value("CANCELLED"));

        // повторная отмена — 409
        mvc.perform(patch("/api/appointments/{id}/cancel", id).header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Пересечение интервалов: 10:00–11:00 занято -> 10:30 получает 409, 11:00 проходит")
    void overlapIsRejected() throws Exception {
        String a = register();
        String b = register();
        book(a, TUESDAY, "10:00", 201);
        JsonNode error = body(book(b, TUESDAY, "10:30", 409));
        assertThat(error.get("message").asText()).contains("already booked");
        book(b, TUESDAY, "11:00", 201); // касание границы — не пересечение
    }

    @Test
    @DisplayName("Расписание: прошлое, выходной, перерыв, вне смены, чужая услуга -> 400")
    void scheduleRules() throws Exception {
        String t = register();
        book(t, MONDAY.minusDays(1), "10:00", 400);         // прошлое
        book(t, MONDAY.plusDays(5), "10:00", 400);          // суббота — выходной у Айгерим
        book(t, TUESDAY, "12:30", 400);                     // задевает перерыв 13:00–14:00
        book(t, TUESDAY, "17:30", 400);                     // 17:30–18:30 выходит за 18:00

        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + t).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("masterId", aigerimId, "serviceId", manicureId,
                                "date", TUESDAY.toString(), "startTime", "10:00"))))
                .andExpect(status().isBadRequest());

        // валидация DTO: пустое тело -> 400 с ошибками по полям
        mvc.perform(post("/api/appointments").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.masterId").exists());
    }

    @Test
    @DisplayName("Права доступа: без токена 401, USER в админке 403, чужая запись 403, ADMIN — 200")
    void accessControl() throws Exception {
        mvc.perform(get("/api/appointments/my")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        String owner = register();
        String stranger = register();
        long id = body(book(owner, TUESDAY, "10:00", 201)).get("id").asLong();

        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + owner)).andExpect(status().isForbidden());
        mvc.perform(post("/api/services").header("Authorization", "Bearer " + owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"category\":\"x\",\"durationMinutes\":30,\"price\":1}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/appointments/{id}", id).header("Authorization", "Bearer " + stranger)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/appointments/{id}/cancel", id).header("Authorization", "Bearer " + stranger)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/appointments/{id}/reschedule", id).header("Authorization", "Bearer " + stranger)
                .contentType(MediaType.APPLICATION_JSON).content("{\"date\":\"" + TUESDAY + "\",\"startTime\":\"15:00\"}"))
                .andExpect(status().isForbidden());

        String admin = login("admin", "admin-test-password");
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeAppointments").value(1));
        mvc.perform(get("/api/admin/appointments").param("q", "SL-").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/appointments/{id}", id).header("Authorization", "Bearer " + admin)).andExpect(status().isOk());

        mvc.perform(get("/api/appointments/my").header("Authorization", "Bearer not.a.token")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"admin\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Одновременное бронирование: 8 клиентов в одну секунду на 10:00 -> успешна ровно одна запись")
    void concurrentBookingOfTheSameSlot() throws Exception {
        int clients = 8;
        List<Long> userIds = new ArrayList<>();
        for (int i = 0; i < clients; i++) {
            register();
        }
        userRepository.findAll().stream().filter(u -> u.getUsername().startsWith("client")).forEach(u -> userIds.add(u.getId()));

        ExecutorService pool = Executors.newFixedThreadPool(clients);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (Long userId : userIds) {
            futures.add(pool.submit(() -> {
                start.await(); // все потоки стартуют одновременно
                try {
                    appointmentService.create(userId, new AppointmentRequest(aigerimId, haircutId, TUESDAY, LocalTime.of(10, 0)));
                    success.incrementAndGet();
                } catch (ConflictException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(success.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(userIds.size() - 1);
        assertThat(appointmentRepository.countByStatus(AppointmentStatus.CONFIRMED)).isEqualTo(1);
    }

    @Test
    @DisplayName("Даже в обход сервиса база не даст сохранить пересекающиеся записи (EXCLUDE-ограничение)")
    void databaseConstraintBlocksOverlapWithoutService() throws Exception {
        register();
        User user = userRepository.findAll().stream().filter(u -> u.getUsername().startsWith("client")).findFirst().orElseThrow();
        Master master = masterRepository.findById(aigerimId).orElseThrow();
        ServiceItem service = serviceRepository.findById(haircutId).orElseThrow();

        appointmentRepository.saveAndFlush(raw("SL-RAW001", user, master, service, TUESDAY.atTime(10, 0)));

        assertThatThrownBy(() -> appointmentRepository.saveAndFlush(raw("SL-RAW002", user, master, service, TUESDAY.atTime(10, 30))))
                .isInstanceOf(DataIntegrityViolationException.class);

        // отменённая запись время не занимает: CANCELLED не попадает под ограничение
        Appointment cancelled = raw("SL-RAW003", user, master, service, TUESDAY.atTime(15, 0));
        cancelled.setStatus(AppointmentStatus.CANCELLED);
        appointmentRepository.saveAndFlush(cancelled);
        appointmentRepository.saveAndFlush(raw("SL-RAW004", user, master, service, TUESDAY.atTime(15, 0)));
    }

    private Appointment raw(String code, User user, Master master, ServiceItem service, LocalDateTime start) {
        Appointment a = new Appointment();
        a.setBookingCode(code);
        a.setUser(user);
        a.setMaster(master);
        a.setService(service);
        a.setStartTime(start);
        a.setEndTime(start.plusMinutes(service.getDurationMinutes()));
        a.setPrice(service.getPrice());
        a.setStatus(AppointmentStatus.CONFIRMED);
        return a;
    }

    @Test
    @DisplayName("Календарь: выходные и прошлые дни недоступны, рабочие показывают свободные слоты")
    void calendar() throws Exception {
        mvc.perform(get("/api/masters/{id}/calendar", aigerimId).param("serviceId", String.valueOf(haircutId))
                        .param("from", MONDAY.minusDays(1).toString()).param("days", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reason").value("PAST"))        // воскресенье до "сегодня"
                .andExpect(jsonPath("$[1].available").value(true))       // понедельник (сегодня, 08:00)
                .andExpect(jsonPath("$[6].reason").value("DAY_OFF"));    // суббота
    }
}
