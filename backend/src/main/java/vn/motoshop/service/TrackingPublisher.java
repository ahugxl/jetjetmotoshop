package vn.motoshop.service;

public interface TrackingPublisher {
  void publish(Event event);

  record Event(String eventType, Long userId, Long productId, Integer quantity, String colorCode) {
    public Event(String eventType, Long userId, Long productId, Integer quantity) {
      this(eventType, userId, productId, quantity, null);
    }
  }
}
