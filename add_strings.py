import io, re, sys

EN = """
    <!-- ===== Juzoor 4.5.0 : navigation bar ===== -->
    <string name="nav_home">Home</string>
    <string name="nav_tools">Tools</string>
    <string name="nav_logcat">Logcat</string>
    <string name="nav_settings">Settings</string>
    <string name="log_nav_open">Navigation: opening %1$s</string>

    <!-- ===== Juzoor 4.5.0 : free tools ===== -->
    <string name="free_tools_title">Free tools</string>
    <string name="free_tools_desc">Six offline utilities available on every tier, no license required.</string>
    <string name="free_section_title">Free (Trial) toolkit</string>
    <string name="free_section_desc">Read-only analysis helpers that never leave the device.</string>
    <string name="free_open">Open</string>
    <string name="free_pick">Choose file</string>
    <string name="free_run">Run</string>
    <string name="free_idle">Choose a file, then run the tool.</string>
    <string name="free_running">Working…</string>
    <string name="free_result">Result</string>
    <string name="free_hex_title">Basic hex viewer</string>
    <string name="free_hex_desc">Read-only 16-byte hex dump of any file up to 1 MB.</string>
    <string name="free_hex_limit">Trial limit: the first 1 MB is shown.</string>
    <string name="free_hash_title">Hash calculator</string>
    <string name="free_hash_desc">MD5, SHA-1 and SHA-256 of a file, computed locally.</string>
    <string name="free_apk_title">APK info viewer</string>
    <string name="free_apk_desc">Package name, version, permissions and launcher icon.</string>
    <string name="free_apk_none">This file is not a readable APK archive.</string>
    <string name="free_apk_icon">Launcher icon saved to %1$s</string>
    <string name="free_log_title">Quick log search</string>
    <string name="free_log_desc">Filter the live in-app log by any keyword.</string>
    <string name="free_search_hint">Search the live log…</string>
    <string name="free_search_none">No matching entries.</string>
    <string name="free_search_count">%1$d matching entries.</string>
    <string name="free_image_title">Basic image viewer</string>
    <string name="free_image_desc">Dimensions, format and a scaled preview of any image.</string>
    <string name="free_image_none">This file is not a readable image.</string>
    <string name="free_image_info">%1$d × %2$d px · %3$s · %4$s</string>
    <string name="free_theme_title">Theme switcher</string>
    <string name="free_theme_desc">Flip between the dark and light Material 3 palettes.</string>
    <string name="free_theme_now_dark">Dark palette applied.</string>
    <string name="free_theme_now_light">Light palette applied.</string>

    <!-- ===== Juzoor 4.5.0 : premium reversing suite ===== -->
    <string name="pro_section_title">Premium reversing suite</string>
    <string name="pro_section_desc">Nine deep-analysis engines introduced in 4.5.0, all fully offline.</string>
    <string name="pro_lang_label">Target language</string>
    <string name="pro_lang_java">Java</string>
    <string name="pro_lang_kotlin">Kotlin</string>
    <string name="pro_lang_cpp">C++</string>
    <string name="pro_lang_csharp">C#</string>
    <string name="pro_lang_python">Python</string>
    <string name="pro_transpiler_title">Universal Smali transpiler</string>
    <string name="pro_transpiler_desc">Parse Smali into an AST and emit Java, Kotlin, C++, C# or Python pseudo-code.</string>
    <string name="pro_pseudodebug_title">Smali pseudo-debugger</string>
    <string name="pro_pseudodebug_desc">Simulate registers, set breakpoints and trace every instruction.</string>
    <string name="pro_repack_title">Asset repacker</string>
    <string name="pro_repack_desc">Unpack, edit and rebuild an APK without touching its signature blocks.</string>
    <string name="pro_obfuscate_title">Advanced obfuscator</string>
    <string name="pro_obfuscate_desc">Rename every class to a/b/c… and emit a reversible mapping file.</string>
    <string name="pro_certclone_title">Certificate cloner</string>
    <string name="pro_certclone_desc">Extract and clone the signing certificate chain of any APK.</string>
    <string name="pro_scriptdec_title">Script decompiler</string>
    <string name="pro_scriptdec_desc">Recover constants from .pyc and .luac and pretty-print JSON payloads.</string>
    <string name="pro_hookgen_title">Hook generator</string>
    <string name="pro_hookgen_desc">Generate an Xposed module and a native hook skeleton for a target method.</string>
    <string name="pro_dbx_title">Database extractor</string>
    <string name="pro_dbx_desc">Pull Room, SQLite and Realm databases out of an APK and list their tables.</string>
    <string name="pro_deepdisasm_title">Deep native disassembler</string>
    <string name="pro_deepdisasm_desc">Disassemble x86, x64, ARM and ARM64 code from PE, ELF and Mach-O binaries.</string>
    <string name="log_pro_tool_opened">Premium tool opened: %1$s</string>

    <!-- ===== Juzoor 4.5.0 : settings ===== -->
    <string name="settings_interface">Interface</string>
    <string name="settings_bg_logo">Gold emblem background</string>
    <string name="settings_bg_logo_d">Paint the Juzoor vector emblem behind the home and tools screens.</string>
    <string name="settings_dynamic_color">Dynamic colour</string>
    <string name="settings_dynamic_color_d">Sample the accent from the wallpaper, the Material You way.</string>
    <string name="settings_animations">Motion and animations</string>
    <string name="settings_animations_d">Fade, rise and press feedback across every screen.</string>
    <string name="settings_reversing">Deep reversing</string>
    <string name="settings_deep_disasm">Deep native disassembly</string>
    <string name="settings_deep_disasm_d">Disassemble every .so, .dll and .dylib found inside an APK.</string>
    <string name="settings_pseudo_debug">Smali pseudo-debugger</string>
    <string name="settings_pseudo_debug_d">Enable breakpoints and step tracing in the transpiler pipeline.</string>
    <string name="settings_transpiler_lang">Transpiler target language</string>
    <string name="settings_transpiler_lang_d">Language emitted by the universal Smali transpiler.</string>
    <string name="settings_strings">String extraction</string>
    <string name="settings_last_strings">Last extracted strings</string>
    <string name="settings_last_transpile">Last transpilation</string>
    <string name="settings_strings_unlimited">No minimum length: every ASCII, UTF-8 and UTF-16 run is kept.</string>

    <!-- ===== Juzoor 4.5.0 : tamper reasons ===== -->
    <string name="security_threat_title">Security threat detected</string>
    <string name="security_threat_body">Juzoor stopped because the running process is being instrumented.</string>
    <string name="security_reason_debugger">A debugger is attached to Juzoor.</string>
    <string name="security_reason_hook">An instrumentation framework was detected: %1$s</string>
    <string name="security_reason_emulator">Juzoor is running on an emulator.</string>
    <string name="security_reason_signature">The application signature does not match the official build.</string>
    <string name="security_reason_magisk">A systemless root framework was detected.</string>
    <string name="security_reason_frida">A Frida server or gadget was detected.</string>
    <string name="security_reason_xposed">An Xposed-compatible hooking framework was detected.</string>
    <string name="log_security_threat">Tamper detected: %1$s</string>
"""

