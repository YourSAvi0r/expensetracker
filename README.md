# Expense Tracker with Analytics - Backend (Milestones 1-4)

Spring Boot 4.1 + Maven + MySQL 8 backend and the existing HTML/CSS/JavaScript frontend. The backend
serves the frontend and provides authenticated REST APIs for the implemented expense-tracker modules.

For the Vercel + Render + TiDB Cloud deployment walkthrough, see [DEPLOYMENT.md](DEPLOYMENT.md).

## 1. Install once
- JDK 21 (Temurin from adoptium.net). Check: `java -version`
- Maven 3.9+ (`mvn -v`) OR IntelliJ IDEA Community (it bundles Maven)
- MySQL 8 with `expense_tracker_schema.sql` already imported
- Postman (optional, curl also works)

## 2. Create a limited MySQL user (do NOT use root)
Run in MySQL Workbench / mysql CLI as an admin. Replace the database name and password.

    CREATE USER 'expense_app'@'localhost' IDENTIFIED BY 'choose-a-strong-password';
    GRANT SELECT, INSERT, UPDATE, DELETE ON expense_tracker.* TO 'expense_app'@'localhost';
    FLUSH PRIVILEGES;

Optional proof that Milestone 1 cannot change data: for this milestone only, grant `SELECT` alone.

## 3. Configure
    copy .env.example .env        (Windows)       cp .env.example .env     (macOS/Linux)
Open `.env` and set DB_NAME, DB_USERNAME and DB_PASSWORD. `.env` is in `.gitignore`.
The checked-in `.env.example` contains local-only settings and a placeholder password; replace the
placeholder with the password for your limited MySQL user. Do not copy production secrets into it.
Local diagnostics are enabled by this example only; the application default is disabled.

## 4. Run
    mvn spring-boot:run
Success looks like: `Started ExpenseTrackerApplication in x seconds` and `Tomcat started on port 8080`.
(IntelliJ: open the folder, wait for Maven to import, open ExpenseTrackerApplication, click the green Run arrow.
The working directory must be the project folder so `.env` is found.)

## 5. Test
| Request | Expected |
|---|---|
| GET http://localhost:8080/api/health | `{"status":"UP","application":"expense-tracker-backend","serverTimeUtc":"..."}` |
| GET http://localhost:8080/api/health/db | HTTP 200 and `"status":"UP"`, `tablesFound":12`, `viewsFound":7` |

`/api/health/db` statuses: `UP` (all good), `SCHEMA_INCOMPLETE` (connected, something missing - see the
`missingTables` / `missingViews` lists), `DOWN` (HTTP 503, cannot connect).

## 6. Common errors
| Message in the console | Cause and fix |
|---|---|
| `Could not resolve placeholder 'DB_USERNAME'` | `.env` missing/misnamed or not in the project root. Create it from `.env.example`. |
| `Communications link failure` / `Connection refused` | MySQL is not running, or DB_HOST/DB_PORT is wrong. |
| `Access denied for user` | Wrong DB_USERNAME/DB_PASSWORD, or the user was created for a different host. |
| `Unknown database 'xyz'` | DB_NAME does not match the database you imported the schema into. |
| `Public Key Retrieval is not allowed` | Local MySQL only: set `DB_ALLOW_PUBLIC_KEY_RETRIEVAL=true` in `.env`. |
| `Port 8080 was already in use` | Set `PORT=8081` in `.env`. |
| `release version 21 not supported` / `invalid target release` | Your JDK is older than 21. Install JDK 21. |
| `/api/health/db` shows `SCHEMA_INCOMPLETE` | Import `expense_tracker_schema.sql` into the same database. |

## 7. Packages
    controller/  HTTP only: HealthController, DiagnosticsController, AuthController
    service/     business logic: AuthService, PasswordService, SessionService, health/diagnostic services
    repository/  database access (Spring Data JPA interfaces)
    entity/      one class per table (+ entity/enums)
    dto/         JSON request/response shapes
    security/    cookie handling, request filters, 401/403 replies
    config/      SecurityConfig (rulebook), AuthProperties (settings), SchedulingConfig
    exception/   ApiException + GlobalExceptionHandler (one JSON error format)

## Milestone 2 - entities
* 12 entities in `entity/` (one per table) and 7 enums in `entity/enums/`. `ddl-auto=validate`: Hibernate only
  compares the entities with your tables at startup; it never changes the schema.
* New read-only check: GET http://localhost:8080/api/diagnostics/mappings -> `"status":"OK"`, `"entitiesMapped":12`.
  Diagnostics are disabled by default; enable them only for local development.
* Lombok is used for getters/setters. If the IDE says "cannot find symbol getXxx()": enable annotation processing
  (IntelliJ: Settings > Build > Compiler > Annotation Processors) and reload Maven.

| Startup error | Meaning |
|---|---|
| `Schema-validation: missing column [x] in table [y]` | an entity field has no column in MySQL (name typo, or the schema file was changed) |
| `wrong column type encountered in column [x] in table [y]; found [...], but expecting [...]` | the Java type does not fit the MySQL type; send me the full line |
| `missing table [x]` | schema not imported into DB_NAME |

