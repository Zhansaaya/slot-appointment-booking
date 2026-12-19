package com.appointment.booking.service;

import com.appointment.booking.config.BookingProperties;
import com.appointment.booking.dto.AppointmentRequest;
import com.appointment.booking.dto.AppointmentResponse;
import com.appointment.booking.dto.RescheduleRequest;
import com.appointment.booking.entity.*;
import com.appointment.booking.exception.BadRequestException;
import com.appointment.booking.exception.ConflictException;
import com.appointment.booking.exception.ForbiddenException;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;

import static com.appointment.booking.service.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit-тесты бизнес-логики записи. Репозитории заменены Mockito-заглушками (@Mock):
 * проверяем только правила сервиса, без базы данных и без Spring.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AppointmentServiceTest {

    @Mock AppointmentRepository appointmentRepository;
    @Mock AppointmentHistoryRepository historyRepository;
    @Mock MasterRepository masterRepository;
    @Mock ServiceItemRepository serviceRepository;
    @Mock UserRepository userRepository;

    AppointmentService service;
    Appointment lastSaved;

    final User client = user(1);
    final User stranger = user(2);
    final ServiceItem haircut = service(10, 60);
    final Master master = master(100, haircut);

    @BeforeEach
    void setUp() {
        service = new AppointmentService(appointmentRepository, historyRepository, masterRepository, serviceRepository,
                userRepository, new ScheduleCalculator(), new BookingCodeGenerator(), new BookingProperties(30, 60), CLOCK);

        when(masterRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(master));
        when(serviceRepository.findById(10L)).thenReturn(Optional.of(haircut));
        when(userRepository.getReferenceById(1L)).thenReturn(client);
        when(userRepository.getReferenceById(2L)).thenReturn(stranger);
        when(appointmentRepository.existsOverlapping(anyLong(), any(), any(), anyLong())).thenReturn(false);
        when(appointmentRepository.existsByBookingCode(anyString())).thenReturn(false);
        // saveAndFlush "присваивает" id, как это сделала бы база, и запоминает сохранённую запись
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            if (a.getId() == null) a.setId(555L);
            lastSaved = a;
            return a;
        });
        when(appointmentRepository.findWithDetailsById(555L)).thenAnswer(inv -> Optional.ofNullable(lastSaved));
    }

    private AppointmentRequest request(java.time.LocalDate date, String time) {
        return new AppointmentRequest(100L, 10L, date, LocalTime.parse(time));
    }

    @Nested
    @DisplayName("Создание записи")
    class Create {

        @Test
        @DisplayName("Успешная запись: CONFIRMED, конец = начало + длительность, история CREATED")
        void createsAppointment() {
            AppointmentResponse result = service.create(1L, request(MONDAY, "10:00"));

            assertThat(result.status()).isEqualTo(AppointmentStatus.CONFIRMED);
            assertThat(result.startTime()).isEqualTo(LocalTime.of(10, 0));
            assertThat(result.endTime()).isEqualTo(LocalTime.of(11, 0));
            assertThat(result.bookingCode()).startsWith("SL-");
            assertThat(result.price()).isEqualByComparingTo(haircut.getPrice());
            verify(masterRepository).findByIdForUpdate(100L); // мастер заблокирован перед проверкой
            verify(historyRepository).save(argThat((AppointmentHistory h) -> h.getAction() == HistoryAction.CREATED));
        }

        @Test
        @DisplayName("Занятое время (пересечение интервалов) -> 409 Conflict, запись не сохраняется")
        void rejectsOverlap() {
            // В базе уже есть 10:00–11:00. Пробуем 10:30–11:30.
            when(appointmentRepository.existsOverlapping(eq(100L), eq(MONDAY.atTime(10, 30)), eq(MONDAY.atTime(11, 30)), eq(-1L)))
                    .thenReturn(true);

            assertThatThrownBy(() -> service.create(1L, request(MONDAY, "10:30")))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already booked");
            verify(appointmentRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Запись в прошлое -> 400")
        void rejectsPast() {
            // "сейчас" = понедельник 08:00; 07:00 того же дня уже прошло
            assertThatThrownBy(() -> service.create(1L, request(MONDAY.minusDays(1), "10:00")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("in the past");
        }

        @Test
        @DisplayName("Вне рабочего времени -> 400")
        void rejectsOutsideWorkingHours() {
            assertThatThrownBy(() -> service.create(1L, request(MONDAY, "17:30")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("outside the master");
        }

        @Test
        @DisplayName("Пересечение с перерывом мастера -> 400")
        void rejectsBreak() {
            assertThatThrownBy(() -> service.create(1L, request(MONDAY, "12:30")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("break");
        }

        @Test
        @DisplayName("Выходной мастера -> 400")
        void rejectsDayOff() {
            assertThatThrownBy(() -> service.create(1L, request(SUNDAY, "10:00")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("is off");
        }

        @Test
        @DisplayName("Слишком далеко вперёд -> 400")
        void rejectsTooFarAhead() {
            assertThatThrownBy(() -> service.create(1L, request(MONDAY.plusDays(70), "10:00")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("Мастер не выполняет услугу -> 400")
        void rejectsServiceNotProvidedByMaster() {
            ServiceItem other = service(11, 30);
            when(serviceRepository.findById(11L)).thenReturn(Optional.of(other));

            assertThatThrownBy(() -> service.create(1L, new AppointmentRequest(100L, 11L, MONDAY, LocalTime.of(10, 0))))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("doesn't offer");
        }

        @Test
        @DisplayName("Несуществующий или выключенный мастер -> 404")
        void rejectsUnknownMaster() {
            master.setActive(false);
            assertThatThrownBy(() -> service.create(1L, request(MONDAY, "10:00")))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("База отклонила INSERT (EXCLUDE-ограничение при гонке) -> 409")
        void databaseConstraintBecomesConflict() {
            // doThrow().when() не вызывает настоящий метод при настройке заглушки
            // (when(mock.saveAndFlush(any())) вызвал бы уже настроенный ответ с null и упал бы с NPE)
            doThrow(new DataIntegrityViolationException("no_overlapping_confirmed_appointments"))
                    .when(appointmentRepository).saveAndFlush(any());

            assertThatThrownBy(() -> service.create(1L, request(MONDAY, "10:00")))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("just taken");
        }
    }

    @Nested
    @DisplayName("Отмена записи")
    class Cancel {

        Appointment booked;

        @BeforeEach
        void existing() {
            booked = appointment(7, client, master, haircut, TUESDAY.atTime(10, 0));
            when(appointmentRepository.findWithDetailsById(7L)).thenReturn(Optional.of(booked));
        }

        @Test
        @DisplayName("Владелец отменяет свою запись -> CANCELLED + история")
        void ownerCancels() {
            AppointmentResponse result = service.cancel(7L, 1L);

            assertThat(result.status()).isEqualTo(AppointmentStatus.CANCELLED);
            assertThat(booked.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
            verify(historyRepository).save(argThat((AppointmentHistory h) -> h.getAction() == HistoryAction.CANCELLED));
        }

        @Test
        @DisplayName("Чужую запись отменить нельзя -> 403")
        void strangerCannotCancel() {
            assertThatThrownBy(() -> service.cancel(7L, 2L)).isInstanceOf(ForbiddenException.class);
            assertThat(booked.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        }

        @Test
        @DisplayName("Повторная отмена -> 409")
        void cannotCancelTwice() {
            booked.setStatus(AppointmentStatus.CANCELLED);
            assertThatThrownBy(() -> service.cancel(7L, 1L)).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("Прошедшую запись отменить нельзя -> 400")
        void cannotCancelPast() {
            booked.setStartTime(MONDAY.minusDays(1).atTime(10, 0));
            booked.setEndTime(MONDAY.minusDays(1).atTime(11, 0));
            assertThatThrownBy(() -> service.cancel(7L, 1L)).isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("Несуществующая запись -> 404")
        void unknownAppointment() {
            assertThatThrownBy(() -> service.cancel(999L, 1L)).isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Перенос записи")
    class Reschedule {

        Appointment booked;

        @BeforeEach
        void existing() {
            booked = appointment(7, client, master, haircut, TUESDAY.atTime(10, 0));
            when(appointmentRepository.findWithDetailsById(7L)).thenReturn(Optional.of(booked));
        }

        @Test
        @DisplayName("Успешный перенос: новое время, история RESCHEDULED со старым и новым временем")
        void reschedules() {
            AppointmentResponse result = service.reschedule(7L, 1L, new RescheduleRequest(TUESDAY, LocalTime.of(15, 0)));

            assertThat(result.startTime()).isEqualTo(LocalTime.of(15, 0));
            assertThat(booked.getEndTime()).isEqualTo(TUESDAY.atTime(16, 0));
            // при проверке пересечений сама запись исключается (excludeId = 7)
            verify(appointmentRepository).existsOverlapping(100L, TUESDAY.atTime(15, 0), TUESDAY.atTime(16, 0), 7L);
            verify(historyRepository).save(argThat((AppointmentHistory h) -> h.getAction() == HistoryAction.RESCHEDULED
                    && h.getOldStart().equals(TUESDAY.atTime(10, 0))
                    && h.getNewStart().equals(TUESDAY.atTime(15, 0))));
        }

        @Test
        @DisplayName("Новое время занято -> 409, запись не меняется")
        void rejectsBusyTime() {
            when(appointmentRepository.existsOverlapping(100L, TUESDAY.atTime(15, 0), TUESDAY.atTime(16, 0), 7L)).thenReturn(true);

            assertThatThrownBy(() -> service.reschedule(7L, 1L, new RescheduleRequest(TUESDAY, LocalTime.of(15, 0))))
                    .isInstanceOf(ConflictException.class);
            assertThat(booked.getStartTime()).isEqualTo(TUESDAY.atTime(10, 0));
        }

        @Test
        @DisplayName("Чужую запись перенести нельзя -> 403")
        void strangerCannotReschedule() {
            assertThatThrownBy(() -> service.reschedule(7L, 2L, new RescheduleRequest(TUESDAY, LocalTime.of(15, 0))))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("Отменённую запись перенести нельзя -> 409")
        void cancelledCannotBeRescheduled() {
            booked.setStatus(AppointmentStatus.CANCELLED);
            assertThatThrownBy(() -> service.reschedule(7L, 1L, new RescheduleRequest(TUESDAY, LocalTime.of(15, 0))))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("Перенос на выходной -> 400")
        void cannotMoveToDayOff() {
            assertThatThrownBy(() -> service.reschedule(7L, 1L, new RescheduleRequest(SUNDAY, LocalTime.of(10, 0))))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("То же самое время -> 400")
        void sameTimeIsRejected() {
            assertThatThrownBy(() -> service.reschedule(7L, 1L, new RescheduleRequest(TUESDAY, LocalTime.of(10, 0))))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    @Test
    @DisplayName("upcoming/visited вычисляются относительно часов салона")
    void upcomingFlag() {
        Appointment future = appointment(8, client, master, haircut, TUESDAY.atTime(10, 0));
        Appointment past = appointment(9, client, master, haircut, MONDAY.minusDays(3).atTime(10, 0));
        LocalDateTime now = LocalDateTime.now(CLOCK);

        assertThat(DtoMapper.toAppointment(future, now).upcoming()).isTrue();
        assertThat(DtoMapper.toAppointment(past, now).visited()).isTrue();
    }
}
