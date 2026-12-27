# Keep HiddenApiBypass and Android Bluetooth reflection targets intact for AAP L2CAP PSM 0x1001.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**
-keep class android.bluetooth.BluetoothSocket { *; }
-keep class android.bluetooth.BluetoothDevice { *; }
-keep class com.example.podsdroid.PodsWidgetProvider { *; }
