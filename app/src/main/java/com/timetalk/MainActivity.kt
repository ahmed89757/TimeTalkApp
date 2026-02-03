package com.timetalk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.*

class MainActivity : AppCompatActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // إنشاء واجهة بسيطة
        createSimpleUI()
        
        // بدء الخدمة تلقائياً
        startTimeService()
        Toast.makeText(this, "التطبيق يعمل! هز الهاتف لسماع الوقت", Toast.LENGTH_LONG).show()
        
        // إغلاق التطبيق، الخدمة تعمل في الخلفية
        Handler(Looper.getMainLooper()).postDelayed({
            finish()
        }, 2000)
    }
    
    private fun createSimpleUI() {
        // إنشاء واجهة برمجياً بدون XML
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(Color.parseColor("#2196F3"))
            setPadding(50, 50, 50, 50)
        }
        
        val title = TextView(this).apply {
            text = "⏰ تطبيق الوقت الناطق"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 50)
        }
        
        val message = TextView(this).apply {
            text = "📱 هز الهاتف لسماع الوقت\n\n" +
                   "🔊 سيعمل التطبيق في الخلفية\n" +
                   "⏰ ويخبرك بالوقت عند الهز"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }
        
        val startButton = Button(this).apply {
            text = "▶️ تشغيل الآن"
            textSize = 20f
            setBackgroundColor(Color.parseColor("#4CAF50"))
            setTextColor(Color.WHITE)
            setPadding(50, 30, 50, 30)
            
            setOnClickListener {
                startTimeService()
                Toast.makeText(context, "التطبيق يعمل في الخلفية", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        
        val stopButton = Button(this).apply {
            text = "⏹️ إيقاف التطبيق"
            textSize = 20f
            setBackgroundColor(Color.parseColor("#F44336"))
            setTextColor(Color.WHITE)
            setPadding(50, 30, 50, 30)
            visibility = View.GONE // مخفي لأننا لا نحتاجه
        }
        
        layout.addView(title)
        layout.addView(message)
        layout.addView(startButton)
        layout.addView(stopButton)
        
        setContentView(layout)
    }
    
    private fun startTimeService() {
        val serviceIntent = Intent(this, TimeService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }
}

// ============================
// الخدمة التي تعمل في الخلفية
// ============================
class TimeService : Service(), TextToSpeech.OnInitListener, SensorEventListener {
    
    private lateinit var tts: TextToSpeech
    private lateinit var sensorManager: SensorManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var lastShakeTime: Long = 0
    private val SHAKE_THRESHOLD = 800.0
    
    override fun onCreate() {
        super.onCreate()
        Log.d("TimeService", "✅ الخدمة بدأت")
        
        // 1. تهيئة التحدث
        tts = TextToSpeech(this, this)
        
        // 2. تهيئة مستشعر الهز
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        
        // 3. منع الهاتف من النوم
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TimeTalk::WakeLock"
        )
        wakeLock.acquire(10 * 60 * 1000L) // 10 دقائق
        
        // 4. إشعار للخلفية (لأندرويد 8+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "time_channel",
                "⏰ تطبيق الوقت",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "هز الهاتف لسماع الوقت"
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
            
            val notification = Notification.Builder(this, "time_channel")
                .setContentTitle("⏰ تطبيق الوقت الناطق")
                .setContentText("هز الهاتف لسماع الوقت")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setPriority(Notification.PRIORITY_LOW)
                .build()
            
            startForeground(1, notification)
        }
        
        // 5. رسالة ترحيب
        Handler(Looper.getMainLooper()).postDelayed({
            if (::tts.isInitialized) {
                tts.speak("التطبيق جاهز، هز الهاتف", TextToSpeech.QUEUE_FLUSH, null, null)
            }
        }, 1000)
    }
    
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            // محاولة استخدام العربية
            val result = tts.setLanguage(Locale("ar"))
            if (result == TextToSpeech.LANG_MISSING_DATA || 
                result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale.US // الإنجليزية كبديل
                Log.d("TimeService", "⚠️ العربية غير مدعومة، استخدم الإنجليزية")
            } else {
                Log.d("TimeService", "✅ العربية مدعومة")
            }
            
            // إعدادات الصوت
            tts.setSpeechRate(0.85f) // سرعة متوسطة
            tts.setPitch(1.0f) // طبقة صوت طبيعية
        } else {
            Log.e("TimeService", "❌ فشل تهيئة التحدث")
        }
    }
    
    override fun onSensorChanged(event: SensorEvent?) {
        event?.let {
            if (it.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                val currentTime = System.currentTimeMillis()
                
                // منع هزات متتارية (3 ثواني بين كل هزة)
                if (currentTime - lastShakeTime > 3000) {
                    val x = it.values[0]
                    val y = it.values[1]
                    val z = it.values[2]
                    
                    // حساب قوة الهزة
                    val acceleration = Math.sqrt(
                        (x * x + y * y + z * z).toDouble()
                    ) - SensorManager.GRAVITY_EARTH
                    
                    if (acceleration > SHAKE_THRESHOLD) {
                        lastShakeTime = currentTime
                        speakCurrentTime()
                        vibratePhone()
                    }
                }
            }
        }
    }
    
    private fun speakCurrentTime() {
        val calendar = Calendar.getInstance()
        
        // الحصول على الوقت
        var hour = calendar.get(Calendar.HOUR)
        if (hour == 0) hour = 12 // تحويل 0 إلى 12
        
        val minute = calendar.get(Calendar.MINUTE)
        val amPm = if (calendar.get(Calendar.AM_PM) == Calendar.AM) "صباحاً" else "مساءً"
        
        // النطق بالعربية
        val timeText = "الساعة الآن $hour و $minute دقيقة $amPم"
        
        Log.d("TimeService", "🕒 نطق الوقت: $timeText")
        tts.speak(timeText, TextToSpeech.QUEUE_FLUSH, null, null)
    }
    
    private fun vibratePhone() {
        try {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        200, 
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(200)
            }
        } catch (e: Exception) {
            Log.e("TimeService", "❌ فشل الاهتزاز: ${e.message}")
        }
    }
    
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // لا شيء مطلوب هنا
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY // الخدمة تعيد تشغيل نفسها
    }
    
    override fun onDestroy() {
        Log.d("TimeService", "⛔ الخدمة توقفت")
        
        // تنظيف الموارد
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        
        if (::sensorManager.isInitialized) {
            sensorManager.unregisterListener(this)
        }
        
        if (::wakeLock.isInitialized && wakeLock.isHeld) {
            wakeLock.release()
        }
        
        super.onDestroy()
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
}

