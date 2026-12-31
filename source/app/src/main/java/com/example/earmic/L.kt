package com.example.earmic

import android.content.Context
import java.util.Locale

// Tiny translation helper: English text in the code, Arabic looked up here.
object L {
    fun isAr(c: Context): Boolean {
        val p = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("lang", "auto")
        return when (p) {
            "ar" -> true
            "en" -> false
            else -> Locale.getDefault().language == "ar"
        }
    }

    fun t(c: Context, s: String): String = if (isAr(c)) (ar[s] ?: s) else s

    private val ar = mapOf(
        "Off" to "إيقاف",
        "Auto" to "تلقائي",
        "Always on" to "تفعيل دائم",
        "Bottom" to "أسفل",
        "Top right" to "أعلى اليمين",
        "Top left" to "أعلى اليسار",
        "Bottom right" to "أسفل اليمين",
        "Top center" to "أعلى الوسط",
        "Bottom left" to "أسفل اليسار",
        "Bottom center" to "أسفل الوسط",
        "0.5 s" to "0.5 ث",
        "1 s" to "1 ث",
        "2 s" to "2 ث",
        "3 s" to "3 ث",
        "Version" to "الإصدار",
        "Yellow dot: switching to your earphones.\nGreen dot: ready to talk." to
            "النقطة الصفراء: جارٍ التبديل إلى سماعتك.\nالنقطة الخضراء: جاهز للتحدث.",
        "Start EarMic for" to "تشغيل EarMic لـ",
        "Choose earphones" to "اختر السماعات",
        "Dot position" to "موضع النقطة",
        "Stop delay after recording ends" to "التأخير قبل الإيقاف بعد انتهاء التسجيل",
        "Vibration when ready (0 = off)" to "الاهتزاز عند الجاهزية (0 = إيقاف)",
        "Move the slider or type a number to feel it. Higher is stronger." to
            "حرّك الشريط أو اكتب رقمًا لتشعر به. الرقم الأعلى أقوى.",
        "This phone can't change vibration strength: any value above 0 gives its standard tick." to
            "هذا الهاتف لا يمكنه تغيير قوة الاهتزاز: أي قيمة فوق 0 تعطي النقرة القياسية.",
        "Ignore video recording" to "تجاهل تسجيل الفيديو",
        "Notification settings (turn on Minimize)" to "إعدادات الإشعار (فعّل التصغير)",
        "On the page that opens, switch on Minimize so the notification stays one line." to
            "في الصفحة التي ستفتح، فعّل «تصغير» ليبقى الإشعار في سطر واحد.",
        "Open phone's app settings" to "فتح إعدادات التطبيق في الهاتف",
        "Show details" to "عرض التفاصيل",
        "Copy log" to "نسخ السجل",
        "Copied" to "تم النسخ",
        "Check for updates" to "التحقق من التحديثات",
        "Bluetooth permission" to "إذن البلوتوث",
        "Notifications" to "الإشعارات",
        "Status dot (display over other apps)" to "نقطة الحالة (العرض فوق التطبيقات الأخرى)",
        "Keep running in the background" to "الاستمرار في العمل بالخلفية",
        "Allow" to "سماح",
        "Finish setup" to "إكمال الإعداد",
        "Your phone may have its own battery switches too: in the app's settings (button below) turn on Autostart and set Battery to No restrictions." to
            "قد يكون لهاتفك مفاتيح بطارية خاصة به أيضًا: في إعدادات التطبيق (الزر أدناه) فعّل التشغيل التلقائي واجعل البطارية «بلا قيود».",
        "No earphones found" to "لم يتم العثور على سماعات",
        "Pair your earphones in Bluetooth settings first." to "اقرن سماعاتك من إعدادات البلوتوث أولاً.",
        "OK" to "حسنًا",
        "Save" to "حفظ",
        "Any sound device" to "أي جهاز صوت",
        "Chosen earphones" to "سماعات محددة",
        "Earphone priority" to "أولوية السماعات",
        "Drag the handle on the left up or down, or press the arrows on the right. The first one that is connected is used." to
            "اسحب المقبض الموجود على اليسار للأعلى أو للأسفل، أو اضغط على الأسهم الموجودة على اليمين. يُستخدم أول جهاز متصل.",
        "Leave out these devices" to "استبعاد هذه الأجهزة",
        "The dot can't show: allow display over other apps." to "لا يمكن عرض النقطة: اسمح بالعرض فوق التطبيقات الأخرى.",
        "Bluetooth permission is off: EarMic can't see your earphones." to "إذن البلوتوث متوقف: لا يستطيع EarMic رؤية سماعاتك.",
        "Notifications are off: the notification can't show." to "الإشعارات متوقفة: لا يمكن عرض الإشعار.",
        "Tick at least one" to "حدد جهازًا واحدًا على الأقل",
        "Cancel" to "إلغاء",
        "connected" to "متصل",
        "When more than one is connected" to "عند اتصال أكثر من جهاز",
        "Preferred" to "المفضّل",
        "Latest connected" to "الأحدث اتصالًا",
        "Preferred earphones" to "السماعات المفضّلة",
        "EarMic is off." to "EarMic متوقف.",
        "Waiting. Your earphone mic is used only while an app is recording." to
            "في الانتظار. يُستخدم ميكروفون السماعة فقط أثناء تسجيل أحد التطبيقات.",
        "Your earphone mic stays on while your earphones are connected. Music sounds like a call." to
            "يبقى ميكروفون السماعة يعمل ما دامت السماعات متصلة. يبدو الصوت كأنه مكالمة.",
        "Any sound device (default)" to "أي جهاز صوت (الافتراضي)",
        "selected" to "محدد",
        "EarMic: always on" to "EarMic: تفعيل دائم",
        "EarMic: auto" to "EarMic: تلقائي",
        "Waiting for earphones" to "في انتظار السماعات",
        "EarMic Off" to "EarMic متوقف",
        "EarMic Auto" to "EarMic تلقائي",
        "EarMic On" to "EarMic يعمل",
        "Huawei phone" to "هاتف Huawei",
        "Huawei closes background apps aggressively. In Battery, App launch, find EarMic, switch to Manage manually and allow Auto-launch, Secondary launch and Run in background." to
            "يغلق هاتف Huawei التطبيقات في الخلفية بقوة. من إعدادات البطارية ثم تشغيل التطبيقات، ابحث عن EarMic وحوّله إلى الإدارة اليدوية وفعّل التشغيل التلقائي والتشغيل الثانوي والتشغيل في الخلفية.",
        "Open Huawei battery settings" to "فتح إعدادات بطارية Huawei",
        "Keep waiting in the background for earphones" to "البقاء في الخلفية بانتظار السماعات",
        "EarMic stays ready even when your earphones are away, so it never misses them coming back. The notification stays." to
            "يبقى EarMic جاهزًا حتى عند فصل السماعات، فلا يفوّته اتصالها من جديد. يبقى الإشعار ظاهرًا.",
        "EarMic stops when your earphones disconnect and the notification goes away. It may miss them coming back on some phones." to
            "يتوقف EarMic عند فصل السماعات ويختفي الإشعار. وقد لا يلتقط عودتها في بعض الهواتف."
    )
}
