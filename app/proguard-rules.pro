# mbassador (pulled in by smbj) references optional Java EE Expression Language classes
# that are not present on Android.
-dontwarn javax.el.BeanELResolver
-dontwarn javax.el.ELContext
-dontwarn javax.el.ELResolver
-dontwarn javax.el.ExpressionFactory
-dontwarn javax.el.FunctionMapper
-dontwarn javax.el.ValueExpression
-dontwarn javax.el.VariableMapper

# OkHttp optional TLS providers that are not on Android
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Please add these rules to your existing keep rules in order to suppress warnings.
# This is generated automatically by the Android Gradle plugin.
-dontwarn io.netty.internal.tcnative.AsyncSSLPrivateKeyMethod
-dontwarn io.netty.internal.tcnative.AsyncTask
-dontwarn io.netty.internal.tcnative.Buffer
-dontwarn io.netty.internal.tcnative.CertificateCallback
-dontwarn io.netty.internal.tcnative.CertificateCompressionAlgo
-dontwarn io.netty.internal.tcnative.CertificateVerifier
-dontwarn io.netty.internal.tcnative.Library
-dontwarn io.netty.internal.tcnative.SSL
-dontwarn io.netty.internal.tcnative.SSLContext
-dontwarn io.netty.internal.tcnative.SSLPrivateKeyMethod
-dontwarn io.netty.internal.tcnative.SSLSessionCache
-dontwarn io.netty.internal.tcnative.SessionTicketKey
-dontwarn io.netty.internal.tcnative.SniHostNameMatcher
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
-dontwarn org.apache.log4j.Level
-dontwarn org.apache.log4j.Logger
-dontwarn org.apache.log4j.Priority
-dontwarn org.apache.logging.log4j.Level
-dontwarn org.apache.logging.log4j.LogManager
-dontwarn org.apache.logging.log4j.Logger
-dontwarn org.apache.logging.log4j.message.MessageFactory
-dontwarn org.apache.logging.log4j.spi.ExtendedLogger
-dontwarn org.apache.logging.log4j.spi.ExtendedLoggerWrapper
# Netty (under the Ktor server) creates channels by reflection and updates fields through atomic field updaters by name.
# Keep io.netty.buffer.** intact so R8 does not rewrite AbstractByteBufAllocator / ByteBuf hierarchies into
# bytecode rejected by ART's verifier (VerifyError / NoClassDefFoundError on ByteBufAllocator at server start).
-keep class io.netty.buffer.** { *; }
-dontwarn com.oracle.svm.core.annotate.**
-keep class io.netty.channel.socket.nio.** { <init>(...); }
-keep class io.netty.channel.ReflectiveChannelFactory { *; }
-keepclassmembers class io.netty.** {
    volatile <fields>;
}
-dontwarn java.lang.management.**

# Google Cast manifest-declared options provider (loaded by reflection).
-keep class mano.algo.caster.cast.CastOptionsProvider { *; }

# Native FreeRDP JNI bridge and callback interface (invoked from libfreerdp_jni.so).
-keep class mano.algo.caster.remote.FreeRdpNative { *; }
-keep interface mano.algo.caster.remote.FreeRdpNative$Callback { *; }
-keep class * implements mano.algo.caster.remote.FreeRdpNative$Callback { *; }

# WebRTC native JNI bindings.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
