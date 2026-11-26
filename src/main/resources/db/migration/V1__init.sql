-- 예약할 수 있는 자원. capacity 는 같은 시각에 동시에 쓸 수 있는 최대 단위 수
CREATE TABLE resource (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       varchar(100) NOT NULL,
    capacity   int          NOT NULL CHECK (capacity > 0),
    created_at timestamptz  NOT NULL
);

CREATE TABLE reservation (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    start_at   timestamptz NOT NULL,
    end_at     timestamptz NOT NULL,
    status     varchar(20) NOT NULL,
    created_at timestamptz NOT NULL,
    CHECK (start_at < end_at)
);

-- 예약 하나가 여러 자원을 함께 잡을 수 있다. 겹침 조회를 테이블 하나로 끝내려고 기간을 항목에도 둔다
CREATE TABLE reservation_item (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reservation_id bigint      NOT NULL REFERENCES reservation (id),
    resource_id    bigint      NOT NULL REFERENCES resource (id),
    units          int         NOT NULL CHECK (units > 0),
    start_at       timestamptz NOT NULL,
    end_at         timestamptz NOT NULL
);

-- "이 자원에서 이 기간과 겹치는 예약" 조회용: 같음 조건(resource_id) 다음에 범위(start_at)
CREATE INDEX idx_reservation_item_resource_period ON reservation_item (resource_id, start_at, end_at);
CREATE INDEX idx_reservation_item_reservation ON reservation_item (reservation_id);