## Milestone 3 - authentication

### What it does
| Endpoint | Needs login | What it does |
|---|---|---|
| `POST /api/auth/register` | no | creates the user, the profile row and the 7 default categories in ONE transaction, then signs in (201) |
| `POST /api/auth/login` | no | e-mail **or** username + password; optional `"rememberMe": true` (200) |
| `POST /api/auth/logout` | no | deletes the session in MySQL and removes the cookie (200) |
| `GET  /api/auth/me` | **yes** | the signed-in user: `fullName`, `username`, `email` (401 if not signed in) |
| `GET  /api/health` | no | unchanged |
| `GET  /api/health/db`, `/api/diagnostics/mappings` | no **only while** `DIAGNOSTICS_ENABLED=true` | unchanged; blocked (403) when false |

Every other URL (all the future ones) answers **401** until you are signed in.

### How login works (in simple words)
1. Login succeeds -> the server makes a random 43-character token, stores only its **SHA-256 hash** in `user_sessions`,
   and sends the token to the browser as the cookie `ET_SESSION` (`HttpOnly`, `SameSite`, `Secure` online).
2. On every request `SessionAuthenticationFilter` hashes the cookie, looks it up, checks it has not expired, and tells
   Spring Security who you are (`AuthenticatedUser`). Controllers read it with `@AuthenticationPrincipal`.
3. **Golden rule:** every query for personal data uses `me.userId()` from the session. A user id sent by the browser is never used.
4. Passwords: new ones are hashed with **BCrypt**. Old browser-made hashes (`pbkdf2-sha256`, e.g. the demo user) still work once,
   and are replaced by BCrypt right after that user's first successful login.
5. 5 wrong passwords in a row lock that account for 5 minutes (HTTP 429). The counter is saved in `users`.
6. Changing data (POST/PUT/PATCH/DELETE) needs the header `X-Requested-With` (any value). This, the SameSite cookie and the
   CORS allow-list together are the CSRF protection. The frontend will add the header to every `fetch()`.

### Files added or changed
New: `config/` (3), `security/` (9), `repository/` (5), `service/` (PasswordService, SessionService, SessionCleanupJob, AuthService),
`dto/` (5), `exception/` (2), `controller/AuthController`, `docs/postman/ExpenseTracker-M3.postman_collection.json` (Postman import file).
Changed: `pom.xml` (+ spring-boot-starter-security), `application.properties` (+ auth, CORS, UTC lines), `.env.example`, this README.
Your `.env` needs **no** change: every new setting has a safe default.

### Run
    mvn spring-boot:run
(IntelliJ: reload Maven first because `pom.xml` changed - the little "m" refresh icon.)
Success: `Started ExpenseTrackerApplication` and **no** line saying `Using generated security password`.

### Test with Postman
1. Start the backend with `mvn spring-boot:run`, then in Postman choose **Import > Files** and select `docs/postman/ExpenseTracker-M3.postman_collection.json` from the project folder. The collection's `baseUrl` defaults to `http://localhost:8080`.
2. Run the requests **in order, one by one**. Postman keeps the `ET_SESSION` cookie by itself. Every request already has the
   `X-Requested-With` header and every test line shows green when the status is as expected:

| # | Request | Expected |
|---|---|---|
| 1 | Health | 200 `UP` |
| 2 | Register new user | **201**, body has fullName/username/email and **no** password/hash/id; cookie `ET_SESSION` appears (Cookies link under Send) |
| 3 | Me | 200 |
| 4 | Logout | 200 |
| 5 | Me after logout | **401** |
| 6 | Login wrong password | **401** `Wrong email, username or password.` |
| 7 | Login correct (by username) | 200 |
| 8 | Login correct (by e-mail) | 200 |
| 9 | Register duplicate username | **409** |
| 10 | Register weak password | **400** with `fieldErrors.password` |
| 11 | Register without the X-Requested-With header | **403** |
| 12 | Logout (end) | 200 |

3. Lock-out: send "Login wrong password" **5 times** -> the 5th answers 401, the 6th answers **429**. Unlock for more testing:
   `UPDATE users SET locked_until = NULL, failed_login_count = 0 WHERE username = 'yourtester';`
4. Demo user (only if you imported `expense_tracker_demo_data.sql`): login `demo` / `Demo@1234` -> 200. Then in MySQL
   `SELECT username, password_algo FROM users WHERE username='demo';` shows **bcrypt** (it was `pbkdf2-sha256`). Delete this account before going online.

### Check the database (MySQL Workbench)
    SELECT user_id, username, password_algo, LEFT(password_hash,7) AS hash_start, failed_login_count, locked_until FROM users;
    SELECT session_id, user_id, LENGTH(token_hash) AS hash_length, remember_me, expires_at FROM user_sessions;
    SELECT category_name, type FROM categories WHERE user_id = (SELECT user_id FROM users WHERE username = 'yourtester');
    SELECT user_id, min_balance, theme FROM user_profiles;
