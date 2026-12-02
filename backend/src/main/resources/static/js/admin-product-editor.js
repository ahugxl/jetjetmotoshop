document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("product-editor");
  if (!form) return;
  let uploads = 0;
  const submit = form.querySelector('button:not([type="button"])');
  const lines = (value) => value.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  const safeImage = (url) => /^(https?:\/\/|\/(?!\/))/.test(url);
  const syncBusy = () => { submit.disabled = uploads > 0; };

  function imageEditor(panel, field, limit, changed = () => {}) {
    const picker = panel.querySelector("[data-image-files]");
    const status = panel.querySelector("[data-image-status]");
    const previews = panel.querySelector("[data-image-previews]");
    function draw() {
      previews.replaceChildren();
      for (const url of lines(field.value)) {
        if (!safeImage(url)) continue;
        const figure = document.createElement("figure");
        const img = document.createElement("img");
        img.src = url; img.alt = "Ảnh sản phẩm"; img.loading = "lazy";
        const remove = document.createElement("button");
        remove.type = "button"; remove.className = "secondary"; remove.textContent = "Bỏ ảnh";
        remove.addEventListener("click", () => {
          field.value = lines(field.value).filter((value) => value !== url).join("\n");
          changed(); draw();
        });
        figure.append(img, remove); previews.append(figure);
      }
    }
    field.addEventListener("input", () => { draw(); changed(); });
    picker.addEventListener("change", async () => {
      const files = Array.from(picker.files || []);
      if (!files.length) return;
      status.textContent = "";
      const count = limit === 1 ? files.length : lines(field.value).length + files.length;
      if (count > limit || files.some((file) => !["image/png", "image/jpeg"].includes(file.type) || file.size > 8 * 1024 * 1024)) {
        status.textContent = `Chọn tối đa ${limit} ảnh PNG/JPEG, mỗi ảnh không quá 8 MB.`;
        picker.value = ""; return;
      }
      uploads++; syncBusy(); picker.disabled = true;
      try {
        for (let index = 0; index < files.length; index++) {
          status.textContent = `Đang tải ảnh ${index + 1}/${files.length} lên Cloudinary…`;
          const body = new FormData(); body.append("file", files[index]);
          const headers = {};
          const csrf = document.querySelector('meta[name="_csrf"]');
          const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
          if (csrf && csrfHeader) headers[csrfHeader.content] = csrf.content;
          const response = await fetch("/api/admin/media", {method: "POST", body, headers, credentials: "same-origin"});
          if (!(response.headers.get("content-type") || "").includes("json")) throw new Error("Phiên đăng nhập đã hết hạn. Đăng nhập lại rồi tải ảnh.");
          const result = await response.json();
          if (!response.ok) throw new Error(result.detail || result.message || result.title || "Không tải được ảnh lên Cloudinary.");
          if (!result.url || !result.url.startsWith("https://res.cloudinary.com/")) throw new Error("Cloudinary chưa trả về đường dẫn ảnh hợp lệ.");
          field.value = limit === 1 ? result.url : [...lines(field.value), result.url].join("\n");
          changed(); draw();
        }
        status.textContent = "Đã tải lên Cloudinary. Bấm Lưu sản phẩm để lưu thông tin.";
      } catch (error) {
        status.textContent = error.message || "Tải ảnh chưa thành công. Vui lòng thử lại.";
      } finally {
        uploads--; syncBusy(); picker.disabled = false; picker.value = "";
      }
    });
    draw();
  }
  for (const panel of form.querySelectorAll("[data-image-editor]")) {
    imageEditor(panel, form.elements.namedItem(panel.dataset.imageEditor), Number(panel.dataset.imageLimit));
  }

  const raw = form.elements.namedItem("colors");
  const rows = document.getElementById("product-color-rows");
  const existing = lines(raw.value).map((line) => line.split("|"));
  // Preserve malformed submitted input for correction instead of silently dropping it.
  if (existing.some((fields) => fields.length !== 6)) return;
  const colors = [];
  function syncColors() {
    raw.value = colors.map((color) => color.fields.map((field, index) => index === 4
      ? lines(field.value).join(",") : field.value.trim()).join("|")).join("\n");
  }
  function addColor(values = ["", "", "", "", "", "0"]) {
    const row = document.createElement("fieldset"); row.className = "color-editor-row";
    const legend = document.createElement("legend"); legend.textContent = "Thông tin màu";
    row.append(legend);
    const fields = [];
    const names = ["Tên màu (bắt buộc)", "Mã màu (bắt buộc)", "Mã màu hiển thị (không bắt buộc)", "URL ảnh màu", "Thư viện ảnh màu (mỗi dòng một URL)", "Tồn kho ban đầu (chỉ khi thêm sản phẩm)"];
    for (let index = 0; index < names.length; index++) {
      const label = document.createElement("label"); label.textContent = names[index];
      const field = document.createElement(index === 4 ? "textarea" : "input");
      if (index !== 4) field.type = index === 5 ? "number" : "text";
      field.value = index === 4 ? values[index].split(",").filter(Boolean).join("\n") : values[index];
      if (index < 2) field.required = true;
      if (index === 0) field.maxLength = 80;
      if (index === 1) { field.pattern = "[a-z0-9][a-z0-9_-]{0,39}"; field.maxLength = 40; }
      if (index === 2) { field.pattern = "#[0-9a-fA-F]{6}"; field.placeholder = "#cc2222"; }
      if (index === 3) field.maxLength = 1000;
      if (index === 5) { field.min = "0"; field.step = "1"; field.required = true; field.readOnly = Boolean(form.elements.namedItem("id").value); }
      field.addEventListener("input", () => {
        field.setCustomValidity(field.value.includes("|") ? "Không nhập dấu | trong thông tin màu." : ""); syncColors();
      });
      fields.push(field); label.append(field); row.append(label);
      if (index === 3 || index === 4) {
        const panel = document.createElement("div"); panel.className = "media-editor";
        const uploadLabel = document.createElement("label"); uploadLabel.textContent = index === 3 ? "Chọn ảnh màu từ máy" : "Thêm ảnh thư viện màu từ máy";
        const picker = document.createElement("input"); picker.type = "file"; picker.accept = "image/png,image/jpeg";
        picker.multiple = index === 4; picker.setAttribute("data-image-files", ""); uploadLabel.append(picker);
        const status = document.createElement("p"); status.setAttribute("data-image-status", ""); status.setAttribute("role", "status");
        const preview = document.createElement("div"); preview.className = "media-previews"; preview.setAttribute("data-image-previews", "");
        panel.append(uploadLabel, status, preview); row.append(panel);
        imageEditor(panel, field, index === 3 ? 1 : 20, syncColors);
      }
    }
    const color = {fields, row}; colors.push(color);
    const remove = document.createElement("button"); remove.type = "button"; remove.className = "secondary"; remove.textContent = "Bỏ màu khỏi trang giới thiệu";
    remove.addEventListener("click", () => {
      if (!window.confirm("Bỏ thông tin màu này? Phiên bản và tồn kho vẫn được quản lý riêng tại Hàng hóa / Nhập kho.")) return;
      colors.splice(colors.indexOf(color), 1); row.remove(); syncColors();
    });
    row.append(remove); rows.append(row); syncColors();
  }
  for (const values of existing) addColor(values);
  document.getElementById("product-color-editor").hidden = false;
  document.getElementById("raw-product-colors").hidden = true;
  document.getElementById("add-product-color").addEventListener("click", () => addColor());
  form.addEventListener("submit", (event) => {
    syncColors();
    if (uploads > 0) event.preventDefault();
  });
});
