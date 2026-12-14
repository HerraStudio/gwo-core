package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.animation.GunSprintStates;
import com.sgr792.gwo.client.animation.AirborneSprintStride;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.media.RuntimePose;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.UnaryOperator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;

public final class RuntimeAnimationChannelHandler {
    static final long FIRE_TO_SPRINT_MS = 180L;

    /** Dual-wield fire channels keep their own clocks and commands while the sprint takes over. */
    public void fadeDualFireIntoSprint() {
        long now = System.currentTimeMillis();
        fadePlayingShot("fire_left", now);
        fadePlayingShot("fire_right", now);
    }

    private void fadePlayingShot(String channel, long now) {
        Sequence shot = channels.get(channel);
        if (shot != null && shot.sprintFadeStartedMs == 0L) shot.sprintFadeStartedMs = now;
    }
    private final PersistentLoopPlayback persistentLoops = new PersistentLoopPlayback();
    public void configurePersistentLoops(GunDefinition.PoseGraphSettings settings) {
        persistentLoops.configure(settings.persistentLoops());
    }
    public float persistentLoopTime(String name, float length) {
        if (persistentLoops.enabled()) for (Sequence sequence : channels.values()) sequence.updateSnapshot();
        return persistentLoops.time(name, length);
    }
    @FunctionalInterface private interface PhaseSink {
        void advance(String state, double from, double to);
    }
    private boolean sprintGrounded = true;
    private RuntimePose nativePose;
    private UnaryOperator<String> nativeClipResolver;
    private long nativeSequenceId;
    private final java.util.Set<Sequence> nativeSequences =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Call after tasks have released suspended channels, before closing their pose. */
    public void unbindNativePose() {
        if (nativePose == null) return;
        if (!channels.isEmpty() || !nativeSequences.isEmpty()) {
            throw new IllegalStateException("Release active and suspended native channels before unbinding");
        }
        nativePose = null;
        nativeClipResolver = null;
    }

    /** Bind before Lua starts channels. The render instance owns and closes the pose. */
    public void bindNativePose(RuntimePose pose, UnaryOperator<String> clipResolver) {
        Objects.requireNonNull(pose);
        Objects.requireNonNull(clipResolver);
        if (nativePose == pose) return;
        if (nativePose != null || !channels.isEmpty()) {
            throw new IllegalStateException("Bind native animation before starting channels");
        }
        nativePose = pose;
        nativeClipResolver = clipResolver;
    }

