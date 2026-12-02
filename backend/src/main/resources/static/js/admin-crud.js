document.addEventListener("DOMContentLoaded", () => {
  document.addEventListener("click", (event) => {
    const opener = event.target.closest("[data-open]");
    if (opener) {
      const dialog = document.getElementById(opener.dataset.open);
      if (dialog) {
        event.preventDefault();
        dialog.showModal();
      }
    }
    const closer = event.target.closest("[data-close]");
    if (closer) closer.closest("dialog")?.close();
  });
  document.querySelectorAll("dialog").forEach((dialog) =>
    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) {
        const b = dialog.getBoundingClientRect();
        if (
          event.clientX < b.left ||
          event.clientX > b.right ||
          event.clientY < b.top ||
          event.clientY > b.bottom
        )
          dialog.close();
      }
    }),
  );
  document.querySelectorAll("form label").forEach((label) => {
    const input = label.querySelector(
      "input:not([type=hidden]):not([type=checkbox]),select,textarea",
    );
    if (!input || label.closest(".crud-toolbar,.report-filter")) return;
    if (!label.querySelector("small")) {
      const help = document.createElement("small");
      help.textContent =
        input.tagName === "SELECT"
          ? "Chọn một giá trị trong danh sách."
          : input.type === "number"
            ? "Nhập số" + (input.min !== "" ? " từ " + input.min : "") + "."
            : input.type === "datetime-local"
              ? "Chọn ngày và giờ Việt Nam."
              : input.type === "date"
                ? "Chọn ngày cần xem."
                : {
                    customerName: "Họ tên người mua hoặc người nhận hàng.",
                    phone: "Ví dụ: 0901234567.",
                    note: "Ghi chú thêm về yêu cầu hoặc thông tin nhận hàng.",
                    reason: "Nêu rõ căn cứ để cửa hàng kiểm tra lại.",
                  }[input.name] ||
                  (input.required
                    ? "Điền thông tin này trước khi lưu."
                    : "Có thể để trống nếu không có thông tin bổ sung.");
      label.append(help);
    }

    const badge = document.createElement("span");
    badge.className = "field-requirement";
    badge.textContent = input.required ? "Bắt buộc" : "Không bắt buộc";
    label.append(badge);
  });
  document.querySelectorAll("[data-local-search]").forEach((input) =>
    input.addEventListener("input", () => {
      const term = input.value.trim().toLocaleLowerCase("vi");
      document.querySelectorAll(input.dataset.localSearch).forEach((row) => {
        row.hidden = !row.textContent.toLocaleLowerCase("vi").includes(term);
      });
    }),
  );
  document.querySelectorAll('[data-auto-submit]').forEach(input => {
    input.addEventListener('change', () => input.form?.requestSubmit());
  });
  const receipt = document.querySelector("#new-receipt form");
  if (receipt) {
    const variant = receipt.querySelector("[name=variantId]"),
      serials = receipt.querySelector("[name=serials]");
    const update = () => {
      serials.required =
        variant.selectedOptions[0]?.dataset.type === "MOTORBIKE";
      const badge = serials
        .closest("label")
        .querySelector(".field-requirement");
      if (badge)
        badge.textContent = serials.required ? "Bắt buộc" : "Không bắt buộc";
    };
    variant.addEventListener("change", update);
    update();
  }
  // Persisted values remain numeric; display amounts as Vietnamese đồng.
  document.querySelectorAll("input[type=number]").forEach((input) => {
    if (["price","unitPrice","unitCost","cost","amount","cashReceived"].includes(input.name)) {
      input.step="1";
      if(input.min!=="" && Number(input.min)>0)input.min=String(Math.ceil(Number(input.min)));
    }
    if (input.value && Number(input.value) % 1 === 0)
      input.value = String(Number(input.value));
  });
});
