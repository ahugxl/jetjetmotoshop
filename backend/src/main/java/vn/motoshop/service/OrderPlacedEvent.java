package vn.motoshop.service;

public record OrderPlacedEvent(Long orderId, CartStore.Snapshot cart) {}