Expected: `hash_start` = `$2a$12$` (BCrypt), `hash_length` = 64 (a hash, not the cookie), 7 categories, one profile row per user.

### curl (alternative to Postman; Windows: use curl.exe in PowerShell or Git Bash)
    curl -i -c jar.txt -H "Content-Type: application/json" -H "X-Requested-With: curl" -d "{\"fullName\":\"Test User\",\"username\":\"curltester\",\"email\":\"curl@example.com\",\"password\":\"Test@12345\"}" http://localhost:8080/api/auth/register
    curl -i -b jar.txt http://localhost:8080/api/auth/me
    curl -i -b jar.txt -c jar.txt -X POST -H "X-Requested-With: curl" http://localhost:8080/api/auth/logout

### Settings (all optional, in `.env`)
| Variable | Default | Meaning |
|---|---|---|
| `COOKIE_SECURE` | false | **true when hosted online (HTTPS)**; false on http://localhost |
| `COOKIE_SAME_SITE` | Lax | Lax = frontend and API on the same site. None = different domain (needs COOKIE_SECURE=true) |
| `SESSION_HOURS` / `REMEMBER_DAYS` | 12 / 30 | session length without / with "Remember me" |
| `BCRYPT_STRENGTH` | 12 | 10-14 |
| `CORS_ALLOWED_ORIGINS` | localhost:5500, 127.0.0.1:5500 | frontend addresses allowed to call the API from a browser |

### Common errors
| Symptom | Cause and fix |
|---|---|
| `cannot find symbol ... security` / `package org.springframework.security does not exist` | Maven has not reloaded `pom.xml`. Click the Maven refresh icon (or `mvn clean compile`). |
| Console prints `Using generated security password` | `SecurityConfig` is not being loaded: check it is in `com.expensetracker.config`. |
| `403` and `Missing required header X-Requested-With` | Add the header to POST/PUT/PATCH/DELETE requests (value can be anything). |
| `401` on `/api/auth/me` right after login | The cookie was not stored/sent: use Postman's cookie jar (not a different tool), same host `localhost`, and do not mix `localhost` and `127.0.0.1`. |
| `415 Unsupported Media Type` | Add header `Content-Type: application/json`. |
| `400 The request body is missing or is not valid JSON` | Body must be raw JSON; check commas and quotes. |
| `403` on `/api/health/db` | Diagnostics are off: set `DIAGNOSTICS_ENABLED=true` in `.env` (development only). |
| `429 Too many failed attempts` | Wait 5 minutes or run the UPDATE shown above. |
| `COOKIE_SAME_SITE=None only works together with COOKIE_SECURE=true` | Startup check working as intended. |
| Browser console: `blocked by CORS policy` | The page's address is not in `CORS_ALLOWED_ORIGINS` (exact match, no trailing slash). |
| Anything else at startup | Copy the **whole** red error (especially the lines starting `Caused by:`) and send it to me. |

### Known limits (deliberate, planned for later)
* Password reset by e-mail, change password, logout-everywhere, delete account: later milestones (tables already exist).
* The lock-out message after 5 tries reveals that an account exists. IP-based rate limiting will be added in the hardening milestone.
* `README`/`.env` safety: never zip or send your real `.env`; it contains your database password.

## Milestone 4 - category management

These authenticated REST endpoints manage rows in the existing `categories` table. They do not create or
modify database tables. The current user's ID always comes from the signed-in session cookie, never from
the request body or URL.

| Method and URL | Expected result |
|---|---|
| `GET /api/categories` | `200`, current user's categories, sorted by type and name; each item includes `transactionCount` |
| `POST /api/categories` | `201`, creates a category |
| `PUT /api/categories/{categoryId}` | `200`, updates the current user's category |
| `DELETE /api/categories/{categoryId}` | `204`, deletes an unused category and its budgets (the existing MySQL cascade applies) |

Example create or update JSON:

    {
      "categoryName": "Dining out",
      "type": "Expense",
      "color": "#F472B6"
    }

`color` may be `null`; otherwise it must be `#RRGGBB`. Names are trimmed, limited to 50 characters, and
must be unique per user and type (case-insensitive). A category with transactions cannot be deleted or
changed between Income and Expense. A category with a budget cannot change type either. A category
belonging to someone else is returned as `404`, just like a category that does not exist.

### Test with Postman

1. Start the server and run the Milestone 3 Postman collection's register or login request first. Keep
   using the same Postman cookie jar so the `ET_SESSION` cookie is sent.
2. Send `GET http://localhost:8080/api/categories`. A newly registered account should have its seven
   starter categories.
3. Send `POST http://localhost:8080/api/categories` with the JSON above and the
   `Content-Type: application/json` and `X-Requested-With: Postman` headers.
4. Use the returned `categoryId` for `PUT /api/categories/{categoryId}` or `DELETE /api/categories/{categoryId}`.
   The existing global error format returns `400` for invalid fields, `404` for non-owned/missing IDs, and
   `409` for duplicate names or categories protected by existing data.
5. To verify user isolation, log in as another test account and request the first account's category ID:
   it must return `404`.

