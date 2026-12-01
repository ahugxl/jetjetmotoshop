-- Chỉ tạo nền tảng; schema nghiệp vụ thuộc giai đoạn sau.
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE application_baseline (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO application_baseline (id) VALUES (1);
