DS-BOLY/
├── .github/workflows/
│   └── build_apk.yml              # ফোনে থেকেই GitHub-এ APK বিল্ড করার অটোমেশন স্ক্রিপ্ট
├── app/
│   ├── build.gradle.kts           # অ্যাপের লাইব্রেরি ও SDK কনফিগারেশন
│   └── src/main/
│       ├── AndroidManifest.xml    # পারমিশন, সার্ভিস ও অ্যাক্সেসিবিলিটি ডিক্লারেশন
│       ├── res/xml/
│       │   └── accessibility_service_config.xml
│       └── java/com/byarthokobi/dsboly/
│           ├── MainActivity.kt                  # মূল UI এন্ট্রি পয়েন্ট
│           ├── DSBolyApplication.kt             # অ্যাপ ইনিশিয়ালাইজেশন ও DB
│           ├── ai/
│           │   ├── PersonaPrompt.kt             # সুমাইয়া ও আতিকের ব্যক্তিত্ব ও রুলস
│           │   ├── GeminiBrainService.kt        # Gemini API (Multimodal, Search, Function Calling)
│           │   └── IntentActionParser.kt        # ভয়েস কমান্ড থেকে ফোনের কাজ আলাদা করা
│           ├── voice/
│           │   ├── VoiceRecognizerManager.kt    # বাংলা ও ইংরেজি Speech-to-Text
│           │   └── DualVoiceTTSEngine.kt        # সুমাইয়া (নারী) ও আতিক (পুরুষ) কণ্ঠ ইঞ্জিন
│           ├── system/
│           │   ├── PhoneController.kt           # কল, SMS, অ্যাপ লঞ্চ, ফ্ল্যাশ, ভলিউম, অ্যালার্ম
│           │   ├── BolyAccessibilityService.kt  # স্ক্রিন কন্ট্রোল ও UI অটোমেশন
│           │   ├── BolyNotificationListener.kt  # নোটিফিকেশন পড়া
│           │   ├── AlwaysReadyService.kt        # ব্যাকগ্রাউন্ড ফোরগ্রাউন্ড সার্ভিস
│           │   └── BootReceiver.kt              # ফোন রিস্টার্ট হলে অটো-স্টার্ট
│           ├── data/
│           │   ├── MemoryDatabase.kt            # Room Database (স্মৃতি ও চ্যাট হিস্ট্রি)
│           │   └── UserPreferences.kt           # Encrypted SharedPreferences (API Key ও ভয়েস চয়েস)
│           └── ui/
│               ├── theme/Theme.kt               # Dark & Light Premium Theme
│               ├── components/VoiceWave.kt      # অ্যানিমেটেড সাউন্ড ওয়েভ ও অ্যাভাটার
│               └── screens/MainScreen.kt        # হোম, মেমোরি, হিস্ট্রি ও সেটিংস UI
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