The HTML frontend is intentionally unchanged in this milestone; it still stores its data locally. The API
is ready to be integrated with it in a later milestone.

Run the focused backend tests from the project root:

    mvn test

## Milestone 4b - transaction management

These authenticated REST endpoints manage rows in the existing `transactions` table. They enforce the
schema's composite relationship: a transaction category must belong to the signed-in user and have the
same Income or Expense type.

| Method and URL | Expected result |
|---|---|
| `GET /api/transactions` | `200`, the current user's transactions, newest date first |
| `GET /api/transactions?type=Expense&categoryId=1&dateFrom=2026-11-01&dateTo=2026-11-30&search=upi` | `200`, filtered and searched transactions |
| `GET /api/transactions/{transactionId}` | `200`, or `404` for a missing or another user's transaction |
| `POST /api/transactions` | `201`, creates a transaction |
| `PUT /api/transactions/{transactionId}` | `200`, updates the current user's transaction |
| `DELETE /api/transactions/{transactionId}` | `204`, deletes the current user's transaction |

Example create or update JSON:

    {
      "type": "Expense",
      "categoryId": 12,
      "amount": 250.50,
      "txnDate": "2026-11-28",
      "paymentMode": "UPI",
      "note": "Lunch"
    }

The amount must be above zero and have at most 8 whole digits and 2 decimal places. The date is a
calendar date in `YYYY-MM-DD` format. Payment mode and note have 30 and 255 character limits. The search
checks note, category name and payment mode. `dateFrom` must not be later than `dateTo`.

### Test with Postman

1. Log in first through the Milestone 3 collection and keep the `ET_SESSION` cookie.
2. Send `GET http://localhost:8080/api/transactions`. It should return `200` and only the signed-in
   user's data.
3. Send `POST http://localhost:8080/api/transactions` with `Content-Type: application/json`,
   `X-Requested-With: Postman`, and an `Expense` category ID owned by the logged-in user.
4. Use the returned `transactionId` with `GET`, `PUT` and `DELETE`.
5. Verify the composite key by trying an Income transaction with an Expense category and vice versa.
   It must return `400`.
6. Log in as another account and request the first account's `transactionId`; it must return `404`.

Run all focused and existing tests:

    mvn clean test

## Milestone 4c - budget management

These authenticated REST endpoints manage monthly limits in the existing `budgets` table. A budget
belongs to an Expense category and can exist once per category and month.

| Method and URL | Expected result |
|---|---|
| `GET /api/budgets` | `200`, all current user's budgets |
| `GET /api/budgets?month=2026-11` | `200`, budgets for that month |
| `GET /api/budgets/{budgetId}` | `200`, or `404` for missing or another user's budget |
| `POST /api/budgets` | `201`, creates a monthly budget |
| `PUT /api/budgets/{budgetId}` | `200`, updates a monthly budget |
| `DELETE /api/budgets/{budgetId}` | `204`, deletes the budget |

Example create or update JSON:

    {
      "categoryId": 12,
      "monthYear": "2026-11",
      "limitAmount": 100.00
    }

The category must belong to the signed-in user and be an Expense category. The month must use
`YYYY-MM`. One budget is allowed for a category and month. The response includes `spentAmount`,
`balance`, `percentUsed` and status: `On track`, `Warning` at 80% or more, or `Exceeded` above 100%.

### Test with Postman

1. Restart or run the backend after rebuilding if it was already running:

       mvn clean test
       mvn spring-boot:run

2. Log in through the authentication collection and keep the `ET_SESSION` cookie.
3. Create an Expense category or use one from `GET /api/categories`.
4. Send `POST /api/budgets` with `Content-Type: application/json`, `X-Requested-With: Postman`, and
   the JSON example above.
5. Send `GET /api/budgets?month=2026-11`.
6. Use the returned `budgetId` for `GET`, `PUT` and `DELETE`.
7. Try an Income category; it must return `400`. Try the same category and month twice; it must return
   `409`. Log in as another account and request the first account's budget ID; it must return `404`.

## Milestone 4d - analytics and dashboard summaries

These authenticated endpoints read the existing MySQL views. They do not duplicate or create analytics
tables and always filter data by the signed-in user.

| Method and URL | Returns |
|---|---|
| `GET /api/analytics/dashboard?month=2026-11` | Combined monthly summary, net balance, category expenses, budgets, and daily totals |
| `GET /api/analytics/month?month=2026-11` | Income, expense, savings, transaction count and savings rate |
| `GET /api/analytics/year?year=2026` | Monthly summaries for the requested year |
| `GET /api/analytics/categories?month=2026-11` | Expense totals and percentage share by category |
| `GET /api/analytics/budgets?month=2026-11` | Budget, spent, balance, percentage used and status |
| `GET /api/analytics/daily?month=2026-11` | Daily income, expense and transaction totals |
| `GET /api/analytics/balance` | Overall net balance and minimum-balance warning |

The report month and year must be valid in `YYYY-MM` and `YYYY` format. If a month has no transactions,
the monthly summary returns zero values. Category and budget lists are empty when no matching rows exist.