// ============================
// ملف AndroidManifest.xml (لنسخه في ملف منفصل)
// ============================
/*
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    
    <uses-feature android:name="android.hardware.sensor.accelerometer" 
                  android:required="false" />
    
    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="⏰ الوقت الناطق"
        android:theme="@style/Theme.AppCompat.Light.DarkActionBar"
        tools:targetApi="31">
        
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:screenOrientation="portrait">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        
        <service
            android:name=".TimeService"
            android:enabled="true"
            android:exported="false" />
            
    </application>
</manifest>
*/

// ============================
// ملف build.gradle (لنسخه في ملف منفصل)
// ============================
/*
plugins {
    id 'com.android.application'
    id 'org.jetbrains.kotlin.android'
}

android {
    namespace 'com.timetalk'
    compileSdk 34

    defaultConfig {
        applicationId "com.timetalk.app"
        minSdk 21
        targetSdk 34
        versionCode 1
        versionName "1.0"
        
        testInstrumentationRunner "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            minifyEnabled false
            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
        }
    }
    
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_1_8
        targetCompatibility JavaVersion.VERSION_1_8
    }
    
    kotlinOptions {
        jvmTarget = '1.8'
    }
}

dependencies {
    implementation 'androidx.core:core-ktx:1.12.0'
    implementation 'androidx.appcompat:appcompat:1.6.1'
    implementation 'com.google.android.material:material:1.10.0'
    implementation 'androidx.constraintlayout:constraintlayout:2.1.4'
    
    testImplementation 'junit:junit:4.13.2'
    androidTestImplementation 'androidx.test.ext:junit:1.1.5'
    androidTestImplementation 'androidx.test.espresso:espresso-core:3.5.1'
}
*/
