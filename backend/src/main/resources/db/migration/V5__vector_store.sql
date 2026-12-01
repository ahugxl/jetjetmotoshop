-- Số chiều cố định khi migrate lần đầu; đổi model cần migration/reindex có chủ đích.
CREATE TABLE vector_store (
 id UUID PRIMARY KEY,
 content TEXT,
 metadata JSONB,
 embedding vector(${vectorDimensions})
);
CREATE INDEX vector_store_hnsw ON vector_store USING hnsw (embedding vector_cosine_ops);
-- Backend JDBC propriétaire; aucune politique publique Data API pour ces documents.
ALTER TABLE vector_store ENABLE ROW LEVEL SECURITY;
