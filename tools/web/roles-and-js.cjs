process.chdir(require("path").resolve(__dirname, "../.."));
const baseURL = process.env.E2E_BASE_URL || "http://localhost:8080";
const { chromium } = require("@playwright/test");
const fs = require("fs");
(async () => {
  const browser = await chromium.launch({ headless: true, channel: "chrome" });
  const results = [];
  const failures = [];
  const password = process.env.E2E_PASSWORD;
  if (!password)
    throw Error(
      "Set E2E_PASSWORD for existing demo accounts. Do not use production accounts.",
    );
  for (const role of ["customer1", "seller1", "admin1"]) {
    const context = await browser.newContext();
    const page = await context.newPage();
    page.on("pageerror", (e) => failures.push(e.message));
    await page.goto(baseURL + "/login");
    await page.locator("[name=username]").fill(role);
    await page.locator("[name=password]").fill(password);
    await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
    await page.waitForURL(role === "customer1" ? "**/cart" : "**/admin");
    await page.reload();
    if ((await page.locator('form[action="/logout"]').count()) !== 1)
      throw Error(role + " session reload failed");
    const admin = await page.goto(baseURL + "/admin");
    if (role === "customer1" && admin.status() !== 403)
      throw Error("customer admin not blocked");
    if (role !== "customer1" && admin.status() !== 200)
      throw Error(role + " admin failed " + admin.status());
    if (role === "seller1") {
      if (await page.locator('a[href="/admin/users"]').count())
        throw Error("Seller users menu visible");
    }
    if (role === "admin1") {
      if (!(await page.locator('a[href="/admin/users"]').count()))
        throw Error("Admin menu missing");
    }
    if (role !== "customer1") {
      for (const path of [
        "/admin/products",
        "/admin/products/new",
        "/admin/orders",
        "/admin/consultations",
        "/admin/articles",
        "/admin/users",
        "/admin/analytics",
      ]) {
        const r = await page.goto(baseURL + path);
        const expected =
          role === "seller1" &&
          ["/admin/users", "/admin/analytics"].includes(path)
            ? 403
            : 200;
        if (r.status() !== expected)
          throw Error(role + " " + path + " HTTP " + r.status());
      }
    }
    results.push({
      role,
      sessionReload: true,
      adminStatus: admin.status(),
      readOnlyRoleChecks: true,
    });
    await context.close();
  }
  const context = await browser.newContext();
  const page = await context.newPage();
  const calls = [];
  const events = [];
  page.on("pageerror", (e) => failures.push(e.message));
  await page.route(
    (url) => url.pathname.startsWith("/api/"),
    async (route) => {
      const req = route.request();
      const url = new URL(req.url());
      calls.push({ path: url.pathname, method: req.method() });
      if (url.pathname === "/api/track/events") {
        events.push(...JSON.parse(req.postData()).events);
        return route.fulfill({ json: { accepted: 1, ignored: 0 } });
      }
      if (url.pathname === "/api/track/consent")
        return route.fulfill({
          json: {
            anonymousId: JSON.parse(req.postData()).anonymousId,
            consent: JSON.parse(req.postData()).consent,
          },
        });
      if (url.pathname === "/api/recommendations")
        return route.fulfill({ json: [] });
      if (url.pathname === "/api/chat/history")
        return route.fulfill({ json: [] });
      if (url.pathname === "/api/chat")
        return route.fulfill({
          contentType: "text/event-stream",
          body: 'event: meta\ndata: {"conversationId":"11111111-1111-4111-8111-111111111111"}\n\nevent: delta\ndata: {"text":"Xin chào "}\n\nevent: delta\ndata: {"text":"MotoShop"}\n\nevent: products\ndata: {"productIds":[1]}\n\nevent: done\ndata: {}\n\n',
        });
      if (url.pathname === "/api/products/1")
        return route.fulfill({
          json: {
            id: 1,
            name: "Xe minh họa <script>",
            slug: "xe-demo",
            price: 100,
            thumbnailUrl: "/art/colors/scooter-red-main.svg",
          },
        });
      return route.fulfill({ json: {} });
    },
  );
  await page.goto(baseURL + "/");
  await page.locator("#consent-yes").click();
  await page.waitForFunction(
    () =>
      document.querySelector("#consent-status").textContent ===
      "Đã bật theo dõi.",
  );
  await page.locator("#chat summary").click();
  await page.locator("#chat-message").fill("Tư vấn xe");
  await page.locator("#chat-form button").first().click();
  await page.waitForFunction(() =>
    document
      .querySelector("#chat-output")
      .textContent.includes("Xin chào MotoShop"),
  );
  await page.locator("#chat-output a").waitFor();
  if (await page.locator("#chat-output script").count())
    throw Error("Unescaped chat product");
  results.push({ check: "mock SSE deltas and product card", passed: true });
  await page.locator("#consent-no").click();
  await page.waitForFunction(
    () =>
      document.querySelector("#consent-status").textContent ===
      "Đã tắt theo dõi.",
  );
  const before = events.length;
  await page.goto(baseURL + "/products/1");
  await page.goto(baseURL + "/");
  await page.waitForTimeout(200);
  if (events.length !== before) throw Error("Events after consent disabled");
  results.push({ check: "consent off no event requests", passed: true });
  await page.route("**/api/chat", (route) =>
    route.fulfill({ status: 429, json: { message: "limit" } }),
  );
  await page.locator("#chat summary").click();
  await page.locator("#chat-message").fill("Test 429");
  await page.locator("#chat-form button").first().click();
  await page.waitForFunction(() =>
    document.querySelector("#chat-status").textContent.includes("Quá nhiều"),
  );
  results.push({ check: "chat 429 shown", passed: true });
  await context.close();
  await browser.close();
  const report = {
    results,
    pageErrors: failures,
    scope:
      "Role pages use live cloud read-only; chat/tracking intercepted, no model or cloud tracking writes",
  };
  fs.writeFileSync(
    ".cache/thymeleaf-roles-js.json",
    JSON.stringify(report, null, 2),
  );
  console.log(JSON.stringify(report, null, 2));
  if (failures.length) process.exit(1);
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
