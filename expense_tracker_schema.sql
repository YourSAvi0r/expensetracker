CREATE DATABASE IF NOT EXISTS expense_tracker;
USE expense_tracker;

-- =====================================================================================
--  EXPENSE TRACKER WITH ANALYTICS  -  MySQL schema  (multi-user, cloud-ready)
--  Author : Animesh Kumar Gupta  |  BCA, Uttaranchal University  |  Guide: Gautam Kumar Pandey
--  Target : MySQL 8.0.16 or newer (CHECK constraints are enforced from 8.0.16)
--
--  HOW TO RUN
--    CLI        : mysql -u USER -p DATABASE_NAME < expense_tracker_schema.sql
--    phpMyAdmin : select your database -> Import -> choose this file
--    Cloud      : most hosts give you an EXISTING database + user, so the CREATE DATABASE
--                 lines below are commented out. Select your database, then import.
--  The file is safe to run again: every CREATE uses IF NOT EXISTS and nothing is dropped.
--
--  WHAT EACH TABLE REPLACES IN THE WEBSITE (index.html keeps everything in localStorage "et_db")
--    DB.u  (users)          -> users + user_profiles
--    DB.c  (categories)     -> categories              (default 7 come from default_categories)
--    DB.t  (transactions)   -> transactions
--    DB.b  (budgets)        -> budgets
--    DB.l  (loans)          -> loans
--    DB.nt (notes)          -> notes + note_attachments
--    DB.ev (activity feed)  -> activity_log
--    sessionStorage et_u / localStorage et_rem  -> user_sessions   ("Remember me")
--    "Forgot password"      -> password_resets
--
--  RELATIONSHIPS (all one-to-many unless noted)
--    users 1--1 user_profiles
--    users 1--N user_sessions | password_resets | categories | transactions | loans | notes | activity_log
--    categories 1--N transactions      categories 1--N budgets      notes 1--N note_attachments
--
--  DATA-ISOLATION RULES ENFORCED BY THE DATABASE ITSELF (not only by application code)
--    * A transaction can only use a category that belongs to the SAME user and has the SAME type
--      (composite foreign key fk_txn_category).
--    * A budget can only be set on an EXPENSE category (composite foreign key + CHECK).
--    * A category that has transactions cannot be deleted or changed from Income to Expense.
--    * One budget per category per month. One category name per user per type.
--
--  ACCOUNT DELETION (the website's "Delete account")
--    Because of the rule above, deleting a user needs two statements, inside one transaction:
--        START TRANSACTION;
--          DELETE FROM transactions WHERE user_id = ?;
--          DELETE FROM users        WHERE user_id = ?;   -- cascades to everything else
--        COMMIT;
--
--  OTHER NOTES
--    * Every table must be queried with WHERE user_id = ? (budgets/note_attachments via their parent).
--    * Money is DECIMAL(10,2) as in the synopsis (max 99,999,999.99). Dates are DATE.
--    * Timestamps are DATETIME, stored in the server time zone. Run your cloud DB / API in UTC.
--    * Passwords: never store plain text. See the users table for the hash columns.
-- =====================================================================================

-- CREATE DATABASE IF NOT EXISTS expense_tracker CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
-- USE expense_tracker;

SET NAMES utf8mb4;

-- To rebuild from scratch (DELETES ALL DATA), run these first, in this order:
-- DROP VIEW IF EXISTS v_loan_totals, v_loan_summary, v_user_balance, v_budget_vs_actual,
--                     v_category_expense, v_monthly_summary, v_transaction_history;
-- DROP TABLE IF EXISTS activity_log, note_attachments, notes, loans, budgets, transactions,
--                      categories, default_categories, password_resets, user_sessions,
--                      user_profiles, users;


-- =====================================================================================
-- 1. USERS  (login identity)
--    Website: sign up needs full name, email, username, password (8+ chars, letter + number).
--    Login accepts email OR username, case-insensitive -> both are UNIQUE (case-insensitive collation).
-- =====================================================================================
CREATE TABLE IF NOT EXISTS users (
  user_id             INT UNSIGNED     NOT NULL AUTO_INCREMENT,
  full_name           VARCHAR(100)     NOT NULL,
  username            VARCHAR(50)      NOT NULL COMMENT 'store lower-case, as the website does',
  email               VARCHAR(255)     NOT NULL,
  password_hash       VARCHAR(255)     NOT NULL COMMENT 'hash only - never the password itself',
  password_salt       VARCHAR(64)      NULL     COMMENT 'per-user random salt (NULL if the algorithm embeds it, e.g. bcrypt)',
  password_algo       VARCHAR(20)      NOT NULL DEFAULT 'pbkdf2-sha256'
                      COMMENT 'pbkdf2-sha256 = website v2 (150000 rounds); sha256 = old v1 accounts SHA-256(salt+password); bcrypt; argon2id',
  failed_login_count  TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'website locks login for 30 s after 5 wrong attempts',
  locked_until        DATETIME         NULL,
  last_login_at       DATETIME         NULL,
  created_at          DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at          DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  UNIQUE KEY uq_users_username (username),
  UNIQUE KEY uq_users_email (email),
  CONSTRAINT chk_users_not_blank CHECK (
    CHAR_LENGTH(TRIM(full_name)) > 0 AND CHAR_LENGTH(TRIM(username)) > 0 AND CHAR_LENGTH(TRIM(email)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 2. USER_PROFILES  (1:1 with users - photo and settings)
--    Create one row right after registration:  INSERT INTO user_profiles (user_id) VALUES (?);
-- =====================================================================================
CREATE TABLE IF NOT EXISTS user_profiles (
  user_id                INT UNSIGNED  NOT NULL,
  profile_photo          MEDIUMBLOB    NULL     COMMENT '200x200 JPEG the website creates in Profile -> Change photo',
  min_balance            DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT 'Minimum-balance warning; 0 = switched off',
  theme                  ENUM('light','dark') NOT NULL DEFAULT 'light',
  menu_style             ENUM('full','mini')  NOT NULL DEFAULT 'full' COMMENT 'Customize menu: Detailed / Compact',
  menu_show_desc         TINYINT(1)    NOT NULL DEFAULT 1,
  menu_hidden            JSON          NULL     COMMENT 'e.g. ["loan","notes"] - menu items the user hid',
  menu_order             JSON          NULL     COMMENT 'e.g. ["tx","dash","an"] - custom menu order',
  notifications_read_at  DATETIME(3)   NULL     COMMENT '"Mark all as read" time; newer activity_log rows count as unread',
  read_alerts            JSON          NULL     COMMENT 'texts of budget/loan alerts already marked read',
  updated_at             DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_profiles_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT chk_profiles_min_balance CHECK (min_balance >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 3. USER_SESSIONS  (login sessions and "Remember me")
--    Store only the SHA-256 of the random token; give the browser the token in a secure cookie.
--    Purge old rows now and then:  DELETE FROM user_sessions WHERE expires_at < NOW();
--    (The website currently keeps the password in localStorage for Remember me - do NOT copy that to the server.)
-- =====================================================================================
CREATE TABLE IF NOT EXISTS user_sessions (
  session_id    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id       INT UNSIGNED    NOT NULL,
  token_hash    CHAR(64)        NOT NULL COMMENT 'SHA-256 hex of the session token',
  remember_me   TINYINT(1)      NOT NULL DEFAULT 0,
  ip_address    VARCHAR(45)     NULL,
  user_agent    VARCHAR(255)    NULL,
  created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_used_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  expires_at    DATETIME        NOT NULL,
  PRIMARY KEY (session_id),
  UNIQUE KEY uq_sessions_token (token_hash),
  KEY idx_sessions_user (user_id),
  KEY idx_sessions_expiry (expires_at),
  CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 4. PASSWORD_RESETS  (website "Forgot your password?")
--    On a server, a reset must be proven with a one-time token sent to the registered e-mail.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS password_resets (
  reset_id    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id     INT UNSIGNED    NOT NULL,
  token_hash  CHAR(64)        NOT NULL COMMENT 'SHA-256 hex of the e-mailed token',
  created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  expires_at  DATETIME        NOT NULL,
  used_at     DATETIME        NULL,
  PRIMARY KEY (reset_id),
  UNIQUE KEY uq_resets_token (token_hash),
  KEY idx_resets_user (user_id),
  CONSTRAINT fk_resets_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 5. DEFAULT_CATEGORIES  (template copied to every new user - website function defCats())
--    After creating a user, run (replace ? with the new user_id):
--      INSERT INTO categories (user_id, category_name, type, color)
--      SELECT ?, category_name, type, color FROM default_categories ORDER BY default_id;
-- =====================================================================================
CREATE TABLE IF NOT EXISTS default_categories (
  default_id     TINYINT UNSIGNED     NOT NULL,
  category_name  VARCHAR(50)          NOT NULL,
  type           ENUM('Income','Expense') NOT NULL,
  color          CHAR(7)              NOT NULL,
  PRIMARY KEY (default_id),
  UNIQUE KEY uq_default_categories (type, category_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO default_categories (default_id, category_name, type, color) VALUES
  (1, 'Salary',    'Income',  '#c6f432'),
  (2, 'Freelance', 'Income',  '#4ade80'),
  (3, 'Food',      'Expense', '#38bdf8'),
  (4, 'Travel',    'Expense', '#fbbf24'),
  (5, 'Rent',      'Expense', '#f472b6'),
  (6, 'Shopping',  'Expense', '#a78bfa'),
  (7, 'Bills',     'Expense', '#fb923c');


-- =====================================================================================
-- 6. CATEGORIES  (Income / Expense heads, each user has their own)
--    Website: name + type + colour. The "New category" form rejects a name already used by the same
--    user (case-insensitive). The same name MAY exist once as Income and once as Expense (this happens
--    through the inline "+ Add new category" and CSV import), so uniqueness is (user, type, name).
--    The two extra UNIQUE keys below look redundant but are REQUIRED as targets of the composite
--    foreign keys in transactions and budgets.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS categories (
  category_id    INT UNSIGNED         NOT NULL AUTO_INCREMENT,
  user_id        INT UNSIGNED         NOT NULL,
  category_name  VARCHAR(50)          NOT NULL,
  type           ENUM('Income','Expense') NOT NULL,
  color          CHAR(7)              NULL COMMENT '#rrggbb from the colour picker; NULL = website picks a palette colour',
  created_at     DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (category_id),
  UNIQUE KEY uq_categories_user_type_name (user_id, type, category_name),
  UNIQUE KEY uq_categories_owner_type (category_id, user_id, type),   -- target of fk_txn_category
  UNIQUE KEY uq_categories_id_type (category_id, type),               -- target of fk_budgets_category
  CONSTRAINT fk_categories_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT chk_categories_name  CHECK (CHAR_LENGTH(TRIM(category_name)) > 0),
  CONSTRAINT chk_categories_color CHECK (color IS NULL OR color REGEXP '^#[0-9A-Fa-f]{6}$')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 7. TRANSACTIONS  (every income / expense entry)
--    Website: type, category, amount (> 0, 2 decimals), date, payment mode (UPI, Cash, Card,
--    Net Banking - CSV import may bring other text, so it is VARCHAR), note.
--    "type" is repeated here on purpose: the composite FK then guarantees it equals the category's
--    type, and that the category belongs to the same user_id.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS transactions (
  transaction_id  BIGINT UNSIGNED      NOT NULL AUTO_INCREMENT,
  user_id         INT UNSIGNED         NOT NULL,
  category_id     INT UNSIGNED         NOT NULL,
  type            ENUM('Income','Expense') NOT NULL,
  amount          DECIMAL(10,2)        NOT NULL,
  txn_date        DATE                 NOT NULL,
  payment_mode    VARCHAR(30)          NOT NULL DEFAULT 'Cash',
  note            VARCHAR(255)         NOT NULL DEFAULT '',
  created_at      DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (transaction_id),
  KEY idx_txn_user_date      (user_id, txn_date),               -- lists, date filters, monthly reports
  KEY idx_txn_user_type_date (user_id, type, txn_date),         -- income/expense totals
  KEY idx_txn_category_date  (category_id, txn_date),           -- budget "spent" per month
  KEY idx_txn_category_owner (category_id, user_id, type),      -- used by fk_txn_category
  CONSTRAINT fk_txn_user     FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT fk_txn_category FOREIGN KEY (category_id, user_id, type)
                             REFERENCES categories (category_id, user_id, type)
                             ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT chk_txn_amount  CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 8. BUDGETS  (monthly limit per EXPENSE category)
--    No user_id on purpose (as in the synopsis ER diagram): the owner is category -> user.
--    month_year is 'YYYY-MM', exactly the format the website uses.
--    Warning at 80 % and alert above 100 % are calculated in v_budget_vs_actual.
--    category_type is always 'Expense'; it exists only so the FK can reject budgets on Income categories.
--    Deleting a category removes its budgets (as the website does).
-- =====================================================================================
CREATE TABLE IF NOT EXISTS budgets (
  budget_id      INT UNSIGNED         NOT NULL AUTO_INCREMENT,
  category_id    INT UNSIGNED         NOT NULL,
  category_type  ENUM('Income','Expense') NOT NULL DEFAULT 'Expense',
  month_year     CHAR(7)              NOT NULL COMMENT 'YYYY-MM',
  limit_amount   DECIMAL(10,2)        NOT NULL,
  created_at     DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at     DATETIME             NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (budget_id),
  UNIQUE KEY uq_budgets_category_month (category_id, month_year),
  CONSTRAINT fk_budgets_category FOREIGN KEY (category_id, category_type)
                                 REFERENCES categories (category_id, type)
                                 ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT chk_budgets_expense_only CHECK (category_type = 'Expense'),
  CONSTRAINT chk_budgets_month        CHECK (month_year REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
  CONSTRAINT chk_budgets_limit        CHECK (limit_amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 9. LOANS  (money you borrowed or lent - website "Loans" page)
--    "Record payment" adds to amount_paid; a loan is Settled when amount_paid = amount.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS loans (
  loan_id      INT UNSIGNED  NOT NULL AUTO_INCREMENT,
  user_id      INT UNSIGNED  NOT NULL,
  person_name  VARCHAR(60)   NOT NULL COMMENT 'person or lender',
  loan_type    ENUM('borrowed','lent') NOT NULL DEFAULT 'borrowed' COMMENT 'website: b = I borrowed, l = I lent',
  amount       DECIMAL(10,2) NOT NULL,
  amount_paid  DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT 'repaid (borrowed) or received (lent) so far',
  due_date     DATE          NULL,
  color        CHAR(7)       NOT NULL DEFAULT '#c6f432',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (loan_id),
  KEY idx_loans_user_due (user_id, due_date),
  CONSTRAINT fk_loans_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT chk_loans_name   CHECK (CHAR_LENGTH(TRIM(person_name)) > 0),
  CONSTRAINT chk_loans_amount CHECK (amount > 0),
  CONSTRAINT chk_loans_paid   CHECK (amount_paid >= 0 AND amount_paid <= amount),
  CONSTRAINT chk_loans_color  CHECK (color REGEXP '^#[0-9A-Fa-f]{6}$')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 10. NOTES  (website "Personal notes": title, text, attachments)
--     updated_at is the "date - x min ago" shown on each note card.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS notes (
  note_id     INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id     INT UNSIGNED NOT NULL,
  title       VARCHAR(100) NOT NULL DEFAULT '',
  body        MEDIUMTEXT   NULL,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (note_id),
  KEY idx_notes_user_updated (user_id, updated_at),
  CONSTRAINT fk_notes_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- 11. NOTE_ATTACHMENTS  (images shrunk to 1280 px JPEG, PDFs up to 1.5 MB in the website)
--     Kept in a separate table so listing notes never loads the file bytes.
--     Raw bytes go here (not base64). Make sure max_allowed_packet is at least 8 MB.
--     For very large use, store files in cloud storage instead and keep only the path/URL.
CREATE TABLE IF NOT EXISTS note_attachments (
  attachment_id  INT UNSIGNED      NOT NULL AUTO_INCREMENT,
  note_id        INT UNSIGNED      NOT NULL,
  file_name      VARCHAR(255)      NOT NULL,
  file_kind      ENUM('image','pdf') NOT NULL,
  mime_type      VARCHAR(100)      NOT NULL,
  file_size      INT UNSIGNED      NOT NULL COMMENT 'bytes',
  file_data      MEDIUMBLOB        NOT NULL,
  sort_order     SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  created_at     DATETIME          NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (attachment_id),
  KEY idx_attachments_note (note_id, sort_order),
  CONSTRAINT fk_attachments_note FOREIGN KEY (note_id) REFERENCES notes (note_id) ON DELETE CASCADE,
  CONSTRAINT chk_attachments_size CHECK (file_size > 0 AND file_size <= 5242880)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
-- 12. ACTIVITY_LOG  (website "Activities" panel and bell notifications)
--     The website keeps 30 days; the bell shows the last 7. Purge with a daily job:
--       DELETE FROM activity_log WHERE created_at < NOW() - INTERVAL 30 DAY;
--     Budget / low-balance / loan-due ALERTS are not stored - they are computed by the views below.
-- =====================================================================================
CREATE TABLE IF NOT EXISTS activity_log (
  activity_id  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id      INT UNSIGNED    NOT NULL,
  action       ENUM('added','updated','deleted') NOT NULL,
  entity_type  ENUM('transaction','category','budget','loan','note') NOT NULL,
  description  VARCHAR(500)    NOT NULL COMMENT 'e.g. Added expense 900 on Food',
  created_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (activity_id),
  KEY idx_activity_user_time (user_id, created_at),
  CONSTRAINT fk_activity_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================================================
--  VIEWS  - the five reports of the synopsis, plus dashboard helpers.
--  SQL SECURITY INVOKER avoids "definer does not exist" errors when you import on a cloud host.
--  Always filter by user:  SELECT * FROM v_monthly_summary WHERE user_id = ? ORDER BY month_year;
-- =====================================================================================

-- Transaction history (list page, filters, CSV export). Search with LIKE on note / category_name / payment_mode.
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_transaction_history AS
SELECT t.transaction_id, t.user_id, t.txn_date, t.type,
       c.category_id, c.category_name, c.color AS category_color,
       t.amount, t.payment_mode, t.note, t.created_at, t.updated_at
FROM transactions t
JOIN categories c ON c.category_id = t.category_id;

-- Report 1 + 3: Monthly summary / monthly trend (income vs expense bar chart).
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_monthly_summary AS
SELECT m.user_id, m.month_year, m.total_income, m.total_expense,
       m.total_income - m.total_expense AS savings,
       m.transaction_count,
       CASE WHEN m.total_income > 0
            THEN ROUND((m.total_income - m.total_expense) / m.total_income * 100, 1) END AS savings_rate_pct
FROM (
  SELECT t.user_id,
         DATE_FORMAT(t.txn_date, '%Y-%m') AS month_year,
         SUM(CASE WHEN t.type = 'Income'  THEN t.amount ELSE 0 END) AS total_income,
         SUM(CASE WHEN t.type = 'Expense' THEN t.amount ELSE 0 END) AS total_expense,
         COUNT(*) AS transaction_count
  FROM transactions t
  GROUP BY t.user_id, DATE_FORMAT(t.txn_date, '%Y-%m')
) m;

-- Report 2: Category-wise expense with percentage share (pie / donut chart).
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_category_expense AS
SELECT x.user_id, x.month_year, x.category_id, x.category_name, x.color, x.total_spent,
       ROUND(x.total_spent / SUM(x.total_spent) OVER (PARTITION BY x.user_id, x.month_year) * 100, 1) AS share_pct
FROM (
  SELECT t.user_id, DATE_FORMAT(t.txn_date, '%Y-%m') AS month_year,
         c.category_id, c.category_name, c.color, SUM(t.amount) AS total_spent
  FROM transactions t
  JOIN categories c ON c.category_id = t.category_id
  WHERE t.type = 'Expense'
  GROUP BY t.user_id, DATE_FORMAT(t.txn_date, '%Y-%m'), c.category_id, c.category_name, c.color
) x;

-- Report 4: Budget versus actual. Website levels: Warning from 80 %, Exceeded only ABOVE 100 %.
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_budget_vs_actual AS
SELECT x.budget_id, x.user_id, x.category_id, x.category_name, x.color, x.month_year,
       x.limit_amount, x.spent,
       x.limit_amount - x.spent AS balance,
       ROUND(x.spent / x.limit_amount * 100, 1) AS percent_used,
       CASE WHEN x.spent >  x.limit_amount        THEN 'Exceeded'
            WHEN x.spent >= x.limit_amount * 0.8  THEN 'Warning'
            ELSE 'On track' END AS status
FROM (
  SELECT b.budget_id, c.user_id, c.category_id, c.category_name, c.color, b.month_year, b.limit_amount,
         COALESCE((SELECT SUM(t.amount)
                   FROM transactions t
                   WHERE t.category_id = b.category_id
                     AND t.type = 'Expense'
                     AND t.txn_date >= STR_TO_DATE(CONCAT(b.month_year, '-01'), '%Y-%m-%d')
                     AND t.txn_date <  DATE_ADD(STR_TO_DATE(CONCAT(b.month_year, '-01'), '%Y-%m-%d'), INTERVAL 1 MONTH)
                  ), 0) AS spent
  FROM budgets b
  JOIN categories c ON c.category_id = b.category_id
) x;

-- Net balance, and whether it is below the user's minimum balance (low-balance warning).
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_user_balance AS
SELECT x.user_id, x.total_income, x.total_expense,
       x.total_income - x.total_expense AS balance,
       x.min_balance,
       CASE WHEN x.min_balance > 0 AND x.total_income - x.total_expense < x.min_balance THEN 1 ELSE 0 END AS below_minimum
FROM (
  SELECT u.user_id,
         COALESCE(SUM(CASE WHEN t.type = 'Income'  THEN t.amount END), 0) AS total_income,
         COALESCE(SUM(CASE WHEN t.type = 'Expense' THEN t.amount END), 0) AS total_expense,
         COALESCE(p.min_balance, 0) AS min_balance
  FROM users u
  LEFT JOIN transactions  t ON t.user_id = u.user_id
  LEFT JOIN user_profiles p ON p.user_id = u.user_id
  GROUP BY u.user_id, p.min_balance
) x;

-- Loans with remaining amount, % repaid and status (Settled / Overdue / Due soon = within 7 days / Active).
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_loan_summary AS
SELECT l.loan_id, l.user_id, l.person_name, l.loan_type, l.amount, l.amount_paid,
       l.amount - l.amount_paid AS amount_remaining,
       ROUND(l.amount_paid / l.amount * 100, 1) AS percent_paid,
       l.due_date,
       DATEDIFF(l.due_date, CURDATE()) AS days_to_due,
       CASE WHEN l.amount_paid >= l.amount THEN 'Settled'
            WHEN l.due_date < CURDATE() THEN 'Overdue'
            WHEN DATEDIFF(l.due_date, CURDATE()) <= 7 THEN 'Due soon'
            ELSE 'Active' END AS status,
       l.color
FROM loans l;

-- "You owe" / "Owed to you" / "Active loans" cards. (Users with no loans have no row here.)
CREATE OR REPLACE SQL SECURITY INVOKER VIEW v_loan_totals AS
SELECT l.user_id,
       SUM(CASE WHEN l.loan_type = 'borrowed' THEN l.amount - l.amount_paid ELSE 0 END) AS you_owe,
       SUM(CASE WHEN l.loan_type = 'lent'     THEN l.amount - l.amount_paid ELSE 0 END) AS owed_to_you,
       SUM(CASE WHEN l.amount_paid < l.amount THEN 1 ELSE 0 END)                        AS active_loans
FROM loans l
GROUP BY l.user_id;

-- =====================================================================================
--  END OF SCHEMA
-- =====================================================================================