AR = """
    <!-- ===== Juzoor 4.5.0 : شريط التنقل ===== -->
    <string name="nav_home">الرئيسية</string>
    <string name="nav_tools">الأدوات</string>
    <string name="nav_logcat">السجل</string>
    <string name="nav_settings">الإعدادات</string>
    <string name="log_nav_open">التنقل: فتح %1$s</string>

    <!-- ===== Juzoor 4.5.0 : الأدوات المجانية ===== -->
    <string name="free_tools_title">الأدوات المجانية</string>
    <string name="free_tools_desc">ست أدوات تعمل دون اتصال ومتاحة لكل المستخدمين دون ترخيص.</string>
    <string name="free_section_title">حزمة الأدوات المجانية (تجريبي)</string>
    <string name="free_section_desc">أدوات تحليل للقراءة فقط لا تغادر الجهاز أبدًا.</string>
    <string name="free_open">فتح</string>
    <string name="free_pick">اختيار ملف</string>
    <string name="free_run">تشغيل</string>
    <string name="free_idle">اختر ملفًا ثم شغّل الأداة.</string>
    <string name="free_running">جارٍ العمل…</string>
    <string name="free_result">النتيجة</string>
    <string name="free_hex_title">عارض سداسي عشري أساسي</string>
    <string name="free_hex_desc">عرض سداسي عشري للقراءة فقط بواقع 16 بايت لكل سطر حتى 1 ميجابايت.</string>
    <string name="free_hex_limit">حد النسخة التجريبية: يُعرض أول 1 ميجابايت فقط.</string>
    <string name="free_hash_title">حاسبة البصمات</string>
    <string name="free_hash_desc">حساب MD5 وSHA-1 وSHA-256 لأي ملف محليًا.</string>
    <string name="free_apk_title">عارض معلومات APK</string>
    <string name="free_apk_desc">اسم الحزمة والإصدار والأذونات وأيقونة التطبيق.</string>
    <string name="free_apk_none">هذا الملف ليس أرشيف APK صالحًا للقراءة.</string>
    <string name="free_apk_icon">تم حفظ الأيقونة في %1$s</string>
    <string name="free_log_title">بحث سريع في السجل</string>
    <string name="free_log_desc">تصفية السجل المباشر داخل التطبيق بأي كلمة مفتاحية.</string>
    <string name="free_search_hint">ابحث في السجل المباشر…</string>
    <string name="free_search_none">لا توجد نتائج مطابقة.</string>
    <string name="free_search_count">%1$d نتيجة مطابقة.</string>
    <string name="free_image_title">عارض صور أساسي</string>
    <string name="free_image_desc">الأبعاد والصيغة ومعاينة مصغّرة لأي صورة.</string>
    <string name="free_image_none">هذا الملف ليس صورة صالحة للقراءة.</string>
    <string name="free_image_info">%1$d × %2$d بكسل · %3$s · %4$s</string>
    <string name="free_theme_title">مبدّل المظهر</string>
    <string name="free_theme_desc">التبديل بين لوحتي Material 3 الداكنة والفاتحة.</string>
    <string name="free_theme_now_dark">تم تطبيق اللوحة الداكنة.</string>
    <string name="free_theme_now_light">تم تطبيق اللوحة الفاتحة.</string>

    <!-- ===== Juzoor 4.5.0 : حزمة الهندسة العكسية المميزة ===== -->
    <string name="pro_section_title">حزمة الهندسة العكسية المميزة</string>
    <string name="pro_section_desc">تسعة محركات تحليل عميق جديدة في 4.5.0، جميعها تعمل دون اتصال.</string>
    <string name="pro_lang_label">اللغة الهدف</string>
    <string name="pro_lang_java">Java</string>
    <string name="pro_lang_kotlin">Kotlin</string>
    <string name="pro_lang_cpp">C++</string>
    <string name="pro_lang_csharp">C#</string>
    <string name="pro_lang_python">Python</string>
    <string name="pro_transpiler_title">المترجم الشامل لسمالي</string>
    <string name="pro_transpiler_desc">تحليل سمالي إلى شجرة نحو وإخراج كود Java أو Kotlin أو C++ أو C# أو Python.</string>
    <string name="pro_pseudodebug_title">مصحح سمالي شبه حقيقي</string>
    <string name="pro_pseudodebug_desc">محاكاة المسجلات ونقاط التوقف وتتبع كل تعليمة.</string>
    <string name="pro_repack_title">معيد تجميع الموارد</string>
    <string name="pro_repack_desc">فك وتعديل وإعادة بناء APK دون المساس بكتل التوقيع.</string>
    <string name="pro_obfuscate_title">مشوّش متقدم</string>
    <string name="pro_obfuscate_desc">إعادة تسمية كل الأصناف إلى a/b/c… مع ملف تعيين قابل للعكس.</string>
    <string name="pro_certclone_title">مستنسخ الشهادات</string>
    <string name="pro_certclone_desc">استخراج واستنساخ سلسلة شهادة التوقيع لأي APK.</string>
    <string name="pro_scriptdec_title">مفكك السكربتات</string>
    <string name="pro_scriptdec_desc">استعادة الثوابت من ‎.pyc‎ و‎.luac‎ وتنسيق حمولات JSON.</string>
    <string name="pro_hookgen_title">مولّد الخطافات</string>
    <string name="pro_hookgen_desc">توليد وحدة Xposed وهيكل خطاف أصلي للدالة الهدف.</string>
    <string name="pro_dbx_title">مستخرج قواعد البيانات</string>
    <string name="pro_dbx_desc">سحب قواعد Room وSQLite وRealm من APK وسرد جداولها.</string>
    <string name="pro_deepdisasm_title">مفكك أصلي عميق</string>
    <string name="pro_deepdisasm_desc">تفكيك تعليمات x86 وx64 وARM وARM64 من ملفات PE وELF وMach-O.</string>
    <string name="log_pro_tool_opened">تم فتح أداة مميزة: %1$s</string>

    <!-- ===== Juzoor 4.5.0 : الإعدادات ===== -->
    <string name="settings_interface">الواجهة</string>
    <string name="settings_bg_logo">خلفية الشعار الذهبي</string>
    <string name="settings_bg_logo_d">رسم شعار جذور المتجهي خلف شاشتي الرئيسية والأدوات.</string>
    <string name="settings_dynamic_color">الألوان الديناميكية</string>
    <string name="settings_dynamic_color_d">استخلاص اللون المميز من خلفية الجهاز بأسلوب Material You.</string>
    <string name="settings_animations">الحركة والانتقالات</string>
    <string name="settings_animations_d">تأثيرات الظهور والضغط في كل الشاشات.</string>
    <string name="settings_reversing">الهندسة العكسية العميقة</string>
    <string name="settings_deep_disasm">تفكيك أصلي عميق</string>
    <string name="settings_deep_disasm_d">تفكيك كل ملفات ‎.so‎ و‎.dll‎ و‎.dylib‎ داخل APK.</string>
    <string name="settings_pseudo_debug">مصحح سمالي شبه حقيقي</string>
    <string name="settings_pseudo_debug_d">تفعيل نقاط التوقف وتتبع الخطوات في مسار الترجمة.</string>
    <string name="settings_transpiler_lang">اللغة الهدف للمترجم</string>
    <string name="settings_transpiler_lang_d">اللغة التي يُخرجها المترجم الشامل لسمالي.</string>
    <string name="settings_strings">استخراج النصوص</string>
    <string name="settings_last_strings">آخر عدد نصوص مستخرجة</string>
    <string name="settings_last_transpile">آخر عملية ترجمة</string>
    <string name="settings_strings_unlimited">دون حد أدنى للطول: يُحفظ كل تسلسل ASCII وUTF-8 وUTF-16.</string>

    <!-- ===== Juzoor 4.5.0 : أسباب كشف العبث ===== -->
    <string name="security_threat_title">تم كشف تهديد أمني</string>
    <string name="security_threat_body">أوقف جذور العملية لأنها تخضع لأدوات حقن أو تتبع.</string>
    <string name="security_reason_debugger">يوجد مصحح أخطاء متصل بجذور.</string>
    <string name="security_reason_hook">تم كشف إطار حقن: %1$s</string>
    <string name="security_reason_emulator">يعمل جذور على محاكي.</string>
    <string name="security_reason_signature">توقيع التطبيق لا يطابق الإصدار الرسمي.</string>
    <string name="security_reason_magisk">تم كشف إطار صلاحيات جذر بدون نظام.</string>
    <string name="security_reason_frida">تم كشف خادم أو أداة Frida.</string>
    <string name="security_reason_xposed">تم كشف إطار خطافات متوافق مع Xposed.</string>
    <string name="log_security_threat">تم كشف عبث: %1$s</string>
"""

for path, block in (("juzoor/res/values/strings.xml", EN),
                    ("juzoor/res/values-ar/strings.xml", AR)):
    with io.open(path, encoding="utf-8") as f:
        text = f.read()
    if "nav_home" in text:
        print("already present:", path)
        continue
    idx = text.rindex("</resources>")
    text = text[:idx] + block + "\n</resources>\n"
    with io.open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print("updated", path)
