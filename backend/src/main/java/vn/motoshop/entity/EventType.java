package vn.motoshop.entity;

public enum EventType {
  PAGE_VIEW,
  PRODUCT_VIEW,
  PRODUCT_DWELL,
  SEARCH,
  FILTER,
  ADD_TO_CART,
  REMOVE_FROM_CART,
  WISHLIST,
  GUEST_ADD_TO_CART,
  GUEST_REMOVE_FROM_CART,
  CHECKOUT_START,
  PURCHASE,
  ORDER_PLACED,
  CASH_COLLECTED,
  RECO_IMPRESSION,
  RECO_CLICK,
  CHAT_QUESTION,
  CONSULTATION_SUBMIT;

  public boolean serverOnly() {
    return this == WISHLIST
        || this == CASH_COLLECTED
        || this == ORDER_PLACED
        || this == ADD_TO_CART
        || this == REMOVE_FROM_CART
        || this == CHECKOUT_START
        || this == PURCHASE
        || this == CHAT_QUESTION
        || this == CONSULTATION_SUBMIT;
  }
}
