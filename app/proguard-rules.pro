# kotlinx.serialization：备份文件格式与类型安全导航路由
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.trackly.app.**$$serializer { *; }
-keepclassmembers class com.trackly.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.trackly.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ML Kit（截图识别）：清单 meta-data 里登记的组件注册类按类名反射创建。它自带的旧版
# firebase-components 规则只保留类名，R8 完整模式下会删掉无参构造函数和 getComponents()，
# 运行时注册失败，识别时在 InputImage 里空指针。这里把它们完整保留。
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
    public java.util.List getComponents();
}
