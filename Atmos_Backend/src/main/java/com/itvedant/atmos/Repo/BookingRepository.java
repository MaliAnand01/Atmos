package com.itvedant.atmos.Repo;

import com.itvedant.atmos.Entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    // These lock the rows, so a payment, a cancellation and the clean-up job take turns on a booking.
    // Plain SQL, because TiDB rejects the "for update of" that Hibernate can write for MySQL.
    @Query(value = "SELECT * FROM bookings WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);
    @Query(value = "SELECT * FROM bookings WHERE razorpay_order_id = :orderId FOR UPDATE", nativeQuery = true)
    Optional<Booking> findByRazorpayOrderIdForUpdate(@Param("orderId") String orderId);
    @Query(value = "SELECT * FROM bookings WHERE event_id = :eventId ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Booking> findByEventIdForUpdate(@Param("eventId") Long eventId);
    @Query(value = "SELECT * FROM bookings WHERE user_id = :userId ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Booking> findByUserIdForUpdate(@Param("userId") Long userId);

    List<Booking> findByUserId(Long userId);
    List<Booking> findByEventOrganizerId(Long organizerId);
    List<Booking> findByStatusAndBookingTimeBefore(String status, LocalDateTime time);
    List<Booking> findByStatusInAndPaymentStatusAndRazorpayOrderIdNotNullAndBookingTimeAfter(
            List<String> statuses, String paymentStatus, LocalDateTime time);
    boolean existsByRazorpayOrderId(String orderId);
    void deleteByUserId(Long userId);
    void deleteByEventId(Long eventId);
}
