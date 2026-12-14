package com.sgr792.gwo.client.render.command;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class RenderCommandQueue {
    private final Deque<Frame> frames = new ArrayDeque<>();
    private final Deque<Frame> availableFrames = new ArrayDeque<>();

    public RenderCommandQueue() {
        frames.push(new Frame());
    }

    public void beginFrame() {
        Frame frame = availableFrames.pollFirst();
        frames.push(frame == null ? new Frame() : frame);
    }

    public void endFrame() {
        if (frames.size() > 1) {
            Frame released = frames.pop();
            release(released);
            availableFrames.offerFirst(released);
        } else {
            clear();
        }
    }

    public void add(RenderCommand command) {
        if (command == null) return;
        RenderCommand accepted = command.accept();
        Frame frame = current();
        try {
            frame.commands.add(accepted);
            frame.counts.merge(accepted.pass(), 1, Integer::sum);
        } catch (Throwable failure) {
            accepted.close();
            throw failure;
        }
    }

    public void replace(int index, RenderCommand command) {
        if (command == null) {
            drop(index);
            return;
        }
        RenderCommand accepted = command.accept();
        RenderCommand replaced;
        try {
            replaced = current().commands.set(index, accepted);
        } catch (Throwable failure) {
            accepted.close();
            throw failure;
        }
        replaced.close();
        recount(current());
    }

    public void drop(int index) {
        RenderCommand dropped = current().commands.remove(index);
        dropped.close();
        recount(current());
    }

    public int total() {
        return current().commands.size();
    }

    public int count(RenderCommandPass pass) {
        return current().counts.getOrDefault(pass, 0);
    }

    public List<RenderCommand> commands() {
        return Collections.unmodifiableList(current().commands);
    }

    public List<RenderCommand> commands(RenderCommandPass pass) {
        List<RenderCommand> commands = current().commands;
        if (pass == null || commands.isEmpty()) return List.of();
        return commands.stream().filter(command -> command.pass() == pass).toList();
    }

    public void execute(RenderCommandPass pass) {
        if (pass == null) return;
        try {
            for (RenderCommand command : List.copyOf(current().commands)) {
                if (command.pass() == pass) {
                    command.execute();
                }
            }
        } catch (Throwable failure) {
            clear();
            throw failure;
        }
    }

    public void clear() {
        release(current());
    }

    private Frame current() {
        return frames.peek();
    }

    private static void release(Frame frame) {
        for (RenderCommand command : frame.commands) command.close();
        frame.commands.clear();
        frame.counts.clear();
    }

    private static void recount(Frame frame) {
        frame.counts.clear();
        for (RenderCommand command : frame.commands) {
            frame.counts.merge(command.pass(), 1, Integer::sum);
        }
    }

    private static final class Frame {
        private final List<RenderCommand> commands = new ArrayList<>();
        private final Map<RenderCommandPass, Integer> counts = new EnumMap<>(RenderCommandPass.class);
    }
}