### Test with Postman

1. Restart or run the backend after rebuilding:

       mvn clean test
       mvn spring-boot:run

2. Log in through the authentication collection and keep the `ET_SESSION` cookie.
3. Send `GET http://localhost:8080/api/analytics/dashboard?month=2026-11`.
4. Compare the response with:

       GET /api/analytics/month?month=2026-11
       GET /api/analytics/categories?month=2026-11
       GET /api/analytics/budgets?month=2026-11
       GET /api/analytics/daily?month=2026-11
       GET /api/analytics/balance

5. Try `month=11-2026` or `year=26`; both must return `400`.
6. Log out and request dashboard again; it must return `401`.

## Milestone 4e - loan management

These authenticated REST endpoints manage rows in the existing `loans` table.

| Method and URL | Expected result |
|---|---|
| `GET /api/loans` | `200`, current user's loans |
| `GET /api/loans/{loanId}` | `200`, or `404` for missing or another user's loan |
| `POST /api/loans` | `201`, creates a loan with `amountPaid` equal to zero |
| `PUT /api/loans/{loanId}` | `200`, updates name, type, amount, due date or colour |
| `POST /api/loans/{loanId}/payments` | `200`, adds a payment and recalculates remaining balance/status |
| `DELETE /api/loans/{loanId}` | `204`, deletes the loan |

Create or update JSON:

    {
      "personName": "Rahul",
      "loanType": "borrowed",
      "amount": 1000.00,
      "dueDate": "2026-12-15",
      "color": "#AABBCC"
    }

Payment JSON:

    {
      "amount": 400.00
    }

`loanType` is `borrowed` or `lent`. Amount and payment must be above zero. A payment cannot exceed the
remaining balance. Updating a loan cannot reduce its amount below `amountPaid`. Due loans return
`Settled`, `Overdue`, `Due soon` or `Active`.

### Test with Postman

1. Restart or run the backend after rebuilding:

       mvn clean test
       mvn spring-boot:run

2. Log in and keep the `ET_SESSION` cookie.
3. Send `POST /api/loans` with `Content-Type: application/json`, `X-Requested-With: Postman`, and
   the JSON example above.
4. Send `GET /api/loans` and use the returned `loanId`.
5. Record a payment through `POST /api/loans/{loanId}/payments`.
6. Try a payment above the remaining balance; it must return `400`.
7. Request or update another account's loan ID; it must return `404` or remain inaccessible.

## Milestone 4f - personal notes and attachments

These authenticated endpoints manage rows in `notes` and `note_attachments`.

| Method and URL | Expected result |
|---|---|
| `GET /api/notes` | `200`, current user's notes; newest updates first; attachment metadata only |
| `GET /api/notes/{noteId}` | `200`, or `404` for missing or another user's note |
| `POST /api/notes` | `201`, creates a note |
| `PUT /api/notes/{noteId}` | `200`, updates a note |
| `DELETE /api/notes/{noteId}` | `204`, deletes a note and cascades its attachments |
| `POST /api/notes/{noteId}/attachments` | `201`, uploads an image or PDF |
| `GET /api/notes/{noteId}/attachments/{attachmentId}` | `200`, downloads raw file bytes |
| `DELETE /api/notes/{noteId}/attachments/{attachmentId}` | `204`, deletes one attachment |

Create or update JSON:

    {
      "title": "School fees",
      "body": "Pay before the 15th."
    }

A note must have at least a title or body. Attachment upload uses `multipart/form-data` with the file field
named `file`. Only image MIME types and `application/pdf` are accepted. The maximum size is 5 MB.
Note listings include attachment metadata but not file bytes.

### Test with Postman

1. Restart or run the backend after rebuilding:

       mvn clean test
       mvn spring-boot:run

2. Log in and keep the `ET_SESSION` cookie.
3. Send `POST /api/notes` with `Content-Type: application/json`, `X-Requested-With: Postman`, and
   the JSON example above.
4. Use the returned `noteId` for `GET`, `PUT` and `DELETE`.
5. For an image or PDF, open Postman **Body > form-data**, add key `file`, change it to **File**, choose
   a file, and send `POST /api/notes/{noteId}/attachments`.
6. Use the attachment ID to download or delete it.
7. Try an empty note, unsupported file MIME type, or file above 5 MB; each must return `400`.

## Milestone 4g - activity logs and notifications

These authenticated endpoints read and update server-side activity and notification state.

| Method and URL | Expected result |
|---|---|
| `GET /api/activity` | `200`, current user's activity from the last 30 days |
| `GET /api/activity/recent` | `200`, current user's activity from the last 7 days |
| `GET /api/activity/notifications` | `200`, unread count, read timestamp, recent activity and acknowledged alerts |
| `POST /api/activity/notifications/read` | `200`, updates `notifications_read_at` and stores acknowledged alerts |

The server now writes an `activity_log` entry after category, transaction, budget, loan and note
mutations. Entries contain only the action, entity type and a safe description. The frontend must not
submit or trust activity descriptions.

