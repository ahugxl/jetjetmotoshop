package vn.motoshop.api;

import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import vn.motoshop.security.ChatLimits;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.ChatOwnership;
import vn.motoshop.service.ChatService;
import vn.motoshop.service.TrackingPublisher;

@RestController
@RequestMapping("/api/chat")
public class ChatController {
  private final ChatService chat;
  private final ChatOwnership ownership;
  private final ChatLimits limits;
  private final TrackingPublisher tracking;
  private final CurrentUser current;

  public ChatController(
      ChatService chat,
      ChatOwnership ownership,
      ChatLimits limits,
      TrackingPublisher tracking,
      CurrentUser current) {
    this.chat = chat;
    this.ownership = ownership;
    this.limits = limits;
    this.tracking = tracking;
    this.current = current;
  }

  public record Request(
      @NotBlank @Size(max = 1000) String message, UUID conversationId, UUID anonymousId) {}

  public record History(
      String conversationId, java.time.Instant updatedAt, List<Message> messages) {}

  public record Message(String role, String text) {}

  @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public Flux<ServerSentEvent<Object>> stream(
      @RequestBody @Valid Request body, HttpServletRequest request, HttpServletResponse response) {
    Long uid = current.optionalId();
    limits.check(uid == null ? "ip:" + request.getRemoteAddr() : "user:" + uid);
    String owner = ownership.owner(body.anonymousId(), request, response, true);
    String id = ownership.acquire(owner, body.conversationId());
    tracking.publish(new TrackingPublisher.Event("CHAT_QUESTION", uid, null, null));
    try {
      return chat.stream(id, body.message(), SecurityContextHolder.getContext().getAuthentication())
          .map(c -> ServerSentEvent.builder(c.data()).event(c.event()).build());
    } catch (RuntimeException ex) {
      ownership.release(id);
      throw ex;
    }
  }

  @GetMapping("/history")
  public List<History> history(
      @RequestParam(required = false) UUID conversationId,
      @RequestParam(required = false) UUID anonymousId,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
      HttpServletRequest request,
      HttpServletResponse response) {
    String owner = ownership.owner(anonymousId, request, response, false);
    return ownership.history(owner, conversationId, page, size).stream()
        .map(
            c ->
                new History(
                    c.getId(),
                    c.getUpdatedAt(),
                    c.getMessages().stream()
                        .filter(
                            m ->
                                m.type().equals("USER")
                                    || m.type().equals("ASSISTANT")
                                        && (m.calls() == null || m.calls().isEmpty()))
                        .map(m -> new Message(m.type(), m.text()))
                        .toList()))
        .toList();
  }

  @DeleteMapping("/{conversationId}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void delete(
      @PathVariable UUID conversationId,
      @RequestParam(required = false) UUID anonymousId,
      HttpServletRequest request,
      HttpServletResponse response) {
    ownership.delete(ownership.owner(anonymousId, request, response, false), conversationId);
  }
}
