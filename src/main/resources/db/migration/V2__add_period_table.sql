CREATE TABLE period (
    type       VARCHAR(20)  NOT NULL,
    start_at   TIMESTAMP(6) NOT NULL,
    end_at     TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    CONSTRAINT pk_period PRIMARY KEY (type),
    CONSTRAINT ck_period_type CHECK (type IN ('APPLICATION', 'SURVEY'))
);
