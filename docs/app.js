(() => {
  "use strict";

  const PACKAGE_ID = "com.aistudio.videoearnbd.vkrqzm";
  const MIN_VALID_APK_BYTES = 1000000;

  const I18N = {
    bn: {
      langBtn: "English",
      brandTag: "অফিসিয়াল Android APK",
      navDownload: "ডাউনলোড",
      navScreens: "স্ক্রিনশট",
      navFeatures: "ফিচার",
      navInstall: "ইনস্টল গাইড",
      navPwa: "ওয়েব শর্টকাট",
      navFaq: "প্রশ্নোত্তর",
      statusChecking: "সর্বশেষ Signed Release APK যাচাই করা হচ্ছে...",
      statusReady: "স্বাক্ষর যাচাইকৃত Official Signed Release APK প্রস্তুত",
      statusPending: "Signed Release APK এখনো প্রকাশিত হয়নি (অপেক্ষমাণ)",
      statusDebugBlocked: "নিরাপত্তার জন্য Debug APK ব্লক করা হয়েছে — Release APK প্রয়োজন",
      statusError: "রিলিজ তথ্য লোড করা যায়নি — পুনরায় চেষ্টা করুন",
      heroTitlePlain: "VideoEarn BD Official APK ডাউনলোড করুন",
      heroSubtitle:
        "বাংলাদেশের নিজস্ব শর্ট-ভিডিও ক্রিয়েটর ও রিওয়ার্ড অ্যান্ড্রয়েড অ্যাপ। শর্ট ভিডিও দেখুন, নিজের ভিডিও আপলোড করুন এবং bKash, Nagad বা Rocket-এর মাধ্যমে সহজেই আয় করুন।",
      copyBtn: "কপি",
      metaVersionLabel: "ভার্সন (Version)",
      metaSizeLabel: "ফাইলের সাইজ",
      metaDateLabel: "রিলিজ তারিখ",
      metaMinSdkLabel: "ন্যূনতম Android",
      downloadBtnReady: "Download VideoEarn BD APK",
      downloadBtnPending: "Signed Release APK প্রস্তুত হচ্ছে",
      noticeReady:
        "সর্বশেষ যাচাইকৃত Signed Release APK সরাসরি স্থায়ী GitHub Releases থেকে নিরাপদ HTTPS লিংকে ডাউনলোড হবে।",
      noticePending:
        "নিরাপত্তার স্বার্থে কোনো ডেমো বা ভুয়া APK লিংক দেওয়া হয়নি। GitHub Releases-এ Signed Release APK প্রকাশিত হওয়ার সাথে সাথেই এই ডাউনলোড বাটনটি স্বয়ংক্রিয়ভাবে চালু হবে।",
      noticeDebugBlocked:
        "সর্বশেষ রিলিজে শুধুমাত্র Debug APK পাওয়া গেছে। আপনার নির্দেশ অনুযায়ী প্রকৃত Release Keystore দিয়ে Signed Release APK তৈরি না হওয়া পর্যন্ত ডাউনলোড বাটন বন্ধ রাখা হয়েছে।",
      verifySigBtn: "🔐 Signature ও SHA-256 দেখুন",
      refreshReleaseBtn: "↻ সর্বশেষ রিলিজ রিফ্রেশ",
      guideQuickBtn: "📱 ইনস্টল নিয়ম",
      githubReleaseBtn: "📦 GitHub Release পেজ",
      checksumInfo:
        "ডাউনলোডের পর ফাইলের ডিজিটাল স্বাক্ষর মিলিয়ে নিশ্চিত হতে পারেন যে এটি আসল VideoEarn BD APK:",
      copyShaBtn: "📋 SHA-256 কপি",
      verifyFileBtn: "🛡 ডাউনলোড করা APK ফাইল যাচাই করুন",
      updateCheckLabel: "আপনার ফোনের বর্তমান ভার্সন পরীক্ষা করুন:",
      optNotInstalled: "এখনো ইনস্টল করিনি",
      updatePendingHint:
        "একই Package ID ও Signing Certificate থাকায় নতুন APK ইনস্টল করলে আপনার পূর্বের ডেটা অক্ষত থাকবে।",
      showcaseSub: "শর্ট ভিডিও, ক্রিয়েটর আপলোড ও দ্রুত মোবাইল ওয়ালেট পেআউট",
      screensEyebrow: "অ্যাপ প্রিভিউ",
      screensTitle: "VideoEarn BD অ্যাপের ভেতরের অভিজ্ঞতা",
      screensDesc:
        "দ্রুত ভিডিও স্ট্রিমিং, নিরাপদ Firebase অ্যাকাউন্ট, ক্লাউড মিডিয়া আপলোড এবং বাংলাদেশি মোবাইল ব্যাংকিং ওয়ালেট—সবকিছু এক অ্যাপেই।",
      scr1Badge: "ভিডিও ফিড",
      scr1Title: "শর্ট ভিডিও দেখুন ও কয়েন জমান",
      scr1Desc: "ফুল-স্ক্রিন ExoPlayer ভিডিও ফিড, লাইক, কমেন্ট ও রিয়েল-টাইম ওয়াচ রিওয়ার্ড।",
      scr2Badge: "BDT ওয়ালেট",
      scr2Title: "bKash, Nagad ও Rocket উইথড্র",
      scr2Desc: "সুরক্ষিত ব্যালেন্স হিসাব ও TrxID-যাচাইকৃত উইথড্রয়াল ট্র্যাকিং সিস্টেম।",
      scr3Badge: "ক্রিয়েটর আপলোড",
      scr3Title: "গ্যালারি থেকে ভিডিও ও ছবি আপলোড",
      scr3Desc: "ক্লাউড আপলোড ও স্বয়ংক্রিয় পাবলিক ফিড সিঙ্ক—সব ডিভাইসে তাৎক্ষণিক প্রদর্শিত হয়।",
      scr4Badge: "সুরক্ষিত অ্যাকাউন্ট",
      scr4Title: "Google লগইন, OTP ও রেফারাল",
      scr4Desc: "সহজ Google Sign-In, Phone OTP এবং বন্ধুদের আমন্ত্রণ জানিয়ে অতিরিক্ত বোনাস।",
      featuresEyebrow: "মূল বৈশিষ্ট্য",
      featuresTitle: "কেন VideoEarn BD Official App ব্যবহার করবেন?",
      feat1Title: "স্মুথ শর্ট ভিডিও অভিজ্ঞতা",
      feat1Desc: "কম ডেটা খরচে দ্রুত বাফার-মুক্ত শর্ট ভিডিও দেখা এবং তাৎক্ষণিক এনগেজমেন্ট সুবিধা।",
      feat2Title: "বাংলাদেশি পেমেন্ট সাপোর্ট",
      feat2Desc: "bKash, Nagad এবং Rocket-এর মাধ্যমে সহজে টাকা উত্তোলনের আবেদন ও লাইভ স্ট্যাটাস দেখা যায়।",
      feat3Title: "যাচাইকৃত Signed Release APK",
      feat3Desc: "প্রতিটি রিলিজ APK ডিজিটাল কীস্টোর দিয়ে স্বাক্ষরিত ও apksigner দ্বারা যাচাইকৃত—কোনো মডিফাইড ফাইল নয়।",
      feat4Title: "স্বয়ংক্রিয় সর্বশেষ আপডেট",
      feat4Desc: "নতুন ভার্সন রিলিজ হলেই এই ওয়েবসাইটে নতুন ভার্সন, সাইজ ও স্থায়ী ডাউনলোড লিংক আপডেট হয়।",
      feat5Title: "রেফারাল ও ক্রিয়েটর বোনাস",
      feat5Desc: "নিজের কোড শেয়ার করে টিম গড়ুন এবং নিয়মিত শর্ট-ভিডিও তৈরি করে দর্শকদের কাছে পৌঁছান।",
      feat6Title: "সব ব্রাউজার ও ফোনে সহজ ব্যবহার",
      feat6Desc:
        "Google Chrome, Firefox, Samsung Internet সহ যেকোনো মোবাইল ও কম্পিউটার ব্রাউজারে সহজেই ডাউনলোডযোগ্য।",
      installEyebrow: "ইনস্টল নির্দেশিকা",
      installTitle: "Android ফোনে নিরাপদভাবে APK ইনস্টল করার ধাপ",
      installDesc:
        "Chrome, Firefox বা Samsung Internet ব্রাউজার ব্যবহার করে সরাসরি অফিসিয়াল ওয়েবসাইট থেকে APK ডাউনলোড ও ইনস্টল করতে নিচের ৪টি ছবিসহ ধাপ অনুসরণ করুন।",
      step1Title: "অফিসিয়াল APK ডাউনলোড করুন",
      step1Desc:
        'উপরের সবুজ "Download VideoEarn BD APK" বাটনে ট্যাপ করে Chrome, Firefox বা Samsung Internet দিয়ে VideoEarnBD.apk ডাউনলোড করুন।',
      step2Title: "ডাউনলোড করা ফাইল খুলুন",
      step2Desc:
        "ব্রাউজারের Downloads তালিকা বা নোটিফিকেশন বার থেকে ডাউনলোড শেষ হওয়া VideoEarnBD.apk ফাইলটিতে ট্যাপ করুন।",
      step3Title: "Install Unknown Apps অনুমতি দিন",
      step3Desc:
        "Android চাইলে Settings-এ গিয়ে Allow from this source (আপনার ব্রাউজার) একবার চালু করে ব্যাক করুন।",
      step4Title: "ইনস্টল করে ওপেন করুন",
      step4Desc:
        "Install চাপুন। ইনস্টল শেষে Google বা Phone OTP দিয়ে লগইন করে VideoEarn BD ব্যবহার শুরু করুন।",
      securityWarnTitle: "⚠ নিরাপত্তার জন্য সতর্কতা — শুধু অফিসিয়াল ওয়েবসাইট থেকেই APK নিন",
      securityWarnBody:
        "অন্য কোনো থার্ড-পার্টি ওয়েবসাইট, টেলিগ্রাম গ্রুপ বা অজানা লিংক থেকে VideoEarn BD-এর মডিফাইড/আনঅফিসিয়াল APK ডাউনলোড করবেন না। সর্বদা এই অফিসিয়াল HTTPS ওয়েবসাইট থেকে প্যাকেজ আইডি (com.aistudio.videoearnbd.vkrqzm) ও SHA-256 মিলিয়ে ইনস্টল করুন।",
      pwaBadge: "ব্রাউজার ওয়েবসাইট শর্টকাট (PWA) • Android APK নয়",
      pwaTitle: "এই অফিসিয়াল ডাউনলোড ওয়েবসাইটটি Home Screen-এ সংরক্ষণ করুন",
      pwaDesc:
        "এটি শুধুমাত্র এই অফিসিয়াল ওয়েবপোর্টাল দ্রুত খোলার ও নতুন APK আপডেট দেখার ব্রাউজার শর্টকাট—এটি আসল VideoEarn BD Android APK অ্যাপের বিকল্প নয়। সম্পূর্ণ অ্যাপ ও রিওয়ার্ড ফিচার পেতে উপরের মূল Android APK-টি ডাউনলোড করে ইনস্টল করুন।",
      pwaBtn: "📲 ওয়েবসাইট শর্টকাট যোগ করুন (PWA)",
      pwaHint: 'Chrome, Samsung Internet বা Edge মেনু থেকে "Add to Home screen" দিয়েও যোগ করা যায়।',
      faqEyebrow: "সচরাচর জিজ্ঞাসা",
      faqTitle: "VideoEarn BD APK সম্পর্কিত প্রশ্নোত্তর",
      faq1Q: "১. ওয়েবসাইটে ডাউনলোড বাটন বন্ধ দেখালে কী করব?",
      faq1A:
        "আমরা কোনো ভুয়া বা ডেমো APK দেই না। যখনই ডেভেলপার GitHub Releases-এ সর্বশেষ Signed Release APK প্রকাশ করবেন, কয়েক সেকেন্ডের মধ্যেই বাটনটি স্বয়ংক্রিয়ভাবে সবুজ ও সক্রিয় হয়ে যাবে।",
      faq2Q: "২. এটি কি আসল ও নিরাপদ VideoEarn BD অ্যাপ?",
      faq2A:
        "হ্যাঁ। প্রতিটি ফাইল অফিসিয়াল প্যাকেজ আইডি (com.aistudio.videoearnbd.vkrqzm) এবং Release Keystore স্বাক্ষর (SHA-256) যাচাইয়ের পর সরাসরি GitHub Releases থেকে সরবরাহ করা হয়।",
      faq3Q: "৩. Play Store ছাড়া APK ইনস্টল করলে ফোনে সতর্কতা এলে কী করব?",
      faq3A:
        'Android-এ যেকোনো ওয়েবসাইট থেকে APK ডাউনলোডে Chrome একবার সতর্কতা দেখায়। আমাদের অফিসিয়াল HTTPS সাইট থেকে ডাউনলোড করলে নিশ্চিন্তে "Download anyway" ও "Install" করতে পারেন।',
      faq4Q: "৪. নতুন আপডেট এলে কীভাবে পাব?",
      faq4A:
        "এই একই লিংক বুকমার্ক করে রাখুন। প্রতিবার নতুন Release APK প্রকাশ হওয়ার সাথে সাথেই এই পেজ স্বয়ংক্রিয়ভাবে নতুন ভার্সন ও ডাউনলোড লিংক দেখাবে।",
      footerNote:
        "প্যাকেজ আইডি: com.aistudio.videoearnbd.vkrqzm • বিনামূল্যে HTTPS ও স্থায়ী GitHub Releases ডাউনলোড।",
      toastCopied: "Package ID কপি করা হয়েছে",
      toastShaCopied: "SHA-256 তথ্য কপি করা হয়েছে",
      toastRefreshed: "সর্বশেষ রিলিজ তথ্য পরীক্ষা করা হয়েছে",
      toastPwaManual: 'ব্রাউজারের ⋮ মেনু থেকে "Add to Home screen" চাপুন (শুধু ওয়েবসাইট শর্টকাটের জন্য)'
    },
    en: {
      langBtn: "বাংলা",
      brandTag: "Official Android APK",
      navDownload: "Download",
      navScreens: "Screenshots",
      navFeatures: "Features",
      navInstall: "Install Guide",
      navPwa: "Web Shortcut",
      navFaq: "FAQ",
      statusChecking: "Verifying latest Signed Release APK...",
      statusReady: "Verified Official Signed Release APK Ready",
      statusPending: "Signed Release APK Pending Publication",
      statusDebugBlocked: "Debug APK Blocked — Release Keystore Signed APK Required",
      statusError: "Could not refresh release metadata — please retry",
      heroTitlePlain: "Download Official VideoEarn BD APK",
      heroSubtitle:
        "Bangladesh's short-video creator and reward Android app. Watch short reels, publish your own videos, and withdraw BDT rewards via bKash, Nagad, or Rocket.",
      copyBtn: "Copy",
      metaVersionLabel: "Version",
      metaSizeLabel: "File Size",
      metaDateLabel: "Release Date",
      metaMinSdkLabel: "Min Android",
      downloadBtnReady: "Download VideoEarn BD APK",
      downloadBtnPending: "Awaiting Signed Release APK",
      noticeReady:
        "Downloads the latest signature-verified Signed Release APK directly from permanent GitHub Releases HTTPS hosting.",
      noticePending:
        "No demo or fake APK links are ever shown. This download button unlocks automatically once the Signed Release APK is published on GitHub Releases.",
      noticeDebugBlocked:
        "Only a debug-signed build was detected in the latest release. The download button stays locked until a genuine Release-Keystore signed APK is published.",
      verifySigBtn: "🔐 View Signature & SHA-256",
      refreshReleaseBtn: "↻ Refresh Release",
      guideQuickBtn: "📱 Install Steps",
      githubReleaseBtn: "📦 GitHub Release",
      checksumInfo:
        "Verify the APK package ID, signing certificate SHA-256, and file SHA-256 after downloading:",
      copyShaBtn: "📋 Copy SHA-256",
      verifyFileBtn: "🛡 Verify Downloaded APK File",
      updateCheckLabel: "Check your currently installed version:",
      optNotInstalled: "Not installed yet",
      updatePendingHint:
        "Because Package ID and Signing Certificate remain identical, installing updates preserves your existing app data.",
      showcaseSub: "Short videos, creator uploads & fast mobile wallet payouts",
      screensEyebrow: "App Preview",
      screensTitle: "Inside the VideoEarn BD Experience",
      screensDesc:
        "Smooth short-video playback, secure Firebase accounts, cloud uploads, and local wallet payouts in one lightweight Android app.",
      scr1Badge: "Video Feed",
      scr1Title: "Watch Reels & Earn Rewards",
      scr1Desc: "Full-screen ExoPlayer video feed with likes, comments, and watch progress rewards.",
      scr2Badge: "BDT Wallet",
      scr2Title: "bKash, Nagad & Rocket Payouts",
      scr2Desc: "Protected balance ledger and TrxID-verified withdrawal tracking.",
      scr3Badge: "Creator Upload",
      scr3Title: "Upload Videos & Photos from Gallery",
      scr3Desc: "Cloud media uploads synchronized automatically to the public feed across devices.",
      scr4Badge: "Secure Account",
      scr4Title: "Google Sign-In, OTP & Referrals",
      scr4Desc: "Native Google login, Firebase Phone OTP, and referral bonus rewards.",
      featuresEyebrow: "Key Features",
      featuresTitle: "Why Download VideoEarn BD Official App?",
      feat1Title: "Smooth Short-Video Playback",
      feat1Desc: "Low-data short video streaming optimized for Android phones across Bangladesh.",
      feat2Title: "Local Wallet Withdrawals",
      feat2Desc: "Request payouts cleanly via bKash, Nagad, or Rocket with live status updates.",
      feat3Title: "Cryptographically Signed APK",
      feat3Desc: "Every release is signed with the official upload keystore and verified via apksigner.",
      feat4Title: "Automatic Version Updates",
      feat4Desc: "Whenever a new release is published, this page automatically updates with the latest APK.",
      feat5Title: "Creator & Referral Rewards",
      feat5Desc: "Grow your audience by sharing short videos and inviting friends with your referral code.",
      feat6Title: "Works in Every Browser",
      feat6Desc:
        "Download directly from Google Chrome, Firefox, Samsung Internet, or any desktop/mobile browser.",
      installEyebrow: "Install Guide",
      installTitle: "How to Install APK Safely on Android",
      installDesc:
        "Follow these 4 visual steps to download and install the official signed APK using Chrome, Firefox, or Samsung Internet.",
      step1Title: "Download the Official APK",
      step1Desc:
        'Tap the green "Download VideoEarn BD APK" button above to download VideoEarnBD.apk via Chrome, Firefox, or Samsung Internet.',
      step2Title: "Open the Downloaded File",
      step2Desc: "Tap the completed VideoEarnBD.apk file in your browser Downloads list or notification bar.",
      step3Title: "Allow Unknown Apps Permission",
      step3Desc: "If prompted by Android, enable Allow from this source for your browser and return.",
      step4Title: "Install & Sign In",
      step4Desc: "Tap Install, then open VideoEarn BD and sign in with Google or Phone OTP.",
      securityWarnTitle: "⚠ Security Warning — Install Only from This Official Website",
      securityWarnBody:
        "Never install modified or unofficial APKs from third-party sites or unknown Telegram links. Always download over HTTPS from this official portal and verify Package ID (com.aistudio.videoearnbd.vkrqzm) and SHA-256.",
      pwaBadge: "Browser Website Shortcut (PWA) • Not the Android APK",
      pwaTitle: "Add This Official Portal to Your Home Screen",
      pwaDesc:
        "This adds a quick web shortcut to reopen this download portal and check for new APK releases—it is NOT a replacement for the native VideoEarn BD Android APK app above.",
      pwaBtn: "📲 Add Website Shortcut (PWA)",
      pwaHint: 'You can also use "Add to Home screen" from your Chrome, Samsung Internet, or Edge menu.',
      faqEyebrow: "FAQ",
      faqTitle: "Frequently Asked Questions",
      faq1Q: "1. Why is the download button disabled right now?",
      faq1A:
        "We never provide fake or placeholder APK files. As soon as a verified Signed Release APK is published to GitHub Releases, the button automatically activates.",
      faq2Q: "2. How do I know this APK is authentic and safe?",
      faq2A:
        "Every build is verified for package ID com.aistudio.videoearnbd.vkrqzm and official release certificate SHA-256 before being linked here.",
      faq3Q: "3. Chrome warned me about downloading an APK file. Is that normal?",
      faq3A:
        "Yes, Android Chrome shows a standard prompt for any APK outside Google Play. Downloading directly from this HTTPS official page gives you the untouched signed release.",
      faq4Q: "4. How do I get future app updates?",
      faq4A:
        "Bookmark this page. Every new official release automatically updates the version, size, and permanent download link here.",
      footerNote: "Package ID: com.aistudio.videoearnbd.vkrqzm • Free HTTPS & permanent GitHub Releases delivery.",
      toastCopied: "Package ID copied to clipboard",
      toastShaCopied: "SHA-256 details copied to clipboard",
      toastRefreshed: "Checked latest release status",
      toastPwaManual: 'Use your browser ⋮ menu -> "Add to Home screen" (portal shortcut only)'
    }
  };

  let currentLang = localStorage.getItem("videoearn_site_lang") === "en" ? "en" : "bn";
  let deferredInstallPrompt = null;
  let currentRelease = {
    status: "PENDING",
    versionName: "1.3",
    versionCode: 4,
    minAndroid: "Android 7.0+",
    fileSizeBytes: 0,
    publishedAt: "",
    apkDownloadUrl: "",
    releasePageUrl: "",
    sha256Digest: "",
    apkFileSha256: "",
    signingVerified: false
  };

  function el(id) {
    return document.getElementById(id);
  }

  function detectGitHubRepo() {
    const meta = document.querySelector('meta[name="videoearn-repo"]');
    const metaVal = meta ? (meta.getAttribute("content") || "").trim() : "";
    if (/^[a-zA-Z0-9_.-]+\/[a-zA-Z0-9_.-]+$/.test(metaVal)) {
      return metaVal;
    }
    const host = window.location.hostname || "";
    if (host.endsWith(".github.io")) {
      const owner = host.slice(0, -".github.io".length);
      const segments = (window.location.pathname || "/").split("/").filter(Boolean);
      const repo = segments.length > 0 ? segments[0] : `${owner}.github.io`;
      if (owner && repo) {
        return `${owner}/${repo}`;
      }
    }
    return "";
  }

  function formatBytesToMb(bytes) {
    if (!Number.isFinite(bytes) || bytes <= 0) {
      return "—";
    }
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function formatReleaseDate(isoDate) {
    if (!isoDate) {
      return "—";
    }
    const dt = new Date(isoDate);
    if (Number.isNaN(dt.getTime())) {
      return "—";
    }
    try {
      return new Intl.DateTimeFormat(currentLang === "bn" ? "bn-BD" : "en-US", {
        year: "numeric",
        month: "short",
        day: "numeric"
      }).format(dt);
    } catch (_) {
      return dt.toISOString().slice(0, 10);
    }
  }

  function showToast(msg) {
    const toast = el("toastBanner");
    if (!toast) return;
    toast.textContent = msg;
    toast.hidden = false;
    window.clearTimeout(showToast._timer);
    showToast._timer = window.setTimeout(() => {
      toast.hidden = true;
    }, 2800);
  }

  function updateSoftwareJsonLd() {
    const schemaScript = el("software-schema");
    if (!schemaScript) return;
    try {
      const parsed = JSON.parse(schemaScript.textContent || "{}");
      parsed.softwareVersion = currentRelease.versionName || "1.3";
      if (currentRelease.status === "AVAILABLE" && currentRelease.apkDownloadUrl) {
        parsed.downloadUrl = currentRelease.apkDownloadUrl;
        parsed.fileSize = formatBytesToMb(currentRelease.fileSizeBytes);
        if (currentRelease.publishedAt) {
          parsed.datePublished = currentRelease.publishedAt.slice(0, 10);
        }
      } else {
        delete parsed.downloadUrl;
        delete parsed.fileSize;
      }
      schemaScript.textContent = JSON.stringify(parsed, null, 2);
    } catch (_) {
      // Ignore schema parse errors
    }
  }

  function renderUpdateCheck() {
    const select = el("installedVersionSelect");
    const msg = el("updateCheckMsg");
    if (!select || !msg) return;

    const val = select.value;
    const isReady =
      currentRelease.status === "AVAILABLE" &&
      currentRelease.signingVerified === true &&
      Number(currentRelease.fileSizeBytes) >= MIN_VALID_APK_BYTES;
    const latestCode = Number(currentRelease.versionCode) || 4;
    const latestName = currentRelease.versionName || "1.3";

    if (val === "none") {
      msg.textContent = I18N[currentLang].updatePendingHint;
      msg.style.color = "";
      return;
    }

    const installedCode = Number(val);
    if (!isReady) {
      msg.textContent =
        currentLang === "bn"
          ? `নতুন Signed Release APK (v${latestName}) GitHub Releases-এ প্রকাশিত হলে এখান থেকে আপডেট করতে পারবেন।`
          : `Once Signed Release APK (v${latestName}) is published to GitHub Releases, you can update here without losing app data.`;
      msg.style.color = "#fde68a";
    } else if (installedCode < latestCode) {
      msg.textContent =
        currentLang === "bn"
          ? `নতুন আপডেট পাওয়া গেছে! v${latestName} (Build ${latestCode}) ইনস্টল করতে উপরের সবুজ Download বাটনে ট্যাপ করুন—আপনার আগের ডেটা মুছবে না।`
          : `Update available! Tap Download above to upgrade to v${latestName} (Build ${latestCode}) while keeping your existing app data.`;
      msg.style.color = "#86efac";
    } else {
      msg.textContent =
        currentLang === "bn"
          ? `আপনার ফোনে সর্বশেষ প্রকাশিত ভার্সনটিই (v${latestName}) ইনস্টল করা আছে।`
          : `You already have the latest released version (v${latestName}) installed.`;
      msg.style.color = "#1ad1a5";
    }
  }

  function renderReleaseState() {
    const dict = I18N[currentLang];
    const pill = el("releaseStatusPill");
    const statusText = el("releaseStatusText");
    const btn = el("downloadApkBtn");
    const btnText = el("downloadBtnText");
    const notice = el("releaseNoticeText");
    const versionEl = el("metaVersionValue");
    const sizeEl = el("metaSizeValue");
    const dateEl = el("metaDateValue");
    const minSdkEl = el("metaMinSdkValue");
    const shaEl = el("sha256Text");
    const fileShaEl = el("apkFileShaText");
    const releaseLinkEl = el("githubReleaseLink");

    const verLabel = currentRelease.versionCode
      ? `v${currentRelease.versionName} (Build ${currentRelease.versionCode})`
      : `v${currentRelease.versionName || "1.3"}`;
    if (versionEl) versionEl.textContent = verLabel;
    if (sizeEl) sizeEl.textContent = formatBytesToMb(currentRelease.fileSizeBytes);
    if (dateEl) dateEl.textContent = formatReleaseDate(currentRelease.publishedAt);
    if (minSdkEl) minSdkEl.textContent = currentRelease.minAndroid || "Android 7.0+";

    const isVerifiedAvailable =
      currentRelease.status === "AVAILABLE" &&
      currentRelease.signingVerified === true &&
      typeof currentRelease.apkDownloadUrl === "string" &&
      currentRelease.apkDownloadUrl.startsWith("https://") &&
      Number(currentRelease.fileSizeBytes) >= MIN_VALID_APK_BYTES;

    if (isVerifiedAvailable) {
      if (pill) pill.className = "status-pill";
      if (statusText) statusText.textContent = dict.statusReady;
      if (btn) {
        btn.classList.remove("is-disabled");
        btn.setAttribute("aria-disabled", "false");
        btn.setAttribute("href", currentRelease.apkDownloadUrl);
        btn.setAttribute("download", "VideoEarnBD.apk");
      }
      if (btnText) {
        btnText.textContent = `${dict.downloadBtnReady} (v${currentRelease.versionName})`;
      }
      if (notice) {
        notice.className = "release-notice";
        notice.textContent = dict.noticeReady;
      }
      if (shaEl) {
        shaEl.textContent = currentRelease.sha256Digest
          ? `Signer SHA-256: ${currentRelease.sha256Digest}`
          : `Package: ${PACKAGE_ID} (Verified Signed Release APK)`;
      }
      if (fileShaEl) {
        fileShaEl.textContent = currentRelease.apkFileSha256
          ? `APK File SHA-256: ${currentRelease.apkFileSha256}`
          : currentLang === "bn"
          ? "APK File SHA-256: সাইট ডিপ্লয় সম্পন্ন হলে স্বয়ংক্রিয়ভাবে যুক্ত হবে"
          : "APK File SHA-256: Populated automatically by Pages release sync";
      }
      if (releaseLinkEl && currentRelease.releasePageUrl && currentRelease.releasePageUrl.startsWith("https://")) {
        releaseLinkEl.setAttribute("href", currentRelease.releasePageUrl);
        releaseLinkEl.setAttribute("target", "_blank");
        releaseLinkEl.setAttribute("rel", "noopener noreferrer");
        releaseLinkEl.textContent = dict.githubReleaseBtn;
      }
    } else {
      const isDebugBlocked = currentRelease.status === "DEBUG_BLOCKED";
      if (pill) {
        pill.className = isDebugBlocked ? "status-pill is-error" : "status-pill is-pending";
      }
      if (statusText) {
        statusText.textContent = isDebugBlocked ? dict.statusDebugBlocked : dict.statusPending;
      }
      if (btn) {
        btn.classList.add("is-disabled");
        btn.setAttribute("aria-disabled", "true");
        btn.removeAttribute("href");
        btn.removeAttribute("download");
      }
      if (btnText) btnText.textContent = dict.downloadBtnPending;
      if (notice) {
        notice.className = "release-notice is-pending";
        notice.textContent = isDebugBlocked ? dict.noticeDebugBlocked : dict.noticePending;
      }
      if (shaEl) {
        shaEl.textContent =
          currentLang === "bn"
            ? "Signer SHA-256: Signed Release প্রকাশের পর স্বয়ংক্রিয়ভাবে প্রদর্শিত হবে"
            : "Signer SHA-256: Displayed automatically once Signed Release is published";
      }
      if (fileShaEl) {
        fileShaEl.textContent =
          currentLang === "bn"
            ? "APK File SHA-256: Signed Release প্রকাশের পর স্বয়ংক্রিয়ভাবে প্রদর্শিত হবে"
            : "APK File SHA-256: Displayed automatically once Signed Release is published";
      }
      if (releaseLinkEl) {
        releaseLinkEl.setAttribute("href", "#install-guide");
        releaseLinkEl.removeAttribute("target");
        releaseLinkEl.removeAttribute("rel");
        releaseLinkEl.textContent = dict.guideQuickBtn;
      }
    }

    renderUpdateCheck();
    updateSoftwareJsonLd();
  }

  function applyLanguage(lang) {
    currentLang = lang === "en" ? "en" : "bn";
    localStorage.setItem("videoearn_site_lang", currentLang);
    document.documentElement.lang = currentLang;

    const dict = I18N[currentLang];
    const langBtnLabel = el("langToggleLabel");
    if (langBtnLabel) langBtnLabel.textContent = dict.langBtn;

    document.querySelectorAll("[data-i18n]").forEach((node) => {
      const key = node.getAttribute("data-i18n");
      if (key && dict[key]) {
        node.textContent = dict[key];
      }
    });

    const heroTitleEl = document.querySelector(".hero-title");
    if (heroTitleEl) {
      heroTitleEl.textContent = "";
      if (currentLang === "bn") {
        heroTitleEl.append("VideoEarn BD ");
        const span = document.createElement("span");
        span.className = "accent";
        span.textContent = "Official APK";
        heroTitleEl.appendChild(span);
        heroTitleEl.append(" ডাউনলোড করুন");
      } else {
        heroTitleEl.append("Download Official ");
        const span = document.createElement("span");
        span.className = "accent";
        span.textContent = "VideoEarn BD APK";
        heroTitleEl.appendChild(span);
      }
    }

    renderReleaseState();
  }

  function parseGitHubReleaseApi(rel) {
    if (!rel || typeof rel !== "object" || !Array.isArray(rel.assets)) {
      return null;
    }
    const apkAsset =
      rel.assets.find((a) => a && a.name === "VideoEarnBD.apk" && Number(a.size) >= MIN_VALID_APK_BYTES) ||
      rel.assets.find(
        (a) =>
          a &&
          typeof a.name === "string" &&
          a.name.toLowerCase().endsWith(".apk") &&
          Number(a.size) >= MIN_VALID_APK_BYTES
      );

    if (!apkAsset || typeof apkAsset.browser_download_url !== "string") {
      return null;
    }

    const body = typeof rel.body === "string" ? rel.body : "";
    const isDebugRelease =
      body.includes("Installable Debug-Signed APK") && !body.includes("Signed Release APK");
    if (isDebugRelease) {
      return {
        ...currentRelease,
        status: "DEBUG_BLOCKED",
        signingVerified: false,
        apkDownloadUrl: "",
        fileSizeBytes: 0
      };
    }

    const isSignedRelease = body.includes("Signed Release APK");
    if (!isSignedRelease) {
      return null;
    }

    const verMatch = body.match(/Version[^:]*:\s*`?([0-9]+\.[0-9]+(?:\.[0-9]+)?)\s*\((\d+)\)`?/i);
    const shaMatch = body.match(/APK Signer SHA-256[^:]*:\s*`?([0-9A-Fa-f:]{32,})`?/i);

    return {
      status: "AVAILABLE",
      versionName: verMatch ? verMatch[1] : currentRelease.versionName || "1.3",
      versionCode: verMatch ? Number(verMatch[2]) : currentRelease.versionCode || 4,
      minAndroid: "Android 7.0+",
      signingVerified: true,
      fileSizeBytes: Number(apkAsset.size) || 0,
      publishedAt: rel.published_at || rel.created_at || "",
      releaseTag: rel.tag_name || "latest",
      apkDownloadUrl: apkAsset.browser_download_url,
      releasePageUrl: rel.html_url || "",
      sha256Digest: shaMatch ? shaMatch[1].toUpperCase() : currentRelease.sha256Digest || "",
      apkFileSha256: currentRelease.apkFileSha256 || ""
    };
  }

  async function loadReleaseStatus(manualRefresh = false) {
    try {
      const localRes = await fetch("./release-info.json", { cache: "no-store" });
      if (localRes.ok) {
        const localData = await localRes.json();
        if (localData && typeof localData === "object") {
          currentRelease = { ...currentRelease, ...localData };
          renderReleaseState();
        }
      }
    } catch (_) {
      // Continue to live GitHub Releases check
    }

    const repo = detectGitHubRepo();
    if (repo) {
      try {
        const ghRes = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
          headers: { Accept: "application/vnd.github+json" },
          cache: "no-store"
        });
        if (ghRes.ok) {
          const ghJson = await ghRes.json();
          const parsed = parseGitHubReleaseApi(ghJson);
          if (parsed) {
            currentRelease = { ...currentRelease, ...parsed };
            renderReleaseState();
          }
        }
      } catch (_) {
        // Preserve verified state on transient network failure
      }
    }

    if (manualRefresh) {
      showToast(I18N[currentLang].toastRefreshed);
    }
  }

  async function handleLocalApkHashVerify(file) {
    const out = el("apkVerifyResult");
    if (!out || !file) return;
    if (!window.crypto || !window.crypto.subtle) {
      out.className = "verify-result";
      out.textContent =
        currentLang === "bn"
          ? "এই ব্রাউজারে HTTPS SHA-256 ক্যালকুলেশন সমর্থিত নয়।"
          : "Web Crypto SHA-256 is unavailable in this browser context.";
      return;
    }

    out.className = "verify-result";
    out.textContent =
      currentLang === "bn" ? "APK ফাইলের SHA-256 গণনা করা হচ্ছে..." : "Calculating APK file SHA-256...";

    try {
      const buf = await file.arrayBuffer();
      const digestBuf = await window.crypto.subtle.digest("SHA-256", buf);
      const actualHex = Array.from(new Uint8Array(digestBuf))
        .map((b) => b.toString(16).padStart(2, "0"))
        .join("")
        .toUpperCase();

      const expectedHex = (currentRelease.apkFileSha256 || "").replace(/[^0-9A-Fa-f]/g, "").toUpperCase();
      if (expectedHex) {
        if (actualHex === expectedHex) {
          out.className = "verify-result is-match";
          out.textContent =
            currentLang === "bn"
              ? `✓ যাচাই সফল! আপনার নির্বাচিত ফাইলটির SHA-256 হুবহু মিলে গেছে (${actualHex.slice(0, 16)}...)।`
              : `✓ Verified match! Your file SHA-256 matches the official release (${actualHex.slice(0, 16)}...).`;
        } else {
          out.className = "verify-result is-mismatch";
          out.textContent =
            currentLang === "bn"
              ? `✕ সতর্কতা: নির্বাচিত ফাইলটির SHA-256 (${actualHex.slice(0, 16)}...) অফিসিয়াল ফাইলের সাথে মেলেনি।`
              : `✕ Warning: File SHA-256 (${actualHex.slice(0, 16)}...) does not match the official release.`;
        }
      } else {
        out.className = "verify-result";
        out.textContent =
          currentLang === "bn"
            ? `নির্বাচিত ফাইল SHA-256: ${actualHex}`
            : `Selected file SHA-256: ${actualHex}`;
      }
    } catch (_) {
      out.className = "verify-result is-mismatch";
      out.textContent =
        currentLang === "bn" ? "ফাইলটি পড়া যায়নি।" : "Could not read the selected file.";
    }
  }

  function registerServiceWorker() {
    if ("serviceWorker" in navigator && window.location.protocol === "https:") {
      navigator.serviceWorker.register("./sw.js").catch(() => {
        // Silent fallback if unsupported
      });
    }
  }

  function wireControls() {
    window.addEventListener("beforeinstallprompt", (event) => {
      event.preventDefault();
      deferredInstallPrompt = event;
    });

    const langBtn = el("langToggleBtn");
    if (langBtn) {
      langBtn.addEventListener("click", () => {
        applyLanguage(currentLang === "bn" ? "en" : "bn");
      });
    }

    const copyBtn = el("copyPkgBtn");
    if (copyBtn) {
      copyBtn.addEventListener("click", async () => {
        try {
          await navigator.clipboard.writeText(PACKAGE_ID);
          showToast(I18N[currentLang].toastCopied);
        } catch (_) {
          showToast(PACKAGE_ID);
        }
      });
    }

    const copyShaBtn = el("copyShaBtn");
    if (copyShaBtn) {
      copyShaBtn.addEventListener("click", async () => {
        const text = [
          `Package: ${PACKAGE_ID}`,
          currentRelease.sha256Digest ? `Signer SHA-256: ${currentRelease.sha256Digest}` : "",
          currentRelease.apkFileSha256 ? `File SHA-256: ${currentRelease.apkFileSha256}` : ""
        ]
          .filter(Boolean)
          .join("\n");
        try {
          await navigator.clipboard.writeText(text);
          showToast(I18N[currentLang].toastShaCopied);
        } catch (_) {
          showToast(I18N[currentLang].toastShaCopied);
        }
      });
    }

    const verifyInput = el("apkVerifyInput");
    if (verifyInput) {
      verifyInput.addEventListener("change", () => {
        const file = verifyInput.files && verifyInput.files[0];
        if (file) {
          handleLocalApkHashVerify(file);
        }
      });
    }

    const updateSelect = el("installedVersionSelect");
    if (updateSelect) {
      updateSelect.addEventListener("change", renderUpdateCheck);
    }

    const sigBtn = el("toggleChecksumBtn");
    const drawer = el("checksumDrawer");
    if (sigBtn && drawer) {
      sigBtn.addEventListener("click", () => {
        const willShow = drawer.hidden;
        drawer.hidden = !willShow;
        sigBtn.setAttribute("aria-expanded", String(willShow));
      });
    }

    const refreshBtn = el("refreshReleaseBtn");
    if (refreshBtn) {
      refreshBtn.addEventListener("click", () => {
        loadReleaseStatus(true);
      });
    }

    const pwaBtn = el("installPwaBtn");
    if (pwaBtn) {
      pwaBtn.addEventListener("click", async () => {
        if (deferredInstallPrompt) {
          deferredInstallPrompt.prompt();
          try {
            await deferredInstallPrompt.userChoice;
          } catch (_) {
            // Ignore prompt dismissal
          }
          deferredInstallPrompt = null;
        } else {
          showToast(I18N[currentLang].toastPwaManual);
        }
      });
    }

    document.querySelectorAll(".faq-trigger").forEach((trigger) => {
      trigger.addEventListener("click", () => {
        const panel = trigger.nextElementSibling;
        if (!panel) return;
        const expanded = trigger.getAttribute("aria-expanded") === "true";
        trigger.setAttribute("aria-expanded", String(!expanded));
        panel.hidden = expanded;
        const iconSpan = trigger.lastElementChild;
        if (iconSpan) {
          iconSpan.textContent = expanded ? "+" : "−";
        }
      });
    });

    const dlBtn = el("downloadApkBtn");
    if (dlBtn) {
      dlBtn.addEventListener("click", (e) => {
        if (dlBtn.getAttribute("aria-disabled") === "true" || !dlBtn.getAttribute("href")) {
          e.preventDefault();
        }
      });
    }
  }

  document.addEventListener("DOMContentLoaded", () => {
    registerServiceWorker();
    wireControls();
    applyLanguage(currentLang);
    loadReleaseStatus(false);
  });
})();
