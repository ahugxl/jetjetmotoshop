package vn.motoshop.service;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.security.core.Authentication;

public class ChatTurn {
  public volatile ChatOrderService.View orderDraft;
  public final Authentication authentication;
  public final int maxTools;
  public final AtomicInteger calls = new AtomicInteger(), rounds = new AtomicInteger();
  public final List<String> tools = Collections.synchronizedList(new ArrayList<>());
  public final Set<Long> productIds = Collections.synchronizedSet(new LinkedHashSet<>());
  public final List<String> sources = Collections.synchronizedList(new ArrayList<>());

  public ChatTurn(Authentication authentication, int maxTools) {
    this.authentication = authentication;
    this.maxTools = maxTools;
  }

  public void tool(String name) {
    if (calls.incrementAndGet() > maxTools)
      throw new IllegalStateException("Đã đạt giới hạn tool trong lượt chat");
    tools.add(name);
  }
}
