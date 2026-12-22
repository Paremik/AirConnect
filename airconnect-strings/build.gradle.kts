plugins {
    id("com.android.library")
}

// AirConnect-specific labels are maintained in English, Polish, Russian and Ukrainian.
// The app's upstream translations have a separate, wider locale set.
android {
    namespace = "app.airconnect.strings"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
}
