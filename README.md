# AutoPulse OBD (دفعة 1 - الأساس)

مشروع أندرويد مبدئي لتطبيق **AutoPulse OBD** (`com.autopulse.obd`).

## اتجاه المشروع (تم اعتماده)
- **Online-first + AI-first:** التشخيص والشرح والحلول والنصائح المصدرية تعتمد على الاتصال بالإنترنت ونماذج الذكاء الاصطناعي.
- الاتصال بالسيارة يبقى محليًا عبر **ELM327 Bluetooth Classic (RFCOMM)**، لكن تفسير البيانات يتم عبر AI.
- **اللغات الأساسية:** العربية والفرنسية. الإنجليزية قابلة للإضافة للشروحات عند الحاجة.
- الجهاز الافتراضي المستهدف: **Huawei Y7 2019 (Android 8.1 / API 27)**.

## ما تم في الدفعة 1
- إعداد Gradle Kotlin DSL + Version Catalog.
- إعداد Compose + Material 3 + Navigation + Hilt + Room/DataStore/OkHttp/Serialization (اعتماديات أساسية للدفعات القادمة).
- `minSdk 26`, `targetSdk 35`.
- أذونات Bluetooth legacy و Android 12+ في Manifest + `INTERNET`.
- هيكل طبقات/حزم: `bluetooth`, `obd`, `data`, `ai`, `diagnostics`, `ui`, `di`.
- نماذج بيانات أولية (Vehicle, DTC, PID, Live, FreezeFrame, Snapshot, AI request/response).
- واجهة هيكلية بـ 4 تبويبات مع **i18n**: `values` (افتراضي عربي)، `values-ar`, `values-fr`, `values-en`.
- ملفات افتراضية: `remote_config.default.json`, `dtc_seed.json`.

## ما تم في الدفعة 2 (Bluetooth / ELM327)
- **إدارة الصلاحيات:** `BluetoothPermissionHelper` يختار الصلاحيات حسب إصدار أندرويد (Location لـ Android 8.1/Y7 2019، BLUETOOTH_CONNECT/SCAN لـ Android 12+).
- **اكتشاف الأجهزة المقترنة:** `Elm327Manager` يقرأ bonded devices ويعرضها في شاشة الرئيسية.
- **اتصال RFCOMM:** اتصال SPP UUID (`00001101-0000-1000-8000-00805F9B34FB`) مع fallback انعكاسي لبعض نسخ ELM327.
- **تهيئة ELM327:** إرسال `ATZ, ATE0, ATL0, ATS0, ATH0, ATSP0` + قراءة `ATRV`/`ATDP` مع timeouts.
- **إدارة الحالة والأخطاء:** حالات `DISCONNECTED/CONNECTING/INITIALIZING/READY/ERROR`، رسائل خطأ، زر قطع اتصال، وتحديث عند الرجوع للتطبيق.
- **UI:** بطاقة اتصال على Dashboard مع طلب الصلاحيات، تفعيل البلوتوث، اختيار جهاز، اتصال/قطع، وعرض معلومات المحول.
- **تحذير:** الاختبار الحقيقي للبلوتوث يتطلب هاتفًا فعليًا (Y7 2019) ومحول ELM327؛ المحاكي غير موثوق لـ Bluetooth Classic.

## ما تم في الدفعة 3 (OBD Core)
- **طبقة بروتوكول OBD:** `ObdResponseParser` لاستخراج البايتات/الاستجابات الإيجابية، و`ObdCommandService` لتنفيذ أوامر OBD عبر جلسة ELM327.
- **VIN (Mode 09 PID 02):** قراءة VIN مع إمكانية تعديل بيانات المركبة يدويًا في الواجهة.
- **DTCs:** قراءة المخزنة `03`، المعلقة `07`، الدائمة `0A`، مع فك ترميز أكواد `P/C/B/U`.
- **مسح الأعطال (Mode 04):** زر مسح مع **نافذة تأكيد وتحذير سلامة واضح** قبل التنفيذ.
- **Freeze Frame (Mode 02):** قراءة إطار التجميد الأساسي وعرض DTC/قيم الحساسات المتاحة.
- **Live Data (Mode 01):** قراءة PIDs أساسية (RPM, Coolant, STFT, LTFT, MAP, MAF, Voltage, Speed) مع تحويل SAE J1979.
- **Readiness / Pre-purchase:** قراءة `PID 01` (MIL/flags) و`PID 31` (المسافة منذ مسح الأعطال).
- **UI:** شاشة التشخيص أصبحت تفاعلية مع حالات تحميل/خطأ ونصوص AR/FR/EN.

