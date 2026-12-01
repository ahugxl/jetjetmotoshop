process.chdir(require("path").resolve(__dirname, "../.."));
const baseURL = process.env.E2E_BASE_URL || "http://localhost:8080";
const { chromium } = require("@playwright/test");
const fs = require("fs");
(async () => {
  const browser = await chromium.launch({ headless: true, channel: "chrome" });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
  });
  const page = await context.newPage();
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  const results = [];
  for (const path of [
    "/",
    "/products",
    "/motorcycles",
    "/accessories",
    "/search?q=Honda",
    "/about",
    "/contact",
    "/news",
    "/policies",
    "/login",
    "/register",
    "/cart",
  ]) {
    const response = await page.goto(baseURL + path);
    await page.waitForTimeout(250);
    results.push({
      path,
      status: response.status(),
      heading: await page.locator("h1").first().textContent(),
    });
    if (response.status() !== 200)
      throw Error(path + " HTTP " + response.status());
  }
  await page.goto(baseURL + "/");
  await page.waitForFunction(
    () =>
      [...document.querySelectorAll(".reco-status")].every(
        (n) => !n.textContent.includes("Đang tải"),
      ),
    { timeout: 20000 },
  );
  await page.screenshot({
    path: "docs/screenshots/thymeleaf-desktop.png",
    fullPage: true,
  });
  const response = await context.request.get(
    baseURL + "/api/products?size=100",
  );
  const products = (await response.json()).content;
  const product = products.find((p) => p.colors.length >= 2);
  if (!product) throw Error("No live product with >=2 colors");
  await page.goto(
    baseURL + "/products/" + product.slug + "?mau=" + product.colors[1].code,
  );
  if (
    (await page
      .locator(".colors button[aria-pressed=true]")
      .getAttribute("value")) !== product.colors[1].code
  )
    throw Error("Selected color incorrect");
  await page.getByRole("button", { name: "Thêm vào giỏ / đặt cọc" }).click();
  await page.waitForURL("**/cart");
  if (
    !(await page.locator("main").innerText()).includes(product.colors[1].name)
  )
    throw Error("Guest cart lost color");
  results.push({ check: "guest cart selected color", passed: true });
  await page.goto(
    baseURL + "/products/" + product.slug + "?mau=" + product.colors[0].code,
  );
  await page.getByRole("button", { name: "Thêm vào giỏ / đặt cọc" }).click();
  await page.waitForURL("**/cart");
  if ((await page.locator("tbody tr").count()) !== 2)
    throw Error("Two colors not separate");
  results.push({ check: "two guest cart lines by color", passed: true });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto(
    baseURL + "/products/" + product.slug + "?mau=" + product.colors[0].code,
  );
  await page.waitForFunction(
    () =>
      [...document.querySelectorAll(".reco-status")].every(
        (n) => !n.textContent.includes("Đang tải"),
      ),
    { timeout: 20000 },
  );
  await page.screenshot({
    path: "docs/screenshots/thymeleaf-mobile.png",
    fullPage: true,
  });
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > innerWidth,
  );
  if (overflow) throw Error("Mobile overflow");
  results.push({ check: "mobile no overflow", passed: true });
  await page.goto(baseURL + "/admin");
  if (!page.url().endsWith("/login"))
    throw Error("Guest admin did not redirect");
  results.push({ check: "guest admin redirects login", passed: true });
  const report = { results, pageErrors: errors };
  fs.writeFileSync(
    ".cache/thymeleaf-browser.json",
    JSON.stringify(report, null, 2),
  );
  console.log(JSON.stringify(report, null, 2));
  await browser.close();
  if (errors.length) process.exit(1);
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
