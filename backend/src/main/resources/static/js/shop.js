// JavaScript thuần cho phần tương tác; nội dung và form do Thymeleaf render.
(() => {
  "use strict";
  function fallbackImage(image) {
    if (image.tagName !== "IMG" || image.dataset.fallbackUsed) return;
    image.dataset.fallbackUsed = "true";
    image.src = image.dataset.fallback || "/art/accessory.svg";
  }
  document.addEventListener(
    "error",
    (event) => fallbackImage(event.target),
    true,
  );
  document.querySelectorAll("img").forEach((image) => {
    if (image.complete && !image.naturalWidth) fallbackImage(image);
  });
  const csrf = document.querySelector('meta[name="_csrf"]')?.content;
  const csrfHeader = document.querySelector(
    'meta[name="_csrf_header"]',
  )?.content;
  const authenticated =
    document.querySelector('form[action="/logout"]') !== null;
  async function api(url, options = {}) {
    const headers = { "X-Requested-With": "MotoShop", ...options.headers };
    if (options.body) headers["Content-Type"] = "application/json";
    if (csrf && csrfHeader) headers[csrfHeader] = csrf;
    const response = await fetch(url, {
      ...options,
      headers,
      credentials: "same-origin",
    });
    if (!response.ok) {
      const error = new Error(
        response.status === 429
          ? "Quá nhiều yêu cầu. Vui lòng thử lại sau."
          : response.status === 401
            ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            : "Yêu cầu chưa hoàn tất (" + response.status + ").",
      );
      error.status = response.status;
      try {
        error.detail = (await response.json()).message;
      } catch {}
      throw error;
    }
    return response;
  }
  const read = (key, fallback) => {
    try {
      return localStorage.getItem(key) || fallback;
    } catch {
      return fallback;
    }
  };
  const save = (key, value) => {
    try {
      localStorage.setItem(key, value);
    } catch {
      /* Vẫn sử dụng được trang khi trình duyệt chặn storage. */
    }
  };
  let anonymousId = read("motoshop.anonymousId", "");
  if (!anonymousId) {
    anonymousId = crypto.randomUUID();
    save("motoshop.anonymousId", anonymousId);
  }
  let sessionId;
  try {
    sessionId = sessionStorage.getItem("motoshop.sessionId");
    if (!sessionId) {
      sessionId = crypto.randomUUID();
      sessionStorage.setItem("motoshop.sessionId", sessionId);
    }
  } catch {
    sessionId = crypto.randomUUID();
  }
  let consent = read("motoshop.consent", "false") === "true";
  let consentReady = false;
  let queue = [];
  try {
    const pending = JSON.parse(sessionStorage.getItem("motoshop.pendingEvents") || "[]");
    if (consent && Array.isArray(pending))
      queue = pending.filter((event) => event.anonymousId === anonymousId).slice(-200);
  } catch {}
  function persistQueue() {
    try {
      sessionStorage.setItem("motoshop.pendingEvents", JSON.stringify(queue));
    } catch {}
  }
  let flushing = null;
  function flush(keepalive = false) {
    if (flushing) return flushing;
    if (!consent || !consentReady || !queue.length) return Promise.resolve();
    flushing = (async () => {
      try {
        while (consent && consentReady && queue.length) {
          const batch = queue.slice(0, 50);
          await api("/api/track/events", {
            method: "POST",
            body: JSON.stringify({ events: batch }),
            keepalive,
          });
          const sent = new Set(batch.map((event) => event.eventId));
          queue = queue.filter((event) => !sent.has(event.eventId));
          persistQueue();
        }
      } catch {
        persistQueue();
      } finally {
        flushing = null;
      }
    })();
    return flushing;
  }
  function track(eventType, extra = {}) {
    if (!consent) return;
    queue.push({
      eventId: crypto.randomUUID(),
      eventType,
      ts: new Date().toISOString(),
      anonymousId,
      sessionId,
      page: location.pathname + location.search,
      device: matchMedia("(max-width:800px)").matches ? "mobile" : "desktop",
      ...extra,
    });
    queue = queue.slice(-200);
    persistQueue();
    if (queue.length >= 10) flush();
  }
  async function setConsent(enabled) {
    consent = enabled;
    consentReady = false;
    save("motoshop.consent", String(enabled));
    if (!enabled) {
      queue = [];
      persistQueue();
    }
    const status = document.getElementById("consent-status");
    try {
      const initialize = () => api("/api/track/consent", {
          method: "POST",
          body: JSON.stringify({ anonymousId, sessionId, consent: enabled }),
        });
      try {
        await initialize();
      } catch (error) {
        if (error.status !== 403 || !error.detail?.includes("anonymousId")) throw error;
        anonymousId = crypto.randomUUID();
        save("motoshop.anonymousId", anonymousId);
        queue = [];
        persistQueue();
        viewSent = false;
        await initialize();
      }
      if (enabled && authenticated)
        await api("/api/track/link", {
          method: "POST",
          body: JSON.stringify({ anonymousId }),
        });
      consentReady = enabled;
      if (status)
        status.textContent = enabled ? "Đã bật theo dõi." : "Đã tắt theo dõi.";
      if (enabled) document.dispatchEvent(new Event("motoshop:tracking-ready"));
      await flush();
    } catch (error) {
      if (status) status.textContent = error.message;
      document.getElementById("consent")?.classList.remove("hidden");
    }
  }
  document
    .getElementById("consent-yes")
    ?.addEventListener("click", () => setConsent(true));
  document
    .getElementById("consent-no")
    ?.addEventListener("click", () => setConsent(false));
  const consentInitialization = consent ? setConsent(true) : Promise.resolve();
  setInterval(flush, 2000);
  function leave() {
    if (!consent || !consentReady || !queue.length) return;
    const body = JSON.stringify({ events: queue.slice(0, 50) });
    if (!authenticated && navigator.sendBeacon) {
      navigator.sendBeacon(
        "/api/track/events",
        new Blob([body], { type: "application/json" }),
      );
    } else {
      flush(true);
    }
  }
  const product = document.getElementById("product");
  const entered = performance.now();
  let viewSent = false;
  const view = () => {
    if (product && !viewSent && consent) {
      viewSent = true;
      track("PRODUCT_VIEW", {
        productId: Number(product.dataset.productId),
        colorCode: product.dataset.colorCode || undefined,
        dwellMs: Math.min(86400000, Math.round(performance.now() - entered)),
      });
    }
  };
  document.addEventListener("motoshop:tracking-ready", () => {
    view();
    flush();
  });
  consentInitialization.then(() => {
    view();
    return flush();
  });
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      view();
      leave();
    }
  });
  window.addEventListener("pagehide", () => {
    view();
    leave();
  });
  document.querySelectorAll("[data-image]").forEach((button) =>
    button.addEventListener("click", () => {
      const image = document.getElementById("main-image");
      delete image.dataset.fallbackUsed;
      image.src = button.dataset.image;
    }),
  );
  const colorButtons = [...document.querySelectorAll(".colors button")];
  colorButtons.forEach((button, index) =>
    button.addEventListener("keydown", (event) => {
      let next;
      if (event.key === "ArrowRight") next = (index + 1) % colorButtons.length;
      if (event.key === "ArrowLeft")
        next = (index - 1 + colorButtons.length) % colorButtons.length;
      if (event.key === "Home") next = 0;
      if (event.key === "End") next = colorButtons.length - 1;
      if (next !== undefined) {
        event.preventDefault();
        colorButtons[next].focus();
      }
    }),
  );
  document
    .getElementById("search-form")
    ?.addEventListener("submit", (event) => {
      const data = new FormData(event.target);
      const keyword = String(data.get("q") || "").slice(0, 200);
      if (keyword) track("SEARCH", { keyword, source: "search" });
      track("FILTER", { keyword, source: "search" });
      leave();
    });
  function safeImage(value) {
    if (!value) return "";
    try {
      const url = new URL(value, location.origin);
      return ["http:", "https:"].includes(url.protocol) ? url.href : "";
    } catch {
      return "";
    }
  }
  function card(p) {
    const node = document.createElement("article");
    node.className = "product-card";
    const link = document.createElement("a");
    link.href = "/products/" + encodeURIComponent(p.slug || p.id);
    link.className =
      "product-image" + (p.type === "MOTORBIKE" ? " motorcycle-stage" : "");
    const image = document.createElement("img");
    image.src = safeImage(p.thumbnailUrl);
    image.alt = p.name;
    image.loading = "lazy";
    image.className = p.type === "MOTORBIKE" ? "motorcycle-photo" : "";
    image.dataset.fallback =
      p.type === "MOTORBIKE" ? "/art/scooter.svg" : "/art/accessory.svg";
    const badge = document.createElement("span");
    badge.className = "product-badge";
    badge.textContent = p.type === "MOTORBIKE" ? "Xe máy" : "Phụ kiện";
    link.append(image, badge);
    const body = document.createElement("div");
    body.className = "product-card-body";
    const brand = document.createElement("div");
    brand.className = "eyebrow subtle";
    brand.textContent = [p.brand?.name, p.category?.name]
      .filter(Boolean)
      .join(" · ");
    const name = document.createElement("h3");
    const title = document.createElement("a");
    title.href = link.href;
    title.textContent = p.name;
    name.append(title);
    const price = document.createElement("div");
    price.className = "product-price";
    price.textContent =
      p.price > 0
        ? (p.colors?.length > 1 ? "Từ " : "") +
          new Intl.NumberFormat("vi-VN").format(p.price) +
          " ₫"
        : "Liên hệ báo giá";
    const meta = document.createElement("div");
    meta.className = "product-meta";
    const rating = document.createElement("span");
    rating.textContent = p.avgRating > 0 ? p.avgRating.toFixed(1) : "Mới";
    const stock = document.createElement("span");
    stock.textContent = p.stockQuantity > 0 ? "Còn hàng" : "Hết hàng";
    meta.append(rating, stock);
    body.append(brand, name, price, meta);
    node.append(link, body);
    return node;
  }
  document
    .querySelectorAll("[data-recommendations]")
    .forEach(async (section) => {
      const context = section.dataset.recommendations;
      const source = "reco:" + context;
      const params = new URLSearchParams({ context, limit: "4" });
      if (section.dataset.productId)
        params.set("productId", section.dataset.productId);
      const status = section.querySelector(".reco-status");
      status.textContent = "Đang tải gợi ý…";
      try {
        await consentInitialization;
        if (consentReady) params.set("anonymousId", anonymousId);
        view();
        await flush();
        const rows = await (await api("/api/recommendations?" + params)).json();
        status.textContent = rows.length ? "" : "Chưa có gợi ý phù hợp.";
        const observer = new IntersectionObserver(
          (entries) =>
            entries.forEach((entry) => {
              if (entry.isIntersecting && entry.intersectionRatio >= 0.5) {
                track("RECO_IMPRESSION", {
                  productId: Number(entry.target.dataset.id),
                  source,
                });
                observer.unobserve(entry.target);
              }
            }),
          { threshold: 0.5 },
        );
        rows.forEach((item) => {
          const node = card(item.product);
          node.dataset.id = item.product.id;
          node.querySelector("a").addEventListener("click", () => {
            track("RECO_CLICK", { productId: item.product.id, source });
            leave();
          });
          section.querySelector(".reco-results").append(node);
          observer.observe(node);
        });
      } catch (error) {
        status.textContent = error.message;
      }
    });
  const chat = document.getElementById("chat");
  const output = document.getElementById("chat-output");
  const chatStatus = document.getElementById("chat-status");
  let conversationId;
  let chatBusy = false;
  const addMessage = (text) => {
    const p = document.createElement("p");
    p.textContent = text;
    output.append(p);
    return p;
  };
  const history = document.getElementById("chat-history");
  const historyToggle = document.getElementById("chat-history-toggle");
  let historyVersion = 0;
  const hideHistory = () => {
    historyVersion++;
    if (history) history.hidden = true;
    historyToggle?.setAttribute("aria-expanded", "false");
  };
  async function loadHistory() {
    if (!history || history.hidden) return;
    const version = ++historyVersion;
    history.textContent = "Đang tải lịch sử trò chuyện…";
    try {
      const rows = await (
        await api("/api/chat/history?anonymousId=" + anonymousId)
      ).json();
      if (history.hidden || version !== historyVersion) return;
      history.replaceChildren();
      if (!rows.length) {
        const empty = document.createElement("p");
        empty.textContent = "Bạn chưa có cuộc trò chuyện nào.";
        history.append(empty);
      }
      rows.forEach((row) => {
        const button = document.createElement("button");
        button.type = "button";
        button.textContent =
          row.messages
            .find((message) => message.role === "USER")
            ?.text.slice(0, 70) || "Cuộc trò chuyện";
        button.addEventListener("click", () => {
          if (chatBusy) return;
          conversationId = row.conversationId;
          output.replaceChildren();
          row.messages.forEach((message) => addMessage(message.text));
          chatStatus.textContent = "";
          hideHistory();
          output.scrollTop = output.scrollHeight;
        });
        history.append(button);
      });
    } catch (error) {
      if (version === historyVersion && !history.hidden)
        history.textContent =
          "Không tải được lịch sử. Bạn có thể đóng rồi mở lại để thử lại.";
    }
  }
  historyToggle?.addEventListener("click", () => {
    if (!history) return;
    if (history.hidden) {
      history.hidden = false;
      historyToggle.setAttribute("aria-expanded", "true");
      loadHistory();
    } else hideHistory();
  });
  chat?.addEventListener("toggle", () => {
    if (chat.open) track("PAGE_VIEW", { source: "chat" });
    else hideHistory();
  });
  document.getElementById("chat-new")?.addEventListener("click", () => {
    if (!chatBusy) {
      conversationId = undefined;
      output.replaceChildren();
      chatStatus.textContent = "";
      hideHistory();
      document.getElementById("chat-message")?.focus();
    }
  });
  document
    .getElementById("chat-form")
    ?.addEventListener("submit", async (event) => {
      event.preventDefault();
      if (chatBusy) return;
      const input = document.getElementById("chat-message");
      const message = input.value.trim();
      if (!message) return;
      chatBusy = true;
      event.target.querySelector("button").disabled = true;
      input.value = "";
      addMessage(message);
      const answer = addMessage("");
      chatStatus.textContent = "Đang trả lời…";
      let done = false;
      try {
        const response = await api("/api/chat", {
          method: "POST",
          body: JSON.stringify({ message, conversationId, anonymousId }),
        });
        if (!response.body) throw new Error("Trình duyệt không hỗ trợ stream.");
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        async function consume(block) {
          let kind = "message";
          const data = [];
          block.split("\n").forEach((line) => {
            if (line.startsWith("event:")) kind = line.slice(6).trim();
            if (line.startsWith("data:")) data.push(line.slice(5).trimStart());
          });
          if (!data.length) return;
          const value = JSON.parse(data.join("\n"));
          if (kind === "meta") conversationId = value.conversationId;
          if (kind === "delta")
            answer.textContent = (
              answer.textContent + (value.text || "")
            ).slice(0, 24000);
          if (kind === "products" && Array.isArray(value.productIds)) {
            for (const id of [...new Set(value.productIds)]
              .filter(Number.isSafeInteger)
              .slice(0, 8)) {
              try {
                output.append(
                  card(await (await api("/api/products/" + id)).json()),
                );
              } catch {
                /* Sản phẩm ngừng bán không làm hỏng câu trả lời. */
              }
            }
          }
          if (kind === "order-draft" && value.draft) {
            const link = document.createElement("a");
            link.href = value.draft.id
              ? "/account/chat-orders/" + encodeURIComponent(value.draft.id)
              : "/account/chat-orders";
            link.textContent = "Xem dự thảo đơn hàng và xác nhận";
            link.className = "chat-order-link";
            output.append(link);
          }
          if (kind === "error")
            throw new Error(value.message || "Chat chưa hoàn tất.");
          if (kind === "done") done = true;
        }
        try {
          while (true) {
            const chunk = await reader.read();
            buffer += decoder.decode(chunk.value, { stream: !chunk.done });
            buffer = buffer.replace(/\r\n/g, "\n");
            if (buffer.length > 128000) throw new Error("Phản hồi quá dài.");
            let end;
            while ((end = buffer.indexOf("\n\n")) >= 0) {
              const block = buffer.slice(0, end);
              buffer = buffer.slice(end + 2);
              await consume(block);
            }
            if (chunk.done) break;
          }
        } finally {
          await reader.cancel();
        }
        if (!done)
          throw new Error("Kết nối bị ngắt. Bạn có thể gửi lại câu hỏi.");
        chatStatus.textContent = "";
        loadHistory();
      } catch (error) {
        chatStatus.textContent = error.message;
      } finally {
        chatBusy = false;
        event.target.querySelector("button").disabled = false;
      }
    });
})();
