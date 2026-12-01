-- Pending review: not applied to cloud. Existing roles and migrations retained.
CREATE TABLE media_asset (
 id BIGSERIAL PRIMARY KEY,
 cloud_name VARCHAR(100) NOT NULL,
 public_id VARCHAR(255) NOT NULL,
 secure_url VARCHAR(1000) NOT NULL,
 legacy_path VARCHAR(1000),
 previous_urls TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
 checksum VARCHAR(64) NOT NULL,
 purpose VARCHAR(30) NOT NULL CHECK(purpose IN('CATALOG','REVIEW','MIGRATION')),
 uploaded_by_id BIGINT NOT NULL REFERENCES users(id),
 bytes BIGINT NOT NULL CHECK(bytes>0),
 width INTEGER NOT NULL CHECK(width>0),
 height INTEGER NOT NULL CHECK(height>0),
 format VARCHAR(20) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE(cloud_name,public_id),
 UNIQUE(cloud_name,legacy_path)
);
CREATE INDEX media_owner ON media_asset(uploaded_by_id,created_at DESC);
