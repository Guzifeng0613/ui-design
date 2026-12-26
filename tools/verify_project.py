"""Check XML and packaging assumptions without assembling or installing an Android app."""
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET
from zipfile import ZipFile

base = Path(__file__).resolve().parents[1]
app = base / "app"
main = app / "src/main"
sdk = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(".check/platform.zip")
ns = "{http://schemas.android.com/apk/res/android}"
manifest = ET.parse(main / "AndroidManifest.xml").getroot()
application = manifest.find("application")
activity = application.find("activity")
gradle = (app / "build.gradle.kts").read_text(encoding="utf-8")
for key, value in {"minSdk": 34, "compileSdk": 37, "targetSdk": 37}.items():
    assert re.search(rf"\b{key}\s*=\s*{value}\b", gradle)
package = re.search(r'namespace\s*=\s*"([^"]+)"', gradle).group(1)
src = main / "java" / package.replace(".", "/")
assert (src / (activity.get(ns+"name").strip(".") + ".java")).exists()
assert activity.get(ns+"exported") == "true"
assert application.get(ns+"enableOnBackInvokedCallback") == "true"
assert application.get(ns+"allowBackup") == "false"
assert activity.get(ns+"screenOrientation") is None
assert {p.get(ns+"name") for p in manifest.findall("uses-permission")} == {
    "com.oplus.ipemanager.permission.receiver.DOUBLE_CLICK"}
assert "android.intent.action.MAIN" in {v.get(ns+"name") for v in activity.iter("action")}
assert "android.intent.category.LAUNCHER" in {v.get(ns+"name") for v in activity.iter("category")}
resources = set()
refs, attrs, themes = set(), set(), set()
for xml in main.rglob("*.xml"):
    root = ET.parse(xml).getroot()
    if root.tag == "resources":
        for item in root:
            resources.add("@"+item.tag+"/"+item.get("name"))
            if item.tag == "style":
                themes.add(item.get("parent").split("/")[-1])
                attrs.update(i.get("name").split(":")[-1] for i in item)
    elif xml.name != "AndroidManifest.xml":
        resources.add("@" + xml.parent.name + "/" + xml.stem)
    for item in root.iter():
        attrs.update(k[len(ns):] for k in item.keys() if k.startswith(ns))
        refs.update(v for v in list(item.attrib.values())+[item.text or ""] if v.startswith("@") and not v.startswith("@android:"))
assert refs <= resources, refs-resources
if sdk.is_file():
    with ZipFile(sdk) as z:
        xml = next(n for n in z.namelist() if n.endswith("/data/res/values/public-final.xml"))
        symbols = ET.fromstring(z.read(xml))
        for kind, required in (("attr", attrs), ("style", themes)):
            available = {n.get("name") for n in symbols.iter() if n.get("type")==kind}
            assert not (required-available), (kind, required-available)
        print("PASS platform XML symbols", len(attrs), "attributes,", len(themes), "themes")
with ZipFile(base / "gradle/wrapper/gradle-wrapper.jar") as z:
    assert "org/gradle/wrapper/GradleWrapperMain.class" in z.namelist()
    assert z.testzip() is None
assert "9.4.1-bin.zip" in (base / "gradle/wrapper/gradle-wrapper.properties").read_text()
example = json.loads((main / "assets/example.json").read_text(encoding="utf-8"))
assert example == json.loads((base / "examples/design.json").read_text(encoding="utf-8"))
assert (main / "assets/preview.html").read_text(encoding="utf-8").count("<!--FRAMEPAD_DATA-->") == 1
print("PASS manifest, local resources, Gradle configuration, example and asset references")
