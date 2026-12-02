document.addEventListener("DOMContentLoaded", () => {
  for (const form of document.querySelectorAll("[data-review-form]")) {
    const picker = form.querySelector('input[name="files"]');
    const previews = form.querySelector("[data-review-photo-previews]");
    const status = form.querySelector("[data-review-photo-status]");
    let urls = [];
    picker.addEventListener("change", () => {
      for (const url of urls) URL.revokeObjectURL(url);
      urls = []; previews.replaceChildren(); status.textContent = ""; picker.setCustomValidity("");
      const files = Array.from(picker.files || []);
      const existing = Number(form.dataset.existingPhotos || 0);
      if (existing + files.length > 5 || files.some((file) => !["image/png", "image/jpeg"].includes(file.type) || file.size > 8 * 1024 * 1024)) {
        const message = `Tối đa 5 ảnh gồm ${existing} ảnh đã lưu; chọn PNG/JPEG, mỗi ảnh tối đa 8 MB.`;
        picker.setCustomValidity(message); status.textContent = message; return;
      }
      for (const file of files) {
        const image = document.createElement("img");
        const url = URL.createObjectURL(file); urls.push(url);
        image.src = url; image.alt = "Ảnh đánh giá đã chọn"; image.width = 96; image.height = 96;
        previews.append(image);
      }
      if (files.length) status.textContent = "Ảnh sẽ được tải lên Cloudinary khi gửi đánh giá thành công.";
    });
  }
});
