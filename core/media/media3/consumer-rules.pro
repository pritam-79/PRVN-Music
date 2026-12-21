# Preserve ForwardingPlayer.player field accessed reflectively by DelegatingForwardingPlayer
-keepclassmembers class androidx.media3.common.ForwardingPlayer {
    private androidx.media3.common.Player player;
    protected androidx.media3.common.Player player;
    androidx.media3.common.Player player;
}
-keepclassmembers class com.maxrave.media3.exoplayer.DelegatingForwardingPlayer {
    *;
}
