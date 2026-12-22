import os
from playwright.sync_api import sync_playwright, expect

with sync_playwright() as engine:
    browser = engine.chromium.launch()
    page = browser.new_page()
    page.goto("http://localhost:8080/login")
    page.locator("[name=username]").fill("peer")
    page.locator("[name=password]").fill(os.environ["DEMO_PASSWORD"])
    page.locator("button[type=submit]").click()
    expect(page.locator("#events article")).to_have_count(2)
    page.locator("#club").fill("ART")
    page.get_by_text("Search", exact=True).click()
    expect(page.locator("#events article")).to_have_count(1)
    page.get_by_text("Reserve", exact=True).click()
    expect(page.locator("#mine")).to_contain_text("Active")
    page.get_by_text("Cancel", exact=True).click()
    expect(page.locator("#mine")).to_contain_text("Cancelled")
    browser.close()