Activity entries are retained for 30 days by the API query. The notifications box shows at most the
10 most recent activity items from the past 24 hours, along with current computed alerts. Marking all
as read saves the activity timestamp and acknowledged alert text to the user's profile. Older activity
remains available in the separate activity feed.

### Test with Postman

1. Restart or run the backend after rebuilding:

       mvn clean test
       mvn spring-boot:run

2. Log in and keep the `ET_SESSION` cookie.
3. Add or update a category, transaction, budget, loan or note.
4. Send `GET /api/activity`; the change should appear as an activity entry.
5. Send `GET /api/activity/notifications`.
6. Send `POST /api/activity/notifications/read`; the unread count should become `0`.
7. Log out and request activity again; it must return `401`.

## Milestone 4h - CSV import and export

These authenticated endpoints use the existing `transactions` and `categories` tables. No CSV file or
backup table is stored in the database.

| Method and URL | Expected result |
|---|---|
| `GET /api/transactions/export` | `200`, downloads `transactions.csv` |
| `POST /api/transactions/import` with `multipart/form-data` | `200`, imports valid rows and creates missing categories |
| `POST /api/transactions/import` with `Content-Type: text/csv` | `200`, imports raw CSV text |

CSV format:

    date,type,category,amount,mode,note
    2026-11-28,Expense,Food,250.50,UPI,Lunch

The type must be `Income` or `Expense`. Amount must be above zero. Missing category names are created
for the signed-in user with the selected type and no explicit colour. Invalid rows are skipped rather
than aborting the whole import. The response reports imported count, skipped count and row-level errors.

### Test with Postman

1. Restart or run the backend after rebuilding:

       mvn clean test
       mvn spring-boot:run

2. Log in and keep the `ET_SESSION` cookie.
3. Send `GET /api/transactions/export`; in Postman choose **Send and Download** to save the CSV.
4. For file import, use **Body > form-data**, key `file`, choose **File**, select a CSV, and send
   `POST /api/transactions/import`.
5. Alternatively send `Body > raw`, select `Text`, set `Content-Type: text/csv`, and paste the CSV.
6. Verify skipped rows and `400` invalid headers in the response.

## Milestone 4i - password reset

These public endpoints use the existing `password_resets` table.

| Method and URL | Expected result |
|---|---|
| `POST /api/auth/password-reset/request` | `200`, the same generic response for known and unknown emails |
| `POST /api/auth/password-reset/confirm` | `200`, changes the password and revokes existing sessions |

Request JSON:

    {
      "email": "test@example.com"
    }

Confirm JSON:

    {
      "token": "reset-token-from-the-development-response",
      "newPassword": "NewPass123"
    }

Reset rows store only a SHA-256 hash of the token. Tokens expire after 30 minutes and become used after
one successful password change. Resetting a password revokes all sessions for that account.

Set this optional development-only environment variable to test without an e-mail provider:

    RESET_TOKEN_EXPOSED_IN_RESPONSE=true

The default is `false`. In production, keep it false and connect a real e-mail provider to deliver the token.

### Test with Postman

1. Set `RESET_TOKEN_EXPOSED_IN_RESPONSE=true` in `.env` for local testing and restart the backend.
2. Send `POST /api/auth/password-reset/request` with a registered email.
3. Copy `resetToken` from the local-only response.
4. Send `POST /api/auth/password-reset/confirm` with that token and a valid new password.
5. Try the same token again; it must return `400`.
6. Log in with the new password and verify that the old session cookie no longer works.

## Milestone 4j - account deletion

The authenticated account deletion endpoint requires the user's current password.

| Method and URL | Expected result |
|---|---|
| `POST /api/account/delete` | `204`, deletes the account and clears the session cookie |

Request JSON:

    {
      "password": "CurrentPassword123"
    }

Deletion is one transaction: verify the password, delete the user's transactions first, revoke sessions,
and delete the user. Existing MySQL foreign-key cascades remove the profile, categories, budgets, loans,
notes, attachments, password resets and activity records.

### Test with Postman

1. Restart or run the rebuilt backend.
2. Log in and keep the `ET_SESSION` cookie.
3. Send `POST /api/account/delete` with `X-Requested-With: Postman`, `Content-Type: application/json`,
   and the current password.
4. Wrong passwords must return `401` and must not delete data.
5. A successful deletion must return `204` and remove the cookie.
6. `GET /api/auth/me` immediately afterward must return `401`.

Use a dedicated test account for deletion testing. This operation is permanent and cannot be undone.

## Milestone 4k - profile and settings

These authenticated endpoints manage the existing `user_profiles` row and the user's editable identity fields.

| Method and URL | Expected result |
|---|---|
| `GET /api/profile` | `200`, full name, username, email and profile/settings values |
| `PUT /api/profile` | `200`, updates full name, email and settings |
| `POST /api/profile/photo` | `201`, uploads an image profile photo |
| `GET /api/profile/photo` | `200`, downloads the stored image bytes |
| `DELETE /api/profile/photo` | `204`, removes the profile photo |

