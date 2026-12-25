CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at);
CREATE INDEX idx_bookings_status_time ON bookings (status, booking_time);
CREATE INDEX idx_bookings_razorpay_order ON bookings (razorpay_order_id);
