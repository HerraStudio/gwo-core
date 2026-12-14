package com.sgr792.gwo.client.render.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** World-fixed samples; age is measured in simulation ticks, independent of rendering FPS. */
final class SmokeRibbonTrail {
    static final int MAX_NODES=80;
    static final double LIFETIME=24, SPACING=1.5;
    record Node(Vec3 position,double born,double distance) { }
    final List<Node> nodes=new ArrayList<>(MAX_NODES);
    private Vec3 previous;
    private double previousTime, remaining=SPACING, distance;
    private Node head;
    SmokeRibbonTrail(Vec3 origin,double time) {
        previous=origin; previousTime=time;
        head=new Node(origin,time,0); nodes.add(head);
    }
    void append(Vec3 point,double time) {
        if(time<=previousTime)return;
        double length=previous.distanceTo(point);
        if(length<1e-8)return;
        double cursor=remaining;
        int work=0;
        while(cursor<=length && work++<MAX_NODES) {
            double fraction=cursor/length;
            if(nodes.size()==MAX_NODES)nodes.removeFirst();
            nodes.add(new Node(previous.lerp(point,fraction),previousTime+(time-previousTime)*fraction,distance+cursor));
            cursor+=SPACING;
        }
        remaining=cursor>length?cursor-length:SPACING;
        distance+=length; previous=point; previousTime=time;
        head=new Node(point,time,distance);
    }
    Vec3 sample(double time) {
        Node previous=nodes.isEmpty()?head:nodes.getFirst();
        if(time<=previous.born())return previous.position();
        for(int i=1;i<=nodes.size();i++) {
            Node next=i<nodes.size()?nodes.get(i):head;
            if(time<=next.born()) {
                double t=(time-previous.born())/Math.max(1e-9,next.born()-previous.born());
                return previous.position().lerp(next.position(),t);
            }
            previous=next;
        }
        return head.position();
    }
    void prune(double now) { nodes.removeIf(node->now-node.born()>LIFETIME); }
    Node head() { return head; }
    boolean expired(double now) { return now-head.born()>LIFETIME; }
    static float alpha(double age) {
        if(age<=0 || age>=LIFETIME)return 0;
        // Keep the freshly deposited smoke readable before it disperses (ticks: 20 = 1 s).
        double t=Math.max(0,(age-4)/(LIFETIME-4));
        double fade=1-t*t*(3-2*t);
        return (float)(.62*Math.min(1,age/.6)*fade);
    }
    static float width(double age) {
        double t=Math.max(0,Math.min(1,age/LIFETIME));
        return (float)(.06+.12*t);
    }
}
