# Cores are discovered with java.util.ServiceLoader, so R8 must keep every
# EmulatorCore implementation and its no-argument constructor.
-keep class * implements com.khais42x.pocketlink.omni.core.EmulatorCore { <init>(); }
