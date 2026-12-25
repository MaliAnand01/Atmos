package com.itvedant.atmos.Repo;

import com.itvedant.atmos.Entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    // Locks the booking, so two cancel requests at once cannot both give the seats back.
    // Plain SQL, because TiDB rejects the "for update of" that Hibernate can write for MySQL.
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM bookings WHERE id = :id FOR UPDATE", nativeQuery = true)
    java.util.Optional<Booking> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
    List<Booking> findByEventId(Long eventId);
    List<Booking> findByUserId(Long userId);
    List<Booking> findByEventOrganizerId(Long organizerId);
    List<Booking> findByStatusAndBookingTimeBefore(String status, java.time.LocalDateTime time);
    void deleteByUserId(Long userId);
    java.util.Optional<Booking> findByRazorpayOrderId(String rzpOrderId);
    java.util.Optional<Booking> findByRazorpayPaymentId(String rzpPaymentId);
    void deleteByEventId(Long eventId);
}