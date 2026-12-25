CREATE TABLE users (
    id bigint NOT NULL AUTO_INCREMENT,
    email varchar(255) NOT NULL,
    organization_name varchar(255),
    organizer_status varchar(255) NOT NULL,
    otp varchar(255),
    otp_attempts int,
    otp_expiry datetime(6),
    pan_gstin varchar(255),
    password varchar(255) NOT NULL,
    phone varchar(255),
    role varchar(255),
    username varchar(255) NOT NULL,
    verified bit,
    PRIMARY KEY (id),
    CONSTRAINT UK6dotkott2kjsp8vw4d0m25fb7 UNIQUE (email)
);

CREATE TABLE venues (
    id bigint NOT NULL AUTO_INCREMENT,
    address varchar(255) NOT NULL,
    capacity int NOT NULL,
    image_url varchar(1000),
    name varchar(255) NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE events (
    id bigint NOT NULL AUTO_INCREMENT,
    is_active bit NOT NULL,
    age_limit varchar(255),
    available_capacity int NOT NULL,
    category varchar(255),
    date_time datetime(6) NOT NULL,
    description text,
    door_policy text,
    dress_code varchar(255),
    energy_level int NOT NULL,
    image_url varchar(1000),
    organizer_id bigint,
    performer_bio text,
    performer_image varchar(1000),
    performer_name varchar(255),
    price double NOT NULL,
    tagline varchar(255),
    title varchar(255) NOT NULL,
    total_capacity int NOT NULL,
    tour_name varchar(255),
    venue_id bigint NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FKqdxygdernwwt74hdvix9u5nr3 FOREIGN KEY (venue_id) REFERENCES venues (id)
);

CREATE TABLE bookings (
    id bigint NOT NULL AUTO_INCREMENT,
    booking_hash varchar(255),
    booking_time datetime(6) NOT NULL,
    payment_status varchar(255),
    quantity int NOT NULL,
    razorpay_order_id varchar(255),
    razorpay_payment_id varchar(255),
    status varchar(255) NOT NULL,
    event_id bigint NOT NULL,
    user_id bigint NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FK2ww82bk3npaiyu9oeehwtt2q3 FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT FKeyog2oic85xg7hsu2je2lx3s6 FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE wishlists (
    id bigint NOT NULL AUTO_INCREMENT,
    event_id bigint NOT NULL,
    user_id bigint NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT UKkp4aawi89h12nhymrepcno95u UNIQUE (user_id,event_id),
    CONSTRAINT FK5gpbgeht4vkgkcl69qcf2mm9r FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT FK330pyw2el06fn5g28ypyljt16 FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE notifications (
    id bigint NOT NULL AUTO_INCREMENT,
    created_at datetime(6) NOT NULL,
    is_read bit NOT NULL,
    message varchar(255) NOT NULL,
    type varchar(255),
    user_id bigint NOT NULL,
    PRIMARY KEY (id)
);
