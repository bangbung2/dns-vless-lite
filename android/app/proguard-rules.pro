# Keep model/config classes (accessed reflectively or by JSON)
-keep class id.dns.vlesslite.Settings { *; }
-keep class id.dns.vlesslite.DnsProfile { *; }
-keep class id.dns.vlesslite.AccountFields { *; }
-keep class id.dns.vlesslite.ProfileStore { *; }
-keep class id.dns.vlesslite.Vault { *; }
-keep class id.dns.vlesslite.TunnelConfig { *; }
# VpnService subclass and native bridge
-keep class id.dns.vlesslite.TunnelService { *; }
-keep class id.dns.vlesslite.TProxyService { *; }
-keep class hev.htproxy.TProxyService { *; }
# KeepAlive / diagnostics
-keep class id.dns.vlesslite.KeepAliveWorker { *; }
-keep class id.dns.vlesslite.PathDiagnostics { *; }
-keep class id.dns.vlesslite.ResolverRelay { *; }
-keep class id.dns.vlesslite.DnsCheck { *; }
# Keep classes with native methods
-keepclasseswithmembernames class * { native <methods>; }
# Keep entry points / UI
-keep class id.dns.vlesslite.MainActivity { *; }
-keep class id.dns.vlesslite.AppUpdater { *; }
# AndroidX FileProvider
-keep class androidx.core.content.FileProvider { *; }
-keep class androidx.core.content.FileProvider$** { *; }
# org.json used directly
-dontwarn org.json.**
-keep class org.json.** { *; }
# Suppress common warnings
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
