import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.security.KeyStore
import java.security.MessageDigest

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.videoearnbd.vkrqzm"
    minSdk = 24
    targetSdk = 37
    versionCode = 4
    versionName = "1.3"

    // Google Mobile Ads official public test App ID for safe preview builds.
    // Replace with your live AdMob App ID before Play Store release.
    manifestPlaceholders["ADMOB_APP_ID"] =
      System.getenv("ADMOB_APP_ID")?.takeIf { it.isNotBlank() }
        ?: "ca-app-pub-3940256099942544~3347511713"
    buildConfigField(
      "String",
      "ADMOB_REWARDED_AD_UNIT_ID",
      "\"${System.getenv("ADMOB_REWARDED_AD_UNIT_ID")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-3940256099942544/5224354917"}\""
    )
    buildConfigField(
      "String",
      "REWARD_BACKEND_BASE_URL",
      "\"${System.getenv("REWARD_BACKEND_BASE_URL") ?: ""}\""
    )
    // Optional free-tier Cloudinary unsigned upload config (no API secret in client APK).
    // Configure both in AI Studio Secrets or GitHub Secrets for cloud video/photo posting across devices.
    val cloudinaryCloudName = (System.getenv("CLOUDINARY_CLOUD_NAME") ?: "").trim()
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
    val cloudinaryUploadPreset = (System.getenv("CLOUDINARY_UPLOAD_PRESET") ?: "").trim()
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
    buildConfigField(
      "String",
      "CLOUDINARY_CLOUD_NAME",
      "\"$cloudinaryCloudName\""
    )
    buildConfigField(
      "String",
      "CLOUDINARY_UPLOAD_PRESET",
      "\"$cloudinaryUploadPreset\""
    )
    // Optional Meta Facebook Login SDK credentials (no fake defaults, never crashes when unset).
    // Configure both in AI Studio Secrets or GitHub Actions Secrets once Meta App is ready.
    val fbAppId = (System.getenv("FACEBOOK_APP_ID") ?: "").trim().filter { it.isDigit() }
    val fbClientToken = (System.getenv("FACEBOOK_CLIENT_TOKEN") ?: "").trim()
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
    buildConfigField("String", "FACEBOOK_APP_ID", "\"$fbAppId\"")
    buildConfigField("String", "FACEBOOK_CLIENT_TOKEN", "\"$fbClientToken\"")
    manifestPlaceholders["FACEBOOK_LOGIN_SCHEME"] =
      if (fbAppId.isNotEmpty()) "fb$fbAppId" else "fb-unconfigured"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: System.getenv("STORE_PASSWORD")
      val type = System.getenv("STORE_TYPE")
      if (!type.isNullOrBlank()) {
        storeType = type
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Hard guardrail: refuse to build a debug APK with the wrong Firebase project or wrong debug keystore SHA-1.
val verifyFirebaseAndSigningIdentity by tasks.registering {
  group = "verification"
  description = "Verifies app/google-services.json and debug.keystore match gen-lang-client-0692126933 and expected SHA-1."
  val gsFile = file("google-services.json")
  val ksFile = rootProject.file("debug.keystore")
  doLast {
    val expectedPkg = "com.aistudio.videoearnbd.vkrqzm"
    val expectedProjectId = "gen-lang-client-0692126933"
    val expectedSha1Norm = "9f55234e56d1791c88de6a2a28e564ac3031d502"

    if (!gsFile.isFile) {
      throw GradleException("MISSING app/google-services.json! Expected Firebase project: $expectedProjectId")
    }
    @Suppress("UNCHECKED_CAST")
    val parsed = groovy.json.JsonSlurper().parse(gsFile) as Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    val projectInfo = parsed["project_info"] as? Map<String, Any?>
    val actualProjectId = projectInfo?.get("project_id")?.toString().orEmpty()
    if (actualProjectId != expectedProjectId) {
      throw GradleException(
        "WRONG FIREBASE PROJECT in app/google-services.json! Actual='$actualProjectId', Expected='$expectedProjectId'. " +
          "Do NOT use regal-airship-jlhpf."
      )
    }
    @Suppress("UNCHECKED_CAST")
    val clients = (parsed["client"] as? List<Map<String, Any?>>).orEmpty()
    val matchingClient = clients.firstOrNull { client ->
      @Suppress("UNCHECKED_CAST")
      val clientInfo = client["client_info"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
      androidInfo?.get("package_name")?.toString() == expectedPkg
    } ?: throw GradleException(
      "WRONG PACKAGE in app/google-services.json! Expected package_name='$expectedPkg' inside project '$expectedProjectId'."
    )
    @Suppress("UNCHECKED_CAST")
    val oauthClients = (matchingClient["oauth_client"] as? List<Map<String, Any?>>).orEmpty()
    val hasWebClient = oauthClients.any { (it["client_type"] as? Number)?.toInt() == 3 }
    if (!hasWebClient) {
      throw GradleException("app/google-services.json is missing Web OAuth client (client_type=3) for project '$expectedProjectId'.")
    }
    val hasExpectedSha1 = oauthClients.any { client ->
      @Suppress("UNCHECKED_CAST")
      val androidInfo = client["android_info"] as? Map<String, Any?>
      val hash = androidInfo?.get("certificate_hash")?.toString()?.replace(":", "")?.lowercase().orEmpty()
      (client["client_type"] as? Number)?.toInt() == 1 && hash == expectedSha1Norm
    }
    if (!hasExpectedSha1) {
      throw GradleException(
        "app/google-services.json is missing Android OAuth SHA-1 '$expectedSha1Norm' for package '$expectedPkg'."
      )
    }

    if (!ksFile.isFile) {
      throw GradleException("MISSING debug.keystore! Cannot verify expected SHA-1 '$expectedSha1Norm'.")
    }
    val ks = KeyStore.getInstance(KeyStore.getDefaultType())
    ksFile.inputStream().use { input -> ks.load(input, "android".toCharArray()) }
    val cert = ks.getCertificate("androiddebugkey")
      ?: throw GradleException("debug.keystore is missing alias 'androiddebugkey'.")
    val actualSha1Norm = MessageDigest.getInstance("SHA-1")
      .digest(cert.encoded)
      .joinToString("") { b -> "%02x".format(b) }
    if (actualSha1Norm != expectedSha1Norm) {
      val actualColon = actualSha1Norm.chunked(2).joinToString(":") { it.uppercase() }
      val expectedColon = expectedSha1Norm.chunked(2).joinToString(":") { it.uppercase() }
      throw GradleException(
        "WRONG debug.keystore SHA-1! Actual='$actualColon', Expected='$expectedColon'. " +
          "Restore the matching keystore via debug.keystore.base64 / DEBUG_KEYSTORE_BASE64."
      )
    }
  }
}

// Hard guardrail for Release builds: require Firebase identity + real non-debug Release Keystore & signing env.
val verifyFirebaseAndSigningIdentityRelease by tasks.registering {
  group = "verification"
  description = "Verifies Firebase config and requires a valid, non-debug Release Keystore before building release APK."
  val gsFile = file("google-services.json")
  val defaultKsFile = rootProject.file("my-upload-key.jks")
  doLast {
    val expectedPkg = "com.aistudio.videoearnbd.vkrqzm"
    val expectedProjectId = "gen-lang-client-0692126933"
    val expectedDebugSha1Norm = "9f55234e56d1791c88de6a2a28e564ac3031d502"

    if (!gsFile.isFile) {
      throw GradleException("MISSING app/google-services.json! Expected Firebase project: $expectedProjectId")
    }
    @Suppress("UNCHECKED_CAST")
    val parsed = groovy.json.JsonSlurper().parse(gsFile) as Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    val projectInfo = parsed["project_info"] as? Map<String, Any?>
    val actualProjectId = projectInfo?.get("project_id")?.toString().orEmpty()
    if (actualProjectId != expectedProjectId) {
      throw GradleException(
        "WRONG FIREBASE PROJECT in app/google-services.json! Actual='$actualProjectId', Expected='$expectedProjectId'. " +
          "Do NOT use regal-airship-jlhpf."
      )
    }
    @Suppress("UNCHECKED_CAST")
    val clients = (parsed["client"] as? List<Map<String, Any?>>).orEmpty()
    val matchingClient = clients.firstOrNull { client ->
      @Suppress("UNCHECKED_CAST")
      val clientInfo = client["client_info"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
      androidInfo?.get("package_name")?.toString() == expectedPkg
    } ?: throw GradleException(
      "WRONG PACKAGE in app/google-services.json! Expected package_name='$expectedPkg' inside project '$expectedProjectId'."
    )
    @Suppress("UNCHECKED_CAST")
    val oauthClients = (matchingClient["oauth_client"] as? List<Map<String, Any?>>).orEmpty()
    val hasWebClient = oauthClients.any { (it["client_type"] as? Number)?.toInt() == 3 }
    if (!hasWebClient) {
      throw GradleException("app/google-services.json is missing Web OAuth client (client_type=3) for project '$expectedProjectId'.")
    }
    val registeredSha1s = oauthClients.mapNotNull { client ->
      if ((client["client_type"] as? Number)?.toInt() != 1) return@mapNotNull null
      @Suppress("UNCHECKED_CAST")
      val androidInfo = client["android_info"] as? Map<String, Any?>
      androidInfo?.get("certificate_hash")?.toString()?.replace(":", "")?.lowercase()?.takeIf { it.isNotBlank() }
    }

    val keystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() } ?: defaultKsFile.absolutePath
    val ksFile = File(keystorePath)
    if (!ksFile.isFile || ksFile.length() == 0L) {
      throw GradleException(
        "MISSING RELEASE KEYSTORE: '$keystorePath' does not exist or is empty. " +
          "Signed Release APK builds strictly require a real Release Keystore (my-upload-key.jks / KEYSTORE_PATH). " +
          "Debug keystore fallback is forbidden."
      )
    }
    val storePass = System.getenv("STORE_PASSWORD")
    if (storePass.isNullOrBlank()) {
      throw GradleException(
        "MISSING STORE_PASSWORD: Release signing requires STORE_PASSWORD environment variable / secret."
      )
    }
    val alias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
    val keyPass = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: storePass
    val storeType = System.getenv("STORE_TYPE")?.takeIf { it.isNotBlank() }

    val ks = try {
      if (storeType != null) {
        KeyStore.getInstance(storeType).apply {
          ksFile.inputStream().use { input -> load(input, storePass.toCharArray()) }
        }
      } else {
        KeyStore.getInstance(ksFile, storePass.toCharArray())
      }
    } catch (e: Exception) {
      throw GradleException(
        "INVALID RELEASE KEYSTORE OR PASSWORD: Failed to open '$keystorePath' (${e.javaClass.simpleName}). " +
          "Verify STORE_PASSWORD and STORE_TYPE without committing secrets."
      )
    }

    if (!ks.isKeyEntry(alias)) {
      throw GradleException(
        "INVALID RELEASE KEY_ALIAS: Alias '$alias' was not found as a PrivateKeyEntry in '$keystorePath'."
      )
    }
    try {
      ks.getKey(alias, keyPass.toCharArray())
        ?: throw GradleException("Private key entry for alias '$alias' returned null.")
    } catch (e: GradleException) {
      throw e
    } catch (e: Exception) {
      throw GradleException(
        "INVALID RELEASE KEY_PASSWORD: Could not unlock private key for alias '$alias' (${e.javaClass.simpleName})."
      )
    }

    val cert = ks.getCertificate(alias)
      ?: throw GradleException("Release keystore alias '$alias' has no certificate attached.")
    val actualSha1Norm = MessageDigest.getInstance("SHA-1")
      .digest(cert.encoded)
      .joinToString("") { b -> "%02x".format(b) }
    if (actualSha1Norm == expectedDebugSha1Norm) {
      throw GradleException(
        "DEBUG KEYSTORE REJECTED: Release signing keystore matches the Android Debug SHA-1! " +
          "You must provide a real private Release Keystore."
      )
    }
    if (actualSha1Norm !in registeredSha1s) {
      val actualColon = actualSha1Norm.chunked(2).joinToString(":") { it.uppercase() }
      org.gradle.api.logging.Logging.getLogger("verifyRelease").warn(
        "WARNING: Release Keystore SHA-1 ($actualColon) is not yet listed in app/google-services.json. " +
          "Add it to Firebase Console (gen-lang-client-0692126933) so Google Sign-In works in the signed release APK."
      )
    }
  }
}

tasks.matching { it.name == "preDebugBuild" }.configureEach {
  dependsOn(verifyFirebaseAndSigningIdentity)
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
  dependsOn(verifyFirebaseAndSigningIdentityRelease)
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // Firebase dependencies remain disabled while backend setup is deferred.
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.facebook.login)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.ads)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
