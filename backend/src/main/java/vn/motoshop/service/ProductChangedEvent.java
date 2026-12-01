package vn.motoshop.service;

/** Listener cập nhật vector ở giai đoạn AI phải dùng AFTER_COMMIT. */
public record ProductChangedEvent(Long productId) {}
