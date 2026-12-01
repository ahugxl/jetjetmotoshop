(() => {
  "use strict";
  const menu = document.getElementById("menu-toggle");
  menu?.addEventListener("click", () => {
    const open = document.getElementById("main-menu").classList.toggle("open");
    menu.setAttribute("aria-expanded", String(open));
  });
  document.querySelectorAll(".main-nav a,.admin-sidebar nav a").forEach((a) => {
    if (a.pathname === location.pathname) a.classList.add("active");
  });
  const consent = document.getElementById("consent");
  try {
    if (localStorage.getItem("motoshop.consent") !== null)
      consent?.classList.add("hidden");
  } catch {}
  ["consent-yes", "consent-no"].forEach((id) =>
    document
      .getElementById(id)
      ?.addEventListener("click", () => consent?.classList.add("hidden")),
  );
  const receive = document.querySelector("[name=fulfillmentMethod]");
  const pickup = document.querySelector("[name=pickupLocal]");
  function fulfillment() {
    if (!receive) return;
    const chosen = receive.value === "PICKUP";
    document
      .querySelectorAll("[data-pickup-fields]")
      .forEach((e) => (e.hidden = !chosen));
    if (pickup) {
      pickup.required = chosen;
      pickup.disabled = !chosen;
    }
    document
      .querySelectorAll("[data-delivery-fields]")
      .forEach((e) => (e.hidden = chosen));
    document
      .querySelectorAll("[data-delivery-required]")
      .forEach((e) => (e.required = !chosen));
  }
  receive?.addEventListener("change", fulfillment);
  fulfillment();
  const address = document.getElementById("saved-address");
  address?.addEventListener("change", () => {
    const option = address.selectedOptions[0];
    for (const [field, key] of [
      ["customerName", "name"],
      ["phone", "phone"],
      ["address", "address"],
    ]) {
      const input = document.querySelector('[name="' + field + '"]');
      if (option.dataset[key] && input) input.value = option.dataset[key];
    }
  });
  // Avoid losing the chosen color/variant when reloading the server-rendered product.
  document
    .querySelectorAll(".colors button")
    .forEach((button) =>
      button.addEventListener("click", () =>
        sessionStorage.setItem(
          "motoshop.productScroll",
          String(window.scrollY),
        ),
      ),
    );
  try {
    const scroll = sessionStorage.getItem("motoshop.productScroll");
    if (scroll && document.getElementById("product")) {
      window.scrollTo(0, Number(scroll));
      sessionStorage.removeItem("motoshop.productScroll");
    }
  } catch {}
  document.querySelectorAll("[data-confirm]").forEach((form) =>
    form.addEventListener("submit", (e) => {
      if (!confirm(form.dataset.confirm)) e.preventDefault();
    }),
  );
})();
