"""Offline interaction checks for the ZIP actually written by Exchange.java."""
from pathlib import Path
from playwright.sync_api import sync_playwright, expect
import json
import zipfile
import sys

root = Path(__file__).resolve().parents[1]
out = root / ".check"
demo = root / "examples"
expect.set_options(timeout=3500)


def at(page, id):
    return page.locator("#stage [data-id='" + id + "']")


def drag(page, start, end):
    page.mouse.move(*start)
    page.mouse.down()
    page.mouse.move(*end, steps=6)
    page.mouse.up()


def check(browser, name):
    offline = browser.new_context(viewport={"width": 1344, "height": 920}, offline=name != 'webkit',
                                  reduced_motion="reduce", has_touch=True)
    # WebKit on Windows blocks file: in Playwright's offline mode. Abort all network
    # requests explicitly there and keep the assertion that none were attempted.
    if name == "webkit":
        offline.route("http://**/*", lambda route: route.abort())
        offline.route("https://**/*", lambda route: route.abort())
    page = offline.new_page()
    page.set_default_timeout(8000)
    page.set_default_navigation_timeout(25000)
    errors, external = [], []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("request", lambda req: external.append(req.url) if not req.url.startswith('file:') else None)
    page.goto((out / "preview/index.html").as_uri())
    expect(page.locator("#title")).to_have_text("沿途 · 城市漫游")
    expect(page.locator("#stage .box")).to_have_count(26)
    assert page.locator("#design").evaluate("e => JSON.parse(e.textContent)") == json.loads(
        (demo / "design.json").read_text(encoding="utf8"))
    if name == "chromium":
        page.screenshot(path=str(out / "preview.png"))
    at(page, "detail").hover()
    expect(page.locator("#tooltip")).to_have_text("查看途经地点和步行时间")
    at(page, "detail").click()
    expect(at(page, "return")).to_be_visible()
    at(page, "return").click()
    at(page, "heroLink").click()
    expect(at(page, "distance")).to_be_visible()
    page.locator("#back").click()
    at(page, "save").tap()
    expect(page.locator(".dialog")).to_be_visible()
    at(page, "confirm").tap()
    expect(page.locator(".dialog")).to_have_count(0)
    at(page, "save").press("Enter")
    expect(page.locator(".dialog")).to_be_visible()
    page.keyboard.press("Escape")
    at(page, "save").click()
    page.locator("#mask").click(position={"x": 3, "y": 4})
    expect(page.locator("#mask")).to_have_count(0)
    r = page.locator("#stage").bounding_box()
    x, y = r["x"], r["y"]
    w, h = r["width"], r["height"]
    motions = [
        ("LEFT", "cities", "city", (x + 5, y+h/2), (x+150, y+h/2)),
        ("TOP", "search", "query", (x + w/2, y+6), (x+w/2, y+118)),
        ("RIGHT", "saved", "bookmarks", (x+w-5, y+h/2), (x+w-120, y+h/2)),
        ("BOTTOM", "filters", "filter", (x+w/2, y+h-5), (x+w/2, y+h-135)),
    ]
    for side, target, button, start, end in motions:
        at(page, button).click()
        layer = page.locator(".panel")
        expect(layer).to_have_attribute("data-edge", side)
        expect(layer).to_have_attribute("data-page-id", target)
        page.keyboard.press("Escape")
        drag(page, start, end)
        expect(layer).to_have_attribute("data-edge", side)
        drag(page, end, start)
        expect(layer).to_have_count(0)
    drag(page, (x+w*.5, y+h*.5), (x+w*.7, y+h*.5))
    expect(page.locator(".panel")).to_have_count(0)
    page.locator("#inspect").click()
    expect(page.locator("#notes")).to_contain_text("图片焦点")
    expect(at(page, "spot")).to_be_visible()
    page.locator("#inspect").click()
    expect(at(page, "spot")).to_be_hidden()
    # Long press on a clickable frame must suppress the click, including a physical touch pointer.
    target = at(page, "detail").bounding_box()
    cx, cy = target["x"]+target["width"]/2, target["y"]+target["height"]/2
    if name == "chromium":
        cdp = offline.new_cdp_session(page)
        def touch(kind, points):
            cdp.send("Input.dispatchTouchEvent", {"type":kind,"touchPoints":points})
        touch("touchStart", [{"x":cx, "y":cy}])
        expect(page.locator("#tooltip")).to_be_visible()
        touch("touchEnd", [])
        expect(at(page, "detail")).to_be_visible()
        touch("touchStart", [{"x":x+5,"y":y+h/2}])
        touch("touchMove", [{"x":x+144,"y":y+h/2}])
        touch("touchEnd", [])
        expect(page.locator(".panel")).to_have_attribute("data-edge", "LEFT")
        page.keyboard.press("Escape")
    page.select_option("#size", "1280x800")
    for key, attr, value in [("detail","x",790),("avatar","y",18),("separator","width",1280)]:
        assert abs(float(at(page,key).get_attribute("data-"+attr))-value)<0.01, (key,attr)
    page.select_option("#size", "390x844")
    assert abs(float(at(page,"detail").get_attribute("data-width"))-208*390/1024)<.01
    boxes = [at(page, key).bounding_box() for key in ("wordmark", "city", "query", "bookmarks", "avatar")]
    for left, right in zip(boxes, boxes[1:]):
        assert left["x"] + left["width"] <= right["x"] + 0.1, "overlapping phone controls"
    if name == "chromium":
        page.screenshot(path=str(out / "phone.png"))
    page.select_option("#size","auto")
    page.set_viewport_size({"width": 400, "height": 860})
    expect(page.locator("#stage .frame")).to_have_attribute("data-width","376")
    at(page,"save").click()
    expect(page.locator(".dialog")).to_be_visible()
    at(page,"cancel").click()
    page.set_viewport_size({"width": 1100, "height": 740})
    expect(page.locator("#stage .frame")).to_have_attribute("data-width","1044")
    page.select_option("#size","design")
    expect(at(page,"detail")).to_have_attribute("data-x","632")
    page.goto((out/"injection.html").as_uri())
    expect(page.locator("#title")).to_contain_text("window.INJECTED")
    assert page.evaluate("window.INJECTED === undefined")
    assert not errors and not external, (errors,external)
    print("PASS",name,"offline archive, navigation, overlays, edge gestures, hints, layout, safe text")
    offline.close()


with zipfile.ZipFile(demo / "FramePad-demo.zip") as z:
    assert sorted(z.namelist()) == ["design.json","index.html"] and z.testzip() is None
    assert z.read("design.json") == (demo / "design.json").read_bytes()
    assert z.read("index.html") == (demo / "index.html").read_bytes()
    (out / "preview").mkdir(exist_ok=True)
    # Prove that index.html is usable without the companion JSON file.
    (out / "preview/index.html").write_bytes(z.read("index.html"))
with sync_playwright() as pw:
    for name in (sys.argv[1:] or ["chromium"]):
        browser = getattr(pw,name).launch(headless=True)
        try:
            check(browser,name)
        finally:
            browser.close()