Profile JSON:

    {
      "fullName": "Test User",
      "email": "test@example.com",
      "minBalance": 500.00,
      "theme": "dark",
      "menuStyle": "mini",
      "menuShowDesc": false,
      "menuHidden": ["loan", "notes"],
      "menuOrder": ["dash", "tx", "cat", "loan", "bud", "notes", "an"]
    }

Theme values are `light` or `dark`. Menu style values are `full` or `mini`. Menu lists are stored as JSON
in the existing `menu_hidden` and `menu_order` columns. Photo uploads use `multipart/form-data`, key
`file`, image MIME only, 5 MB maximum.

### Test with Postman

1. Restart or run the rebuilt backend.
2. Log in and keep the `ET_SESSION` cookie.
3. Send `GET /api/profile`.
4. Send `PUT /api/profile` with the JSON above.
5. Upload a JPEG or PNG through `POST /api/profile/photo` using form-data key `file`.
6. Send `GET /api/profile/photo` and `DELETE /api/profile/photo`.
7. Try another user's email address; it must return `409`.

## Frontend integration - authentication

The existing [index.html](index.html) now uses the backend session APIs for authentication. Other data
pages remain local-storage-based until their own integration milestones are confirmed.

The frontend uses a small `api()` helper that:

- sends the login cookie with `credentials: "include"`;
- adds `X-Requested-With: Expense-Tracker-Frontend`;
- adds JSON `Content-Type` for POST and PUT JSON bodies;
- shows the backend's `message` field for API errors.

When the frontend is opened through Live Server on `http://localhost:5500`, API calls go to
`http://localhost:8080`. When frontend and backend are served from the same origin, API calls use the
same origin.

Integrated actions:

- Register -> `POST /api/auth/register`
- Login -> `POST /api/auth/login`
- Logout -> `POST /api/auth/logout`
- Page refresh/session restore -> `GET /api/auth/me`
- Password reset request -> `POST /api/auth/password-reset/request`
- Password reset confirm -> `POST /api/auth/password-reset/confirm`
- Account deletion -> `POST /api/account/delete`

The frontend no longer stores a plain or hashed login password in browser storage. Remember-me is sent
to the server rather than storing credentials locally.

### Test in browser

1. Restart the Spring Boot backend with the latest configuration.
2. Start the frontend through VS Code Live Server on port 5500.
3. Open `http://localhost:5500` and register a test account.
4. Refresh the page; the backend cookie should restore the signed-in identity through `/api/auth/me`.
5. Log out and verify registration/login show API validation and HTTP errors in the toast.
6. For password reset, set `RESET_TOKEN_EXPOSED_IN_RESPONSE=true` locally, use Request reset, copy the
   token into the reset modal, and confirm the password change.
7. Log in again and verify old sessions are revoked after password reset.

The current local transaction/category/budget/loan/note data is intentionally unchanged in this
authentication-only integration milestone. Connecting those pages to MySQL REST APIs is the next phase.

## Frontend integration - categories and transactions

After successful login or session restore, the existing frontend loads categories and transactions from
MySQL through these REST endpoints:

| UI action | API call |
|---|---|
| Page load / refresh server data | `GET /api/categories` and `GET /api/transactions` |
| Add or edit category | `POST` or `PUT /api/categories` |
| Delete category | `DELETE /api/categories/{categoryId}` |
| Add or edit transaction | `POST` or `PUT /api/transactions` |
| Delete transaction | `DELETE /api/transactions/{transactionId}` |
| Add category inline from transaction form | `POST /api/categories` |

The server responses are mapped into the frontend's existing local object shape so its rendering code
continues to work:

- category: `categoryId`, `categoryName`, `type`, `color`
- transaction: `transactionId`, `categoryId`, `type`, `amount`, `txnDate`, `paymentMode`, `note`

Category and transaction mutations now update MySQL; they no longer call `save()` for those records.
Budgets, loans and notes remain local until their frontend integrations are completed.

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Log in or register, then open Categories.
3. Add an Expense category and verify it appears after a page refresh.
4. Edit the category and verify the backend response updates it.
5. Open Transactions and add a transaction using that category.
6. Edit and delete the transaction, refreshing between checks.
7. Try deleting a category that has transactions; the frontend should show the server conflict.
8. Confirm category and transaction rows in MySQL after each operation.

## Frontend integration - budgets

Budget data is loaded from MySQL for the currently selected month.

| UI action | API call |
|---|---|
| Load a month | `GET /api/budgets?month=YYYY-MM` |
| Set a new limit | `POST /api/budgets` |
| Edit a limit | `PUT /api/budgets/{budgetId}` |
| Remove a limit | `DELETE /api/budgets/{budgetId}` |

The server response is mapped into the existing frontend budget shape:

- `budgetId` -> `id`
- `categoryId` -> `c`
- `monthYear` -> `m`
- `limitAmount` -> `lim`

Changing the month in the picker reloads budgets for that month. Leave the limit input empty to remove
the selected category budget.

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Log in and open Budgets.
3. Set a limit for an Expense category.
4. Change to another month and verify that the first month’s limit is not shown.
5. Return to the first month and edit or remove the limit.
6. Add an Expense transaction and verify the warning or exceeded status.

