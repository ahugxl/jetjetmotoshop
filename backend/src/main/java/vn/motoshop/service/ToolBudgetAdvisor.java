package vn.motoshop.service;

import org.springframework.ai.chat.client.*;
import org.springframework.ai.chat.client.advisor.api.*;

public class ToolBudgetAdvisor implements BaseAdvisor {
  private final ChatTurn turn;

  public ToolBudgetAdvisor(ChatTurn turn) {
    this.turn = turn;
  }

  public int getOrder() {
    return -100;
  }

  public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
    if (turn.rounds.incrementAndGet() > turn.maxTools + 1)
      throw new IllegalStateException("Đã đạt giới hạn vòng gọi model");
    return request;
  }

  public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
    return response;
  }
}
