# FaziMic

**Use your Bluetooth earphone's microphone for voice notes, instead of the phone's mic.**

Records a WhatsApp voice note with your earphones in, and Android picks the phone's mic anyway? FaziMic fixes that. It switches the microphone to your earphones only while an app is recording, then lets go, so your music keeps playing in normal stereo the rest of the time.

Free, open source, no ads, no tracking, and no internet permission at all.

[Download the latest APK](../../releases/latest) · [Arabic summary below / ملخص بالعربية](#بالعربية)

<p align="center">
  <img src="docs/screenshot-main.png" width="300" alt="FaziMic main screen: modes, devices to leave out, earphone priority">
  <img src="docs/screenshot-settings.png" width="300" alt="FaziMic settings: dot position, stop delay, vibration">
</p>

---

## Why

Many earphones have a good microphone (and good noise cancellation for calls), but apps like WhatsApp and Messenger record voice notes from the phone's own mic. Android only moves the mic to your earphones when it thinks a "call" is happening, and that also drops your music to call quality.

FaziMic switches the mic by itself, only when you need it.

## Features

- **Three modes**: *Off*, *Auto* and *Always on*.
  - **Auto** (default): when an app starts recording, FaziMic moves the mic to your earphones. A moment after the recording ends it lets go, and your music returns to normal.
  - **Always on**: keeps the earphone mic ready the whole time the earphones are connected. (Music sounds like a call in this mode.)
- **Status dot**: yellow while switching, green when you can talk. Six positions to choose from. Hidden in Always on.
- **Vibration when ready**: a small buzz when the earphone mic is ready, with adjustable strength.
- **Custom RGB accent**: adjust red, green and blue values to recolor the screen glow, buttons and accent highlights.
- **Animated equalizer artwork**: a lightweight built-in animation. It is decorative and does not claim to measure live microphone volume.
- **Quick Settings tile** to switch modes in one tap.
- **A notification with Off / Auto / Always on buttons**, showing the name of your earphones.
- **Works with any Bluetooth sound device** by default, or only with the earphones you choose.
- **Leave out devices** you never want it to touch (a PC, a watch, a car).
- **Earphone priority list**: drag or use the arrows to decide which earphones win when several are connected.
- **Keep waiting in the background for earphones**: stays ready when the earphones are away, so it never misses them coming back.
- **Ignore video recording**: leave your camera app alone.
- **English and Arabic**, with the layout never mirrored, so buttons stay where you expect them.

## Install

1. Open the [Releases](../../releases) page and download `FaziMic.apk`.
2. Open it and allow installing from your browser or file manager if Android asks.
3. Open FaziMic and give it the permissions it asks for (see below).
4. Pick **Auto**, put your earphones in, and record a voice note.

Updates install over the previous version. The app's *Check for updates* button opens the Releases page.

### Permissions

| Permission | Why |
|---|---|
| Nearby devices (Bluetooth) | to see which earphones are connected |
| Display over other apps | to draw the status dot |
| Notifications | for the always-visible mode notification |
| Run in the background / battery | so Android doesn't stop it |

There is **no internet permission**. FaziMic never sends anything anywhere.

## Requirements

- **Android 12 or newer** is the supported target. Developed and tested on a Redmagic 11 Pro (Android 16).
- Android 8 to 11 is included but **untested**: it uses an older Bluetooth call-audio method. Reports are welcome.

## Good to know

- The earphone mic works over Bluetooth's call link, so voice quality is that of a phone call. This is a limit of Bluetooth, not of FaziMic.
- Some phones stop background apps aggressively. If FaziMic stops noticing your earphones after a long idle time, allow *Auto-start*, *Secondary launch* and *Background running* for FaziMic in the phone's battery or app settings. (On Huawei and Honor phones the app shows a card with a shortcut.)
- Other apps may choose a Bluetooth device on their own. A PC or speaker that offers call audio can be picked instead of your earphones. Turning off "phone calls" for that device in the Bluetooth settings, or leaving it out in FaziMic, avoids this.

## How it works

On Android 12+, FaziMic asks Android to use your earphones as the "communication device" while an app records, and plays a silent track to keep the route steady. In Auto mode it listens for recordings with `AudioRecordingCallback` and ignores a few system audio sources. It stays out of the way during real phone calls. Nothing is recorded or stored by FaziMic.

## Building it yourself

The upstream Android source is in `EarMic.zip`. During CI, `.github/scripts/apply_fazimic.py` applies the FaziMic changes to that source before building. Each push builds and tests a debug APK and uploads both `FaziMic-debug-apk` and a complete `FaziMic-source` archive. A signed release APK is also produced when the repository has the `KEYSTORE_BASE64` and `KEY_PASSWORD` secrets configured. Keep your signing key private and reuse the same key for every release, otherwise Android will not install an update over the previous signed build.

## License

Open source under the [MIT License](LICENSE).

---

## بالعربية

**FaziMic** تطبيق مجاني ومفتوح المصدر يجعل الأندرويد يستخدم **ميكروفون سماعة البلوتوث** عند تسجيل الرسائل الصوتية (واتساب، ماسنجر وغيرها) بدل ميكروفون الهاتف.

- **ثلاثة أوضاع**: إيقاف، تلقائي، وتفعيل دائم. في الوضع التلقائي يتحول الميكروفون إلى السماعة فقط أثناء التسجيل، ثم تعود الموسيقى بجودتها العادية.
- **نقطة حالة** صفراء أثناء التحويل وخضراء عندما تكون جاهزًا للكلام، مع ست أماكن لاختيارها.
- **اهتزاز عند الجاهزية** بقوة قابلة للتعديل.
- **تخصيص ألوان RGB** مع تأثير إضاءة وإطار متوهج وموجات معادل صوت متحركة للزينة.
- **زر في الإعدادات السريعة** وإشعار فيه أزرار الأوضاع واسم السماعة.
- **استبعاد أجهزة** لا تريد أن يلمسها التطبيق (حاسوب، ساعة، سيارة)، و**ترتيب أولوية** للسماعات.
- **البقاء في الخلفية بانتظار السماعات** حتى لا يفوّت اتصالها من جديد.
- **واجهة بالعربية والإنجليزية** دون قلب مواضع الأزرار.
- **بلا إعلانات، بلا تتبع، وبلا إذن إنترنت**.

**التثبيت**: نزّل `FaziMic.apk` من صفحة [الإصدارات](../../releases)، ثبّته، افتح FaziMic وامنحه الأذونات، ثم اختر الوضع التلقائي وسجّل رسالة صوتية والسماعة في أذنك.

**المتطلبات**: أندرويد 12 أو أحدث (جُرّب على Redmagic 11 Pro بأندرويد 16). أندرويد 8 إلى 11 مدعوم لكن لم يُجرَّب بعد.

**ملاحظة**: صوت ميكروفون السماعة عبر بلوتوث بجودة المكالمات الهاتفية، وهذا حدّ من البلوتوث وليس من FaziMic.
