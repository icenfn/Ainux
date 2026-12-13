# Ainux :terminal release rules. The JNI PTY bridge resolves symbols by name, so the
# native method names must survive obfuscation.

-keep class com.ainux.terminal.TerminalSession { *; }
-keepclasseswithmembernames class com.ainux.terminal.PtyJni { native <methods>; }
