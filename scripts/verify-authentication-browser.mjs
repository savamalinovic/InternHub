/** Requires Playwright and its Chromium browser; see README for the optional setup. */
import assert from 'node:assert/strict';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE_PATH || 'playwright');
const browser = await chromium.launch({ headless: true, channel: 'chromium' });
try {
  for (const [origin, user, route] of [
    ['http://localhost:4200', 'student.demo', '/dashboard'],
    ['http://localhost:8081/faculty', 'faculty.demo', '/home'],
    ['http://localhost:8081/company', 'company.demo', '/home']
  ]) {
    const context = await browser.newContext({ viewport: { width: 390, height: 844 } });
    const page = await context.newPage();
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto(origin + route);
    await page.waitForURL(/\/login/);
    await page.locator('#username').fill(user);
    await page.locator('#password').fill('incorrect');
    await page.getByRole('button', { name: 'Sign in' }).click();
    await page.getByRole('alert').waitFor();
    assert(page.url().includes('/login'));
    await page.locator('#password').fill('InternHub123!');
    await page.getByRole('button', { name: 'Sign in' }).click();
    await page.waitForURL(url => url.pathname.endsWith(route));
    await page.getByRole('heading', { name: new RegExp(user) }).waitFor();
    await page.reload();
    await page.getByRole('heading', { name: new RegExp(user) }).waitFor();
    if (process.env.SCREENSHOT_DIR) await page.screenshot({ path: `${process.env.SCREENSHOT_DIR}/${user}.png`, fullPage: true });
    const cookies = await context.cookies();
    assert(cookies.some(cookie => cookie.httpOnly && cookie.sameSite === 'Lax'));
    assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), 'Mobile page overflows');
    await page.getByRole('button', { name: 'Sign out' }).click();
    await page.waitForURL(/\/login/);
    await page.goto(origin + route);
    await page.waitForURL(/\/login/);
    assert.deepEqual(errors, [], 'Browser runtime errors');
    await context.close();
  }
  console.log('PASS: all three portals redirect guests, reject bad credentials, sign in, survive reload, sign out and fit a mobile viewport.');
} finally {
  await browser.close();
}
