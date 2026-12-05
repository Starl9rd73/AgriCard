plugins { id("com.android.application") }
android { namespace="vn.agricard.mobile";compileSdk=37
 defaultConfig {applicationId="vn.agricard.mobile";minSdk=26;targetSdk=37;versionCode=1;versionName="1.0.0"}
 buildFeatures { buildConfig=true }
 compileOptions {sourceCompatibility=JavaVersion.VERSION_11;targetCompatibility=JavaVersion.VERSION_11}
}