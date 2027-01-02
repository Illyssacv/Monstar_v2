-- =====================================================================
--  Hồ sơ thú cưng, dịch vụ, lịch hẹn, khách sạn thú cưng và sổ tiêm phòng.
-- =====================================================================
CREATE TABLE pets (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id      INTEGER      REFERENCES customers(id),                          -- hồ sơ khách ở quầy
    account_id       BIGINT       REFERENCES shop_accounts(id) ON DELETE SET NULL,   -- tài khoản web đã tạo hồ sơ này
    name             VARCHAR(50)  NOT NULL,
    species          VARCHAR(10)  NOT NULL CHECK (species IN ('DOG', 'CAT', 'OTHER')),
    breed            VARCHAR(50),
    sex              VARCHAR(10)  CHECK (sex IN ('MALE', 'FEMALE')),
    birth_date       DATE,
    weight_kg        NUMERIC(5,1) NOT NULL CHECK (weight_kg > 0 AND weight_kg <= 150),
    neutered         BOOLEAN,
    allergies        VARCHAR(200),
    staff_note       VARCHAR(200),                       -- tính cách, lưu ý; chỉ nhân viên xem
    remind_vaccine   BOOLEAN      NOT NULL DEFAULT TRUE,
    food_product_id  INTEGER      REFERENCES products(id),
    food_days        INTEGER      CHECK (food_days BETWEEN 5 AND 365),               -- bao nhiêu ngày thì ăn hết
    remind_food      BOOLEAN      NOT NULL DEFAULT FALSE,
    food_reminded_at DATE,                               -- ngày mua gần nhất đã nhắc rồi
    deleted          BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK ((food_product_id IS NULL) = (food_days IS NULL)),
    CHECK (NOT remind_food OR food_product_id IS NOT NULL)
);
CREATE INDEX idx_pets_customer ON pets(customer_id) WHERE NOT deleted;
CREATE INDEX idx_pets_account  ON pets(account_id)  WHERE NOT deleted;
CREATE TRIGGER trg_pets_upd BEFORE UPDATE ON pets FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE pet_vaccinations (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pet_id       BIGINT       NOT NULL REFERENCES pets(id),
    name         VARCHAR(100) NOT NULL,
    given_on     DATE         NOT NULL,
    next_on      DATE         CHECK (next_on > given_on),
    employee_id  INTEGER      NOT NULL REFERENCES employees(id),
    reminded_at  TIMESTAMPTZ,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_pet_vaccinations_pet  ON pet_vaccinations(pet_id) WHERE NOT deleted;
CREATE INDEX idx_pet_vaccinations_next ON pet_vaccinations(next_on) WHERE NOT deleted AND next_on IS NOT NULL;

-- GROOM: làm theo giờ, mỗi nhân viên một bé một lúc. HOTEL: tính theo đêm, mỗi phòng một bé.
CREATE TABLE services (
    id            INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(100)  NOT NULL,
    kind          VARCHAR(10)   NOT NULL CHECK (kind IN ('GROOM', 'HOTEL')),
    minutes       INTEGER       CHECK (minutes BETWEEN 15 AND 480 AND minutes % 15 = 0),
    price_small   NUMERIC(15,0) NOT NULL CHECK (price_small >= 0),                   -- dưới 5 kg
    price_medium  NUMERIC(15,0) NOT NULL CHECK (price_medium >= 0),                  -- 5 tới 15 kg
    price_large   NUMERIC(15,0) NOT NULL CHECK (price_large >= 0),                   -- trên 15 kg
    online        BOOLEAN       NOT NULL DEFAULT TRUE,                               -- khách đặt được trên web
    deleted       BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK ((kind = 'GROOM') = (minutes IS NOT NULL))
);
CREATE UNIQUE INDEX idx_services_name ON services(lower(name)) WHERE NOT deleted;
CREATE TRIGGER trg_services_upd BEFORE UPDATE ON services FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE hotel_rooms (
    id       INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name     VARCHAR(50) NOT NULL,
    deleted  BOOLEAN     NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX idx_hotel_rooms_name ON hotel_rooms(lower(name)) WHERE NOT deleted;

CREATE TABLE appointments (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pet_id         BIGINT       NOT NULL REFERENCES pets(id),
    account_id     BIGINT       REFERENCES shop_accounts(id) ON DELETE SET NULL,     -- khách tự đặt trên web
    online         BOOLEAN      NOT NULL DEFAULT FALSE,
    employee_id    INTEGER      REFERENCES employees(id),
    room_id        INTEGER      REFERENCES hotel_rooms(id),
    starts_at      TIMESTAMPTZ  NOT NULL,
    ends_at        TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(10)  NOT NULL DEFAULT 'CONFIRMED'
                   CHECK (status IN ('PENDING', 'CONFIRMED', 'DOING', 'DONE', 'CANCELLED')),
    note           VARCHAR(255),                         -- dặn dò của khách hoặc quầy
    result_note    VARCHAR(255),                         -- nhân viên ghi khi làm xong
    cancel_reason  VARCHAR(200),
    order_id       INTEGER      REFERENCES orders(id),   -- hóa đơn đã tính tiền, NULL là chưa
    request_id     VARCHAR(64)  UNIQUE,                  -- gửi lại cùng mã thì không đặt hai lần
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at),
    CHECK (num_nonnulls(employee_id, room_id) = 1),
    CHECK (order_id IS NULL OR status = 'DONE'),
    -- Một nhân viên, một phòng không bao giờ nhận hai lịch chồng giờ, kể cả khi hai máy đặt cùng lúc. Làm xong thì trống lại
    CONSTRAINT appointments_employee_busy EXCLUDE USING gist
        (int4range(employee_id, employee_id, '[]') WITH &&, tstzrange(starts_at, ends_at) WITH &&) WHERE (status IN ('PENDING', 'CONFIRMED', 'DOING') AND employee_id IS NOT NULL),
    CONSTRAINT appointments_room_busy EXCLUDE USING gist
        (int4range(room_id, room_id, '[]') WITH &&, tstzrange(starts_at, ends_at) WITH &&) WHERE (status IN ('PENDING', 'CONFIRMED', 'DOING') AND room_id IS NOT NULL)
);
CREATE INDEX idx_appointments_pet     ON appointments(pet_id);
CREATE INDEX idx_appointments_starts  ON appointments(starts_at);
CREATE INDEX idx_appointments_account ON appointments(account_id) WHERE account_id IS NOT NULL;
CREATE INDEX idx_appointments_order   ON appointments(order_id) WHERE order_id IS NOT NULL;
CREATE TRIGGER trg_appointments_upd BEFORE UPDATE ON appointments FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE appointment_services (
    appointment_id  BIGINT        NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
    service_id      INTEGER       NOT NULL REFERENCES services(id),
    quantity        INTEGER       NOT NULL DEFAULT 1 CHECK (quantity > 0),           -- số đêm với khách sạn
    unit_price      NUMERIC(15,0) NOT NULL CHECK (unit_price >= 0),
    PRIMARY KEY (appointment_id, service_id)
);

-- Dịch vụ trong hóa đơn, tách khỏi order_details vì không có kho và không trả lại được. orders.total_amount gồm cả hai.
CREATE TABLE order_services (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id        INTEGER       NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    service_id      INTEGER       NOT NULL REFERENCES services(id),
    appointment_id  BIGINT        REFERENCES appointments(id),
    name            VARCHAR(150)  NOT NULL,              -- tên lúc bán
    pet_name        VARCHAR(50),
    quantity        INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price      NUMERIC(15,0) NOT NULL CHECK (unit_price >= 0),
    subtotal        NUMERIC(15,0) NOT NULL CHECK (subtotal = quantity * unit_price)
);
CREATE INDEX idx_order_services_order ON order_services(order_id);

-- Bộ phận Chăm sóc thú cưng: những người nhận được lịch dịch vụ
ALTER TABLE employees
    DROP CONSTRAINT employees_departments_check,
    ADD CONSTRAINT employees_departments_check
        CHECK (departments <@ ARRAY['SALES', 'ONLINE', 'PACKING', 'STOCK', 'DELIVERY', 'GROOMING']::VARCHAR(20)[]);

ALTER TABLE inbox_messages
    DROP CONSTRAINT inbox_messages_kind_check,
    ADD CONSTRAINT inbox_messages_kind_check
        CHECK (kind IN ('ORDER', 'LEAVE', 'SCHEDULE', 'ATTENDANCE', 'CASH', 'REPORT', 'NOTICE', 'PACKING', 'STOCK', 'REVIEW', 'SERVICE'));
