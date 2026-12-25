# Atmos

Find events in Mumbai by mood. Move a slider from chill to high energy, pick a night, and book a ticket with a QR code.

**Live site:** [theatmos.vercel.app](https://theatmos.vercel.app). The server is on a free plan and sleeps when nobody visits, so logging in can take about a minute the first time.

## What it does

- **Attendees** browse by mood, category or search, save events, book tickets and cancel them.
- **Organizers** publish events in a four-step form once an admin approves them, and see their orders.
- **Admins** approve organizers and manage users, events and venues.
- Sign-up and password resets use a six-digit code sent by email.
- Payments go through Razorpay in test mode. Free events skip payment. A signed webhook and a scheduled check make sure a paid ticket arrives even if the buyer closes the page.

## Built with

- **Backend:** Java 17, Spring Boot 3.4, Spring Security with JWT, Spring Data JPA, MySQL or H2
- **Frontend:** React 19, Vite, Tailwind CSS, Framer Motion, GSAP
- **Services:** Google Apps Script for email, Razorpay for payments, Render and Vercel for hosting

## Run it

You need Java 17 or newer and Node.js 20.19 or newer. No database is needed: it uses a built-in one until you set `DB_URL`.

```bash
cd Atmos_Backend
cp .env.example .env
./mvnw spring-boot:run
```

```bash
cd Atmos_Frontend
cp .env.example .env.local
npm install
npm run dev
```

To send real emails, follow the steps at the top of `Atmos_Backend/gmail-sender.gs`.

Open `http://localhost:5173`. Set `ADMIN_PASSWORD` and `DEMO_PASSWORD` in `.env` to log in as `admin@atmos.com`, `organizer@atmos.com` or `testuser@gmail.com`.

## Tests

```bash
cd Atmos_Backend
./mvnw test
```

They run the real app through sign-up, password reset, publishing, booking, cancelling and permission checks. A small local server stands in for the mail script.

## Where things are

- `Atmos_Backend/src/main/java/com/itvedant/atmos`: `Controller`, `Service`, `Repo`, `Entity`, `security`
- `Atmos_Frontend/src`: `pages`, `components`, `services`
- `.env.example` in each folder lists the settings. Real keys are never committed.
