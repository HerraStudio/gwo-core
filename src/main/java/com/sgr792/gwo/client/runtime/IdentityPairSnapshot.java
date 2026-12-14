package com.sgr792.gwo.client.runtime;

import java.util.function.Supplier;

/** Bounded, render-thread snapshot keyed by immutable input identities. */
public final class IdentityPairSnapshot<T> {
    private Object first,second;
    private T value;
    public void clear() {
        first = second = null;
        value = null;
    }

    public T get(Object first,Object second,Supplier<T> create){
        if(value==null||this.first!=first||this.second!=second){
            T next=create.get();
            this.first=first;this.second=second;value=next;
        }
        return value;
    }
}