## Frontend integration - loans

Loan pages now load and mutate server data through `/api/loans`.

| UI action | API call |
|---|---|
| Load loans | `GET /api/loans` |
| Create or edit loan | `POST` or `PUT /api/loans` |
| Delete loan | `DELETE /api/loans/{loanId}` |
| Record payment | `POST /api/loans/{loanId}/payments` |

The server response is mapped into the existing frontend loan shape:

- `loanId` -> `id`
- `personName` -> `n`
- `loanType=borrowed/lent` -> `k=b/l`
- `amount` -> `a`
- `amountPaid` -> `p`
- `dueDate` -> `due`
- `color` -> `col`

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Log in and open Loans.
3. Add a borrowed loan and a lent loan.
4. Refresh the page and verify both loans appear.
5. Edit one loan and record a partial payment.
6. Verify remaining balance, status and settled state.
7. Delete a loan and verify it disappears after refresh.

## Frontend integration - notes and attachments

Personal notes now load and mutate through `/api/notes`; attachment bytes are stored through the
existing note-attachment endpoints.

| UI action | API call |
|---|---|
| Load notes | `GET /api/notes` |
| Create or edit note | `POST` or `PUT /api/notes/{noteId}` |
| Delete note | `DELETE /api/notes/{noteId}` |
| Upload attachment | `POST /api/notes/{noteId}/attachments` with multipart file |
| Download attachment | `GET /api/notes/{noteId}/attachments/{attachmentId}` |
| Delete attachment | `DELETE /api/notes/{noteId}/attachments/{attachmentId}` |

Only image and PDF files up to 5 MB are accepted. Each attachment has separate **Open** and
**Download** actions; file bytes are fetched only when either action is selected.

### Test in browser

1. Restart the backend and open `http://127.0.0.1:8080/` so the frontend and API share a session.
2. Log in and open Personal Notes.
3. Create a note with text and attach an image or PDF.
4. Refresh and verify the note and attachment metadata remain.
5. Open the attachment and verify image display or PDF download.
6. Edit the note, remove an existing attachment, and add a new one.
7. Delete the note and verify it disappears after refresh.

## Frontend integration - CSV

The existing import/export modal now uses the server for CSV operations.

| UI action | API call |
|---|---|
| Export all transactions as CSV | `GET /api/transactions/export` |
| Import pasted or selected CSV | `POST /api/transactions/import` with `text/csv` |

Choosing JSON backup still uses the existing local JSON restore function. PDF export remains
client-generated from the currently selected transaction rows.

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Open Import / Export.
3. Select all transactions and CSV export, then verify the downloaded file.
4. Paste a valid CSV row and import it.
5. Refresh and verify the imported transaction appears.
6. Import an invalid header or invalid row and verify the server message or skipped count.

## Frontend integration - profile and settings

The profile menu now loads settings from `/api/profile` and writes updates through `PUT /api/profile`.

| UI action | API call |
|---|---|
| Load profile/settings | `GET /api/profile` |
| Edit name/email/minimum/theme/menu | `PUT /api/profile` |
| Upload profile photo | `POST /api/profile/photo` |
| Load profile photo | `GET /api/profile/photo` |
| Remove profile photo | `DELETE /api/profile/photo` |

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Log in and open Profile.
3. Edit name and email, then refresh and verify both remain.
4. Set minimum balance and verify the dashboard warning.
5. Toggle theme and refresh.
6. Customize menu style or hidden items and refresh.
7. Upload and remove a profile photo.

## Frontend integration - analytics

The dashboard and analytics page now load the server dashboard summary for the selected month.

| UI action | API call |
|---|---|
| Load dashboard analytics | `GET /api/analytics/dashboard?month=YYYY-MM` |
| Change month | Reloads the dashboard summary and category/budget data |

Server data is used for monthly income, expense, savings, transaction count and category expense
shares. Existing chart and loan UI components remain rendered from the integrated local view arrays.

### Test in browser

1. Restart the backend and open the frontend through Live Server.
2. Log in and open Overview or Analytics.
3. Verify monthly cards match MySQL transaction totals.
4. Change the month and verify cards/category share reload.
5. Add or delete a transaction and refresh analytics.

## Frontend integration - activity and notifications

The dashboard activity panel and notifications bell now use server-side activity data.

| UI action | API call |
|---|---|
| Load activity feed | `GET /api/activity` |
| Load notification status | `GET /api/activity/notifications` |
| Mark notifications read | `POST /api/activity/notifications/read` |

Server activity entries are mapped into the existing `DB.ev` shape. Mutations for categories,
transactions, budgets, loans and notes create server activity rows.

### Test in browser

1. Restart the backend and open `http://127.0.0.1:8080/` so the frontend and API share a session.
2. Log in and create, edit or delete a category or transaction.
3. Open the dashboard and verify the Activity panel contains the server entry.
4. Open Notifications and verify the unread badge/status.
5. Mark notifications read and refresh; the unread state should remain cleared.
6. Confirm the notification box shows no more than 10 items and excludes activity older than 24 hours.
