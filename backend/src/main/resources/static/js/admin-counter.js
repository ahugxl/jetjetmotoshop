document.addEventListener("DOMContentLoaded", () => {
  const picker = document.getElementById("counter-catalog"),
    body = document.getElementById("counter-lines"),
    form = document.getElementById("counter-sale");
  const selected = new Map(),
    variants = window.counterCatalog || [],
    vehicles = window.counterVehicles || [],
    money = (n) =>
      new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 }).format(n) +
      " ₫";
  const field = (name, value, type = "hidden") => {
    const input = document.createElement("input");
    input.type = type;
    input.name = name;
    input.value = value;
    input.setAttribute("form", "counter-sale");
    return input;
  };
  let previewVersion=0;
  async function refreshPayable(){
    const version=++previewVersion;
    const cash=form.elements.cashReceived;
    const submit=document.getElementById('counter-submit');
    submit.disabled=true;
    if(selected.size===0){cash.value='0';document.getElementById('counter-total').textContent='Chưa chọn hàng.';return;}
    document.getElementById('counter-total').textContent='Đang tính tiền và khuyến mãi…';
    try{
      const headers={'Content-Type':'application/json'};
      headers[document.querySelector('meta[name="_csrf_header"]').content]=document.querySelector('meta[name="_csrf"]').content;
      const lines=Array.from(selected.values(),item=>({productId:item.variant.product_id,variantId:item.variant.id,quantity:item.quantity}));
      const response=await fetch('/admin/business/counter/preview',{method:'POST',headers,body:JSON.stringify(lines)});
      if(!response.headers.get('content-type')?.includes('application/json'))throw new Error('Không lấy được giá. Hãy tải lại trang hoặc đăng nhập lại.');
      const data=await response.json();
      if(version!==previewVersion)return;
      if(!response.ok)throw new Error(data.message||'Không tính được số tiền. Hãy kiểm tra lại hàng đã chọn.');
      cash.value=String(data.total);
      cash.max=String(data.total);
      document.getElementById('counter-total').textContent='Tổng phải thu (đã tính khuyến mãi): '+money(data.total);
      submit.disabled=false;
    }catch(error){
      if(version===previewVersion){cash.value='0';document.getElementById('counter-total').textContent=error.message;}
    }
  }
  function draw() {
    body.replaceChildren();
    let index = 0;
    for (const [id, item] of selected) {
      const v = item.variant,
        tr = document.createElement("tr"),
        name = document.createElement("td");
      name.textContent =
        v.product_name + " · " + v.name + " · " + (v.color_name || "");
      name.append(
        field(`lines[${index}].productId`, v.product_id),
        field(`lines[${index}].variantId`, v.id),
      );
      tr.append(name);
      const quantityCell = document.createElement("td"),
        quantity = field(`lines[${index}].quantity`, item.quantity, "number");
      quantity.min = "1";
      quantity.max = String(Math.min(99, v.stock_quantity));
      quantity.required = true;
      quantity.addEventListener("change", () => {
        item.quantity = Number(quantity.value);
        draw();
      });
      quantityCell.append(quantity);
      tr.append(quantityCell);
      const serialCell = document.createElement("td");
      if (v.product_type === "MOTORBIKE") {
        const list = document.createElement("select");
        list.multiple = true;
        list.size = 3;
        list.required = true;
        list.name = `lines[${index}].vehicleIds`;
        list.setAttribute("form", "counter-sale");
        list.setAttribute("aria-label", "Chọn số khung của " + v.product_name);
        for (const unit of vehicles.filter(
          (x) => Number(x.variant_id) === Number(v.id),
        )) {
          const option = document.createElement("option");
          option.value = unit.id;
          option.textContent = unit.chassis_number + " · " + unit.engine_number;
          option.selected = item.units.includes(String(unit.id));
          list.append(option);
        }
        list.addEventListener("change", () => {
          item.units = Array.from(list.selectedOptions, (o) => o.value);
        });
        serialCell.append(list);
        const help = document.createElement("small");
        help.textContent =
          "Chọn " + item.quantity + " xe. Giữ Ctrl để chọn nhiều.";
        serialCell.append(help);
      } else serialCell.textContent = "Phụ kiện không cần số khung";
      tr.append(serialCell);
      const price = document.createElement("td");
      price.className = "number";
      price.textContent = money(v.price * item.quantity);
      tr.append(price);
      const action = document.createElement("td"),
        remove = document.createElement("button");
      remove.type = "button";
      remove.className = "danger";
      remove.textContent = "Bỏ dòng";
      remove.addEventListener("click", () => {
        selected.delete(id);
        draw();
      });
      action.append(remove);
      tr.append(action);
      body.append(tr);
      index++;
    }
    document.getElementById("counter-empty").hidden = selected.size > 0;
    document.getElementById("counter-submit").disabled = true;
    refreshPayable();
  }
  document.getElementById("counter-add").addEventListener("click", () => {
    for (const option of picker.selectedOptions) {
      const v = variants.find((x) => Number(x.id) === Number(option.value));
      if (v && !selected.has(String(v.id)))
        selected.set(String(v.id), { variant: v, quantity: 1, units: [] });
    }
    draw();
  });
  document
    .getElementById("counter-search")
    .addEventListener("input", (event) => {
      const term = event.target.value.toLocaleLowerCase("vi");
      for (const option of picker.options) {
        option.hidden = !option.textContent
          .toLocaleLowerCase("vi")
          .includes(term);
        if (option.hidden) option.selected = false;
      }
    });
  document
    .getElementById("counter-customer")
    .addEventListener("change", (event) => {
      const option = event.target.selectedOptions[0];
      if (option.value) {
        form.elements.customerName.value = option.dataset.name;
        form.elements.phone.value = option.dataset.phone;
      }
    });
  form.addEventListener("submit", (event) => {
    for (const item of selected.values())
      if (
        item.variant.product_type === "MOTORBIKE" &&
        item.units.length !== item.quantity
      ) {
        event.preventDefault();
        alert(
          "Chọn đúng " +
            item.quantity +
            " số khung cho " +
            item.variant.product_name,
        );
        return;
      }
  });
  draw();
});
