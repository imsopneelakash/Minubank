# MinuBank v2 — সেটআপ চেকলিস্ট (Firebase Google login + GitHub APK)

নতুন কাঠামো: **login + হিসাবের database = Firebase (free)**, আর **কোড + ওয়েব + APK = GitHub**।
আগের token দিয়ে login আর `minubank-data` repo আর লাগবে না।

নিচের ধাপগুলো এই ক্রমেই করুন। যেখানে ⭐ আছে, সেখান থেকে পাওয়া মানটা আমাকে দিলে/বসালে বাকিটা আমি সাজিয়ে দেব।

## ১. Firebase project তৈরি
1. [Firebase console](https://console.firebase.google.com)-এ যান, নিজের Google account দিয়ে login করুন
2. **Add project** → নাম দিন `MinuBank` → Continue
3. Google Analytics চাইলে **বন্ধ** রাখতে পারেন (দরকার নেই) → **Create project**

## ২. Google login চালু
1. বাঁদিকের মেনু → **Build → Authentication → Get started**
2. **Sign-in method** ট্যাব → **Google** → **Enable** → support email হিসেবে নিজের email বেছে **Save**
3. **Settings** ট্যাব → **Authorized domains** → **Add domain** → লিখুন:
   `imsopneelakash.github.io`
   (এটা না করলে ওয়েবসাইট থেকে login হবে না)

## ৩. Firestore database তৈরি + rules
1. বাঁদিকের মেনু → **Build → Firestore Database → Create database**
2. Location: `asia-south1` (Mumbai) বা কাছের যেকোনোটা → **Production mode**-এ তৈরি করুন
3. **Rules** ট্যাবে গিয়ে সব মুছে `firestore.rules` ফাইলের পুরো লেখাটা paste করুন → **Publish**
   (এই rules-এ শুধু নিজের account-ই নিজের হিসাব দেখতে/বদলাতে পারবে, বাকি সব বন্ধ)

## ৪. Web app register + config ⭐
1. ⚙️ **Project settings** → **Your apps** → **Web** আইকন (`</>`) → নাম `MinuBank Web` → **Register app**
2. সেখানে `firebaseConfig` নামে একটা কোড দেখাবে — ওটাই ⭐ আমাকে পাঠান (এটা secret না, ওয়েবসাইটে থাকেই)
3. আমি ওটা `index.html`-এর উপরের placeholder-এ বসিয়ে live করে দেব

## ৫. Android app register + google-services.json ⭐
1. ⚙️ **Project settings** → **Your apps** → **Android** আইকন
2. **Android package name** হুবহু লিখুন: `com.akashrahman.minubank`
3. App nickname: `MinuBank`
4. **Debug signing certificate SHA-1**: এটা APK বানানোর key থেকে আসবে — প্রথম APK build-এর পর আমি বের করে দেব, তখন এখানে বসাতে হবে (এটা ছাড়া APK-র ভেতরে Google login কাজ করবে না)
5. **Register app** → `google-services.json` ফাইলটা **Download** করে ⭐ আমাকে দিন (আমি `android/app/`-এ বসাব)
6. একই ফাইলের ভেতরে `client_type: 3` ওয়ালা **Web client ID**-টাও লাগবে APK-র login-এর জন্য — ফাইলটা দিলেই আমি বের করে বসিয়ে দেব

## ৬. APK workflow paste (একবারই)
আমার GitHub access দিয়ে workflow ফাইল push করা যায় না, তাই এই একটা ধাপ আপনার:
1. [নতুন ফাইল তৈরির পেজ খুলুন](https://github.com/imsopneelakash/Minubank/new/main/.github/workflows)
2. ফাইলের নাম লিখুন: `build-apk.yml`
3. `build-apk.yml` ফাইলের পুরো লেখাটা paste করে **Commit changes**
4. GitHub নিজে থেকে APK বানানো শুরু করবে (Actions ট্যাবে দেখা যাবে)

## ৭. APK install + টেস্ট
1. Build শেষ হলে ডাউনলোড লিংক:
   `https://github.com/imsopneelakash/Minubank/releases/download/apk-latest/MinuBank.apk`
2. ফোনে ডাউনলোড করে install করুন (প্রথমবার "unknown app" অনুমতি চাইতে পারে — Allow করুন)
3. অ্যাপ খুলে **Continue with Google** → নিজের Google account বেছে নিন
4. প্রথমবার হিসাব একদম খালি আসবে — **opening balance** নিজে বসান, তারপর একটা deposit দিয়ে দেখুন
5. একই account দিয়ে কম্পিউটারের ব্রাউজারে [ওয়েব version](https://imsopneelakash.github.io/Minubank/) খুলে দেখুন হিসাবটা sync হয়েছে কিনা

## মনে রাখবেন
- ওয়েব version update দিলে APK-ও নিজে থেকে update হয়ে যাবে (APK live ওয়েবটাই load করে) — বারবার install লাগবে না
- শুধু Android-এর নিজস্ব অংশ (icon, login bridge) বদলালে নতুন APK লাগবে, একই লিংক থেকে
- হিসাব শুধু আপনার Google account-এর — অন্য কেউ MinuBank-এ login করলেও সে শুধু নিজের খালি হিসাবই দেখবে
