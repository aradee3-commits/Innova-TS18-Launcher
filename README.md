# Innova TS18 Launcher

نسخة تجريبية أولى (0.1.0)، واجهة أندرويد عربية أفقية لشاشة 1280×720. التصميم البرمجي مستوحى من التصميم المعتمد وليس نسخة مطابقة للصورة.

- يدعم اختيار Launcher كواجهة Home من إعدادات Android، دون روت أو تغيير النظام.
- لون قابل للتغيير RGB مع حفظ الاختيار؛ أربع خانات تطبيقات قابلة للتخصيص بالضغط المطول والتبديل من الإعدادات.
- اختيار تطبيق الملاحة والهاتف من التطبيقات المثبتة. بطاقة الملاحة تفتح التطبيق ولا تعرض خريطة حية.
- اختيار منصة الموسيقى؛ بعد السماح بالوصول للإشعارات وبدء التشغيل في تطبيق مثبت، يستخدم MediaSession للتحكم حسب دعم التطبيق، بما فيه ±15 ثانية وشريط التقدم. لا يقرأ محتوى الإشعارات ولا يرسله إلى أي خادم.
- لا توجد بيانات سرعة أو حرارة أو حالة اتصال وهمية. رسم السيارة والخريطة رمزيان.
- دعم الراديو والبلوتوث الخاصين بالشركة والتكامل مع خرائط حية داخل البطاقة يحتاج اختبارًا منفصلًا. لا تُعدّل إعدادات السيارة أو واجهة النظام.

## Build
Open Actions → Build Android APK → successful run → Artifacts → Innova-TS18-debug. Extract app-debug.apk from the downloaded ZIP. This is a debug build; signing for stable upgrades is not configured. GitHub hosted runners can generate different debug keys across runs.

## Testing
Only install and configure while parked, with the vehicle owner's approval. Test initially as an ordinary app before selecting as Home, then test reboot, wake, factory Home restoration, hardware keys and factory camera with a qualified adult/installer. If any original function changes, restore the factory launcher. Never use video or configure apps while driving. Notification access is optional and can be revoked in Settings.

No physical TS18 device testing has been performed. Android version shown by the device does not prove vendor API compatibility.