## ما تم في الدفعة 4 (AI / Internet / Cache)
- **مزودو AI:** واجهة موحدة مع تنفيذ `OpenAI-compatible` و`Gemini` adapter (generateContent).
- **تخزين آمن:** مفاتيح API تُخزن محليًا عبر `EncryptedSharedPreferences` (Keystore-backed)، مع اختيار المزود النشط.
- **Remote Config:** تحميل `remote_config.default.json` محليًا + دعم URL اختياري لجلب JSON عن بُعد (prompts/providers/rules) مع fallback محلي.
- **تحليل منظم:** إرسال Payload JSON (مركبة، DTCs، Freeze Frame، Live Data، Readiness، مسافة منذ المسح) وإلزام النموذج بإرجاع JSON بالحقول المطلوبة (ملخص، أسباب محتملة، أعراض، خطوات فحص، خطورة/توصية قيادة، ثقة/عدم يقين).
- **Smart Cache اختياري:** كاش ملفي محلي للتحليلات الشائعة (DTCs/مركبة/جاهزية) قابل للتفعيل/المسح من الإعدادات. يتم تجاوزه تلقائيًا عند وجود Live Data/Freeze Frame/ملاحظات أو لقطات مقارنة.
- **UI:** شاشة الإعدادات لإدارة المزود/المفتاح/Remote Config/الكاش، وشاشة التشخيص لزر "تشغيل تحليل AI" وعرض النتيجة المنظمة.

## ملاحظات الاختبار
- لا يمكن البناء في هذه البيئة (لا يوجد Android SDK/Gradle). اختبر عبر Android Studio على **Huawei Y7 2019** مع محول ELM327 حقيقي.
- أوامر OBD تختلف دعمها بين المركبات؛ التطبيق يعالج `NO DATA`/الأخطاء بشكل أساسي، لكن يلزم اختبار ميداني.
- **سلامة:** لا تقرأ/تمسح الأعطال أثناء القيادة. مسح الأعطال قد يحذف Freeze Frame ومؤشرات الجاهزية.

## التشغيل/التجربة
هذه البيئة الحالية لا تحتوي Android SDK/Gradle/adb مثبتة، لذلك لا يمكن بناء APK هنا مباشرة.

للتجربة:
1. افتح المجلد `AutoPulseOBD` في **Android Studio**.
2. دع Android Studio يزامن Gradle ويحمّل SDK المطلوب.
3. للتجربة السريعة للواجهة: استخدم **Emulator** (يكفي لغير البلوتوث).
4. للاختبار الحقيقي ELM327/Bluetooth: استخدم **هاتف Huawei Y7 2019** عبر USB Debugging (المحاكي لا يغطي Bluetooth Classic الحقيقي بشكل موثوق).

## ملاحظات أمان
- لا تقرأ/تمسح الأعطال أثناء قيادة السيارة.
- مسح الأعطال (`Mode 04`) سيُنفذ لاحقًا مع تأكيد وتحذير واضح.
- مفاتيح API ستُخزن محليًا بشكل مشفر ولا تُرسل لغير المزود المحدد.

## ما تم في الدفعة 5 (الميزات الإبداعية)
- **المساعد التفاعلي خطوة بخطوة:** بطاقة في شاشة التشخيص تسمح بإدخال إجابة/ملاحظة ثم طلب خطوة AI التالية؛ يتم تمرير سياق الحالة + ملاحظات المستخدم إلى النموذج مع `inspectionMode=guided`.
- **Before/After Fix:** حفظ لقطة قبل الإصلاح وبعده (ملف JSON محلي في `filesDir` كـ snapshots عملية، ليست قاعدة تشخيص مصدر حقيقة)، مقارنة محلية للفروق (عدد DTCs وقيم PIDs المشتركة)، وإرسال المقارنة للتحليل AI.
- **No-DTC Anomaly Detection:** فحص قواعد بسيطة للقراءات الحية (حرارة coolant، جهد البطارية، STFT/LTFT) مع عرض النتائج وإمكانية إرسالها للتحليل AI.
- **Pre-Purchase Mode:** قراءة Readiness/MIL والمسافة منذ مسح الأعطال (`PID 01/31`) مع تلخيص تحذيري (مثل المسح الأخير لمسافة قصيرة) وإرسال التحليل AI.
- **i18n:** إضافة نصوص AR/FR/EN للميزات الجديدة.

## ما تم في الدفعة 6 (التهذيب والتجربة)
- **Live Data polling:** شاشة القراءات الحية تدعم الآن بدء/إيقاف القراءة المستمرة (كل ~1.5s) مع إيقاف تلقائي عند مغادرة الشاشة.
- **شاشة Live Data:** أصبحت تفاعلية وتعرض القيم الحالية من `DiagnosticsViewModel` بدل placeholders.
- **اختيار اللغة داخل التطبيق:** إضافة اختيار ar/fr/en في الإعدادات باستخدام `AppCompatDelegate.setApplicationLocales` + `locales_config.xml` وتهيئة AppCompat.
- **تحسينات إعدادات:** حفظ لغة المستخدم في التخزين الآمن المحلي.
- **تنبيه بناء:** لم يتم تشغيل Gradle/Android build في هذه البيئة لعدم توفر Android SDK/Gradle wrapper JAR.

## خطوات الاختبار على جهازك (Huawei Y7 2019)
1. افتح المشروع في Android Studio ودع Gradle Sync يكتمل.
2. شغّل على Y7 2019 عبر USB Debugging.
3. اختبر البلوتوث: اقتران ELM327، اتصال، تهيئة AT، قراءة DTC/Live.
4. اختبر AI: أدخل API key، اختر مزود، شغّل التحليل وتحقق من JSON/النتيجة المنظمة.
5. اختبر اللغة: بدّل ar/fr/en من الإعدادات وتأكد من تحديث الواجهة.