    @FunctionalInterface
    private interface NativeCall { void run() throws IOException; }
    private static void nativeCall(NativeCall call) {
        try { call.run(); } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    public void setSprintGrounded(boolean grounded) {
        if (sprintGrounded == grounded) return;
        sprintGrounded = grounded;
        Sequence sprint = channels.get("sprint");
        if (sprint != null) {
            sprint.sample(sprint.pausedAtMs > 0L ? sprint.pausedAtMs
                    : Math.max(System.currentTimeMillis(), sprint.cachedAtMs));
        }
    }
    private final Map<String, Sequence> channels = new HashMap<>();
    private final Map<String, Track> tracks = new HashMap<>();
    private final Map<String, TransitionPose> transitions = new HashMap<>();
    private record TransitionPose(String clip, float time, float seconds, long expiresAt) {}

    /** Visual sampling only. The outgoing segment no longer owns commands or the sprint channel. */
    private record SprintModeBlend(float offset, float length, float speed, boolean loop,
                                   float outgoingTime, float seconds) {
        float sample(float remainingWeight) {
            float elapsed = (1.0F - remainingWeight) * seconds;
            float phase = Math.max(0.0F, outgoingTime - offset) + elapsed * speed;
            // A destination loop also loops its paired sample. Keep a finite source just inside its end.
            return loop ? offset + phase % length : Math.min(offset + phase, Math.nextDown(offset + length));
        }

        static boolean switchesMode(String from, String to) {
            return GunSprintStates.SUPER_SPRINT_IN.equals(to)
                    && (GunSprintStates.SPRINT_IN.equals(from) || GunSprintStates.SPRINT_LOOP.equals(from))
                    || GunSprintStates.SPRINT_LOOP.equals(to)
                    && (GunSprintStates.SUPER_SPRINT_IN.equals(from) || GunSprintStates.SUPER_SPRINT_LOOP.equals(from));
        }
    }

    /** Save only pose coordinates, never a completed task's commands or live ownership. */
    public void retainTransition(String channel, float seconds) {
        retainTransition(channel, channel, seconds);
    }

    /** Carries a canceled action's sample into its successor, even when their routes differ. */
    public void retainTransition(String sourceChannel, String targetChannel, float seconds) {
        if (targetChannel == null || targetChannel.isBlank()
                || !Float.isFinite(seconds) || seconds <= 0.0F) return;
        Sequence sequence = channels.get(sourceChannel);
        if (sequence == null) return;
        transitions.put(targetChannel, new TransitionPose(sequence.clipName(), sequence.timeSeconds(),
                seconds, System.currentTimeMillis() + 100L));
    }
    private long structuralGeneration;
    private long preparedArrayGeneration=Long.MIN_VALUE;
    private String[] preparedNames=new String[0];
    private Sequence[] preparedSequences=new Sequence[0];

    public long structuralGeneration() {
        return structuralGeneration;
    }

    private void structureChanged() {
        structuralGeneration++;
    }

    public void start(String channel, String clipName, float durationSeconds, boolean loop, boolean keepLastFrame) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, 1.0F);
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, speed, null, List.of());
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed,
                      ItemStack commandStack, List<GunDefinition.AnimationCommand> commands) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, speed,
                0.0F, commandStack, commands);
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                      ItemStack commandStack, List<GunDefinition.AnimationCommand> commands) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, clipName);
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                      ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                      String logicalState) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, logicalState, 0.0F);
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                      ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                      String logicalState, float transitionSeconds) {
        start(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, logicalState, transitionSeconds, "");
    }

    public void start(String channel, String clipName, float durationSeconds,
                      boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                      ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                      String logicalState, float transitionSeconds, String ownerId) {
        if (channel == null || channel.isBlank() || clipName == null || clipName.isBlank()) return;
        track(channel).play(new Segment(clipName, Math.max(0.0F, durationSeconds),
                loop, keepLastFrame, Math.max(0.001F, speed), Math.max(0.0F, clipStartSeconds),
                commandTrack(commandStack, commands, clipStartSeconds), logicalState, ownerId),
                Math.max(0.0F, transitionSeconds));
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed) {
        append(channel, clipName, durationSeconds, loop, keepLastFrame, speed, null, List.of());
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed,
                       ItemStack commandStack, List<GunDefinition.AnimationCommand> commands) {
        append(channel, clipName, durationSeconds, loop, keepLastFrame, speed,
                0.0F, commandStack, commands);
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                       ItemStack commandStack, List<GunDefinition.AnimationCommand> commands) {
        append(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, clipName);
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                       ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                       String logicalState) {
        append(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, logicalState, "");
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                       ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                       String logicalState, String ownerId) {
        append(channel, clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                commandStack, commands, logicalState, ownerId, 0.0F);
    }

    public void append(String channel, String clipName, float durationSeconds,
                       boolean loop, boolean keepLastFrame, float speed, float clipStartSeconds,
                       ItemStack commandStack, List<GunDefinition.AnimationCommand> commands,
                       String logicalState, String ownerId, float incomingBlendSeconds) {
        if (channel == null || channel.isBlank() || clipName == null || clipName.isBlank()) return;
        track(channel).append(new Segment(clipName, Math.max(0.0F, durationSeconds),
                loop, keepLastFrame, Math.max(0.001F, speed), Math.max(0.0F, clipStartSeconds),
                commandTrack(commandStack, commands, clipStartSeconds), logicalState, ownerId,
                Math.max(0.0F, incomingBlendSeconds)));
    }

    public Sequence channel(String channel) {
        return live(channel);
    }

    public Track track(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Track name cannot be blank");
        }
        return tracks.computeIfAbsent(name, Track::new);
    }

    public Sequence firstActive(String... channelNames) {
        if (channelNames == null) return null;
        for (String channelName : channelNames) {
            Sequence sequence = channel(channelName);
            if (sequence != null) return sequence;
        }
        return null;
    }

    /** Advance queued visual clips before the frame builds its pose topology.
     * Finished final clips remain owned until the normal tick removes them. */
    public void prepareRenderFrame() {
        if (channels.isEmpty()) return;
        if (preparedArrayGeneration != structuralGeneration) rebuildPreparedArrays();
        long now = System.currentTimeMillis();
        for (Sequence sequence : preparedSequences) {
            if (sequence.pausedAtMs > 0L || sequence.queue.isEmpty()) continue;
            if (sequence.nativePose != null) sequence.sampleNative(false);
            else { sequence.roll(now); sequence.sample(now); }
        }
    }

    public void tick() {
        prepareStructural(System.currentTimeMillis());
    }

    public void prepareStructural(long nowMs) {
        if (channels.isEmpty()) return;
        if(preparedArrayGeneration!=structuralGeneration)rebuildPreparedArrays();
        for(int i=0;i<preparedSequences.length;i++)preparedSequences[i].prepare(nowMs);
        for(int i=preparedSequences.length-1;i>=0;i--){
            Sequence candidate=preparedSequences[i];
            if(candidate.finished()){
                Sequence sequence = channels.remove(preparedNames[i]);
                if (sequence != null) {
                    sequence.removed();
                    structureChanged();
                }
            }
        }
        if(preparedArrayGeneration!=structuralGeneration)rebuildPreparedArrays();
    }
    private void rebuildPreparedArrays(){
        preparedNames=new String[channels.size()];preparedSequences=new Sequence[channels.size()];int i=0;
        for(Map.Entry<String,Sequence> entry:channels.entrySet()){preparedNames[i]=entry.getKey();preparedSequences[i]=entry.getValue();i++;}
        preparedArrayGeneration=structuralGeneration;
        RuntimePoseGraph.preparedArraysRebuilt();
    }

    public List<String> debugLines() {
        if (channels.isEmpty()) return List.of("anim: none");
        List<String> lines = new ArrayList<>();
        channels.forEach((channel, sequence) -> lines.add(String.format(Locale.ROOT,
                "anim.%s: %s t=%.3f p=%.0f%%",
                channel, sequence.clipName(), sequence.timeSeconds(), sequence.progress() * 100.0F)));
        return lines;
    }

    public List<AnimationCommandEvent> pollCommands() {
        if (channels.isEmpty()) return List.of();
        List<AnimationCommandEvent> due = new ArrayList<>();
        channels.values().forEach(sequence -> due.addAll(sequence.pollCommands()));
        return due.isEmpty() ? List.of() : due;
    }

    public void replaceCommands(String channel, ItemStack stack, List<GunDefinition.AnimationCommand> commands) {
        Sequence sequence = live(channel);
        if (sequence != null) {
            sequence.replaceCommands(stack, commands);
        }
    }

    /** Drops authored follow-up segments without interrupting the segment already on screen. */
    public boolean discardQueuedSegments(String channel) {
        Sequence sequence = live(channel);
        return sequence != null && sequence.discardQueuedSegments();
    }

    public void clear(String channel) {
        Track track = tracks.get(channel);
        if (track != null) {
            track.clear();
        } else {
            if (channels.remove(channel) != null) structureChanged();
        }
    }

    public void clearAll() {
        persistentLoops.clear();
        transitions.clear();
        if (!channels.isEmpty()) structureChanged();
        channels.values().forEach(Sequence::releaseNative);
        channels.clear();
    }

    /**
     * Detaches every live channel owned by one finite task and freezes its sequence clock. The
     * detached sequences cannot be cleared or overwritten by the interrupting action.
     */
    public SuspendedChannels suspendOwner(String ownerId) {
        if (ownerId == null || ownerId.isBlank() || channels.isEmpty()) {
            return SuspendedChannels.EMPTY;
        }
        long nowMs = System.currentTimeMillis();
        Map<String, Sequence> detached = new HashMap<>();
        var iterator = channels.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Sequence> entry = iterator.next();
            if (!entry.getValue().ownedBy(ownerId)) continue;
            Sequence sequence = entry.getValue();
            sequence.pause(nowMs);
            detached.put(entry.getKey(), sequence);
            iterator.remove();
        }
        if (detached.isEmpty()) return SuspendedChannels.EMPTY;
        structureChanged();
        return new SuspendedChannels(Map.copyOf(detached));
    }

    /** Detaches only a currently sampled pose; queued future segments are never recovery poses. */
    SuspendedChannels captureRecovery(String ownerId) {
        if (ownerId == null || ownerId.isBlank()) return SuspendedChannels.EMPTY;
        long now = System.currentTimeMillis();
        Map<String, Sequence> captured = new HashMap<>();
        var iterator = channels.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Sequence sequence = entry.getValue();
            if (!sequence.ownedByCurrent(ownerId)) continue;
            sequence.pause(Math.max(now, sequence.cachedAtMs));
            // Native preparation can cross a segment boundary. Recheck its actual owner.
            if (!sequence.ownedByCurrent(ownerId) || sequence.finished()) {
                sequence.resume(now);
                continue;
            }
            captured.put(entry.getKey(), sequence);
            iterator.remove();
        }
        if (!captured.isEmpty()) structureChanged();
        return new SuspendedChannels(captured);
    }

    void recover(SuspendedChannels captured, String ownerId, long durationMs,
                 int actionProgress, Map<String, String> variables) {
        long now = System.currentTimeMillis();
        captured.sequences().forEach((name, sequence) -> {
            sequence.beginRecovery(ownerId, now, durationMs, actionProgress, variables);
            Sequence replaced = channels.put(name, sequence);
            if (replaced != null && replaced != sequence) replaced.removed();
        });
        if (!captured.isEmpty()) structureChanged();
    }

    Map<String, String> recoveryVariables() {
        for (Sequence sequence : channels.values()) {
            if (!sequence.recoveryVariables.isEmpty()) return sequence.recoveryVariables;
        }
        return Map.of();
    }

    /** Restores a previously detached task at the exact sampled pose where it was paused. */
    public boolean resume(SuspendedChannels suspended) {
        if (suspended == null || suspended.sequences().isEmpty()) return false;
        long nowMs = System.currentTimeMillis();
        suspended.sequences().forEach((name, sequence) -> {
            Sequence replaced = channels.put(name, sequence);
            if (replaced != null && replaced != sequence) replaced.removed();
            sequence.resume(nowMs);
        });
        structureChanged();
        return true;
    }

    /** Releases detached sequences when their suspended task is canceled instead of resumed. */
    public void discard(SuspendedChannels suspended) {
        if (suspended == null || suspended.sequences().isEmpty()) return;
        suspended.sequences().values().forEach(Sequence::removed);
    }

    /**
     * Permanently removes every live sequence owned by a canceled finite task.
     *
     * <p>Task interruption is different from pause/resume: once an action such as inspect is
     * interrupted by fire, none of its animation layers may remain underneath the incoming
     * action and become visible again later.</p>
     */
    public int discardOwner(String ownerId) {
        if (ownerId == null || ownerId.isBlank() || channels.isEmpty()) return 0;
        int discarded = 0;
        var iterator = channels.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Sequence> entry = iterator.next();
            Sequence sequence = entry.getValue();
            if (!sequence.ownedBy(ownerId)) continue;
            iterator.remove();
            sequence.removed();
            discarded++;
        }
        if (discarded > 0) structureChanged();
        return discarded;
    }

    /** Removes late channels from task instances that are no longer the active finite action. */
    public int discardForeignOwners(String allowedOwnerId) {
        String allowed = allowedOwnerId == null ? "" : allowedOwnerId;
        if (channels.isEmpty()) return 0;
        int discarded = 0;
        var iterator = channels.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Sequence> entry = iterator.next();
            Sequence sequence = entry.getValue();
            if (!sequence.hasForeignOwner(allowed)) continue;
            iterator.remove();
            sequence.removed();
            discarded++;
        }
        if (discarded > 0) structureChanged();
        return discarded;
    }

    public List<String> foreignOwnedChannels(String allowedOwnerId) {
        String allowed = allowedOwnerId == null ? "" : allowedOwnerId;
        if (channels.isEmpty()) return List.of();
        ArrayList<String> foreign = new ArrayList<>();
        channels.forEach((name, sequence) -> {
            if (sequence.hasForeignOwner(allowed)) foreign.add(name);
        });
        return foreign.isEmpty() ? List.of() : List.copyOf(foreign);
    }

    private Sequence live(String channel) {
        return channels.get(channel);
    }

    private static CommandTrack commandTrack(ItemStack stack, List<GunDefinition.AnimationCommand> commands,
                                             float clipStartSeconds) {
        return commands == null || commands.isEmpty()
                ? null
                : new CommandTrack(stack, commands, Math.max(0.0F, clipStartSeconds));
    }

    public static final class Sequence {
        private PhaseSink phaseSink;
        private double consumedPhaseTime;
        private void advancePhase(double time) {
            if (phaseSink == null || recoveryDurationMs > 0) return;
            double end = Math.max(consumedPhaseTime, time);
            phaseSink.advance(current.logicalState(), consumedPhaseTime, end);
            consumedPhaseTime = end;
        }
        private void finishPhaseSegment() {
            advancePhase(current.clipStartSeconds() + current.durationSeconds());
            consumedPhaseTime = 0;
        }
        private Segment current;
        private RuntimePose nativePose;
        private Runnable nativeReleased;
        private String nativeChannel;
        private UnaryOperator<String> nativeClipResolver;
        private final Deque<Long> nativeTokens = new ArrayDeque<>();
        private long nativeToken = 1, nextNativeToken = 1;
        private long nativeRevision = Long.MIN_VALUE;
        private TransitionPose externalNativeTransition;

        /** Key used by the native pose graph, distinct from the Lua channel name. */
        public String nativeChannel() { return nativeChannel == null ? "" : nativeChannel; }

        private void attachNative(RuntimePose pose, String channel, UnaryOperator<String> resolver,
                                  float blend) {
            nativePose = pose;
            nativeChannel = channel;
            nativeClipResolver = resolver;
            playNative(current, blend, false, false, nativeToken);
            sampleNative(true);
        }

        private void playNative(Segment segment, float blend, boolean append, boolean reset, long token) {
            nativeCall(() -> nativePose.playChannel(nativeChannel,
                    nativeClipResolver.apply(segment.clipName()), segment.durationSeconds(), segment.speed(),
                    segment.clipStartSeconds(), blend, segment.loop(), segment.keepLastFrame(), reset, append,
                    false, true, token));
        }

        private void controlNative(RuntimePose.ChannelControl control) {
            nativeCall(() -> nativePose.controlChannel(nativeChannel, control, false, true));
        }

        private void releaseNative() {
            if (nativePose == null) return;
            controlNative(RuntimePose.ChannelControl.CLEAR);
            nativePose = null;
            if (nativeReleased != null) { nativeReleased.run(); nativeReleased = null; }
        }

        private void sampleNative(boolean tick) {
            boolean grounded = sprintGrounded == null || sprintGrounded.getAsBoolean();
            RuntimePose.State state;
            try { state = nativePose.channelState(nativeChannel, tick); }
            catch (IOException failure) { throw new UncheckedIOException(failure); }
            if (state.token() != nativeToken) {
                if (stride != null) stride = new AirborneSprintStride(grounded);
                sprintModeBlend = null;
                if (!nativeTokens.contains(state.token())) {
                    throw new IllegalStateException("Native animation returned an unknown segment identity");
                }
                do {
                    finishPhaseSegment();
                    current = queue.removeFirst();
                    consumedPhaseTime = current.clipStartSeconds();
                    nativeToken = nativeTokens.removeFirst();
                } while (nativeToken != state.token());
            }
            String previousClip = state.previousClip();
            float previousTime = state.previousTime();
            float previousWeight = state.previousWeight();
            if (externalNativeTransition != null) {
                // A new native clock has no knowledge of a canceled clock on another route.
                // Use its own command clock so pause, speed and clip offsets remain correct.
                float elapsed = Math.max(0.0F, state.commandTime() - current.clipStartSeconds())
                        / current.speed();
                float weight = Math.max(0.0F, 1.0F - elapsed / externalNativeTransition.seconds());
                if (nativeToken == 1L && weight > 0.0F) {
                    previousClip = externalNativeTransition.clip();
                    previousTime = externalNativeTransition.time();
                    previousWeight = weight;
                } else {
                    externalNativeTransition = null;
                }
            }
            if (nativeRevision != state.revision() || !cachedLogicalState.equals(current.logicalState())
                    || !transitionPreviousClip.equals(previousClip)) {
                nativeRevision = state.revision();
                structuralChange.run();
            }
            cachedClipName = current.clipName();
            cachedLogicalState = current.logicalState();
            cachedTimeSeconds = state.commandTime();
            cachedSprintTime = hasStridePair()
                    ? current.clipStartSeconds() + stride.sampleNative(
                            Math.max(0, state.commandTime() - current.clipStartSeconds()), current.durationSeconds(),
                            current.speed(), grounded)
                    : state.time();
            cachedProgress = state.progress();
            cachedFinished = state.finished();
            transitionPreviousClip = previousClip;
            transitionPreviousTime = previousTime;
            cachedTransitionWeight = previousWeight;
            if (previousWeight <= 0.0F) sprintModeBlend = null;
            cachedAtMs = pausedAtMs > 0 ? pausedAtMs : System.currentTimeMillis();
            advancePhase(cachedTimeSeconds);
        }
        private final Runnable structuralChange;
        private long startedMs;
        private final Deque<Segment> queue = new ArrayDeque<>();
        private final List<AnimationCommandEvent> pendingCommands = new ArrayList<>();
        private long cachedAtMs = Long.MIN_VALUE;
        private String cachedClipName = "";
        private String cachedLogicalState = "";
        private float cachedTimeSeconds;
        private float cachedProgress;
        private boolean cachedFinished;
        private Consumer<Sequence> onRemoved;
        private String transitionPreviousClip;
        private float transitionPreviousTime;
        private float transitionSeconds;
        private long transitionStartedMs;
        private AirborneSprintStride stride;

        boolean hasStridePair() { return stride != null && current.loop() && current.durationSeconds() > 0; }
        float strideAnchor() { return current.clipStartSeconds() + stride.anchor(); }
        float strideAnchorWeight() { return stride.anchorWeight(); }
        private float cachedSprintTime;
        private float cachedTransitionWeight;
        private SprintModeBlend sprintModeBlend;
        private long pausedAtMs;
        private long recoveryStartedMs;
        private long sprintFadeStartedMs;
        private long recoveryDurationMs;
        private int recoveryActionProgress;
        private int lastPoseActionProgress = -1;
        private Map<String, String> recoveryVariables = Map.of();
        private java.util.function.BooleanSupplier sprintGrounded;

        private Sequence(Segment current, Runnable structuralChange, String transitionPreviousClip,
                         float transitionPreviousTime, float transitionSeconds) {
            this.current = current;
            this.structuralChange = structuralChange;
            this.transitionPreviousClip = transitionPreviousClip == null ? "" : transitionPreviousClip;
            this.transitionPreviousTime = Math.max(0.0F, transitionPreviousTime);
            this.transitionSeconds = Math.max(0.0F, transitionSeconds);
            this.startedMs = System.currentTimeMillis();
            this.transitionStartedMs = startedMs;
            prepare(startedMs);
        }

        private void append(Segment segment) {
            if (nativePose != null) {
                sampleNative(false);
                Segment tail = queue.isEmpty() ? current : queue.getLast();
                long token = nextNativeToken + 1;
                playNative(segment, segment.incomingBlendSeconds(), true,
                        queuedHandoffOvershoot(tail.logicalState(), segment.logicalState(), 1) == 0, token);
                nextNativeToken = token;
                nativeTokens.addLast(token);
            }
            queue.addLast(segment);
            cachedAtMs = Long.MIN_VALUE;
            structuralChange.run();
        }

        private boolean discardQueuedSegments() {
            if (nativePose != null) sampleNative(false);
            if (queue.isEmpty()) return false;
            if (nativePose != null) controlNative(RuntimePose.ChannelControl.DISCARD_QUEUE);
            nativeTokens.clear();
            queue.clear();
            cachedAtMs = Long.MIN_VALUE;
            structuralChange.run();
            return true;
        }

        public String clipName() {
            updateSnapshot();
            return cachedClipName;
        }

        public String logicalState() {
            updateSnapshot();
            return cachedLogicalState;
        }

        public float timeSeconds() {
            updateSnapshot();
            return hasStridePair() ? cachedSprintTime : cachedTimeSeconds;
        }

        public float progress() {
            updateSnapshot();
            return cachedProgress;
        }

        public boolean finished() {
            updateSnapshot();
            return cachedFinished;
        }

        /** True while the current segment still hands off to another authored segment. */
        public boolean hasQueuedSegment() {
            return !queue.isEmpty();
        }

        private void prepare(long nowMs) {
            if (recoveryDurationMs > 0L) { sampleRecovery(nowMs); return; }
            if (nativePose != null) { sampleNative(true); return; }
            if (pausedAtMs > 0L) nowMs = pausedAtMs;
            roll(nowMs);
            sample(nowMs);
            if (!transitionPreviousClip.isBlank() && cachedTransitionWeight <= 0.0F) {
                sprintModeBlend = null;
                // The transition pair can temporarily replace a zero-weight authored ADS/hip
                // pair in the immutable pose graph. Publish one structural change when that
                // transition expires so the normal pair becomes available again.
                transitionPreviousClip = "";
                transitionPreviousTime = 0.0F;
                transitionSeconds = 0.0F;
                structuralChange.run();
            }
        }

        public String transitionPreviousClip() { return transitionPreviousClip; }
        public float transitionPreviousTime() {
            if (sprintModeBlend != null) updateSnapshot();
            return sprintModeBlend == null ? transitionPreviousTime : sprintModeBlend.sample(cachedTransitionWeight);
        }
        public float transitionPreviousWeight() {
            updateSnapshot();
            if (sprintModeBlend != null) {
                float w = cachedTransitionWeight;
                return w * w * (3.0F - 2.0F * w);
            }
            return cachedTransitionWeight;
        }

        private void sample(long nowMs) {
            if (recoveryDurationMs > 0L) { sampleRecovery(nowMs); return; }
            if (nativePose != null) { sampleNative(false); return; }
            cachedAtMs = nowMs;
            cachedClipName = current.clipName();
            cachedLogicalState = current.logicalState();
            float elapsed = (nowMs - startedMs) * 0.001F * current.speed();
            if (hasStridePair()) {
                cachedSprintTime = current.clipStartSeconds() + stride.sample(
                        (nowMs - startedMs) * .001, current.durationSeconds(), current.speed(), sprintGrounded.getAsBoolean());
            }
            if (current.loop() && current.durationSeconds() > 0.0F) {
                cachedTimeSeconds = current.clipStartSeconds() + elapsed % current.durationSeconds();
            } else {
                // A finite segment is structurally removed only on the next client tick. Render
                // frames between its authored endpoint and that tick must keep sampling the real
                // tail, not advance beyond the clip and fall back to bind/idle transforms.
                // keepLastFrame controls lifetime; it must not control sample-range safety.
                cachedTimeSeconds = current.clipStartSeconds()
                        + Math.min(elapsed, current.durationSeconds());
            }
            cachedProgress = current.durationSeconds() <= 0.0F
                    ? 1.0F
                    : Math.min(1.0F, Math.max(0.0F, elapsed / current.durationSeconds()));
            float realElapsed = Math.max(0.0F, (nowMs - transitionStartedMs) * 0.001F);
            cachedTransitionWeight = transitionPreviousClip.isBlank() || transitionSeconds <= 0.0F
                    ? 0.0F : Math.max(0.0F, 1.0F - realElapsed / transitionSeconds);
            cachedFinished = queue.isEmpty() && !current.loop() && !current.keepLastFrame()
                    && current.durationSeconds() > 0.0F && elapsed >= current.durationSeconds();
            advancePhase(cachedTimeSeconds);
        }

        private void beginRecovery(String ownerId, long nowMs, long durationMs,
                                   int actionProgress, Map<String, String> variables) {
            // pause() already sampled both components on their own clock. Keep the native
            // clock paused until removal; RESUME would advance the canceled holster again.
            if (nativePose != null && !queue.isEmpty()) controlNative(RuntimePose.ChannelControl.DISCARD_QUEUE);
            queue.clear();
            nativeTokens.clear();
            pendingCommands.clear();
            current = new Segment(current.clipName(), current.durationSeconds(), current.loop(),
                    current.keepLastFrame(), current.speed(), current.clipStartSeconds(), null,
                    current.logicalState(), ownerId);
            recoveryStartedMs = nowMs;
            recoveryDurationMs = Math.max(1L, durationMs);
            recoveryActionProgress = lastPoseActionProgress >= 0 ? lastPoseActionProgress
                    : Math.clamp(actionProgress, 0, 1000);
            recoveryVariables = variables == null ? Map.of() : Map.copyOf(variables);
            pausedAtMs = 0L;
            cachedAtMs = nowMs;
            cachedFinished = false;
        }

        private void sampleRecovery(long nowMs) {
            if (pausedAtMs > 0L) nowMs = pausedAtMs;
            cachedAtMs = nowMs;
            cachedFinished = nowMs - recoveryStartedMs >= recoveryDurationMs;
            // Clip time, progress and the previous-pose pair stay exactly as captured.
        }

        int actionProgress(int currentProgress) {
            if (recoveryDurationMs > 0L) return recoveryActionProgress;
            lastPoseActionProgress = Math.clamp(currentProgress, 0, 1000);
            return lastPoseActionProgress;
        }

        float recoveryWeight() {
            if (recoveryDurationMs <= 0L && sprintFadeStartedMs == 0L) return 1.0F;
            updateSnapshot();
            long start = recoveryDurationMs > 0L ? recoveryStartedMs : sprintFadeStartedMs;
            long duration = recoveryDurationMs > 0L ? recoveryDurationMs : FIRE_TO_SPRINT_MS;
            float t = Math.clamp((cachedAtMs - start) / (float) duration, 0.0F, 1.0F);
            return 1.0F - t * t * (3.0F - 2.0F * t);
        }

        private List<AnimationCommandEvent> pollCommands() {
            updateSnapshot();
            List<AnimationCommandEvent> currentEvents = current.commandTrack() == null ? List.of()
                    : current.commandTrack().poll(cachedTimeSeconds, current.loop(),
                            current.clipStartSeconds() + current.durationSeconds());
            if (pendingCommands.isEmpty()) return currentEvents;
            List<AnimationCommandEvent> result = new ArrayList<>(pendingCommands);
            pendingCommands.clear();
            result.addAll(currentEvents);
            return result;
        }

        private void replaceCommands(ItemStack stack, List<GunDefinition.AnimationCommand> commands) {
            if (nativePose != null) sampleNative(false);
            current = current.withCommandTrack(commandTrack(stack, commands, current.clipStartSeconds()));
        }

        public void onRemoved(Consumer<Sequence> onRemoved) {
            this.onRemoved = onRemoved;
        }

        private void removed() {
            if (phaseSink != null) { updateSnapshot(); phaseSink = null; }
            releaseNative();
            if (onRemoved != null) {
                onRemoved.accept(this);
            }
        }

        private void updateSnapshot() {
            long now = pausedAtMs > 0L ? pausedAtMs : System.currentTimeMillis();
            if (now > cachedAtMs) {
                sample(now);
            }
        }

        boolean ownedByCurrent(String ownerId) {
            return ownerId != null && !ownerId.isBlank() && Objects.equals(ownerId, current.ownerId());
        }

        private boolean ownedBy(String ownerId) {
            if (Objects.equals(ownerId, current.ownerId())) return true;
            for (Segment segment : queue) {
                if (Objects.equals(ownerId, segment.ownerId())) return true;
            }
            return false;
        }

        private boolean hasForeignOwner(String allowedOwnerId) {
            if (!current.ownerId().isBlank() && !Objects.equals(allowedOwnerId, current.ownerId())) return true;
            for (Segment segment : queue) {
                if (!segment.ownerId().isBlank() && !Objects.equals(allowedOwnerId, segment.ownerId())) return true;
            }
            return false;
        }

        private void pause(long nowMs) {
            if (pausedAtMs > 0L) return;
            prepare(nowMs);
            if (nativePose != null && recoveryDurationMs <= 0L) {
                controlNative(RuntimePose.ChannelControl.PAUSE);
                // Native pause prepares at its own timestamp; it may cross a
                // segment boundary after the preceding Java event query.
                sampleNative(false);
            }
            pausedAtMs = nowMs;
        }

        private void resume(long nowMs) {
            if (pausedAtMs <= 0L) return;
            if (nativePose != null && recoveryDurationMs <= 0L) controlNative(RuntimePose.ChannelControl.RESUME);
            if (recoveryDurationMs > 0L) recoveryStartedMs += Math.max(0L, nowMs - pausedAtMs);
            startedMs += Math.max(0L, nowMs - pausedAtMs);
            transitionStartedMs += Math.max(0L, nowMs - pausedAtMs);
            pausedAtMs = 0L;
            cachedAtMs = Long.MIN_VALUE;
        }

        private void roll(long nowMs) {
            while (!queue.isEmpty() && !current.loop() && !current.keepLastFrame()
                    && current.durationSeconds() > 0.0F) {
                float elapsed = (nowMs - startedMs) * 0.001F * current.speed();
                if (elapsed < current.durationSeconds()) {
                    break;
                }
                float overshoot = Math.max(0.0F, elapsed - current.durationSeconds());
                Segment previous = current;
                finishPhaseSegment();
                if (previous.commandTrack() != null) {
                    float end = previous.clipStartSeconds() + previous.durationSeconds();
                    pendingCommands.addAll(previous.commandTrack().poll(end, false, end));
                }
                current = queue.removeFirst();
                consumedPhaseTime = current.clipStartSeconds();
                sprintModeBlend = null;
                float carriedOvershoot = queuedHandoffOvershoot(
                        previous.logicalState(), current.logicalState(), overshoot);
                startedMs = nowMs - Math.round(
                        carriedOvershoot / Math.max(0.001F, current.speed()) * 1000.0F);
                // Never reuse the transition that preceded the outgoing segment. An explicitly
                // blended follow-up starts from that segment's endpoint, without visiting idle.
                transitionPreviousClip = current.incomingBlendSeconds() > 0.0F ? previous.clipName() : "";
                // A looped receiver also loops its paired sample. Freeze the outgoing
                // finite endpoint just inside its interval so it cannot wrap to frame zero.
                float previousEnd = previous.clipStartSeconds() + previous.durationSeconds();
                transitionPreviousTime = 0.0F;
                if (current.incomingBlendSeconds() > 0.0F) {
                    transitionPreviousTime = current.loop()
                            ? Math.max(previous.clipStartSeconds(), Math.nextDown(previousEnd)) : previousEnd;
                }
                transitionSeconds = current.incomingBlendSeconds();
                transitionStartedMs = startedMs;
                if (stride != null) stride = new AirborneSprintStride(sprintGrounded.getAsBoolean());
                cachedTransitionWeight = 0.0F;
                structuralChange.run();
            }
        }
    }

    public record Segment(String clipName, float durationSeconds, boolean loop, boolean keepLastFrame, float speed,
                          float clipStartSeconds, CommandTrack commandTrack, String logicalState, String ownerId,
                          float incomingBlendSeconds) {
        public Segment(String clipName, float durationSeconds, boolean loop, boolean keepLastFrame, float speed,
                       float clipStartSeconds, CommandTrack commandTrack, String logicalState, String ownerId) {
            this(clipName, durationSeconds, loop, keepLastFrame, speed, clipStartSeconds,
                    commandTrack, logicalState, ownerId, 0.0F);
        }
        public Segment {
            logicalState = logicalState == null || logicalState.isBlank() ? clipName : logicalState;
            ownerId = ownerId == null ? "" : ownerId;
        }

        private Segment withCommandTrack(CommandTrack commandTrack) {
            return new Segment(clipName, durationSeconds, loop, keepLastFrame, speed,
                    clipStartSeconds, commandTrack, logicalState, ownerId, incomingBlendSeconds);
        }
    }

    public record SuspendedChannels(Map<String, Sequence> sequences) {
        private static final SuspendedChannels EMPTY = new SuspendedChannels(Map.of());

        public SuspendedChannels {
            sequences = sequences == null || sequences.isEmpty() ? Map.of() : Map.copyOf(sequences);
        }

        public boolean isEmpty() {
            return sequences.isEmpty();
        }
    }

    public final class Track {
        private final String name;
        private boolean activated = true;
        private List<Consumer<Sequence>> onPlayedCallbacks;

        private Track(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        public boolean activated() {
            return activated;
        }

        public void setActivated(boolean activated) {
            if (this.activated == activated) return;
            this.activated = activated;
            structureChanged();
        }

        public void activate() {
            setActivated(true);
        }

        public void deactivate() {
            setActivated(false);
        }

        public boolean hasAnimation() {
            return live(name) != null;
        }

        public Sequence current() {
            return live(name);
        }

        public float progress() {
            Sequence sequence = current();
            return sequence == null ? 0.0F : sequence.progress();
        }

        public void clear() {
            Sequence sequence = channels.remove(name);
            if (sequence != null) {
                sequence.removed();
                structureChanged();
            }
        }

        public void play(Segment segment) {
            play(segment, 0.0F);
        }

        public void play(Segment segment, float transitionSeconds) {
            Sequence old = channels.get(name);
            TransitionPose retained = transitions.remove(name);
            String previousClip = "";
            float previousTime = 0.0F;
            SprintModeBlend modeBlend = null;
            if (old != null) {
                previousClip = old.clipName();
                previousTime = old.timeSeconds();
                Segment source = old.current;
                if ("sprint".equals(name) && sprintGrounded && transitionSeconds > 0.0F && source.durationSeconds() > 0.0F
                        && SprintModeBlend.switchesMode(source.logicalState(), segment.logicalState())) {
                    if (!segment.loop() && segment.durationSeconds() > 0.0F) {
                        transitionSeconds = Math.min(transitionSeconds, segment.durationSeconds() / segment.speed());
                    }
                    modeBlend = new SprintModeBlend(source.clipStartSeconds(), source.durationSeconds(),
                            source.speed(), source.loop(), previousTime, transitionSeconds);
                }
                if (nativePose == null) { channels.remove(name); old.removed(); }
            } else if (retained != null && retained.expiresAt() >= System.currentTimeMillis()) {
                previousClip = retained.clip();
                previousTime = retained.time();
                transitionSeconds = Math.max(transitionSeconds, retained.seconds());
            }
            Sequence sequence = new Sequence(segment, RuntimeAnimationChannelHandler.this::structureChanged,
                    previousClip, previousTime, transitionSeconds);
            if (persistentLoops.enabled()) {
                sequence.phaseSink = persistentLoops::advance;
                sequence.consumedPhaseTime = segment.clipStartSeconds();
            }
            if ("sprint".equals(name)) {
                sequence.sprintGrounded = () -> RuntimeAnimationChannelHandler.this.sprintGrounded;
                sequence.stride = new AirborneSprintStride(sprintGrounded);
                sequence.sprintModeBlend = modeBlend;
                sequence.sample(sequence.startedMs);
            }
            if (nativePose != null) {
                String key = old == null ? "sequence-" + (++nativeSequenceId) : old.nativeChannel();
                if (old == null && !previousClip.isBlank() && transitionSeconds > 0.0F) {
                    sequence.externalNativeTransition = new TransitionPose(previousClip, previousTime,
                            transitionSeconds, 0L);
                }
                sequence.attachNative(nativePose, key, nativeClipResolver, transitionSeconds);
                nativeSequences.add(sequence);
                sequence.nativeReleased = () -> nativeSequences.remove(sequence);
                if (old != null) {
                    channels.remove(name);
                    // The old clock was sampled above; the native channel now belongs to its successor.
                    old.phaseSink = null;
                    old.nativePose = null; // Ownership of this clock transferred to the replacement.
                    if (old.nativeReleased != null) { old.nativeReleased.run(); old.nativeReleased = null; }
                    old.removed();
                }
            }
            channels.put(name, sequence);
            structureChanged();
            handlePlayed(sequence);
        }

        public void append(Segment segment) {
            Sequence sequence = live(name);
            if (sequence == null) {
                play(segment);
                return;
            }
            sequence.append(segment);
        }

        public Track onPlayed(Consumer<Sequence> callback) {
            if (callback == null) return this;
            if (onPlayedCallbacks == null) {
                onPlayedCallbacks = new ArrayList<>();
            }
            onPlayedCallbacks.add(callback);
            return this;
        }

        private void handlePlayed(Sequence sequence) {
            if (onPlayedCallbacks == null) return;
            for (Consumer<Sequence> callback : onPlayedCallbacks) {
                callback.accept(sequence);
            }
        }
    }

    static float queuedHandoffOvershoot(String previousState, String nextState, float overshoot) {
        boolean authoredSprintLoopHandoff =
                ("sprint_in".equals(previousState) && "sprint_loop".equals(nextState))
                || ("super_sprint_in".equals(previousState)
                        && "super_sprint_loop".equals(nextState));
        return authoredSprintLoopHandoff ? 0.0F : Math.max(0.0F, overshoot);
    }

    public record AnimationCommandEvent(ItemStack stack, GunDefinition.AnimationCommand command) {}

    static final class CommandTrack {
        private final ItemStack stack;
        private final List<GunDefinition.AnimationCommand> commands;
        private int nextIndex;
        private float lastTime;

        CommandTrack(ItemStack stack, List<GunDefinition.AnimationCommand> commands, float clipStartSeconds) {
            this.stack = stack == null ? null : stack.copy();
            this.commands = commands.stream()
                    .filter(command -> command.time() >= clipStartSeconds)
                    .sorted(Comparator.comparingDouble(GunDefinition.AnimationCommand::time))
                    .toList();
            this.lastTime = clipStartSeconds;
        }

        List<AnimationCommandEvent> poll(float currentTime, boolean loop, float clipEndSeconds) {
            if (commands.isEmpty()) return List.of();
            boolean wrapped = loop && currentTime < lastTime;
            lastTime = currentTime;
            if (!wrapped && !due(currentTime)) return List.of();

            List<AnimationCommandEvent> events = new ArrayList<>();
            if (wrapped) {
                // Deliver the previous loop's tail before rewinding to the first command of this slice.
                emitThrough(clipEndSeconds, events);
                nextIndex = 0;
            }
            emitThrough(currentTime, events);
            return events;
        }

        private boolean due(float time) {
            return nextIndex < commands.size() && commands.get(nextIndex).time() <= time;
        }

        private void emitThrough(float time, List<AnimationCommandEvent> events) {
            while (due(time)) events.add(new AnimationCommandEvent(stack, commands.get(nextIndex++)));
        }
    }
}
