# Innova TS18 Launcher

نسخة تجريبية (0.3.1)، واجهة أندرويد عربية أفقية لشاشة 1280×720. التصميم البرمجي مستوحى من التصميم المعتمد وليس نسخة مطابقة للصورة.

- يدعم اختيار Launcher كواجهة Home من إعدادات Android، دون روت أو تغيير النظام.
- لون قابل للتغيير RGB مع حفظ الاختيار؛ أربع خانات تطبيقات قابلة للتخصيص بالضغط المطول والتبديل من الإعدادات.
- اختيار تطبيق الملاحة والهاتف من التطبيقات المثبتة. بطاقة الملاحة تعرض خريطة OpenStreetMap حية عبر الإنترنت، وتحديد الموقع اختياري بإذن المستخدم. زر فتح الملاحة يفتح التطبيق المختار؛ لا يوجد توجيه منعطف بمنعطف داخل البطاقة.
- اختيار منصة الموسيقى؛ بعد السماح بالوصول للإشعارات وبدء التشغيل في تطبيق مثبت، يستخدم MediaSession للتحكم حسب دعم التطبيق، بما فيه ±15 ثانية وشريط التقدم. لا يقرأ محتوى الإشعارات ولا يرسله إلى أي خادم.
- لا توجد بيانات سرعة أو حرارة أو حالة اتصال وهمية. الخلفية والصورة أو الشعار مستقلان ويمكن اختيارهما من الجهاز. PNG يحافظ على الشفافية؛ لا تُرفع الصور إلى أي خادم.
- دعم الراديو والبلوتوث الخاصين بالشركة يحتاج اختبارًا منفصلًا. لا تُعدّل إعدادات السيارة أو واجهة النظام.

## Build
Open Actions → Build Android APK → successful run → Artifacts → Innova-TS18-debug. Extract app-debug.apk from the downloaded ZIP. This is a debug build; signing for stable upgrades is not configured. GitHub hosted runners can generate different debug keys across runs.

## Testing
Only install and configure while parked, with the vehicle owner's approval. Test initially as an ordinary app before selecting as Home, then test reboot, wake, factory Home restoration, hardware keys and factory camera with a qualified adult/installer. If any original function changes, restore the factory launcher. Never use video or configure apps while driving. Notification access is optional and can be revoked in Settings.

No physical TS18 device testing has been performed. Android version shown by the device does not prove vendor API compatibility.

## Map privacy and limitations
Map display uses osmdroid 6.1.20 (archived upstream) with standard OpenStreetMap tiles, local cache and attribution. Tile requests expose the viewed region and IP to the tile service. Location is optional, foreground only, and can be disabled from settings. No bulk downloads, route calculation, or guaranteed availability. See https://operations.osmfoundation.org/policies/tiles/. Existing v0.2 panoramic images are not automatically imported because they can already include the car.

## Image picker fallback (0.3.1)
Files, gallery and an optional permission-based local MediaStore image picker are offered separately. The internal gallery lists up to 500 indexed images and does not require a separate document picker. If USB media is not indexed, copy the image into the device Pictures/DCIM folder with its file manager. Direct USB access is device-dependent. Target SDK remains 32 so the optional legacy read-media permission applies to the supported firmware. Imported images remain local and PNG transparency is preserved.
